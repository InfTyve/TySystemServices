package com.android.ty.systemservices.log

import android.content.Context
import android.util.Log
import java.io.File

/**
 * 日志文件清理（全局通用）。
 *
 * 只管**应用自己落盘的日志文件**（崩溃记录等），不碰系统的 logcat 环形缓冲，
 * 所以不会影响其他应用或系统排查。两个分支共用同一份实现：
 * - [com.android.ty.systemservices.LogScreen] 的工具栏「清理日志文件」；
 * - [com.android.ty.systemservices.LogUserActivity] 的清理按钮。
 *
 * 所有失败都吞掉并记一行 warning，清理动作本身不应该把页面带崩。
 */
object LogCleaner {

    private const val TAG = "LogCleaner"

    /** 统计结果：文件个数与总字节数 */
    data class Stats(val count: Int, val bytes: Long) {
        val isEmpty: Boolean get() = count == 0
    }

    /** 当前占用的日志文件情况 */
    fun stats(context: Context): Stats = collect(context).let { files ->
        Stats(files.size, files.sumOf { it.length() })
    }

    /**
     * 删除全部日志文件。
     *
     * @return 被删掉的文件数与释放的字节数
     */
    fun clearAll(context: Context): Stats {
        val files = collect(context)
        var removed = 0
        var bytes = 0L
        files.forEach { file ->
            val size = file.length()
            if (file.delete()) {
                removed++
                bytes += size
            }
        }
        if (removed > 0) {
            Log.i(TAG, "cleared $removed log files, $bytes bytes")
        }
        return Stats(removed, bytes)
    }

    /** 需要清理的目录，集中在这里，后续加新目录不用改调用方 */
    private fun dirs(context: Context): List<File> = listOf(
        File(context.filesDir, "crash"),
        File(context.cacheDir, "logs"),
    )

    private fun collect(context: Context): List<File> = try {
        dirs(context)
            .filter { it.isDirectory }
            .flatMap { dir -> dir.listFiles()?.filter { it.isFile } ?: emptyList() }
    } catch (t: Throwable) {
        Log.w(TAG, "collect log files failed", t)
        emptyList()
    }
}
