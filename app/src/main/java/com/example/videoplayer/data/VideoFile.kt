package com.example.videoplayer.data

import androidx.compose.runtime.Immutable
import java.io.Serializable

@Immutable
data class VideoFile(
    val id: String,
    val name: String,
    val path: String,
    val size: Long,
    val duration: Long, // 毫秒
    val width: Int,
    val height: Int,
    val mimeType: String,
    val lastModified: Long,
    val thumbnailPath: String? = null
) : Serializable

@Immutable
data class VideoFolder(
    val id: String,
    val name: String,
    val path: String,
    val videoCount: Int,
    val totalSize: Long,
    val lastModified: Long,
    val thumbnailPath: String? = null,
    val subfolders: List<VideoFolder> = emptyList(),
    val videos: List<VideoFile> = emptyList()
) : Serializable

@Immutable
sealed class MediaItem {
    abstract val id: String
    abstract val name: String
    abstract val path: String

    data class Folder(
        override val id: String,
        override val name: String,
        override val path: String,
        val videoCount: Int,
        val thumbnailPath: String? = null
    ) : MediaItem()

    data class Video(
        override val id: String,
        override val name: String,
        override val path: String,
        val duration: Long,
        val size: Long,
        val thumbnailPath: String? = null
    ) : MediaItem()
}

@Immutable
data class FileTreeNode(
    val path: String,
    val name: String,
    val isFolder: Boolean,
    val children: List<FileTreeNode> = emptyList(),
    val videoFile: VideoFile? = null,
    val videoCount: Int = 0,
    val totalSize: Long = 0L
)