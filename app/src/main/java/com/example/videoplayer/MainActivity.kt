package com.example.videoplayer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.videoplayer.data.VideoFile
import com.example.videoplayer.data.VideoRepository
import com.example.videoplayer.ui.VideoPlayerViewModel
import com.example.videoplayer.ui.components.*
import com.example.videoplayer.ui.theme.VideoPlayerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VideoPlayerTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    VideoPlayerApp()
                }
            }
        }
    }
}

@Composable
fun VideoPlayerApp() {
    val context = LocalContext.current
    val repository = remember { VideoRepository(context.applicationContext) }
    val viewModel: VideoPlayerViewModel = remember { VideoPlayerViewModel(repository) }

    val uiState by viewModel.uiState.collectAsState()
    var currentVideoFile by remember { mutableStateOf<VideoFile?>(null) }
    var showFolderPicker by remember { mutableStateOf(!uiState.hasFolderSelected) }

    // 显示视频播放器
    if (currentVideoFile != null) {
        VideoPlayerScreen(
            videoFile = currentVideoFile!!,
            onBack = {
                currentVideoFile = null
            }
        )
    } else {
        // 显示文件夹选择器
        if (showFolderPicker || !uiState.hasFolderSelected) {
            FolderPickerScreen(
                onFolderSelected = { uri ->
                    viewModel.selectFolder(uri)
                    showFolderPicker = false
                }
            )
        } else {
            // 显示媒体网格
            when {
                uiState.isLoading -> {
                    LoadingScreen()
                }
                uiState.errorMessage != null -> {
                    ErrorScreen(
                        errorMessage = uiState.errorMessage!!,
                        onRetry = { viewModel.refresh() },
                        onDismiss = {
                            viewModel.clearError()
                            showFolderPicker = true
                        }
                    )
                }
                else -> {
                    MediaGrid(
                        mediaItems = uiState.currentMediaItems,
                        currentPath = uiState.currentPath,
                        canGoBack = uiState.canGoBack,
                        onBackClick = { viewModel.goBack() },
                        onMediaItemClick = { mediaItem ->
                            when (mediaItem) {
                                is com.example.videoplayer.data.MediaItem.Folder -> {
                                    viewModel.enterFolder(mediaItem.path)
                                }
                                is com.example.videoplayer.data.MediaItem.Video -> {
                                    val videoFile = viewModel.getVideoForPlayback(mediaItem.id)
                                    if (videoFile != null) {
                                        currentVideoFile = videoFile
                                    }
                                }
                            }
                        },
                        onMediaItemLongClick = { /* 处理长按操作 */ },
                        onRefresh = { viewModel.refresh() }
                    )
                }
            }
        }
    }
}