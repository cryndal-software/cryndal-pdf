/*
 * Copyright (c) 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.example.ui.library

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CryndalDatabase
import com.example.data.DocumentEntity
import com.example.data.DocumentRepository
import com.example.data.DocumentSourceType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LibraryFilter(val label: String) {
    ALL("All"),
    SCANNED("Scanned"),
    WRITTEN("Written"),
    IMPORTED("Imported"),
    STARRED("Starred")
}

data class LibraryUiState(
    val documents: List<DocumentEntity> = emptyList(),
    val totalCount: Int = 0,
    val searchQuery: String = "",
    val activeFilter: LibraryFilter = LibraryFilter.ALL,
    val isImporting: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class LibraryViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = DocumentRepository(
        application,
        CryndalDatabase.getInstance(application).documentDao()
    )

    private val searchQuery = MutableStateFlow("")
    private val activeFilter = MutableStateFlow(LibraryFilter.ALL)
    private val isImporting = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<LibraryUiState> = combine(
        repository.allDocuments,
        searchQuery,
        activeFilter,
        isImporting,
        combine(statusMessage, errorMessage) { s, e -> s to e }
    ) { docs, query, filter, importing, (status, error) ->
        val filtered = docs.filter { doc ->
            val matchesFilter = when (filter) {
                LibraryFilter.ALL -> true
                LibraryFilter.SCANNED -> doc.sourceType == DocumentSourceType.SCANNED.name
                LibraryFilter.WRITTEN -> doc.sourceType == DocumentSourceType.WRITTEN.name
                LibraryFilter.IMPORTED -> doc.sourceType == DocumentSourceType.IMPORTED.name
                LibraryFilter.STARRED -> doc.isFavorite
            }
            val matchesQuery = query.isBlank() || doc.title.contains(query.trim(), ignoreCase = true)
            matchesFilter && matchesQuery
        }
        LibraryUiState(
            documents = filtered,
            totalCount = docs.size,
            searchQuery = query,
            activeFilter = filter,
            isImporting = importing,
            statusMessage = status,
            errorMessage = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState()
    )

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setFilter(filter: LibraryFilter) {
        activeFilter.value = filter
    }

    fun importExternalPdf(uri: Uri, onImported: (Long) -> Unit) {
        viewModelScope.launch {
            isImporting.value = true
            val id = repository.importExternalPdf(uri)
            isImporting.value = false
            if (id != null) {
                onImported(id)
            } else {
                errorMessage.value = "Could not open this PDF file."
            }
        }
    }

    fun toggleFavorite(doc: DocumentEntity) {
        viewModelScope.launch {
            repository.toggleFavorite(doc)
        }
    }

    fun renameDocument(doc: DocumentEntity, newTitle: String) {
        viewModelScope.launch {
            repository.renameDocument(doc.id, newTitle)
            statusMessage.value = "Renamed to \"$newTitle\""
        }
    }

    fun deleteDocument(doc: DocumentEntity) {
        viewModelScope.launch {
            repository.deleteDocument(doc)
            statusMessage.value = "Deleted \"${doc.title}\""
        }
    }

    fun exportDocument(doc: DocumentEntity, targetUri: Uri) {
        viewModelScope.launch {
            val ok = repository.exportPdfToUri(doc, targetUri)
            if (ok) statusMessage.value = "Saved \"${doc.title}.pdf\" to your phone"
            else errorMessage.value = "Could not save PDF copy."
        }
    }

    fun buildShareIntent(doc: DocumentEntity): Intent? = repository.buildShareIntent(doc)

    fun clearMessages() {
        statusMessage.value = null
        errorMessage.value = null
    }
}
