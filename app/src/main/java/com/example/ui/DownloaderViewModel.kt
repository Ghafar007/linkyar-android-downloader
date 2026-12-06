package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.DownloadEntity
import com.example.data.DownloadRepository
import com.example.data.DownloadStatus
import com.example.data.LinkInspectionResult
import com.example.data.LinkResolver
import com.example.data.MediaKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface LinkInspectionUiState {
    data object Idle : LinkInspectionUiState
    data object Analyzing : LinkInspectionUiState
    data class Ready(
        val result: LinkInspectionResult,
        val selectedOptionIndex: Int = 0
    ) : LinkInspectionUiState
    data class Error(val message: String) : LinkInspectionUiState
}

enum class LibraryFilter(val labelFa: String) {
    ALL("همه"),
    VIDEO("ویدیو"),
    AUDIO("صوت"),
    IMAGE("تصویر"),
    OTHER("سایر")
}

class DownloaderViewModel(application: Application) : AndroidViewModel(application) {
    private val database = AppDatabase.getInstance(application)
    val repository = DownloadRepository(application, database.downloadDao())

    private val _urlInput = MutableStateFlow("")
    val urlInput: StateFlow<String> = _urlInput.asStateFlow()

    private val _inspectionState = MutableStateFlow<LinkInspectionUiState>(LinkInspectionUiState.Idle)
    val inspectionState: StateFlow<LinkInspectionUiState> = _inspectionState.asStateFlow()

    private val _selectedFilter = MutableStateFlow(LibraryFilter.ALL)
    val selectedFilter: StateFlow<LibraryFilter> = _selectedFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _previewItem = MutableStateFlow<DownloadEntity?>(null)
    val previewItem: StateFlow<DownloadEntity?> = _previewItem.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    val allDownloads: StateFlow<List<DownloadEntity>> = repository.allDownloads
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val activeDownloads: StateFlow<List<DownloadEntity>> = combine(allDownloads) { (items) ->
        items.filter {
            it.statusEnum == DownloadStatus.DOWNLOADING || it.statusEnum == DownloadStatus.QUEUED
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredDownloads: StateFlow<List<DownloadEntity>> = combine(
        allDownloads,
        _selectedFilter,
        _searchQuery
    ) { items, filter, query ->
        val q = query.trim().lowercase()
        items.filter { item ->
            val matchesFilter = when (filter) {
                LibraryFilter.ALL -> true
                LibraryFilter.VIDEO -> item.mediaKindEnum == MediaKind.VIDEO
                LibraryFilter.AUDIO -> item.mediaKindEnum == MediaKind.AUDIO
                LibraryFilter.IMAGE -> item.mediaKindEnum == MediaKind.IMAGE
                LibraryFilter.OTHER -> item.mediaKindEnum == MediaKind.DOCUMENT || item.mediaKindEnum == MediaKind.OTHER
            }
            val matchesQuery = q.isEmpty() ||
                item.title.lowercase().contains(q) ||
                item.fileName.lowercase().contains(q) ||
                item.originalUrl.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun onUrlInputChange(newValue: String) {
        _urlInput.value = newValue
        if (newValue.isBlank() && _inspectionState.value !is LinkInspectionUiState.Idle) {
            _inspectionState.value = LinkInspectionUiState.Idle
        }
    }

    fun handleIncomingSharedText(sharedText: String) {
        val extracted = LinkResolver.extractFirstUrl(sharedText) ?: sharedText.trim()
        if (extracted.isNotBlank()) {
            _urlInput.value = extracted
            analyzeCurrentUrl()
        }
    }

    fun pasteAndAnalyze(clipboardText: String?) {
        if (clipboardText.isNullOrBlank()) {
            _snackbarMessage.value = "متنی در حافظه موقت (کلیپ‌بورد) یافت نشد."
            return
        }
        val extracted = LinkResolver.extractFirstUrl(clipboardText) ?: clipboardText.trim()
        _urlInput.value = extracted
        analyzeCurrentUrl()
    }

    fun clearInput() {
        _urlInput.value = ""
        _inspectionState.value = LinkInspectionUiState.Idle
    }

    fun analyzeCurrentUrl() {
        val raw = _urlInput.value.trim()
        if (raw.isEmpty()) {
            _inspectionState.value = LinkInspectionUiState.Error("لطفاً ابتدا یک لینک اینترنتی وارد کنید.")
            return
        }
        viewModelScope.launch {
            _inspectionState.value = LinkInspectionUiState.Analyzing
            val result = repository.inspectLink(raw)
            result.fold(
                onSuccess = { inspection ->
                    _inspectionState.value = LinkInspectionUiState.Ready(inspection, 0)
                },
                onFailure = { error ->
                    _inspectionState.value = LinkInspectionUiState.Error(
                        error.message ?: "بررسی لینک با خطا مواجه شد."
                    )
                }
            )
        }
    }

    fun selectMediaOption(index: Int) {
        val current = _inspectionState.value
        if (current is LinkInspectionUiState.Ready && index in current.result.mediaOptions.indices) {
            _inspectionState.value = current.copy(selectedOptionIndex = index)
        }
    }

    fun startSelectedDownload() {
        val current = _inspectionState.value
        if (current !is LinkInspectionUiState.Ready) return
        val option = current.result.mediaOptions.getOrNull(current.selectedOptionIndex) ?: return

        viewModelScope.launch {
            repository.enqueueDownload(current.result, option)
            _snackbarMessage.value = "دانلود «${option.fileName}» آغاز شد و در گالری ذخیره می‌شود."
        }
    }

    fun cancelDownload(id: Long) {
        repository.cancelDownload(id)
    }

    fun retryDownload(id: Long) {
        viewModelScope.launch {
            repository.retryDownload(id)
            _snackbarMessage.value = "تلاش مجدد برای دانلود آغاز شد."
        }
    }

    fun deleteDownload(entity: DownloadEntity) {
        viewModelScope.launch {
            repository.deleteDownload(entity)
            if (_previewItem.value?.id == entity.id) {
                _previewItem.value = null
            }
            _snackbarMessage.value = "مورد از فهرست دانلودها حذف شد."
        }
    }

    fun clearFinishedDownloads() {
        viewModelScope.launch {
            repository.clearFinished()
            _snackbarMessage.value = "دانلودهای تکمیل‌شده و لغوشده پاک‌سازی شدند."
        }
    }

    fun selectFilter(filter: LibraryFilter) {
        _selectedFilter.value = filter
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun openPreview(entity: DownloadEntity) {
        _previewItem.value = entity
    }

    fun closePreview() {
        _previewItem.value = null
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }
}
