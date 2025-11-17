package com.example.videoplayer.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.videoplayer.data.VideoFile
import com.example.videoplayer.data.VideoRepository
import com.example.videoplayer.data.MediaItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class VideoPlayerUiState(
    val isLoading: Boolean = false,
    val currentMediaItems: List<MediaItem> = emptyList(),
    val currentPath: String = "",
    val hasFolderSelected: Boolean = false,
    val errorMessage: String? = null,
    val canGoBack: Boolean = false,
    val totalVideoCount: Int = 0,
    val totalSize: Long = 0L
)

class VideoPlayerViewModel(
    private val repository: VideoRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(VideoPlayerUiState())
    val uiState: StateFlow<VideoPlayerUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            // 监听Repository的数据变化
            repository.currentMediaItems.collect { items ->
                _uiState.value = _uiState.value.copy(
                    currentMediaItems = items,
                    totalVideoCount = items.count { it is MediaItem.Video }
                )
            }

            repository.currentPath.collect { path ->
                _uiState.value = _uiState.value.copy(
                    currentPath = path,
                    canGoBack = path.isNotEmpty()
                )
            }

            repository.navigationHistory.collect { history ->
                _uiState.value = _uiState.value.copy(
                    canGoBack = history.size > 1
                )
            }
        }
    }

    /**
     * 选择并扫描文件夹
     */
    fun selectFolder(folderUri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                errorMessage = null
            )

            val result = repository.scanFolder(folderUri)
            if (result.isSuccess) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    hasFolderSelected = true,
                    errorMessage = null
                )
            } else {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = "扫描文件夹失败: ${result.exceptionOrNull()?.message}"
                )
            }
        }
    }

    /**
     * 进入子文件夹
     */
    fun enterFolder(folderPath: String) {
        val success = repository.enterFolder(folderPath)
        if (!success) {
            _uiState.value = _uiState.value.copy(
                errorMessage = "无法进入文件夹"
            )
        }
    }

    /**
     * 返回上一级
     */
    fun goBack() {
        val success = repository.goBack()
        if (!success) {
            _uiState.value = _uiState.value.copy(
                errorMessage = "无法返回上一级"
            )
        }
    }

    /**
     * 清除错误消息
     */
    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    /**
     * 重新扫描当前文件夹
     */
    fun refresh() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                errorMessage = null
            )

            val result = repository.refreshCurrentFolder()
            if (result.isSuccess) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = null
                )
            } else {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = "刷新失败: ${result.exceptionOrNull()?.message}"
                )
            }
        }
    }

    /**
     * 清除所有数据
     */
    fun clearData() {
        repository.clearData()
        _uiState.value = VideoPlayerUiState()
    }

    /**
     * 获取视频文件用于播放
     */
    fun getVideoForPlayback(videoId: String): VideoFile? {
        return repository.findVideoById(videoId)
    }

    /**
     * 获取文件夹中的所有视频
     */
    fun getAllVideos(): List<VideoFile> {
        return repository.getAllVideos()
    }
}