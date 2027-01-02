package com.example.mumuplayer.data

import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileWriter
import java.io.PrintWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 统一日志管理器：同时输出到 ADB logcat 和可选的本地文件。
 * 文件日志开关由 [LogSettings] 控制。
 */
object LogManager {

    private var logDir: File? = null
    private var currentLogFile: File? = null
    private var fileWriter: PrintWriter? = null
    private val lock = Any()
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault())
    private val fileTagFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())

    /** 日志级别缩写，与 logcat 一致 */
    private fun levelChar(priority: Int): String = when (priority) {
        Log.VERBOSE -> "V"
        Log.DEBUG -> "D"
        Log.INFO -> "I"
        Log.WARN -> "W"
        Log.ERROR -> "E"
        else -> "?"
    }

    /** 初始化，在 Application.onCreate 或首次使用时调用 */
    fun init(context: Context) {
        logDir = File(context.cacheDir, "logs")
        logDir?.mkdirs()
        // 如果文件日志已开启，追加到已有文件（持续叠加存储）
        if (LogSettings.isEnabled(context)) {
            openFileWriter(context)
        }
    }

    /** 开启文件日志：关闭旧文件并创建新文件 */
    fun enableFileLog(context: Context) {
        LogSettings.setEnabled(context, true)
        // 关闭旧的 writer（如有），确保创建新文件
        closeFileWriter()
        openFileWriter(context)
    }

    /** 关闭文件日志并清空缓存 */
    fun disableFileLog(context: Context) {
        LogSettings.setEnabled(context, false)
        closeFileWriter()
        // 清空日志缓存目录
        logDir?.listFiles()?.forEach { it.delete() }
    }

    /** 获取当前日志文件路径（用于导出） */
    fun getCurrentLogFile(): File? = currentLogFile

    /** 获取所有日志文件（用于导出整个日志目录） */
    fun getLogDir(): File? = logDir

    /** 获取所有日志文件（按时间排序，用于导出） */
    fun getAllLogFiles(): List<File> {
        return logDir?.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".txt") }
            ?.sortedBy { it.name }
            ?: emptyList()
    }

    private fun openFileWriter(context: Context) {
        synchronized(lock) {
            try {
                val dir = logDir ?: File(context.cacheDir, "logs").also { it.mkdirs(); logDir = it }
                // 只有文件不存在时才创建新文件，否则追加到已有文件
                if (currentLogFile == null || !currentLogFile!!.exists()) {
                    val timestamp = fileTagFormat.format(Date())
                    currentLogFile = File(dir, "MuMuPlayer-$timestamp.txt")
                }
                // 追加模式打开，不清除历史内容
                fileWriter = PrintWriter(FileWriter(currentLogFile!!, true), true)
                // 写入启动分隔符
                val header = "\n${"=".repeat(60)}\n" +
                    "[${dateFormat.format(Date())}] 日志会话开始 (PID=${android.os.Process.myPid()})\n" +
                    "${"=".repeat(60)}"
                fileWriter?.println(header)
                fileWriter?.flush()
            } catch (_: Exception) {
                // 文件写入失败不应影响正常功能
            }
        }
    }

    private fun closeFileWriter() {
        synchronized(lock) {
            try {
                val footer = "[${dateFormat.format(Date())}] 日志会话结束\n${"=".repeat(60)}"
                fileWriter?.println(footer)
                fileWriter?.flush()
                fileWriter?.close()
            } catch (_: Exception) {
            } finally {
                fileWriter = null
                currentLogFile = null
            }
        }
    }

    private fun writeToFile(tag: String, msg: String, priority: Int) {
        if (fileWriter == null) return
        synchronized(lock) {
            try {
                val timestamp = dateFormat.format(Date())
                val level = levelChar(priority)
                fileWriter?.println("$timestamp $level/$tag: $msg")
            } catch (_: Exception) {
            }
        }
    }

    // ========== 与 android.util.Log 完全一致的方法签名 ==========

    fun v(tag: String, msg: String): Int {
        val result = Log.v(tag, msg)
        writeToFile(tag, msg, Log.VERBOSE)
        return result
    }

    fun v(tag: String, msg: String, tr: Throwable): Int {
        val result = Log.v(tag, msg, tr)
        writeToFile(tag, "$msg\n${Log.getStackTraceString(tr)}", Log.VERBOSE)
        return result
    }

    fun d(tag: String, msg: String): Int {
        val result = Log.d(tag, msg)
        writeToFile(tag, msg, Log.DEBUG)
        return result
    }

    fun d(tag: String, msg: String, tr: Throwable): Int {
        val result = Log.d(tag, msg, tr)
        writeToFile(tag, "$msg\n${Log.getStackTraceString(tr)}", Log.DEBUG)
        return result
    }

    fun i(tag: String, msg: String): Int {
        val result = Log.i(tag, msg)
        writeToFile(tag, msg, Log.INFO)
        return result
    }

    fun i(tag: String, msg: String, tr: Throwable): Int {
        val result = Log.i(tag, msg, tr)
        writeToFile(tag, "$msg\n${Log.getStackTraceString(tr)}", Log.INFO)
        return result
    }

    fun w(tag: String, msg: String): Int {
        val result = Log.w(tag, msg)
        writeToFile(tag, msg, Log.WARN)
        return result
    }

    fun w(tag: String, msg: String, tr: Throwable): Int {
        val result = Log.w(tag, msg, tr)
        writeToFile(tag, "$msg\n${Log.getStackTraceString(tr)}", Log.WARN)
        return result
    }

    fun w(tag: String, tr: Throwable): Int {
        val result = Log.w(tag, tr)
        writeToFile(tag, Log.getStackTraceString(tr), Log.WARN)
        return result
    }

    fun e(tag: String, msg: String): Int {
        val result = Log.e(tag, msg)
        writeToFile(tag, msg, Log.ERROR)
        return result
    }

    fun e(tag: String, msg: String, tr: Throwable): Int {
        val result = Log.e(tag, msg, tr)
        writeToFile(tag, "$msg\n${Log.getStackTraceString(tr)}", Log.ERROR)
        return result
    }

    fun isFileLoggingEnabled(context: Context): Boolean = LogSettings.isEnabled(context)
}

/**
 * 日志文件开关持久化（使用 SharedPreferences）
 */
object LogSettings {
    private const val PREFS_NAME = "log_settings"
    private const val KEY_ENABLED = "file_log_enabled"

    fun isEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, enabled).apply()
    }
}
