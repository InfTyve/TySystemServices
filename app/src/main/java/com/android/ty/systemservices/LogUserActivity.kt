package com.android.ty.systemservices

import android.os.Bundle
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import com.android.ty.systemservices.compose.ui.theme.TyTheme

/**
 * 日志清理页宿主（面向使用者）。
 *
 * 与 [LogActivity] 相互独立：这里不读 logcat、不渲染日志正文，只展示日志文件
 * 的占用并提供一个清理按钮，避免把整屏日志暴露给普通使用者。
 *
 * 标题栏、返回按钮沿用 [CollapsingToolbarBaseActivity]，Compose 内容放进
 * `content_frame`，页面本体见 [LogUserScreen]。
 */
class LogUserActivity : CollapsingToolbarBaseActivity(TitleStyle.MAIN) {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setBackButton(BackButtonHelper.isFromOwnActivity(this))
        setLargeTitle(R.string.log_user_title)

        val contentFrame = findViewById<FrameLayout>(R.id.content_frame)
        val composeView = ComposeView(this).apply {
            setContent {
                TyTheme {
                    LogUserScreen()
                }
            }
        }
        contentFrame.addView(
            composeView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
    }
}
