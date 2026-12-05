/*
 * Copyright (c) 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.pdf.PageAnnotations
import com.example.pdf.PaperStyle
import com.example.pdf.PdfEngine
import com.example.pdf.ScannedPageDraft
import com.example.pdf.WrittenPageContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class DocumentRepository(
    private val context: Context,
    private val dao: DocumentDao
) {
    private val pdfDir: File = File(context.filesDir, "pdfs").apply { mkdirs() }
    private val thumbDir: File = File(context.filesDir, "thumbs").apply { mkdirs() }
    private val scanCacheDir: File = File(context.cacheDir, "scans").apply { mkdirs() }

    val allDocuments: Flow<List<DocumentEntity>> = dao.observeAllDocuments()

    fun observeDocument(id: Long): Flow<DocumentEntity?> = dao.observeDocumentById(id)

    suspend fun getDocument(id: Long): DocumentEntity? = dao.getDocumentById(id)

    fun createScanTempFile(): File {
        return File(scanCacheDir, "scan_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg")
    }

    suspend fun copyUriToScanTemp(uri: Uri): File? = withContext(Dispatchers.IO) {
        val target = createScanTempFile()
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null
            target
        } catch (_: Exception) {
            if (target.exists()) target.delete()
            null
        }
    }

    suspend fun createPdfFromScans(
        title: String,
        pages: List<ScannedPageDraft>
    ): Long? = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim().ifEmpty { "Scanned Document" }
        val fileName = "${sanitizeFileName(cleanTitle)}_${System.currentTimeMillis()}.pdf"
        val outFile = File(pdfDir, fileName)
        val count = PdfEngine.createPdfFromScannedPages(pages, outFile)
        if (count <= 0 || !outFile.exists()) return@withContext null

        val thumbFile = File(thumbDir, "${fileName.removeSuffix(".pdf")}.jpg")
        PdfEngine.generateFirstPageThumbnail(outFile, thumbFile)

        val now = System.currentTimeMillis()
        dao.insertDocument(
            DocumentEntity(
                title = cleanTitle,
                filePath = outFile.absolutePath,
                thumbnailPath = if (thumbFile.exists()) thumbFile.absolutePath else null,
                pageCount = count,
                fileSizeBytes = outFile.length(),
                sourceType = DocumentSourceType.SCANNED.name,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun createPdfFromWriting(
        title: String,
        pages: List<WrittenPageContent>,
        paperStyle: PaperStyle,
        bodyFontSizeSp: Float
    ): Long? = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim().ifEmpty { "Written Document" }
        val fileName = "${sanitizeFileName(cleanTitle)}_${System.currentTimeMillis()}.pdf"
        val outFile = File(pdfDir, fileName)
        val count = PdfEngine.createPdfFromWrittenPages(pages, paperStyle, bodyFontSizeSp, outFile)
        if (count <= 0 || !outFile.exists()) return@withContext null

        val thumbFile = File(thumbDir, "${fileName.removeSuffix(".pdf")}.jpg")
        PdfEngine.generateFirstPageThumbnail(outFile, thumbFile)

        val now = System.currentTimeMillis()
        dao.insertDocument(
            DocumentEntity(
                title = cleanTitle,
                filePath = outFile.absolutePath,
                thumbnailPath = if (thumbFile.exists()) thumbFile.absolutePath else null,
                pageCount = count,
                fileSizeBytes = outFile.length(),
                sourceType = DocumentSourceType.WRITTEN.name,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun importExternalPdf(uri: Uri): Long? = withContext(Dispatchers.IO) {
        val rawName = resolveDisplayName(uri) ?: "Imported PDF"
        val cleanTitle = rawName.removeSuffix(".pdf").removeSuffix(".PDF").trim().ifEmpty { "Imported PDF" }
        val fileName = "${sanitizeFileName(cleanTitle)}_${System.currentTimeMillis()}.pdf"
        val outFile = File(pdfDir, fileName)

        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null
        } catch (_: Exception) {
            if (outFile.exists()) outFile.delete()
            return@withContext null
        }

        val pageCount = PdfEngine.getPdfPageCount(outFile)
        if (pageCount <= 0) {
            outFile.delete()
            return@withContext null
        }

        val thumbFile = File(thumbDir, "${fileName.removeSuffix(".pdf")}.jpg")
        PdfEngine.generateFirstPageThumbnail(outFile, thumbFile)

        val now = System.currentTimeMillis()
        dao.insertDocument(
            DocumentEntity(
                title = cleanTitle,
                filePath = outFile.absolutePath,
                thumbnailPath = if (thumbFile.exists()) thumbFile.absolutePath else null,
                pageCount = pageCount,
                fileSizeBytes = outFile.length(),
                sourceType = DocumentSourceType.IMPORTED.name,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun saveEditedPdf(
        documentId: Long,
        saveAsNewCopy: Boolean,
        newCopyTitle: String?,
        annotationsByPage: Map<Int, PageAnnotations>,
        deletedPages: Set<Int>,
        appendedWrittenPages: List<WrittenPageContent>,
        appendedPaperStyle: PaperStyle,
        appendedScanPaths: List<String>
    ): Long? = withContext(Dispatchers.IO) {
        val doc = dao.getDocumentById(documentId) ?: return@withContext null
        val sourceFile = File(doc.filePath)
        if (!sourceFile.exists()) return@withContext null

        return@withContext if (saveAsNewCopy) {
            val copyTitle = newCopyTitle?.trim()?.ifEmpty { null } ?: "${doc.title} (Edited)"
            val fileName = "${sanitizeFileName(copyTitle)}_${System.currentTimeMillis()}.pdf"
            val outFile = File(pdfDir, fileName)
            val newCount = PdfEngine.saveAnnotatedPdf(
                sourceFile = sourceFile,
                outputFile = outFile,
                annotationsByPage = annotationsByPage,
                deletedPages = deletedPages,
                appendedWrittenPages = appendedWrittenPages,
                appendedPaperStyle = appendedPaperStyle,
                appendedScanPaths = appendedScanPaths
            )
            if (newCount <= 0 || !outFile.exists()) return@withContext null
            val thumbFile = File(thumbDir, "${fileName.removeSuffix(".pdf")}.jpg")
            PdfEngine.generateFirstPageThumbnail(outFile, thumbFile)
            val now = System.currentTimeMillis()
            dao.insertDocument(
                DocumentEntity(
                    title = copyTitle,
                    filePath = outFile.absolutePath,
                    thumbnailPath = if (thumbFile.exists()) thumbFile.absolutePath else null,
                    pageCount = newCount,
                    fileSizeBytes = outFile.length(),
                    sourceType = doc.sourceType,
                    isFavorite = doc.isFavorite,
                    createdAt = now,
                    updatedAt = now
                )
            )
        } else {
            val newCount = PdfEngine.saveAnnotatedPdf(
                sourceFile = sourceFile,
                outputFile = sourceFile,
                annotationsByPage = annotationsByPage,
                deletedPages = deletedPages,
                appendedWrittenPages = appendedWrittenPages,
                appendedPaperStyle = appendedPaperStyle,
                appendedScanPaths = appendedScanPaths
            )
            if (newCount <= 0) return@withContext null
            val thumbFile = doc.thumbnailPath?.let { File(it) }
                ?: File(thumbDir, "${sourceFile.nameWithoutExtension}.jpg")
            PdfEngine.generateFirstPageThumbnail(sourceFile, thumbFile)
            dao.updateDocument(
                doc.copy(
                    thumbnailPath = if (thumbFile.exists()) thumbFile.absolutePath else doc.thumbnailPath,
                    pageCount = newCount,
                    fileSizeBytes = sourceFile.length(),
                    updatedAt = System.currentTimeMillis()
                )
            )
            doc.id
        }
    }

    suspend fun exportPdfToUri(document: DocumentEntity, targetUri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            val source = File(document.filePath)
            if (!source.exists()) return@withContext false
            try {
                context.contentResolver.openOutputStream(targetUri)?.use { output ->
                    source.inputStream().use { input ->
                        input.copyTo(output)
                    }
                } ?: return@withContext false
                true
            } catch (_: Exception) {
                false
            }
        }

    fun buildShareIntent(document: DocumentEntity): Intent? {
        val file = File(document.filePath)
        if (!file.exists()) return null
        val authority = "${context.packageName}.fileprovider"
        val contentUri = FileProvider.getUriForFile(context, authority, file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, "${document.title}.pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    suspend fun toggleFavorite(document: DocumentEntity) {
        dao.setFavorite(document.id, !document.isFavorite)
    }

    suspend fun renameDocument(documentId: Long, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isNotEmpty()) {
            dao.renameDocument(documentId, trimmed)
        }
    }

    suspend fun deleteDocument(document: DocumentEntity) = withContext(Dispatchers.IO) {
        dao.deleteDocument(document)
        try { File(document.filePath).delete() } catch (_: Exception) {}
        try { document.thumbnailPath?.let { File(it).delete() } } catch (_: Exception) {}
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        } catch (_: Exception) {
            null
        }
    }

    private fun sanitizeFileName(input: String): String {
        return input.replace(Regex("[^A-Za-z0-9_\\-]"), "_").take(40).ifEmpty { "document" }
    }
}
