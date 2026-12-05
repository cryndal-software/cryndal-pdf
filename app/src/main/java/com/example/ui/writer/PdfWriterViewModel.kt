/*
 * Copyright (c) 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.example.ui.writer

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CryndalDatabase
import com.example.data.DocumentRepository
import com.example.pdf.PaperStyle
import com.example.pdf.WrittenPageContent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PdfWriterUiState(
    val title: String = defaultWriteTitle(),
    val pages: List<WrittenPageContent> = listOf(WrittenPageContent()),
    val activePageIndex: Int = 0,
    val paperStyle: PaperStyle = PaperStyle.LINED,
    val bodyFontSizeSp: Float = 16f,
    val isSaving: Boolean = false,
    val errorMessage: String? = null
)

private fun defaultWriteTitle(): String {
    val fmt = SimpleDateFormat("MMM dd, HHmm", Locale.getDefault())
    return "Note ${fmt.format(Date())}"
}

class PdfWriterViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = DocumentRepository(
        application,
        CryndalDatabase.getInstance(application).documentDao()
    )

    private val _uiState = MutableStateFlow(PdfWriterUiState())
    val uiState: StateFlow<PdfWriterUiState> = _uiState.asStateFlow()

    fun updateTitle(title: String) {
        _uiState.update { it.copy(title = title) }
    }

    fun setPaperStyle(style: PaperStyle) {
        _uiState.update { it.copy(paperStyle = style) }
    }

    fun setBodyFontSize(sizeSp: Float) {
        _uiState.update { it.copy(bodyFontSizeSp = sizeSp) }
    }

    fun selectPage(index: Int) {
        if (index in _uiState.value.pages.indices) {
            _uiState.update { it.copy(activePageIndex = index) }
        }
    }

    fun addPage() {
        _uiState.update { state ->
            val updated = state.pages + WrittenPageContent()
            state.copy(pages = updated, activePageIndex = updated.lastIndex)
        }
    }

    fun deleteActivePage() {
        _uiState.update { state ->
            if (state.pages.size <= 1) return@update state
            val mutable = state.pages.toMutableList()
            mutable.removeAt(state.activePageIndex)
            val nextIdx = state.activePageIndex.coerceAtMost(mutable.lastIndex)
            state.copy(pages = mutable, activePageIndex = nextIdx)
        }
    }

    fun updateActiveHeading(heading: String) {
        updateActivePage { it.copy(heading = heading) }
    }

    fun updateActiveBody(body: String) {
        updateActivePage { it.copy(body = body) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun generatePdf(onCreated: (Long) -> Unit) {
        val state = _uiState.value
        if (state.isSaving) return
        val hasContent = state.pages.any { it.heading.isNotBlank() || it.body.isNotBlank() }
        if (!hasContent && state.paperStyle == PaperStyle.PLAIN) {
            _uiState.update { it.copy(errorMessage = "Write a heading or some text first.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val docId = repository.createPdfFromWriting(
                title = state.title,
                pages = state.pages,
                paperStyle = state.paperStyle,
                bodyFontSizeSp = state.bodyFontSizeSp
            )
            _uiState.update { it.copy(isSaving = false) }
            if (docId != null) {
                onCreated(docId)
            } else {
                _uiState.update { it.copy(errorMessage = "Could not create PDF file.") }
            }
        }
    }

    private fun updateActivePage(transform: (WrittenPageContent) -> WrittenPageContent) {
        _uiState.update { state ->
            val idx = state.activePageIndex
            if (idx !in state.pages.indices) return@update state
            val mutable = state.pages.toMutableList()
            mutable[idx] = transform(mutable[idx])
            state.copy(pages = mutable)
        }
    }
}
