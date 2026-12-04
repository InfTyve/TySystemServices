package com.android.ty.systemservices

import android.os.Bundle
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import com.android.ty.systemservices.compose.ui.theme.TyTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier

/**
 * 应用日志页宿主。
 *
 * 与 [AboutActivity] 同构：标题栏、返回按钮由 [CollapsingToolbarBaseActivity] 提供，
 * Compose 内容放进 `content_frame`。页面本体见 [LogScreen]。
 *
 * 入口在开发者页（[com.android.ty.systemservices.compose.ui.screen.DevScreen]），
 * 由于开发者页本身已被口令保护，这里不再重复校验。
 */
class LogActivity : CollapsingToolbarBaseActivity(TitleStyle.MAIN) {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setBackButton(BackButtonHelper.isFromOwnActivity(this))
        setLargeTitle(R.string.log_title)

        val contentFrame = findViewById<FrameLayout>(R.id.content_frame)
        val composeView = ComposeView(this).apply {
            setContent {
                TyTheme {
                    // FrameLayout 宿主不提供 Material 内容色，深色模式下未指定 tint 的
                    // 图标会沿用默认黑色；这里用 Surface 铺底色并注入 onSurface
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.surface,
                    ) {
                        LogScreen()
                    }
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
