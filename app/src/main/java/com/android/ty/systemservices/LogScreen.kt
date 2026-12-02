package com.android.ty.systemservices

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.android.ty.systemservices.log.CrashStore
import com.android.ty.systemservices.log.RuntimeLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

private const val TAB_RUNTIME = 0
private const val TAB_CRASH = 1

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
 * 两个页签：
 * - 运行日志：本进程的 logcat，默认 2 秒自动刷新，可关闭；
 * - 崩溃记录：未捕获异常落盘的完整堆栈，可清空。
 *
 * 两个页签的内容都支持长按选择，工具栏上还有「复制全部」「分享」，
 * 方便直接把整段日志贴给开发者。
 */
@Composable
fun LogScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(TAB_RUNTIME) }
    var runtimeText by remember { mutableStateOf("") }
    var crashText by remember { mutableStateOf("") }
    var autoRefresh by remember { mutableStateOf(true) }
    var refreshTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(tab, refreshTick, autoRefresh) {
        when (tab) {
            TAB_RUNTIME -> {
                runtimeText = withContext(Dispatchers.IO) { RuntimeLog.dump() }
                if (autoRefresh) {
                    while (true) {
                        delay(AUTO_REFRESH_MS)
                        runtimeText = withContext(Dispatchers.IO) { RuntimeLog.dump() }
                    }
                }
            }

            else -> crashText = withContext(Dispatchers.IO) { buildCrashText(context) }
        }
    }

    val currentText = if (tab == TAB_RUNTIME) runtimeText else crashText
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
            if (tab == TAB_CRASH) {
                IconButton(
                    enabled = crashText.isNotBlank(),
                    onClick = {
                        CrashStore.deleteAll(context)
                        crashText = ""
                        refreshTick++
                        Toast.makeText(context, R.string.log_cleared, Toast.LENGTH_SHORT).show()
                    },
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.log_action_clear),
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            if (tab == TAB_RUNTIME) {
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

        Box(modifier = Modifier.fillMaxSize()) {
            if (currentText.isBlank()) {
                Text(
                    text = stringResource(
                        if (tab == TAB_RUNTIME) R.string.log_empty_runtime else R.string.log_empty_crash
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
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
