package com.android.ty.systemservices.log

import android.content.Context
import android.util.Log

/**
 * 运行日志读取。
 *
 * 直接读 logcat，不需要改动任何现有 `Log.d/i/w/e` 调用，也能顺带看到同一进程内
 * 系统框架抛出的警告。两种范围：
 * - [dump]：只取本进程（`--pid`），排查应用自身问题；
 * - [dumpSystem]：不加 `--pid`，取整机最近的日志，排查系统服务 / 权限 / 生命周期问题。
 *
 * 依赖 `android.permission.READ_LOGS`：本应用是 `android.uid.system` 且平台签名，
 * 该权限会被自动授予。若在某些 ROM 上被拒绝，这里只返回空串，由界面提示，
 * 不会抛异常。
 *
 * 两者都先检查 [LogSettings.isCaptureEnabled]：开关关闭时**不执行任何命令**，
 * 直接返回空串，避免后台无谓地读 logcat。
 */
object RuntimeLog {

    private const val TAG = "RuntimeLog"

    /** 一次最多拉多少行，太多会让 Compose 渲染变慢 */
    const val DEFAULT_MAX_LINES = 2000

    /**
     * 拉取本进程最近的日志。
     *
     * @return 日志文本；开关关闭、读取失败或没有日志时返回空串
     */
    fun dump(context: Context, maxLines: Int = DEFAULT_MAX_LINES): String =
        read(context, maxLines, system = false)

    /**
     * 拉取整机最近的日志（不加 `--pid`）。
     *
     * 行数上限单独放宽：系统日志刷得比应用日志快，同样的行数覆盖的时间更短。
     *
     * @return 日志文本；开关关闭、读取失败或没有日志时返回空串
     */
    fun dumpSystem(context: Context, maxLines: Int = DEFAULT_MAX_LINES * 2): String =
        read(context, maxLines, system = true)

    private fun read(context: Context, maxLines: Int, system: Boolean): String {
        if (!LogSettings.isCaptureEnabled(context)) return ""

        return try {
            val command = buildList {
                add("logcat")
                add("-d")
                add("-v")
                add("threadtime")
                add("-t")
                add(maxLines.toString())
                // 取全系统日志时不加 --pid，交给 logcat 自己过滤缓冲
                if (!system) add("--pid=${android.os.Process.myPid()}")
            }

            val process = ProcessBuilder(command)
                .redirectErrorStream(true)
                .start()

            val text = process.inputStream.bufferedReader().use { it.readText() }
            process.waitFor()
            text.trim()
        } catch (t: Throwable) {
            Log.w(TAG, "read logcat failed (system=$system)", t)
            ""
        }
    }
}
