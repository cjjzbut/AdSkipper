package com.example.adskipper.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SkipRecord(
    val packageName: String,
    val appName: String,
    val matchedText: String,
    val method: String,
    val timestamp: Long
)

data class SkipSettings(
    val isEnabled: Boolean = true,
    val showToast: Boolean = true,
    val useGestureFallback: Boolean = true,
    val launchWindowOnly: Boolean = true,
    val launchWindowSeconds: Int = 6,
    val customKeywords: Set<String> = emptySet(),
    val whitelistPackages: Set<String> = DEFAULT_WHITELIST
) {
    companion object {
        val DEFAULT_WHITELIST = setOf(
            "com.android.systemui",
            "com.android.settings",
            "com.android.launcher",
            "com.android.launcher3",
            "com.miui.home",
            "com.huawei.android.launcher",
            "com.oppo.launcher",
            "com.bbk.launcher2",
            "com.sec.android.app.launcher",
            "com.google.android.apps.nexuslauncher",
            "com.android.inputmethod.latin",
            "com.sohu.inputmethod.sogou",
            "com.baidu.input"
        )
    }
}

object AppPreferences {
    private const val PREF_NAME = "ad_skipper_prefs"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_SHOW_TOAST = "show_toast"
    private const val KEY_GESTURE_FALLBACK = "gesture_fallback"
    private const val KEY_LAUNCH_WINDOW_ONLY = "launch_window_only"
    private const val KEY_TOTAL_SKIPPED = "total_skipped"
    private const val KEY_TODAY_SKIPPED = "today_skipped"
    private const val KEY_TODAY_DATE = "today_date"
    private const val KEY_CUSTOM_KEYWORDS = "custom_keywords"
    private const val KEY_WHITELIST = "whitelist_packages"
    private const val KEY_RECENT_LOGS = "recent_logs"
    private const val MAX_LOGS = 30

    private val _settings = MutableStateFlow(SkipSettings())
    val settings: StateFlow<SkipSettings> = _settings.asStateFlow()

    private val _totalSkipped = MutableStateFlow(0)
    val totalSkipped: StateFlow<Int> = _totalSkipped.asStateFlow()

    private val _todaySkipped = MutableStateFlow(0)
    val todaySkipped: StateFlow<Int> = _todaySkipped.asStateFlow()

    private val _recentLogs = MutableStateFlow<List<SkipRecord>>(emptyList())
    val recentLogs: StateFlow<List<SkipRecord>> = _recentLogs.asStateFlow()

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = prefs(context)
            val savedWhitelist = prefs.getStringSet(KEY_WHITELIST, null)
                ?: SkipSettings.DEFAULT_WHITELIST
            val savedKeywords = prefs.getStringSet(KEY_CUSTOM_KEYWORDS, emptySet()) ?: emptySet()

            _settings.value = SkipSettings(
                isEnabled = prefs.getBoolean(KEY_ENABLED, true),
                showToast = prefs.getBoolean(KEY_SHOW_TOAST, true),
                useGestureFallback = prefs.getBoolean(KEY_GESTURE_FALLBACK, true),
                launchWindowOnly = prefs.getBoolean(KEY_LAUNCH_WINDOW_ONLY, true),
                customKeywords = savedKeywords.toSet(),
                whitelistPackages = savedWhitelist.toSet()
            )

            _totalSkipped.value = prefs.getInt(KEY_TOTAL_SKIPPED, 0)
            _todaySkipped.value = loadTodayCount(prefs)
            _recentLogs.value = loadLogs(prefs)
            initialized = true
        }
    }

    fun updateSettings(context: Context, transform: (SkipSettings) -> SkipSettings) {
        init(context)
        val updated = transform(_settings.value)
        _settings.value = updated
        prefs(context).edit()
            .putBoolean(KEY_ENABLED, updated.isEnabled)
            .putBoolean(KEY_SHOW_TOAST, updated.showToast)
            .putBoolean(KEY_GESTURE_FALLBACK, updated.useGestureFallback)
            .putBoolean(KEY_LAUNCH_WINDOW_ONLY, updated.launchWindowOnly)
            .putStringSet(KEY_CUSTOM_KEYWORDS, updated.customKeywords)
            .putStringSet(KEY_WHITELIST, updated.whitelistPackages)
            .apply()
    }

    fun recordSkip(context: Context, record: SkipRecord) {
        init(context)
        val prefs = prefs(context)
        val todayStr = currentDateString()
        val storedDate = prefs.getString(KEY_TODAY_DATE, "")
        val newToday = if (storedDate == todayStr) {
            prefs.getInt(KEY_TODAY_SKIPPED, 0) + 1
        } else {
            1
        }
        val newTotal = prefs.getInt(KEY_TOTAL_SKIPPED, 0) + 1

        val updatedLogs = (listOf(record) + _recentLogs.value).take(MAX_LOGS)
        _totalSkipped.value = newTotal
        _todaySkipped.value = newToday
        _recentLogs.value = updatedLogs

        prefs.edit()
            .putInt(KEY_TOTAL_SKIPPED, newTotal)
            .putInt(KEY_TODAY_SKIPPED, newToday)
            .putString(KEY_TODAY_DATE, todayStr)
            .putString(KEY_RECENT_LOGS, serializeLogs(updatedLogs))
            .apply()
    }

    fun clearLogs(context: Context) {
        init(context)
        _recentLogs.value = emptyList()
        prefs(context).edit().remove(KEY_RECENT_LOGS).apply()
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    private fun currentDateString(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun loadTodayCount(prefs: SharedPreferences): Int {
        val todayStr = currentDateString()
        return if (prefs.getString(KEY_TODAY_DATE, "") == todayStr) {
            prefs.getInt(KEY_TODAY_SKIPPED, 0)
        } else {
            0
        }
    }

    private fun serializeLogs(logs: List<SkipRecord>): String {
        val arr = JSONArray()
        for (item in logs) {
            arr.put(
                JSONObject().apply {
                    put("pkg", item.packageName)
                    put("app", item.appName)
                    put("text", item.matchedText)
                    put("method", item.method)
                    put("ts", item.timestamp)
                }
            )
        }
        return arr.toString()
    }

    private fun loadLogs(prefs: SharedPreferences): List<SkipRecord> {
        val raw = prefs.getString(KEY_RECENT_LOGS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        SkipRecord(
                            packageName = obj.optString("pkg"),
                            appName = obj.optString("app"),
                            matchedText = obj.optString("text"),
                            method = obj.optString("method"),
                            timestamp = obj.optLong("ts")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
