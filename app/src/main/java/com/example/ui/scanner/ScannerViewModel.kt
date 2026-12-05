/*
 * Copyright (c) 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.example.ui.scanner

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CryndalDatabase
import com.example.data.DocumentRepository
import com.example.pdf.NormalizedCropRect
import com.example.pdf.PdfEngine
import com.example.pdf.ScanFilter
import com.example.pdf.ScannedPageDraft
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ScannerStage {
    CAMERA,
    REVIEW
}

data class ScannerUiState(
    val stage: ScannerStage = ScannerStage.CAMERA,
    val pages: List<ScannedPageDraft> = emptyList(),
    val selectedIndex: Int = 0,
    val defaultFilter: ScanFilter = ScanFilter.MAGIC_SCAN,
    val torchEnabled: Boolean = false,
    val isCapturing: Boolean = false,
    val isSavingPdf: Boolean = false,
    val isCropMode: Boolean = false,
    val documentTitle: String = defaultScanTitle(),
    val previewBitmap: Bitmap? = null,
    val isPreviewLoading: Boolean = false,
    val errorMessage: String? = null
)

private fun defaultScanTitle(): String {
    val fmt = SimpleDateFormat("MMM dd, HHmm", Locale.getDefault())
    return "Scan ${fmt.format(Date())}"
}

class ScannerViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = DocumentRepository(
        application,
        CryndalDatabase.getInstance(application).documentDao()
    )

    private val _uiState = MutableStateFlow(ScannerUiState())
    val uiState: StateFlow<ScannerUiState> = _uiState.asStateFlow()

    fun createCaptureOutputFile(): File = repository.createScanTempFile()

    fun setCapturing(capturing: Boolean) {
        _uiState.update { it.copy(isCapturing = capturing) }
    }

    fun toggleTorch() {
        _uiState.update { it.copy(torchEnabled = !it.torchEnabled) }
    }

    fun cycleDefaultFilter() {
        val values = ScanFilter.entries
        _uiState.update { state ->
            val next = values[(values.indexOf(state.defaultFilter) + 1) % values.size]
            state.copy(defaultFilter = next)
        }
    }

    fun onPhotoCaptured(file: File, openReviewImmediately: Boolean = false) {
        val draft = ScannedPageDraft(
            rawImagePath = file.absolutePath,
            filter = _uiState.value.defaultFilter
        )
        _uiState.update { state ->
            val updated = state.pages + draft
            state.copy(
                pages = updated,
                selectedIndex = updated.lastIndex,
                isCapturing = false,
                stage = if (openReviewImmediately) ScannerStage.REVIEW else state.stage
            )
        }
        if (_uiState.value.stage == ScannerStage.REVIEW) {
            refreshSelectedPreview()
        }
    }

    fun importPhotosFromUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val newDrafts = mutableListOf<ScannedPageDraft>()
            for (uri in uris) {
                val copied = repository.copyUriToScanTemp(uri)
                if (copied != null) {
                    newDrafts.add(
                        ScannedPageDraft(
                            rawImagePath = copied.absolutePath,
                            filter = _uiState.value.defaultFilter
                        )
                    )
                }
            }
            if (newDrafts.isNotEmpty()) {
                _uiState.update { state ->
                    val updated = state.pages + newDrafts
                    state.copy(
                        pages = updated,
                        selectedIndex = (updated.size - newDrafts.size).coerceAtLeast(0),
                        stage = ScannerStage.REVIEW,
                        isCropMode = false
                    )
                }
                refreshSelectedPreview()
            } else {
                _uiState.update { it.copy(errorMessage = "Could not load selected images.") }
            }
        }
    }

    fun openReview() {
        if (_uiState.value.pages.isEmpty()) return
        _uiState.update { it.copy(stage = ScannerStage.REVIEW, isCropMode = false) }
        refreshSelectedPreview()
    }

    fun backToCamera() {
        _uiState.update { it.copy(stage = ScannerStage.CAMERA, isCropMode = false) }
    }

    fun selectPage(index: Int) {
        if (index !in _uiState.value.pages.indices) return
        _uiState.update { it.copy(selectedIndex = index, isCropMode = false) }
        refreshSelectedPreview()
    }

    fun rotateSelectedPage() {
        updateSelectedDraft { it.copy(rotationDegrees = (it.rotationDegrees + 90) % 360) }
        refreshSelectedPreview()
    }

    fun setSelectedPageFilter(filter: ScanFilter) {
        updateSelectedDraft { it.copy(filter = filter) }
        refreshSelectedPreview()
    }

    fun toggleCropMode() {
        val enteringCrop = !_uiState.value.isCropMode
        _uiState.update { it.copy(isCropMode = enteringCrop) }
        refreshSelectedPreview()
    }

    fun updateCropRect(rect: NormalizedCropRect) {
        updateSelectedDraft { it.copy(cropRect = rect) }
    }

    fun applyCrop() {
        _uiState.update { it.copy(isCropMode = false) }
        refreshSelectedPreview()
    }

    fun resetCrop() {
        updateSelectedDraft { it.copy(cropRect = NormalizedCropRect(0f, 0f, 1f, 1f)) }
    }

    fun moveSelectedPage(delta: Int) {
        val state = _uiState.value
        val from = state.selectedIndex
        val to = from + delta
        if (from !in state.pages.indices || to !in state.pages.indices) return
        val mutable = state.pages.toMutableList()
        val item = mutable.removeAt(from)
        mutable.add(to, item)
        _uiState.update { it.copy(pages = mutable, selectedIndex = to) }
    }

    fun deleteSelectedPage() {
        val state = _uiState.value
        if (state.pages.isEmpty()) return
        val mutable = state.pages.toMutableList()
        val removed = mutable.removeAt(state.selectedIndex.coerceIn(mutable.indices))
        try { File(removed.rawImagePath).delete() } catch (_: Exception) {}
        if (mutable.isEmpty()) {
            _uiState.update {
                it.copy(
                    pages = emptyList(),
                    selectedIndex = 0,
                    stage = ScannerStage.CAMERA,
                    previewBitmap = null,
                    isCropMode = false
                )
            }
        } else {
            val nextIdx = state.selectedIndex.coerceAtMost(mutable.lastIndex)
            _uiState.update { it.copy(pages = mutable, selectedIndex = nextIdx, isCropMode = false) }
            refreshSelectedPreview()
        }
    }

    fun updateTitle(title: String) {
        _uiState.update { it.copy(documentTitle = title) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun savePdf(onCreated: (Long) -> Unit) {
        val state = _uiState.value
        if (state.pages.isEmpty() || state.isSavingPdf) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingPdf = true, errorMessage = null) }
            val docId = repository.createPdfFromScans(state.documentTitle, state.pages)
            _uiState.update { it.copy(isSavingPdf = false) }
            if (docId != null) {
                onCreated(docId)
            } else {
                _uiState.update { it.copy(errorMessage = "Failed to generate PDF from scanned pages.") }
            }
        }
    }

    private fun updateSelectedDraft(transform: (ScannedPageDraft) -> ScannedPageDraft) {
        _uiState.update { state ->
            val idx = state.selectedIndex
            if (idx !in state.pages.indices) return@update state
            val updated = state.pages.toMutableList()
            updated[idx] = transform(updated[idx])
            state.copy(pages = updated)
        }
    }

    private fun refreshSelectedPreview() {
        val state = _uiState.value
        val draft = state.pages.getOrNull(state.selectedIndex) ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isPreviewLoading = true) }
            // In crop mode, show uncropped image so handles can adjust freely
            val bmp = PdfEngine.loadAndProcessScanBitmap(
                rawPath = draft.rawImagePath,
                filter = draft.filter,
                rotationDegrees = draft.rotationDegrees,
                cropRect = if (state.isCropMode) NormalizedCropRect(0f, 0f, 1f, 1f) else draft.cropRect,
                maxDimension = 1200
            )
            _uiState.update { it.copy(previewBitmap = bmp, isPreviewLoading = false) }
        }
    }
}
