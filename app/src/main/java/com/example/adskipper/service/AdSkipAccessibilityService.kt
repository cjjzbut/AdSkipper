package com.example.adskipper.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.pm.PackageManager
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.example.adskipper.data.AppPreferences
import com.example.adskipper.data.BuiltInRules
import com.example.adskipper.data.SkipRecord
import java.util.concurrent.ConcurrentHashMap

class AdSkipAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentPackage: String? = null
    private var packageEnteredAt: Long = 0L
    private var lastScanAt: Long = 0L
    private val lastSkipPerPackage = ConcurrentHashMap<String, Long>()

    private val screenWidth: Int
        get() = resources.displayMetrics.widthPixels
    private val screenHeight: Int
        get() = resources.displayMetrics.heightPixels

    override fun onServiceConnected() {
        super.onServiceConnected()
        AppPreferences.init(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val settings = AppPreferences.settings.value
        if (!settings.isEnabled) return

        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName || pkg in settings.whitelistPackages) return

        val now = System.currentTimeMillis()

        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (pkg != currentPackage) {
                currentPackage = pkg
                packageEnteredAt = now
            }
        }

        // Launch-window optimization: only scan within N seconds after entering a new app
        if (settings.launchWindowOnly) {
            val windowMs = settings.launchWindowSeconds * 1000L
            if (now - packageEnteredAt > windowMs) return
        }

        // Cooldown after a successful skip in the same app
        val lastSkip = lastSkipPerPackage[pkg] ?: 0L
        if (now - lastSkip < SKIP_COOLDOWN_MS) return

        // Throttle scanning frequency to keep CPU usage minimal
        if (now - lastScanAt < SCAN_THROTTLE_MS) return
        lastScanAt = now

        val root = rootInActiveWindow ?: return
        val match = findSkipCandidate(root, pkg, settings.customKeywords) ?: return

        val rect = Rect()
        match.node.getBoundsInScreen(rect)
        if (!isValidButtonBounds(rect)) return

        val clicked = tryPerformClick(match.node)
        val method = when {
            clicked -> "控件点击"
            settings.useGestureFallback && dispatchTapGesture(rect) -> "手势点击"
            else -> null
        }

        if (method != null) {
            lastSkipPerPackage[pkg] = now
            val appName = resolveAppName(pkg)
            AppPreferences.recordSkip(
                this,
                SkipRecord(
                    packageName = pkg,
                    appName = appName,
                    matchedText = match.label,
                    method = method,
                    timestamp = now
                )
            )
            if (settings.showToast) {
                mainHandler.post {
                    Toast.makeText(this, "已跳过 $appName 广告", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onInterrupt() {
        // No-op
    }

    private data class SkipCandidate(
        val node: AccessibilityNodeInfo,
        val label: String
    )

    private fun findSkipCandidate(
        root: AccessibilityNodeInfo,
        pkg: String,
        customKeywords: Set<String>
    ): SkipCandidate? {
        val appRule = BuiltInRules.APP_RULES[pkg]
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0

        while (queue.isNotEmpty() && visited < MAX_NODES_TO_VISIT) {
            val node = queue.removeFirst()
            visited++

            if (!node.isVisibleToUser) {
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { queue.add(it) }
                }
                continue
            }

            val viewId = node.viewIdResourceName.orEmpty()
            val viewIdLower = viewId.lowercase()
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val candidateText = when {
                text.isNotEmpty() -> text
                desc.isNotEmpty() -> desc
                else -> ""
            }

            // 1. 优先匹配内置 App 专属规则（精确 viewId 或专属关键词）
            if (appRule != null) {
                if (viewId.isNotEmpty() && appRule.viewIds.any { viewId.equals(it, ignoreCase = true) }) {
                    return SkipCandidate(node, candidateText.ifEmpty { viewId.substringAfterLast('/') })
                }
                if (candidateText.isNotEmpty() && appRule.keywords.any { candidateText.contains(it, ignoreCase = true) }) {
                    return SkipCandidate(node, candidateText)
                }
            }

            // 2. 匹配通用文本 / 正则 / 用户自定义关键词
            if (candidateText.isNotEmpty() && candidateText.length <= MAX_LABEL_LENGTH) {
                if (matchesSkipPattern(candidateText, customKeywords)) {
                    return SkipCandidate(node, candidateText)
                }
            }

            // 3. 兜底匹配主流广告 SDK 的跳过控件 ID
            if (viewIdLower.isNotEmpty() && BuiltInRules.SDK_VIEW_ID_HINTS.any { viewIdLower.contains(it) }) {
                if (node.isClickable || hasClickableParent(node)) {
                    return SkipCandidate(node, candidateText.ifEmpty { viewId.substringAfterLast('/') })
                }
            }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun matchesSkipPattern(text: String, customKeywords: Set<String>): Boolean {
        if (customKeywords.any { kw -> kw.isNotBlank() && text.contains(kw, ignoreCase = true) }) {
            return true
        }
        if (BuiltInRules.EXACT_SKIP_KEYWORDS.any { text.equals(it, ignoreCase = true) }) {
            return true
        }
        return BuiltInRules.SKIP_REGEXES.any { it.matches(text) }
    }

    private fun isValidButtonBounds(rect: Rect): Boolean {
        if (rect.isEmpty || rect.width() <= 0 || rect.height() <= 0) return false
        // Reject oversized containers (e.g., full-screen ad banners)
        if (rect.width() > screenWidth * 0.55f || rect.height() > screenHeight * 0.25f) {
            return false
        }
        // Reject off-screen nodes
        if (rect.right <= 0 || rect.bottom <= 0 || rect.left >= screenWidth || rect.top >= screenHeight) {
            return false
        }
        return true
    }

    private fun tryPerformClick(node: AccessibilityNodeInfo): Boolean {
        var target: AccessibilityNodeInfo? = node
        var depth = 0
        while (target != null && depth < 4) {
            if (target.isClickable && target.isEnabled) {
                if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true
                }
            }
            target = target.parent
            depth++
        }
        return false
    }

    private fun hasClickableParent(node: AccessibilityNodeInfo): Boolean {
        var parent = node.parent
        var depth = 0
        while (parent != null && depth < 3) {
            if (parent.isClickable) return true
            parent = parent.parent
            depth++
        }
        return false
    }

    private fun dispatchTapGesture(rect: Rect): Boolean {
        val x = rect.centerX().toFloat().coerceIn(1f, (screenWidth - 1).toFloat())
        val y = rect.centerY().toFloat().coerceIn(1f, (screenHeight - 1).toFloat())
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 40L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    private fun resolveAppName(pkg: String): String {
        return try {
            val info = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(info).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            pkg
        }
    }

    companion object {
        private const val SCAN_THROTTLE_MS = 120L
        private const val SKIP_COOLDOWN_MS = 1800L
        private const val MAX_NODES_TO_VISIT = 120
        private const val MAX_LABEL_LENGTH = 16


    }
}
