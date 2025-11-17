package com.example.videoplayer.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

class VideoRepository(private val context: Context) {
    private val scanner = VideoFileScanner(context)
    private val _currentFolderTree = MutableStateFlow<FileTreeNode?>(null)
    private val _currentMediaItems = MutableStateFlow<List<MediaItem>>(emptyList())
    private val _currentPath = MutableStateFlow<String>("")
    private val _navigationHistory = MutableStateFlow<List<FileTreeNode>>(emptyList())

    val currentFolderTree: Flow<FileTreeNode?> = _currentFolderTree.asStateFlow()
    val currentMediaItems: Flow<List<MediaItem>> = _currentMediaItems.asStateFlow()
    val currentPath: Flow<String> = _currentPath.asStateFlow()
    val navigationHistory: Flow<List<FileTreeNode>> = _navigationHistory.asStateFlow()

    /**
     * 扫描选择的文件夹
     */
    suspend fun scanFolder(folderUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val scanResult = scanner.scanFolder(folderUri)
            if (scanResult.isSuccess) {
                val tree = scanResult.getOrThrow()
                _currentFolderTree.value = tree
                _currentMediaItems.value = scanner.convertToMediaItems(tree)
                _currentPath.value = tree.name
                _navigationHistory.value = listOf(tree)
                Result.success(Unit)
            } else {
                Result.failure(scanResult.exceptionOrNull() ?: Exception("扫描失败"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * 进入子文件夹
     */
    fun enterFolder(folderPath: String): Boolean {
        val currentTree = _currentFolderTree.value ?: return false
        val currentHistory = _navigationHistory.value.toMutableList()

        // 在当前树中查找目标文件夹
        fun findFolder(node: FileTreeNode): FileTreeNode? {
            if (node.path == folderPath && node.isFolder) {
                return node
            }
            return node.children.firstNotNullOfOrNull { child ->
                if (child.isFolder) findFolder(child) else null
            }
        }

        val targetFolder = findFolder(currentTree) ?: return false

        // 更新当前显示内容
        _currentMediaItems.value = scanner.convertToMediaItems(targetFolder)
        _currentPath.value = getCurrentPathDisplay(targetFolder)
        currentHistory.add(targetFolder)
        _navigationHistory.value = currentHistory

        return true
    }

    /**
     * 返回上一级
     */
    fun goBack(): Boolean {
        val history = _navigationHistory.value.toMutableList()
        if (history.size <= 1) return false

        history.removeLastOrNull()
        val previousNode = history.lastOrNull() ?: return false

        _currentMediaItems.value = scanner.convertToMediaItems(previousNode)
        _currentPath.value = getCurrentPathDisplay(previousNode)
        _navigationHistory.value = history

        return true
    }

    /**
     * 获取所有视频文件
     */
    fun getAllVideos(): List<VideoFile> {
        return _currentFolderTree.value?.let { scanner.getAllVideos(it) } ?: emptyList()
    }

    /**
     * 根据ID查找视频文件
     */
    fun findVideoById(id: String): VideoFile? {
        return getAllVideos().find { it.id == id }
    }

    /**
     * 清除当前数据
     */
    fun clearData() {
        _currentFolderTree.value = null
        _currentMediaItems.value = emptyList()
        _currentPath.value = ""
        _navigationHistory.value = emptyList()
    }

    /**
     * 重新扫描当前文件夹
     */
    suspend fun refreshCurrentFolder(): Result<Unit> {
        val currentTree = _currentFolderTree.value ?: return Result.failure(Exception("没有当前文件夹"))
        val uri = Uri.parse(currentTree.path)
        return scanFolder(uri)
    }

    /**
     * 获取当前路径的显示文本
     */
    private fun getCurrentPathDisplay(node: FileTreeNode): String {
        // 简化实现，只显示当前文件夹名称
        // 在完整实现中，应该构建完整的路径层级
        return node.name
    }

    /**
     * 获取文件夹统计信息
     */
    fun getFolderStats(): Pair<Int, Long> {
        val tree = _currentFolderTree.value ?: return Pair(0, 0L)
        return Pair(tree.videoCount, tree.totalSize)
    }
}