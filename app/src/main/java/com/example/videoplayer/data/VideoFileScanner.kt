package com.example.videoplayer.data

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.provider.DocumentsContract
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.videoplayer.utils.PerformanceMonitor
import com.example.videoplayer.utils.MemoryManager
import com.example.videoplayer.utils.FileUtils
import java.io.File

class VideoFileScanner(private val context: Context) {

    companion object {
        private const val TAG = "VideoFileScanner"

        // 支持的视频格式
        val SUPPORTED_VIDEO_EXTENSIONS = setOf(
            "mp4", "avi", "mkv", "mov", "wmv", "flv", "webm", "m4v", "3gp",
            "mpg", "mpeg", "ts", "mts", "m2ts", "vob", "ogv", "rmvb", "rm"
        )
    }

    private val thumbnailGenerator = ThumbnailGenerator(context)

    /**
     * 通过Storage Access Framework扫描选中的文件夹
     */
    suspend fun scanFolder(folderUri: Uri): Result<FileTreeNode> = withContext(Dispatchers.IO) {
        val monitor = PerformanceMonitor.getInstance()
        monitor.startOperation("scanFolder")

        try {
            // 检查内存状况
            if (MemoryManager.shouldClearCache()) {
                Log.d(TAG, "内存不足，清理缩略图缓存")
                thumbnailGenerator.clearCache()
            }

            val folderDocument = DocumentFile.fromTreeUri(context, folderUri)
                ?: run {
                    monitor.logError(
                        PerformanceMonitor.ErrorType.FILE_ACCESS_ERROR,
                        "无法访问文件夹: $folderUri"
                    )
                    return@withContext Result.failure(Exception("无法访问文件夹"))
                }

            val rootNode = scanDocumentFile(folderDocument, folderDocument.name ?: "Root")
            monitor.endOperation("scanFolder")
            Result.success(rootNode)
        } catch (e: Exception) {
            monitor.logError(
                PerformanceMonitor.ErrorType.FILE_ACCESS_ERROR,
                "扫描文件夹失败",
                e
            )
            monitor.endOperation("scanFolder")
            Result.failure(e)
        }
    }

    /**
     * 递归扫描DocumentFile
     */
    private suspend fun scanDocumentFile(documentFile: DocumentFile, name: String): FileTreeNode {
        val children = mutableListOf<FileTreeNode>()
        var videoCount = 0
        var totalSize = 0L
        var videoFile: VideoFile? = null

        if (documentFile.isDirectory) {
            // 扫描子文件和文件夹
            documentFile.listFiles().forEach { child ->
                val childNode = scanDocumentFile(child, child.name ?: "Unknown")
                children.add(childNode)

                if (childNode.isFolder) {
                    videoCount += childNode.videoCount
                    totalSize += childNode.totalSize
                } else {
                    videoCount++
                    totalSize += childNode.videoFile?.size ?: 0L
                }
            }

            // 按名称排序，文件夹在前
            children.sortWith(compareBy<FileTreeNode> { !it.isFolder }.thenBy { it.name })

        } else if (documentFile.isFile && isVideoFile(documentFile.name)) {
            // 处理视频文件
            videoFile = createVideoFile(documentFile)
            videoCount = 1
            totalSize = videoFile.size
        }

        return FileTreeNode(
            path = documentFile.uri.toString(),
            name = name,
            isFolder = documentFile.isDirectory,
            children = children,
            videoFile = videoFile,
            videoCount = videoCount,
            totalSize = totalSize
        )
    }

    /**
     * 创建VideoFile对象
     */
    private suspend fun createVideoFile(documentFile: DocumentFile): VideoFile {
        val uri = documentFile.uri
        val name = documentFile.name ?: "Unknown"
        val size = documentFile.length()
        val lastModified = documentFile.lastModified()

        // 尝试获取媒体信息
        var duration = 0L
        var width = 0
        var height = 0
        var mimeType = documentFile.type ?: "video/*"

        try {
            context.contentResolver.query(
                uri,
                arrayOf(
                    MediaStore.Video.Media.DURATION,
                    MediaStore.Video.Media.WIDTH,
                    MediaStore.Video.Media.HEIGHT,
                    MediaStore.Video.Media.MIME_TYPE
                ),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    // 安全地获取列索引，避免异常
                    val durationIndex = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                    val widthIndex = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
                    val heightIndex = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                    val mimeTypeIndex = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)

                    if (durationIndex >= 0) duration = cursor.getLong(durationIndex)
                    if (widthIndex >= 0) width = cursor.getInt(widthIndex)
                    if (heightIndex >= 0) height = cursor.getInt(heightIndex)
                    if (mimeTypeIndex >= 0) mimeType = cursor.getString(mimeTypeIndex) ?: mimeType
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "无法获取视频文件媒体信息: $name", e)
        }

        // 异步生成缩略图（不阻塞主要扫描流程）
        val thumbnailPath = try {
            thumbnailGenerator.generateThumbnail(uri, uri.toString())
        } catch (e: Exception) {
            Log.w(TAG, "生成缩略图失败: $name", e)
            null
        }

        return VideoFile(
            id = uri.toString(),
            name = name,
            path = uri.toString(),
            size = size,
            duration = duration,
            width = width,
            height = height,
            mimeType = mimeType,
            lastModified = lastModified,
            thumbnailPath = thumbnailPath
        )
    }

    /**
     * 检查是否为支持的视频文件
     */
    private fun isVideoFile(fileName: String?): Boolean {
        if (fileName == null) return false
        return FileUtils.isVideoFile(fileName, SUPPORTED_VIDEO_EXTENSIONS)
    }

    /**
     * 将FileTreeNode转换为MediaItem列表用于UI展示
     */
    fun convertToMediaItems(treeNode: FileTreeNode): List<MediaItem> {
        val items = mutableListOf<MediaItem>()

        treeNode.children.forEach { child ->
            if (child.isFolder && child.videoCount > 0) {
                items.add(
                    MediaItem.Folder(
                        id = child.path,
                        name = child.name,
                        path = child.path,
                        videoCount = child.videoCount
                    )
                )
            } else if (!child.isFolder && child.videoFile != null) {
                val video = child.videoFile
                items.add(
                    MediaItem.Video(
                        id = video.id,
                        name = video.name,
                        path = video.path,
                        duration = video.duration,
                        size = video.size
                    )
                )
            }
        }

        return items
    }

    /**
     * 搜索指定节点下的所有视频文件
     */
    fun getAllVideos(treeNode: FileTreeNode): List<VideoFile> {
        val videos = mutableListOf<VideoFile>()

        fun collectVideos(node: FileTreeNode) {
            if (node.isFolder) {
                node.children.forEach { collectVideos(it) }
            } else if (node.videoFile != null) {
                videos.add(node.videoFile)
            }
        }

        collectVideos(treeNode)
        return videos
    }
}