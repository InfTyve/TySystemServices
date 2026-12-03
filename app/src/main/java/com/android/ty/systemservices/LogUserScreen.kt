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
import com.android.ty.systemservices.compose.ui.widget.AdaptiveContentGrid
import com.android.ty.systemservices.compose.ui.widget.BaseWidget
import com.android.ty.systemservices.compose.ui.widget.InfoTipCard
import com.android.ty.systemservices.compose.ui.widget.PillActionButton
import com.android.ty.systemservices.compose.ui.widget.SegmentedColumn
import com.android.ty.systemservices.log.LogCleaner
import com.android.ty.systemservices.log.LogSettings

/**
 * 面向使用者的日志页：只看「占了多少、能清多少」，不展示日志正文。
 *
 * 与 [LogScreen] 分开的好处是：排查问题（[LogActivity]）和日常清理（本页）
 * 各自一个入口，清理逻辑都收敛在 [LogCleaner]，两边不会各清一半。
 *
 * 日志获取开关不在这里——它在开发者页，本页只显示当前状态，避免把
 * 「是否采集」这种开发期设置暴露给普通使用者。
 */
@Composable
fun LogUserScreen() {
    val context = LocalContext.current
    var stats by remember { mutableStateOf(LogCleaner.stats(context)) }
    var captureEnabled by remember { mutableStateOf(LogSettings.isCaptureEnabled(context)) }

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
                }
            }

            item {
                // 采集状态：关闭时提示去哪打开，不在本页直接给开关
                BaseWidget(
                    icon = Icons.Filled.BugReport,
                    title = stringResource(R.string.log_capture_title),
                    description = stringResource(
                        if (captureEnabled) R.string.log_capture_on else R.string.log_capture_off_hint
                    ),
                )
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
                            captureEnabled = LogSettings.isCaptureEnabled(context)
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
