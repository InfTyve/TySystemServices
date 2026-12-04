package com.android.ty.systemservices

import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.android.ty.systemservices.compose.ui.widget.AdaptiveContentGrid
import com.android.ty.systemservices.compose.ui.widget.BaseWidget
import com.android.ty.systemservices.compose.ui.widget.InfoTipCard
import com.android.ty.systemservices.compose.ui.widget.PillActionButton
import com.android.ty.systemservices.compose.ui.widget.SegmentedColumn
import com.android.ty.systemservices.log.LogCleaner
import com.android.ty.systemservices.log.LogSettings

/**
 * 日志存储页：只看「占了多少、能不能清」，不展示日志正文。
 *
 * 「占用」和「采集状态」放在同一个 [SegmentedColumn] 里，渲染成一张粘连卡片，
 * 不再各占一张卡。
 *
 * 清理动作收敛在 [LogCleaner]，与 [LogScreen] 底部按钮完全一致。
 * 日志获取开关在开发者页，这里只显示状态。
 */
@Composable
fun LogStorageScreen() {
    val context = LocalContext.current
    var stats by remember { mutableStateOf(LogCleaner.stats(context)) }
    var captureEnabled by remember { mutableStateOf(LogSettings.isCaptureEnabled(context)) }

    // 从设置页/日志页返回时刷新占用与开关状态
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                stats = LogCleaner.stats(context)
                captureEnabled = LogSettings.isCaptureEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) { padding ->
        AdaptiveContentGrid(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .nestedScroll(rememberNestedScrollInteropConnection()),
        ) {
            item {
                InfoTipCard(stringResource(R.string.log_user_hint))
            }

            item {
                // 两项合成一张粘连卡片：占用在上、状态在下
                SegmentedColumn {
                    item {
                        BaseWidget(
                            icon = Icons.Filled.Folder,
                            title = stringResource(R.string.log_storage_title),
                            description = if (stats.isEmpty) {
                                stringResource(R.string.log_storage_empty)
                            } else {
                                stringResource(
                                    R.string.log_storage_value,
                                    stats.count,
                                    Formatter.formatFileSize(context, stats.bytes),
                                )
                            },
                        )
                    }
                    item {
                        BaseWidget(
                            icon = Icons.Filled.BugReport,
                            title = stringResource(R.string.log_capture_title),
                            description = stringResource(
                                if (captureEnabled) R.string.log_capture_on else R.string.log_capture_off_hint
                            ),
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PillActionButton(
                        text = stringResource(R.string.log_action_clear_files),
                        icon = Icons.Filled.DeleteSweep,
                        enabled = !stats.isEmpty,
                        onClick = {
                            val removed = LogCleaner.clearAll(context)
                            stats = LogCleaner.stats(context)
                            Toast.makeText(
                                context,
                                context.getString(R.string.log_files_cleared, removed.count),
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                    )
                }
            }
        }
    }
}
