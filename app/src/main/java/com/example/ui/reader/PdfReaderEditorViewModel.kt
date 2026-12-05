/*
 * Copyright (c) 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.example.ui.reader

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CryndalDatabase
import com.example.data.DocumentEntity
import com.example.data.DocumentRepository
import com.example.pdf.NormalizedPoint
import com.example.pdf.PageAnnotations
import com.example.pdf.PaperStyle
import com.example.pdf.PdfEngine
import com.example.pdf.SignatureAnnotation
import com.example.pdf.SignatureStore
import com.example.pdf.StrokeAnnotation
import com.example.pdf.TextAnnotation
import com.example.pdf.WrittenPageContent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class AnnotationTool(val label: String) {
    PEN("Pen"),
    HIGHLIGHT("Highlight"),
    TEXT("Text"),
    SIGN("Sign")
}

data class ReaderEditorUiState(
    val document: DocumentEntity? = null,
    val pageCount: Int = 0,
    val renderedPages: Map<Int, Bitmap> = emptyMap(),
    val isLoadingDocument: Boolean = true,
    val isEditMode: Boolean = false,
    val activeEditPageIndex: Int = 0,
    val activeTool: AnnotationTool = AnnotationTool.PEN,
    val selectedColorArgb: Int = 0xFF111827.toInt(),
    val highlighterColorArgb: Int = 0xFFFACC15.toInt(),
    val penStrokeFraction: Float = 0.0055f,
    val annotationsByPage: Map<Int, PageAnnotations> = emptyMap(),
    val deletedPages: Set<Int> = emptySet(),
    val appendedWrittenPages: List<WrittenPageContent> = emptyList(),
    val appendedScanPaths: List<String> = emptyList(),
    val savedSignature: List<List<NormalizedPoint>> = emptyList(),
    val nightMode: Boolean = false,
    val isSaving: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val hasUnsavedEdits: Boolean
        get() = annotationsByPage.values.any { !it.isEmpty } ||
            deletedPages.isNotEmpty() ||
            appendedWrittenPages.isNotEmpty() ||
            appendedScanPaths.isNotEmpty()

    val visibleSourcePageIndices: List<Int>
        get() = (0 until pageCount).filter { it !in deletedPages }
}

class PdfReaderEditorViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = DocumentRepository(
        application,
        CryndalDatabase.getInstance(application).documentDao()
    )
    private val signatureStore = SignatureStore(application)

    private val _uiState = MutableStateFlow(ReaderEditorUiState())
    val uiState: StateFlow<ReaderEditorUiState> = _uiState.asStateFlow()

    private var loadedDocId: Long = -1L

    fun loadDocument(documentId: Long) {
        if (loadedDocId == documentId && _uiState.value.document != null) return
        loadedDocId = documentId
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingDocument = true) }
            val sig = signatureStore.loadSignature()
            repository.observeDocument(documentId).collect { doc ->
                if (doc == null) {
                    _uiState.update {
                        it.copy(
                            isLoadingDocument = false,
                            errorMessage = "Document not found."
                        )
                    }
                    return@collect
                }
                val file = File(doc.filePath)
                val count = PdfEngine.getPdfPageCount(file)
                _uiState.update { state ->
                    state.copy(
                        document = doc,
                        pageCount = count,
                        savedSignature = sig,
                        isLoadingDocument = false
                    )
                }
                // Preload initial pages
                preloadPages(file, count)
            }
        }
    }

    private fun preloadPages(file: File, count: Int) {
        viewModelScope.launch {
            val map = mutableMapOf<Int, Bitmap>()
            for (i in 0 until count) {
                val bmp = PdfEngine.renderPdfPage(file, i, targetWidth = 1080)
                if (bmp != null) {
                    map[i] = bmp
                    _uiState.update { it.copy(renderedPages = map.toMap()) }
                }
            }
        }
    }

    fun requestPageRenderIfNeeded(pageIndex: Int) {
        val state = _uiState.value
        if (state.renderedPages.containsKey(pageIndex)) return
        val file = state.document?.let { File(it.filePath) } ?: return
        viewModelScope.launch {
            val bmp = PdfEngine.renderPdfPage(file, pageIndex, targetWidth = 1080) ?: return@launch
            _uiState.update { current ->
                current.copy(renderedPages = current.renderedPages + (pageIndex to bmp))
            }
        }
    }

    fun toggleNightMode() {
        _uiState.update { it.copy(nightMode = !it.nightMode) }
    }

    fun enterEditMode(initialPageIndex: Int = 0) {
        val visible = _uiState.value.visibleSourcePageIndices
        val target = if (initialPageIndex in visible) initialPageIndex else (visible.firstOrNull() ?: 0)
        _uiState.update {
            it.copy(
                isEditMode = true,
                activeEditPageIndex = target
            )
        }
    }

    fun exitEditMode(discardChanges: Boolean = true) {
        _uiState.update { state ->
            if (discardChanges) {
                state.copy(
                    isEditMode = false,
                    annotationsByPage = emptyMap(),
                    deletedPages = emptySet(),
                    appendedWrittenPages = emptyList(),
                    appendedScanPaths = emptyList()
                )
            } else {
                state.copy(isEditMode = false)
            }
        }
    }

    fun setActiveEditPage(pageIndex: Int) {
        _uiState.update { it.copy(activeEditPageIndex = pageIndex) }
    }

    fun setActiveTool(tool: AnnotationTool) {
        _uiState.update { it.copy(activeTool = tool) }
    }

    fun setSelectedColor(argb: Int) {
        _uiState.update { state ->
            if (state.activeTool == AnnotationTool.HIGHLIGHT) {
                state.copy(highlighterColorArgb = argb)
            } else {
                state.copy(selectedColorArgb = argb)
            }
        }
    }

    fun setPenStrokeFraction(fraction: Float) {
        _uiState.update { it.copy(penStrokeFraction = fraction) }
    }

    fun addStrokeToActivePage(points: List<NormalizedPoint>) {
        if (points.isEmpty()) return
        val state = _uiState.value
        val pageIdx = state.activeEditPageIndex
        val isHighlighter = state.activeTool == AnnotationTool.HIGHLIGHT
        val stroke = StrokeAnnotation(
            points = points,
            colorArgb = if (isHighlighter) state.highlighterColorArgb else state.selectedColorArgb,
            strokeWidthFraction = if (isHighlighter) 0.032f else state.penStrokeFraction,
            isHighlighter = isHighlighter
        )
        updatePageAnnotations(pageIdx) { current ->
            current.copy(strokes = current.strokes + stroke)
        }
    }

    fun addTextAnnotation(text: String, position: NormalizedPoint, fontSizeSp: Float, colorArgb: Int) {
        if (text.isBlank()) return
        val pageIdx = _uiState.value.activeEditPageIndex
        val item = TextAnnotation(
            text = text.trim(),
            position = position,
            colorArgb = colorArgb,
            fontSizeSp = fontSizeSp
        )
        updatePageAnnotations(pageIdx) { current ->
            current.copy(texts = current.texts + item)
        }
    }

    fun updateTextAnnotation(id: String, newText: String, fontSizeSp: Float, colorArgb: Int) {
        val pageIdx = _uiState.value.activeEditPageIndex
        updatePageAnnotations(pageIdx) { current ->
            current.copy(
                texts = current.texts.map {
                    if (it.id == id) it.copy(text = newText.trim(), fontSizeSp = fontSizeSp, colorArgb = colorArgb)
                    else it
                }
            )
        }
    }

    fun moveTextAnnotation(id: String, deltaX: Float, deltaY: Float) {
        val pageIdx = _uiState.value.activeEditPageIndex
        updatePageAnnotations(pageIdx) { current ->
            current.copy(
                texts = current.texts.map {
                    if (it.id == id) {
                        it.copy(
                            position = NormalizedPoint(
                                (it.position.x + deltaX).coerceIn(0.02f, 0.88f),
                                (it.position.y + deltaY).coerceIn(0.02f, 0.92f)
                            )
                        )
                    } else it
                }
            )
        }
    }

    fun deleteTextAnnotation(id: String) {
        val pageIdx = _uiState.value.activeEditPageIndex
        updatePageAnnotations(pageIdx) { current ->
            current.copy(texts = current.texts.filterNot { it.id == id })
        }
    }

    fun saveAndPlaceSignature(strokes: List<List<NormalizedPoint>>, colorArgb: Int, saveReusable: Boolean) {
        if (strokes.isEmpty()) return
        if (saveReusable) {
            viewModelScope.launch {
                signatureStore.saveSignature(strokes)
                _uiState.update { it.copy(savedSignature = strokes) }
            }
        }
        placeSignatureOnActivePage(strokes, colorArgb)
    }

    fun placeSignatureOnActivePage(strokes: List<List<NormalizedPoint>>, colorArgb: Int) {
        if (strokes.isEmpty()) return
        val pageIdx = _uiState.value.activeEditPageIndex
        val sig = SignatureAnnotation(
            strokes = strokes,
            center = NormalizedPoint(0.5f, 0.72f),
            colorArgb = colorArgb
        )
        updatePageAnnotations(pageIdx) { current ->
            current.copy(signatures = current.signatures + sig)
        }
    }

    fun moveSignatureAnnotation(id: String, deltaX: Float, deltaY: Float) {
        val pageIdx = _uiState.value.activeEditPageIndex
        updatePageAnnotations(pageIdx) { current ->
            current.copy(
                signatures = current.signatures.map {
                    if (it.id == id) {
                        it.copy(
                            center = NormalizedPoint(
                                (it.center.x + deltaX).coerceIn(0.12f, 0.88f),
                                (it.center.y + deltaY).coerceIn(0.08f, 0.92f)
                            )
                        )
                    } else it
                }
            )
        }
    }

    fun deleteSignatureAnnotation(id: String) {
        val pageIdx = _uiState.value.activeEditPageIndex
        updatePageAnnotations(pageIdx) { current ->
            current.copy(signatures = current.signatures.filterNot { it.id == id })
        }
    }

    fun undoLastOnActivePage() {
        val pageIdx = _uiState.value.activeEditPageIndex
        updatePageAnnotations(pageIdx) { current ->
            when {
                current.strokes.isNotEmpty() -> current.copy(strokes = current.strokes.dropLast(1))
                current.texts.isNotEmpty() -> current.copy(texts = current.texts.dropLast(1))
                current.signatures.isNotEmpty() -> current.copy(signatures = current.signatures.dropLast(1))
                else -> current
            }
        }
    }

    fun clearActivePageAnnotations() {
        val pageIdx = _uiState.value.activeEditPageIndex
        _uiState.update { state ->
            state.copy(annotationsByPage = state.annotationsByPage - pageIdx)
        }
    }

    fun deleteActivePage() {
        val state = _uiState.value
        val visible = state.visibleSourcePageIndices
        if (visible.size <= 1) {
            _uiState.update { it.copy(errorMessage = "A PDF must keep at least 1 page.") }
            return
        }
        val toDelete = state.activeEditPageIndex
        val newDeleted = state.deletedPages + toDelete
        val remaining = (0 until state.pageCount).filter { it !in newDeleted }
        val nextActive = remaining.firstOrNull { it > toDelete } ?: remaining.lastOrNull() ?: 0
        _uiState.update {
            it.copy(
                deletedPages = newDeleted,
                activeEditPageIndex = nextActive,
                statusMessage = "Page marked for removal. Save to apply."
            )
        }
    }

    fun appendWrittenPage(heading: String, body: String) {
        if (heading.isBlank() && body.isBlank()) return
        _uiState.update {
            it.copy(
                appendedWrittenPages = it.appendedWrittenPages + WrittenPageContent(
                    heading = heading,
                    body = body
                ),
                statusMessage = "New written page queued. Tap Save to apply."
            )
        }
    }

    fun appendPhotosFromUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val paths = mutableListOf<String>()
            for (uri in uris) {
                val copied = repository.copyUriToScanTemp(uri)
                if (copied != null) paths.add(copied.absolutePath)
            }
            if (paths.isNotEmpty()) {
                _uiState.update {
                    it.copy(
                        appendedScanPaths = it.appendedScanPaths + paths,
                        statusMessage = "${paths.size} photo page(s) queued. Tap Save to apply."
                    )
                }
            }
        }
    }

    fun saveEdits(saveAsNewCopy: Boolean, newTitle: String? = null, onSavedNewCopy: (Long) -> Unit = {}) {
        val state = _uiState.value
        val doc = state.document ?: return
        if (state.isSaving) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val resultId = repository.saveEditedPdf(
                documentId = doc.id,
                saveAsNewCopy = saveAsNewCopy,
                newCopyTitle = newTitle,
                annotationsByPage = state.annotationsByPage,
                deletedPages = state.deletedPages,
                appendedWrittenPages = state.appendedWrittenPages,
                appendedPaperStyle = PaperStyle.PLAIN,
                appendedScanPaths = state.appendedScanPaths
            )
            if (resultId != null) {
                if (saveAsNewCopy) {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            isEditMode = false,
                            annotationsByPage = emptyMap(),
                            deletedPages = emptySet(),
                            appendedWrittenPages = emptyList(),
                            appendedScanPaths = emptyList(),
                            statusMessage = "Saved new PDF copy!"
                        )
                    }
                    onSavedNewCopy(resultId)
                } else {
                    val file = File(doc.filePath)
                    val newCount = PdfEngine.getPdfPageCount(file)
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            isEditMode = false,
                            pageCount = newCount,
                            renderedPages = emptyMap(),
                            annotationsByPage = emptyMap(),
                            deletedPages = emptySet(),
                            appendedWrittenPages = emptyList(),
                            appendedScanPaths = emptyList(),
                            statusMessage = "PDF saved successfully!"
                        )
                    }
                    preloadPages(file, newCount)
                }
            } else {
                _uiState.update {
                    it.copy(isSaving = false, errorMessage = "Failed to save edited PDF.")
                }
            }
        }
    }

    fun toggleFavorite() {
        val doc = _uiState.value.document ?: return
        viewModelScope.launch {
            repository.toggleFavorite(doc)
        }
    }

    fun renameDocument(newTitle: String) {
        val doc = _uiState.value.document ?: return
        viewModelScope.launch {
            repository.renameDocument(doc.id, newTitle)
        }
    }

    fun exportToUri(uri: Uri) {
        val doc = _uiState.value.document ?: return
        viewModelScope.launch {
            val ok = repository.exportPdfToUri(doc, uri)
            _uiState.update {
                if (ok) it.copy(statusMessage = "Saved PDF to your phone!")
                else it.copy(errorMessage = "Could not export PDF.")
            }
        }
    }

    fun buildShareIntent(): Intent? {
        val doc = _uiState.value.document ?: return null
        return repository.buildShareIntent(doc)
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    private fun updatePageAnnotations(
        pageIndex: Int,
        transform: (PageAnnotations) -> PageAnnotations
    ) {
        _uiState.update { state ->
            val current = state.annotationsByPage[pageIndex] ?: PageAnnotations()
            val updated = transform(current)
            val map = if (updated.isEmpty) {
                state.annotationsByPage - pageIndex
            } else {
                state.annotationsByPage + (pageIndex to updated)
            }
            state.copy(annotationsByPage = map)
        }
    }
}
