package com.hinnka.mycamera.utils

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.hinnka.mycamera.BuildConfig
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * 日志管理工具
 * 用于收集和管理应用日志
 */
object PLog {
    private const val TAG = "LogManager"
    private const val MAX_LOG_SIZE = 500 // 最多保存500条日志

    // 使用线程安全的队列存储日志
    private val logQueue = ConcurrentLinkedQueue<LogEntry>()

    // Independent bounded session history. Preview spam cannot evict capture milestones.
    private const val MAX_PERFORMANCE_LOG_SIZE = 600
    private val performanceLock = Any()
    private val performanceLogs = java.util.ArrayDeque<LogEntry>()

    private fun isCapturePerformance(entry: LogEntry): Boolean {
        if (entry.level == LogLevel.ERROR || entry.level == LogLevel.WARNING) return true
        val m = entry.message
        return m.startsWith("Burst metrics ") ||
            m.startsWith("RAW ZSL capture:") ||
            m.startsWith("RAW ZSL memory:") ||
            m.startsWith("Capture reserved:") ||
            m.startsWith("Capture settings:") ||
            m.startsWith("RAW fusion result:") ||
            m.startsWith("RAW MFSR grid") ||
            m.startsWith("RAW burst plan:") ||
            m.startsWith("RAW Ultra Night:") ||
            m.startsWith("MGC Sabre normalization bands:") ||
            m.startsWith("RAW motion candidate:") ||
            m.startsWith("RAW compact SDR") ||
            m.startsWith("RAW identity LUT") ||
            m.startsWith("LUT luminance gain timing") ||
            m.startsWith("RAWmax mergeMode=") ||
            m.startsWith("MGC GLES RAW sharpness measurements") ||
            m.startsWith("MGC Spatial RGB baseFrame=") ||
            m.startsWith("MGC Sabre complete") ||
            m.startsWith("MGC Sabre pre-normalize arena released") ||
            m.startsWith("MGC Sabre merge arena released") ||
            m.startsWith("MGC Sabre resolve arena released") ||
            m.startsWith("MGC Spatial GPU LinearRaw ready") ||
            m.startsWith("RAW upload metrics") ||
            m.startsWith("RAW GPU handoff timing") ||
            m.startsWith("RAW_OUTPUT_RESAMPLING") ||
            m.startsWith("RAW output materialization timing") ||
            m.startsWith("RAW output schedule stage=") ||
            m.startsWith("GPU gainmap build took") ||
            m.startsWith("Photo export policy:") ||
            m.startsWith("exportPhoto JPEG") ||
            m.startsWith("JPEG 4:4:4 export encode result=") ||
            m.startsWith("Deferred RAW DNG timing") ||
            m.startsWith("DNG write timing") ||
            m.startsWith("Finished processing photo:") ||
            m.startsWith("EXIF written to ")
    }

    // 日志等级
    enum class LogLevel {
        VERBOSE, DEBUG, INFO, WARNING, ERROR
    }

    // 日志条目
    data class LogEntry(
        val timestamp: Long,
        val level: LogLevel,
        val tag: String,
        val message: String,
        val throwable: Throwable? = null
    ) {
        fun getFormattedTime(): String {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault())
            return sdf.format(Date(timestamp))
        }

