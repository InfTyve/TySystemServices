package com.android.ty.systemservices.compose.ui.util

import android.os.Build
import android.os.SystemProperties

/**
 * 设备/系统能力判断。
 */
object DeviceUtils {

    /** LineageOS（含 CM 系）在 build.prop 里写入的标识属性 */
    private val LINEAGE_PROPS = arrayOf(
        "ro.lineage.version",
        "ro.lineage.build.version",
        "ro.lineage.device",
        "ro.cm.version",
    )

    /**
     * 是否运行在 LineageOS 上。
     *
     * 优先读系统属性；属性读取被拦截（hidden API 限制）时，
     * 退化为检查 Build.DISPLAY / Build.VERSION.INCREMENTAL 里是否带 lineage 字样。
     */
    fun isLineageOs(): Boolean {
        val hasProp = LINEAGE_PROPS.any { key ->
            runCatching { SystemProperties.get(key) }
                .getOrNull()
                .orEmpty()
                .isNotEmpty()
        }
        if (hasProp) return true

        val fingerprint = "${Build.DISPLAY} ${Build.VERSION.INCREMENTAL}"
        return fingerprint.contains("lineage", ignoreCase = true)
    }

    /**
     * 系统级深色切换至少需要 API 31（Android 12）。
     *
     * 主路径 `UiModeManager.setNightModeActivated()` 是系统接口，
     * 而兜底的 `setApplicationNightMode()` 到 API 31 才公开，
     * 更低的版本没有可靠的系统级切换手段，因此整页跳过。
     */
    fun SupportService(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
}
