package com.android.ty.systemservices

import android.os.Bundle
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import com.android.ty.systemservices.compose.ui.theme.TyTheme

/**
 * 系统日志页宿主（面向使用者）。
 *
 * 与 [LogActivity] 相互独立：这里不显示页签、不读应用内崩溃记录，只把整机 logcat
 * 铺出来并提供「复制全部」，方便使用者直接贴给开发者。
 *
 * 标题栏、返回按钮沿用 [CollapsingToolbarBaseActivity]，Compose 内容放进
 * `content_frame`，页面本体见 [LogUserScreen]。
 */
class LogUserActivity : CollapsingToolbarBaseActivity(TitleStyle.MAIN) {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setBackButton(BackButtonHelper.isFromOwnActivity(this))
        setLargeTitle(R.string.log_system_title)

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
