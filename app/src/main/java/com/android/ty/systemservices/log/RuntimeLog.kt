package com.android.ty.systemservices.log

import android.util.Log

/**
 * 运行日志读取。
 *
 * 直接读 logcat 里**本进程**的日志，不需要改动任何现有 `Log.d/i/w/e` 调用，
 * 也能顺带看到同一进程内系统框架抛出的警告。
 *
 * 依赖 `android.permission.READ_LOGS`：本应用是 `android.uid.system` 且平台签名，
 * 该权限会被自动授予。若在某些 ROM 上被拒绝，这里只返回空串，由界面提示，
 * 不会抛异常。
 */
object RuntimeLog {

    private const val TAG = "RuntimeLog"

    /** 一次最多拉多少行，太多会让 Compose 渲染变慢 */
    const val DEFAULT_MAX_LINES = 2000

    /**
     * 拉取本进程最近的日志。
     *
     * @return 日志文本；读取失败或没有日志时返回空串
     */
    fun dump(maxLines: Int = DEFAULT_MAX_LINES): String {
        return try {
            val process = ProcessBuilder(
                "logcat",
                "-d",
                "-v",
                "threadtime",
                "-t",
                maxLines.toString(),
                "--pid=${android.os.Process.myPid()}",
            )
                .redirectErrorStream(true)
                .start()

            val text = process.inputStream.bufferedReader().use { it.readText() }
            process.waitFor()
            text.trim()
        } catch (t: Throwable) {
            Log.w(TAG, "read logcat failed", t)
            ""
        }
    }
}
