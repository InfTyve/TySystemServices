package com.android.ty.systemservices.log

import android.content.Context

/**
 * 日志获取开关。
 *
 * 关闭后 [RuntimeLog] 不再读取任何 logcat（本进程与系统），界面上会提示已关闭；
 * 崩溃记录不受影响——那是异常发生时的落盘，不属于「主动获取」。
 *
 * 状态存在独立的 SharedPreferences（`log_settings`），与 `dev_settings` 分开，
 * 避免清理开发者开关时把日志开关一起重置。
 */
object LogSettings {

    private const val PREFS = "log_settings"
    private const val KEY_CAPTURE = "capture_enabled"

    /** 默认开启，保持升级前后的行为一致 */
    fun isCaptureEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_CAPTURE, true)

    fun setCaptureEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_CAPTURE, enabled).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
