package com.android.ty.systemservices.log

import android.app.Application
import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 崩溃记录存储。
 *
 * 安装一个兜底的 [Thread.UncaughtExceptionHandler]，把未捕获异常完整写入
 * `filesDir/crash/` 下的文本文件，然后再交回原有的 handler（保持系统默认的
 * "崩溃 -> 退出进程" 行为，不会把应用变成假活状态）。
 *
 * 记录内容包括时间、进程、版本、机型、线程名和完整异常链，方便在没有
 * adb 连接时也能从应用内看到崩溃原因。
 */
object CrashStore {

    private const val TAG = "CrashStore"
    private const val DIR_NAME = "crash"

    /** 最多保留多少个崩溃文件，超出按时间从旧到新删除 */
    private const val MAX_KEPT = 30

    /** 单个文件最多读取多少字符，防止异常堆栈过大撑爆界面 */
    private const val MAX_READ_CHARS = 200_000

    private val timeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    private val fileFormat = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US)

    @Volatile
    private var installed = false

    /** 在 Application.onCreate 里调用一次即可，重复调用会被忽略 */
    fun install(application: Application) {
        if (installed) return
        installed = true

        try {
            dir(application).mkdirs()
        } catch (t: Throwable) {
            Log.w(TAG, "create crash dir failed", t)
        }

        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                save(application, thread, throwable)
            } catch (t: Throwable) {
                Log.e(TAG, "save crash log failed", t)
            } finally {
                if (previous != null) {
                    previous.uncaughtException(thread, throwable)
                } else {
                    // 没有上层 handler 时手动结束进程，避免应用卡在半死状态
                    android.os.Process.killProcess(android.os.Process.myPid())
                    kotlin.system.exitProcess(10)
                }
            }
        }

        trim(application)
    }

    /** 崩溃文件列表，按时间倒序（最近的在前） */
    fun list(context: Context): List<File> {
        val files = dir(context).listFiles { f -> f.isFile && f.name.endsWith(".txt") }
        return files?.sortedByDescending { it.lastModified() } ?: emptyList()
    }

    /** 读取单个崩溃文件，失败时返回可读的错误说明而不是抛异常 */
    fun read(file: File): String {
        return try {
            val text = file.readText()
            if (text.length > MAX_READ_CHARS) {
                text.take(MAX_READ_CHARS) + "\n\n…（内容过长，已截断）"
            } else {
                text
            }
        } catch (t: Throwable) {
            "读取失败：${t.javaClass.simpleName}: ${t.message}"
        }
    }

    fun deleteAll(context: Context) {
        try {
            dir(context).listFiles()?.forEach { it.delete() }
        } catch (t: Throwable) {
            Log.w(TAG, "clear crash logs failed", t)
        }
    }

    private fun dir(context: Context) = File(context.filesDir, DIR_NAME)

    private fun save(application: Application, thread: Thread, throwable: Throwable) {
        val now = Date()
        val file = File(dir(application), "crash-${fileFormat.format(now)}.txt")
        val stack = StringWriter().also { sw ->
            PrintWriter(sw).use { throwable.printStackTrace(it) }
        }.toString()

        val report = buildString {
            appendLine("时间: ${timeFormat.format(now)}")
            appendLine("进程: ${application.packageName} (pid ${android.os.Process.myPid()})")
            appendLine("版本: ${versionName(application)} (${versionCode(application)})")
            appendLine("设备: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("系统: Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("线程: ${thread.name}")
            appendLine("异常: ${throwable.javaClass.name}: ${throwable.message}")
            appendLine()
            appendLine("堆栈:")
            append(stack)
        }

        file.parentFile?.mkdirs()
        file.writeText(report)
    }

    private fun trim(context: Context) {
        try {
            val files = list(context)
            if (files.size <= MAX_KEPT) return
            files.drop(MAX_KEPT).forEach { it.delete() }
        } catch (t: Throwable) {
            Log.w(TAG, "trim crash logs failed", t)
        }
    }

    private fun versionName(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
    } catch (t: Throwable) {
        "?"
    }

    @Suppress("DEPRECATION")
    private fun versionCode(context: Context): Long = try {
        context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
    } catch (t: Throwable) {
        0L
    }
}
