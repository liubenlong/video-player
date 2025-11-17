package com.example.videoplayer.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ThumbnailUtils
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import android.util.Size
import androidx.core.net.toFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class ThumbnailGenerator(private val context: Context) {

    companion object {
        private const val TAG = "ThumbnailGenerator"
        private const val THUMBNAIL_SIZE = 320
        private const val THUMBNAIL_QUALITY = 85
        private const val THUMBNAIL_DIR = "video_thumbnails"
    }

    /**
     * 获取或生成视频缩略图
     */
    suspend fun generateThumbnail(
        videoUri: Uri,
        videoPath: String
    ): String? = withContext(Dispatchers.IO) {
        try {
            // 检查是否已有缓存
            val cachedPath = getCachedThumbnailPath(videoPath)
            if (isThumbnailCached(cachedPath)) {
                return@withContext cachedPath
            }

            // 生成新的缩略图
            val thumbnail = createThumbnail(videoUri)
            if (thumbnail != null) {
                saveThumbnail(thumbnail, cachedPath)
                return@withContext cachedPath
            }
        } catch (e: Exception) {
            Log.w(TAG, "生成缩略图失败: $videoPath", e)
        }
        return@withContext null
    }

    /**
     * 使用MediaStore API创建缩略图
     */
    private suspend fun createThumbnail(videoUri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        return@withContext try {
            // Android 10+ 使用新的ThumbnailUtils
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                context.contentResolver.loadThumbnail(
                    videoUri,
                    Size(THUMBNAIL_SIZE, THUMBNAIL_SIZE),
                    null
                )
            } else {
                // 旧版本使用传统方法
                @Suppress("DEPRECATION")
                run {
                    val path = videoUri.path ?: return@withContext null
                    ThumbnailUtils.createVideoThumbnail(
                        path,
                        MediaStore.Video.Thumbnails.MINI_KIND
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "使用MediaStore创建缩略图失败", e)
            // 备用方法：提取视频帧
            tryExtractFrame(videoUri)
        }
    }

    /**
     * 备用方法：使用ExoPlayer提取视频帧
     */
    private suspend fun tryExtractFrame(videoUri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        // 这里可以使用ExoPlayer的FrameExtractor
        // 为简化实现，返回null，表示使用默认图标
        return@withContext null
    }

    /**
     * 保存缩略图到缓存目录
     */
    private suspend fun saveThumbnail(bitmap: Bitmap, path: String): Boolean = withContext(Dispatchers.IO) {
        return@withContext try {
            val file = File(path)
            file.parentFile?.mkdirs()

            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, THUMBNAIL_QUALITY, out)
            }
            true
        } catch (e: IOException) {
            Log.e(TAG, "保存缩略图失败: $path", e)
            false
        }
    }

    /**
     * 获取缓存缩略图路径
     */
    private fun getCachedThumbnailPath(videoPath: String): String {
        val videoFile = File(videoPath)
        val fileName = "${videoFile.nameWithoutExtension}_${videoFile.lastModified()}.jpg"
        return File(getThumbnailCacheDir(), fileName).absolutePath
    }

    /**
     * 检查缩略图是否已缓存
     */
    private fun isThumbnailCached(path: String): Boolean {
        return File(path).exists()
    }

    /**
     * 获取缩略图缓存目录
     */
    private fun getThumbnailCacheDir(): File {
        val cacheDir = File(context.cacheDir, THUMBNAIL_DIR)
        if (!cacheDir.exists()) {
            cacheDir.mkdirs()
        }
        return cacheDir
    }

    /**
     * 清理缓存
     */
    suspend fun clearCache() = withContext(Dispatchers.IO) {
        try {
            val cacheDir = getThumbnailCacheDir()
            cacheDir.listFiles()?.forEach { file ->
                if (file.delete()) {
                    Log.d(TAG, "删除缓存文件: ${file.name}")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "清理缓存失败", e)
        }
    }

    /**
     * 获取缓存大小
     */
    suspend fun getCacheSize(): Long = withContext(Dispatchers.IO) {
        var size = 0L
        try {
            val cacheDir = getThumbnailCacheDir()
            cacheDir.listFiles()?.forEach { file ->
                if (file.isFile) {
                    size += file.length()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "计算缓存大小失败", e)
        }
        return@withContext size
    }

    /**
     * 清理过期的缩略图（超过30天）
     */
    suspend fun cleanExpiredThumbnails() = withContext(Dispatchers.IO) {
        try {
            val cacheDir = getThumbnailCacheDir()
            val thirtyDaysAgo = System.currentTimeMillis() - (30 * 24 * 60 * 60 * 1000L)

            cacheDir.listFiles()?.forEach { file ->
                if (file.isFile && file.lastModified() < thirtyDaysAgo) {
                    if (file.delete()) {
                        Log.d(TAG, "删除过期缩略图: ${file.name}")
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "清理过期缩略图失败", e)
        }
    }

    /**
     * 批量生成缩略图
     */
    suspend fun generateThumbnails(
        videoFiles: List<VideoFile>,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): Map<String, String?> = withContext(Dispatchers.IO) {
        val results = mutableMapOf<String, String?>()

        videoFiles.forEachIndexed { index, videoFile ->
            onProgress(index + 1, videoFiles.size)
            val thumbnailPath = generateThumbnail(
                Uri.parse(videoFile.path),
                videoFile.path
            )
            results[videoFile.id] = thumbnailPath
        }

        return@withContext results
    }
}