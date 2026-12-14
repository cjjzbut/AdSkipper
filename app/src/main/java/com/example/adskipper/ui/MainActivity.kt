package com.example.adskipper.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.adskipper.data.AppPreferences
import com.example.adskipper.data.BuiltInRules
import com.example.adskipper.data.SkipRecord
import com.example.adskipper.service.AdSkipAccessibilityService
import com.example.adskipper.ui.theme.AdSkipperTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppPreferences.init(this)

        setContent {
            AdSkipperTheme {
                AdSkipperScreen()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdSkipperScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var serviceRunning by remember { mutableStateOf(isAccessibilityServiceEnabled(context)) }
    var ignoringBattery by remember { mutableStateOf(isIgnoringBatteryOptimizations(context)) }
    var showKeywordDialog by remember { mutableStateOf(false) }

    val settings by AppPreferences.settings.collectAsState()
    val totalSkipped by AppPreferences.totalSkipped.collectAsState()
    val todaySkipped by AppPreferences.todaySkipped.collectAsState()
    val recentLogs by AppPreferences.recentLogs.collectAsState()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                serviceRunning = isAccessibilityServiceEnabled(context)
                ignoringBattery = isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("开屏跳过助手", fontWeight = FontWeight.SemiBold) }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ServiceStatusCard(
                    isRunning = serviceRunning,
                    onOpenSettings = {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                )
            }

            item {
                StatsCard(todaySkipped = todaySkipped, totalSkipped = totalSkipped)
            }

            if (!ignoringBattery) {
                item {
                    BatteryTipCard(
                        onRequestIgnore = {
                            val intent = Intent(
                                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:${context.packageName}")
                            )
                            context.startActivity(intent)
                        }
                    )
                }
            }

            item {
                SettingsCard(
                    isEnabled = settings.isEnabled,
                    showToast = settings.showToast,
                    useGestureFallback = settings.useGestureFallback,
                    launchWindowOnly = settings.launchWindowOnly,
                    customKeywords = settings.customKeywords,
                    onToggleEnabled = { v ->
                        AppPreferences.updateSettings(context) { it.copy(isEnabled = v) }
                    },
                    onToggleToast = { v ->
                        AppPreferences.updateSettings(context) { it.copy(showToast = v) }
                    },
                    onToggleGesture = { v ->
                        AppPreferences.updateSettings(context) { it.copy(useGestureFallback = v) }
                    },
                    onToggleLaunchWindow = { v ->
                        AppPreferences.updateSettings(context) { it.copy(launchWindowOnly = v) }
                    },
                    onAddKeyword = { showKeywordDialog = true },
                    onRemoveKeyword = { kw ->
                        AppPreferences.updateSettings(context) {
                            it.copy(customKeywords = it.customKeywords - kw)
                        }
                    }
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "最近跳过记录",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (recentLogs.isNotEmpty()) {
                        IconButton(onClick = { AppPreferences.clearLogs(context) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "清空记录")
                        }
                    }
                }
            }

            if (recentLogs.isEmpty()) {
                item {
                    Text(
                        text = "暂无跳过记录。开启无障碍服务后，打开带开屏广告的应用即可自动跳过。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 24.dp)
                    )
                }
            } else {
                items(recentLogs) { record ->
                    SkipLogRow(record)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }

    if (showKeywordDialog) {
        AddKeywordDialog(
            onDismiss = { showKeywordDialog = false },
            onConfirm = { keyword ->
                if (keyword.isNotBlank()) {
                    AppPreferences.updateSettings(context) {
                        it.copy(customKeywords = it.customKeywords + keyword.trim())
                    }
                }
                showKeywordDialog = false
            }
        )
    }
}

@Composable
private fun ServiceStatusCard(isRunning: Boolean, onOpenSettings: () -> Unit) {
    val containerColor = if (isRunning) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val contentColor = if (isRunning) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = containerColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (isRunning) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = contentColor
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = if (isRunning) "无障碍服务已开启" else "无障碍服务未开启",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = contentColor
                    )
                    Text(
                        text = if (isRunning) "正在本地监测开屏跳过按钮" else "需要授予无障碍权限才能自动跳过",
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.85f)
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(onClick = onOpenSettings) {
                Text(if (isRunning) "去管理" else "去开启")
            }
        }
    }
}

@Composable
private fun StatsCard(todaySkipped: Int, totalSkipped: Int) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = todaySkipped.toString(),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text("今日跳过", style = MaterialTheme.typography.bodySmall)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = totalSkipped.toString(),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text("累计跳过", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun BatteryTipCard(onRequestIgnore: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null)
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "建议关闭电池优化，防止后台无障碍服务被系统杀掉",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            FilledTonalButton(onClick = onRequestIgnore) {
                Text("允许")
            }
        }
    }
}

@Composable
private fun SettingsCard(
    isEnabled: Boolean,
    showToast: Boolean,
    useGestureFallback: Boolean,
    launchWindowOnly: Boolean,
    customKeywords: Set<String>,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleToast: (Boolean) -> Unit,
    onToggleGesture: (Boolean) -> Unit,
    onToggleLaunchWindow: (Boolean) -> Unit,
    onAddKeyword: () -> Unit,
    onRemoveKeyword: (String) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "跳过设置",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))

            SettingSwitchRow(
                title = "启用自动跳过",
                subtitle = "总开关，关闭后暂停所有检测",
                checked = isEnabled,
                onCheckedChange = onToggleEnabled
            )
            SettingSwitchRow(
                title = "跳过提示 (Toast)",
                subtitle = "成功跳过广告时在底部弹出简短提示",
                checked = showToast,
                onCheckedChange = onToggleToast
            )
            SettingSwitchRow(
                title = "手势点击兜底",
                subtitle = "当普通控件点击无效时，自动模拟屏幕坐标点击",
                checked = useGestureFallback,
                onCheckedChange = onToggleGesture
            )
            SettingSwitchRow(
                title = "仅在启动窗口期检测 (6秒)",
                subtitle = "仅在切换应用前 6 秒内检测，省电且防止误触",
                checked = launchWindowOnly,
                onCheckedChange = onToggleLaunchWindow
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("自定义匹配关键词", style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onAddKeyword) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("添加")
                }
            }

            if (customKeywords.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    customKeywords.forEach { kw ->
                        SuggestionChip(
                            onClick = { onRemoveKeyword(kw) },
                            label = { Text("$kw ×") }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SkipLogRow(record: SkipRecord) {
    val timeStr = remember(record.timestamp) {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(record.timestamp))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = record.appName,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "匹配: “${record.matchedText}” · ${record.method}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = timeStr,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AddKeywordDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加自定义关键词") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("例如：关闭、进入首页") },
                singleLine = true
            )
        },
        confirmButton = {
            Button(onClick = { onConfirm(text) }) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

private fun isAccessibilityServiceEnabled(context: Context): Boolean {
    val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
    return enabledServices.any {
        it.resolveInfo.serviceInfo.packageName == context.packageName &&
            it.resolveInfo.serviceInfo.name == AdSkipAccessibilityService::class.java.name
    }
}

private fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}
