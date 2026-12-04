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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.android.ty.systemservices.log.LogSettings
import com.android.ty.systemservices.log.RuntimeLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 日志正文用等宽字体，时间戳和 tag 才能对齐 */
private val SystemLogTextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 11.sp,
    lineHeight = 16.sp,
)

/**
 * 系统日志页（面向使用者）。
 *
 * 只展示**整机** logcat（[RuntimeLog.dumpSystem]，不加 `--pid`），不做页签、不显示应用内
 * 崩溃记录：这一页的用途是让使用者复制一段完整日志发给开发者，所以主按钮就是
 * 「复制全部」，旁边保留分享。
 *
 * 日志获取开关关闭时（[LogSettings]）不执行任何 logcat 命令，只显示提示。
 */
@Composable
fun LogUserScreen() {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var captureEnabled by remember { mutableStateOf(LogSettings.isCaptureEnabled(context)) }
    var refreshTick by remember { mutableIntStateOf(0) }

    // 从别处返回时重新判断开关，关闭时立即清空已加载内容
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val enabled = LogSettings.isCaptureEnabled(context)
                if (enabled != captureEnabled) {
                    captureEnabled = enabled
                    if (!enabled) text = ""
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(refreshTick, captureEnabled) {
        if (!captureEnabled) return@LaunchedEffect
        text = withContext(Dispatchers.IO) { RuntimeLog.dumpSystem(context) }
    }

    val errorColor = MaterialTheme.colorScheme.error
    val warningColor = MaterialTheme.colorScheme.tertiary
    val normalColor = MaterialTheme.colorScheme.onSurface
    val lineCount = remember(text) { if (text.isBlank()) 0 else text.lines().size }

    Column(modifier = Modifier.fillMaxSize()) {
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
                enabled = text.isNotBlank(),
                onClick = { share(context, text) },
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = stringResource(R.string.log_action_share),
                )
            }

            Text(
                text = stringResource(R.string.log_line_count, lineCount),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp),
            )

            Box(modifier = Modifier.weight(1f))

            // 这页唯一的主动作：复制整段发给开发者
            PillActionButton(
                text = stringResource(R.string.log_action_copy),
                icon = Icons.Filled.ContentCopy,
                enabled = text.isNotBlank(),
                onClick = { copyToClipboard(context, text) },
            )
        }

        HorizontalDivider()

        Box(modifier = Modifier.fillMaxSize()) {
            when {
                !captureEnabled -> Text(
                    text = stringResource(R.string.log_capture_off_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 32.dp),
                )

                text.isBlank() -> Text(
                    text = stringResource(R.string.log_empty_system),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center),
                )

                else -> {
                    val lines = remember(text) { text.lines() }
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
                                    style = SystemLogTextStyle,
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
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.log_system_title), text))
    Toast.makeText(context, R.string.log_copied, Toast.LENGTH_SHORT).show()
}

private fun share(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.log_system_title))
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.log_action_share)))
    }
}
