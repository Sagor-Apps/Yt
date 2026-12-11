package com.example.ui.screens.downloads

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.download.DownloadManagerHelper
import com.example.domain.model.DownloadItem
import com.example.domain.model.VideoItem
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
class DownloadsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val downloadManagerHelper: DownloadManagerHelper,
) : ViewModel() {

    val downloads: StateFlow<List<DownloadItem>> = downloadManagerHelper.downloadsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val storageUsedBytes: StateFlow<Long> = downloads.map {
        downloadManagerHelper.calculateTotalDownloadStorageBytes()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    fun pause(id: String) {
        viewModelScope.launch { downloadManagerHelper.pauseDownload(id) }
    }

    fun resumeOrRetry(id: String) {
        viewModelScope.launch { downloadManagerHelper.resumeOrRetryDownload(id) }
    }

    fun cancel(id: String) {
        viewModelScope.launch { downloadManagerHelper.cancelDownload(id) }
    }

    fun delete(id: String) {
        viewModelScope.launch { downloadManagerHelper.deleteDownload(id) }
    }

    fun shareFile(item: DownloadItem) {
        val path = item.filePath ?: return
        val file = File(path)
        if (!file.exists()) return
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val mime = if (file.extension.equals("mp4", true)) "video/mp4" else "audio/*"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, item.title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun toVideoItem(item: DownloadItem) = VideoItem(
        id = item.videoId,
        url = "https://www.youtube.com/watch?v=${item.videoId}",
        title = item.title,
        channelName = item.channelName,
        thumbnailUrl = item.thumbnailUrl,
        durationSeconds = item.durationSeconds,
        isDownloaded = true,
    )
}