        fun getFormattedLog(): String {
            val levelStr = when (level) {
                LogLevel.VERBOSE -> "V"
                LogLevel.DEBUG -> "D"
                LogLevel.INFO -> "I"
                LogLevel.WARNING -> "W"
                LogLevel.ERROR -> "E"
            }

            val throwableStr = throwable?.let { "\n${Log.getStackTraceString(it)}" } ?: ""
            return "${getFormattedTime()} $levelStr/$tag: $message$throwableStr"
        }
    }

    /**
     * 记录 VERBOSE 级别日志
     */
    fun v(tag: String, message: String) {
        addLog(LogLevel.VERBOSE, tag, message)
        Log.v("PLog_$tag", message)
    }

    /**
     * 记录 DEBUG 级别日志
     */
    fun d(tag: String, message: String) {
        addLog(LogLevel.DEBUG, tag, message)
        Log.d("PLog_$tag", message)
    }

    /**
     * 记录 INFO 级别日志
     */
    fun i(tag: String, message: String) {
        addLog(LogLevel.INFO, tag, message)
        Log.i("PLog_$tag", message)
    }

    /**
     * 记录 WARNING 级别日志
     */
    fun w(tag: String, message: String, throwable: Throwable? = null) {
        addLog(LogLevel.WARNING, tag, message, throwable)
        if (throwable != null) {
            Log.w("PLog_$tag", message, throwable)
        } else {
            Log.w("PLog_$tag", message)
        }
    }

    /**
     * 记录 ERROR 级别日志
     */
    fun e(tag: String, message: String, throwable: Throwable? = null) {
        addLog(LogLevel.ERROR, tag, message, throwable)
        if (throwable != null) {
            BuglyHelper.error(Throwable("$tag: $message", throwable))
            Log.e("PLog_$tag", message, throwable)
        } else {
            Log.e("PLog_$tag", message)
        }
    }

    /**
     * 添加日志到队列
     */
    private fun addLog(level: LogLevel, tag: String, message: String, throwable: Throwable? = null) {
        val entry = LogEntry(
            timestamp = System.currentTimeMillis(),
            level = level,
            tag = tag,
            message = message,
            throwable = throwable
        )

        logQueue.offer(entry)
        if (isCapturePerformance(entry)) synchronized(performanceLock) {
            performanceLogs.addLast(entry)
            while (performanceLogs.size > MAX_PERFORMANCE_LOG_SIZE) performanceLogs.removeFirst()
        }
        DngCaptureDiagnostics.record(
            entry.timestamp,
            level.name,
            tag,
            if (throwable == null) message else "$message\n${Log.getStackTraceString(throwable)}",
        )

        // 如果超过最大数量，移除最早的日志
        while (logQueue.size > MAX_LOG_SIZE) {
            logQueue.poll()
        }
    }

    /**
     * 获取所有日志
     */
    fun getAllLogs(): List<LogEntry> {
        return logQueue.reversed()
    }

    /**
     * 获取格式化的所有日志文本
     */
    fun getFormattedLogs(context: Context): String {
        val entries = getAllLogs()
        if (entries.isEmpty()) {
            return "暂无日志记录"
        }

        return buildString {
            appendLine("=== MyCamera 日志记录 ===")
            appendLine("导出时间: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())}")
            appendLine("日志总数: ${entries.size}")
            appendLine("app.packageName: ${context.packageName}")
            appendLine("app.version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("app.flavor: ${BuildConfig.FLAVOR}")
            appendLine("app.buildType: ${BuildConfig.BUILD_TYPE}")
            appendLine("app.lastUpdateTimeMs: ${lastUpdateTime(context) ?: "unavailable"}")
            val appInfo = context.applicationInfo
            for (apkPath in listOf(appInfo.sourceDir) + appInfo.splitSourceDirs.orEmpty()) {
                val apk = File(apkPath)
                appendLine("app.apk.sha256[${apk.name}]: ${sha256(apk) ?: "unavailable"}")
            }
            appendLine("厂商: ${Build.MANUFACTURER}")
            appendLine("型号: ${Build.MODEL}")
            appendLine("Android 版本: ${Build.VERSION.RELEASE}")
            appendLine("=".repeat(50))
            appendLine()

            val performance = synchronized(performanceLock) { performanceLogs.toList() }
            appendLine("=== Retained capture performance (chronological, current app process) ===")
            appendLine("Performance entries: ${performance.size}")
            performance.forEach { entry -> appendLine(entry.getFormattedLog()) }
            appendLine()
            appendLine("=== Recent general logs (newest first) ===")
            entries.forEach { entry ->
                appendLine(entry.getFormattedLog())
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun lastUpdateTime(context: Context): Long? = try {
        context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    private fun sha256(file: File): String? = try {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        digest.digest().joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }

    /**
     * 清空所有日志
     */
    fun clearLogs() {
        logQueue.clear()
        synchronized(performanceLock) { performanceLogs.clear() }
        Log.i(TAG, "日志已清空")
    }

    /**
     * 获取指定等级的日志
     */
    fun getLogsByLevel(level: LogLevel): List<LogEntry> {
        return logQueue.filter { it.level == level }
    }

    /**
     * 获取指定标签的日志
     */
    fun getLogsByTag(tag: String): List<LogEntry> {
        return logQueue.filter { it.tag == tag }
    }

    /**
     * 获取日志统计信息
     */
    fun getLogStats(): Map<LogLevel, Int> {
        return LogLevel.entries.associateWith { level ->
            logQueue.count { it.level == level }
        }
    }
}
