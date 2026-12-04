package com.android.ty.systemservices

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.android.ty.systemservices.compose.ui.widget.PillActionButton
import com.android.ty.systemservices.log.CrashStore
import com.android.ty.systemservices.log.LogCleaner
import com.android.ty.systemservices.log.LogSettings
import com.android.ty.systemservices.log.RuntimeLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

private const val TAB_RUNTIME = 0
private const val TAB_SYSTEM = 1
private const val TAB_CRASH = 2

/** 自动刷新间隔：太短会一直抢焦点，太长又看不到实时日志 */
private const val AUTO_REFRESH_MS = 2_000L

/** 日志正文用等宽字体，时间戳和 tag 才能对齐 */
private val LogTextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 11.sp,
    lineHeight = 16.sp,
)

/**
 * 应用日志界面。
 *
 * 三个页签：
 * - 运行日志：本进程的 logcat，默认 2 秒自动刷新，可关闭；
 * - 系统日志：整机 logcat（不加 `--pid`），手动刷新；
 * - 崩溃记录：未捕获异常落盘的完整堆栈。
 *
 * 内容都支持长按选择，工具栏上有「复制全部」「分享」；底部固定一条清理栏，
 * 显示日志文件占用，并用胶囊按钮一次性清空（[LogCleaner]，与
 * [LogUserActivity] 共用同一份清理逻辑）。
 *
 * 日志获取开关关闭时（[LogSettings]），这里不再读 logcat，只显示提示。
 */
@Composable
fun LogScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(TAB_RUNTIME) }
    var runtimeText by remember { mutableStateOf("") }
    var systemText by remember { mutableStateOf("") }
    var crashText by remember { mutableStateOf("") }
    var autoRefresh by remember { mutableStateOf(true) }
    var captureEnabled by remember { mutableStateOf(LogSettings.isCaptureEnabled(context)) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var stats by remember { mutableStateOf(LogCleaner.stats(context)) }

    // 从设置页返回时同步开关状态；关闭后立即清空已加载内容
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                captureEnabled = LogSettings.isCaptureEnabled(context)
                stats = LogCleaner.stats(context)
                if (!captureEnabled) {
                    runtimeText = ""
                    systemText = ""
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(tab, refreshTick, autoRefresh, captureEnabled) {
        if (!captureEnabled) return@LaunchedEffect

        when (tab) {
            TAB_RUNTIME -> {
                runtimeText = withContext(Dispatchers.IO) { RuntimeLog.dump(context) }
                if (autoRefresh) {
                    while (true) {
                        delay(AUTO_REFRESH_MS)
                        runtimeText = withContext(Dispatchers.IO) { RuntimeLog.dump(context) }
                    }
                }
            }

            TAB_SYSTEM -> systemText = withContext(Dispatchers.IO) { RuntimeLog.dumpSystem(context) }

            else -> crashText = withContext(Dispatchers.IO) { buildCrashText(context) }
        }
    }

    val currentText = when (tab) {
        TAB_RUNTIME -> runtimeText
        TAB_SYSTEM -> systemText
        else -> crashText
    }
    val errorColor = MaterialTheme.colorScheme.error
    val warningColor = MaterialTheme.colorScheme.tertiary
    val normalColor = MaterialTheme.colorScheme.onSurface

    Column(modifier = modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab) {
            Tab(
                selected = tab == TAB_RUNTIME,
                onClick = { tab = TAB_RUNTIME },
                text = { Text(stringResource(R.string.log_tab_runtime)) },
            )
            Tab(
                selected = tab == TAB_SYSTEM,
                onClick = { tab = TAB_SYSTEM },
                text = { Text(stringResource(R.string.log_tab_system)) },
            )
            Tab(
                selected = tab == TAB_CRASH,
                onClick = { tab = TAB_CRASH },
                text = { Text(stringResource(R.string.log_tab_crash)) },
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { refreshTick++ }) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = stringResource(R.string.log_action_refresh),
                )
            }
            IconButton(
                enabled = currentText.isNotBlank(),
                onClick = { copyToClipboard(context, currentText) },
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = stringResource(R.string.log_action_copy),
                )
            }
            IconButton(
                enabled = currentText.isNotBlank(),
                onClick = { share(context, currentText) },
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = stringResource(R.string.log_action_share),
                )
            }

            Spacer(Modifier.weight(1f))

            // 只有本进程日志适合自动刷新：系统日志量大，自动刷会一直滚动
            if (tab == TAB_RUNTIME && captureEnabled) {
                Text(
                    text = stringResource(R.string.log_auto_refresh),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Switch(
                    checked = autoRefresh,
                    onCheckedChange = { autoRefresh = it },
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }

        HorizontalDivider()

        Box(modifier = Modifier.weight(1f)) {
            when {
                !captureEnabled -> Text(
                    text = stringResource(R.string.log_capture_off_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 32.dp),
                )

                currentText.isBlank() -> Text(
                    text = stringResource(
                        when (tab) {
                            TAB_RUNTIME -> R.string.log_empty_runtime
                            TAB_SYSTEM -> R.string.log_empty_system
                            else -> R.string.log_empty_crash
                        }
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center),
                )

                else -> {
                    val lines = remember(currentText) { currentText.lines() }
                    SelectionContainer {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            items(lines.size) { index ->
                                val line = lines[index]
                                Text(
                                    text = line,
                                    style = LogTextStyle,
                                    color = when {
                                        line.contains(" E ") || line.contains(" F ") -> errorColor
                                        line.contains(" W ") -> warningColor
                                        else -> normalColor
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider()

        LogCleanBar(
            stats = stats,
            onClear = {
                val removed = LogCleaner.clearAll(context)
                stats = LogCleaner.stats(context)
                crashText = ""
                refreshTick++
                Toast.makeText(
                    context,
                    context.getString(R.string.log_files_cleared, removed.count),
                    Toast.LENGTH_SHORT,
                ).show()
            },
        )
    }
}

/**
 * 底部清理栏：左边显示占用（文件数 + 体积），右边一个胶囊按钮。
 *
 * 与 [LogUserActivity] 里的清理按钮调用同一个 [LogCleaner.clearAll]，
 * 这里直接原地刷新状态，不需要跳页。
 */
@Composable
private fun LogCleanBar(stats: LogCleaner.Stats, onClear: () -> Unit) {
    val context = LocalContext.current
    Surface(
        // 与正文拉开一层，深色模式下也能看出是独立的底栏
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.log_storage_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = if (stats.isEmpty) {
                        stringResource(R.string.log_storage_empty)
                    } else {
                        stringResource(
                            R.string.log_storage_value,
                            stats.count,
                            Formatter.formatFileSize(context, stats.bytes),
                        )
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            PillActionButton(
                text = stringResource(R.string.log_action_clear_files),
                icon = Icons.Filled.DeleteSweep,
                enabled = !stats.isEmpty,
                onClick = onClear,
            )
        }
    }
}

private fun buildCrashText(context: Context): String {
    val files: List<File> = CrashStore.list(context)
    if (files.isEmpty()) return ""
    return files.joinToString(separator = "\n\n" + "─".repeat(48) + "\n\n") { file ->
        "${file.name}\n\n" + CrashStore.read(file)
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.log_title), text))
    Toast.makeText(context, R.string.log_copied, Toast.LENGTH_SHORT).show()
}

private fun share(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.log_title))
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.log_action_share)))
    }
}
