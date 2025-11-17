package com.example.videoplayer.utils

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * 性能监控和错误报告工具
 */
class PerformanceMonitor private constructor() {

    companion object {
        @Volatile
        private var INSTANCE: PerformanceMonitor? = null

        fun getInstance(): PerformanceMonitor {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: PerformanceMonitor().also { INSTANCE = it }
            }
        }

        private const val TAG = "PerformanceMonitor"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val operationTimes = ConcurrentHashMap<String, Long>()
    private val _errorEvents = MutableSharedFlow<ErrorEvent>()
    val errorEvents: SharedFlow<ErrorEvent> = _errorEvents

    data class ErrorEvent(
        val type: ErrorType,
        val message: String,
        val exception: Throwable? = null,
        val timestamp: Long = System.currentTimeMillis()
    )

    enum class ErrorType {
        FILE_ACCESS_ERROR,
        VIDEO_PLAYBACK_ERROR,
        THUMBNAIL_GENERATION_ERROR,
        MEMORY_ERROR,
        PERMISSION_ERROR,
        NETWORK_ERROR,
        UNKNOWN_ERROR
    }

    /**
     * 记录操作开始时间
     */
    fun startOperation(operationId: String) {
        operationTimes[operationId] = System.currentTimeMillis()
    }

    /**
     * 记录操作结束时间并计算耗时
     */
    fun endOperation(operationId: String, thresholdMs: Long = 1000L) {
        val startTime = operationTimes.remove(operationId) ?: return
        val duration = System.currentTimeMillis() - startTime

        if (duration > thresholdMs) {
            Log.w(TAG, "操作 '$operationId' 耗时过长: ${duration}ms")
        } else {
            Log.d(TAG, "操作 '$operationId' 完成: ${duration}ms")
        }
    }

    /**
     * 记录错误事件
     */
    fun logError(
        type: ErrorType,
        message: String,
        exception: Throwable? = null
    ) {
        val errorEvent = ErrorEvent(type, message, exception)

        scope.launch {
            _errorEvents.emit(errorEvent)
        }

        when (type) {
            ErrorType.FILE_ACCESS_ERROR -> Log.e(TAG, "文件访问错误: $message", exception)
            ErrorType.VIDEO_PLAYBACK_ERROR -> Log.e(TAG, "视频播放错误: $message", exception)
            ErrorType.THUMBNAIL_GENERATION_ERROR -> Log.w(TAG, "缩略图生成失败: $message", exception)
            ErrorType.MEMORY_ERROR -> Log.e(TAG, "内存错误: $message", exception)
            ErrorType.PERMISSION_ERROR -> Log.e(TAG, "权限错误: $message", exception)
            ErrorType.NETWORK_ERROR -> Log.e(TAG, "网络错误: $message", exception)
            ErrorType.UNKNOWN_ERROR -> Log.e(TAG, "未知错误: $message", exception)
        }
    }
}

/**
 * 内存管理工具
 */
object MemoryManager {

    private val maxMemory = Runtime.getRuntime().maxMemory()

    /**
     * 获取当前可用内存比例
     */
    fun getAvailableMemoryRatio(): Float {
        val usedMemory = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()
        return 1f - (usedMemory.toFloat() / maxMemory.toFloat())
    }

    /**
     * 检查是否需要清理内存
     */
    fun shouldClearCache(): Boolean {
        return getAvailableMemoryRatio() < 0.2f // 少于20%可用内存时清理
    }

    /**
     * 建议的缓存大小
     */
    fun getRecommendedCacheSize(): Long {
        return (maxMemory * 0.1).toLong() // 使用最大内存的10%作为缓存
    }
}

/**
 * 网络连接检查工具
 */
object NetworkUtils {

    /**
     * 检查是否为有效的网络视频URL
     */
    fun isValidNetworkUrl(url: String): Boolean {
        return try {
            val uri = android.net.Uri.parse(url)
            uri.scheme in listOf("http", "https", "rtsp", "rtmp")
        } catch (e: Exception) {
            false
        }
    }

    /**
     * 获取视频流的MIME类型
     */
    fun getVideoMimeType(url: String): String {
        return when {
            url.endsWith(".mp4", ignoreCase = true) -> "video/mp4"
            url.endsWith(".webm", ignoreCase = true) -> "video/webm"
            url.endsWith(".mkv", ignoreCase = true) -> "video/x-matroska"
            url.endsWith(".avi", ignoreCase = true) -> "video/x-msvideo"
            else -> "video/*"
        }
    }
}

/**
 * 文件工具类
 */
object FileUtils {

    /**
     * 格式化文件大小
     */
    fun formatFileSize(sizeBytes: Long): String {
        val kb = sizeBytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0

        return when {
            gb >= 1 -> String.format("%.1f GB", gb)
            mb >= 1 -> String.format("%.1f MB", mb)
            kb >= 1 -> String.format("%.1f KB", kb)
            else -> "$sizeBytes B"
        }
    }

    /**
     * 检查文件是否为视频文件
     */
    fun isVideoFile(fileName: String, supportedExtensions: Set<String>): Boolean {
        val extension = fileName.substringAfterLast('.', "").lowercase()
        return supportedExtensions.contains(extension)
    }

    /**
     * 获取文件扩展名
     */
    fun getFileExtension(fileName: String): String {
        return fileName.substringAfterLast('.', "").lowercase()
    }

    /**
     * 生成安全的文件名
     */
    fun generateSafeFileName(originalName: String): String {
        return originalName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
    }
}

/**
 * 通知管理工具
 */
object NotificationUtils {

    /**
     * 创建通知渠道（Android 8.0+）
     */
    fun createNotificationChannel(context: Context) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val channel = android.app.NotificationChannel(
                "video_player_channel",
                "视频播放器通知",
                android.app.NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "视频播放相关的通知"
            }

            val notificationManager = context.getSystemService(android.app.NotificationManager::class.java)
            notificationManager?.createNotificationChannel(channel)
        }
    }
}