/*
 * Copyright (c) 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.example.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.os.Build
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object PdfEngine {

    private const val A4_WIDTH = 1240
    private const val A4_HEIGHT = 1754
    private const val MAX_SCAN_BITMAP_DIM = 1800

    private val renderMutex = Mutex()

    suspend fun getPdfPageCount(file: File): Int = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() == 0L) return@withContext 0
        renderMutex.withLock {
            var pfd: ParcelFileDescriptor? = null
            var renderer: PdfRenderer? = null
            try {
                pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                renderer = PdfRenderer(pfd)
                renderer.pageCount
            } catch (_: Exception) {
                0
            } finally {
                try { renderer?.close() } catch (_: Exception) {}
                try { pfd?.close() } catch (_: Exception) {}
            }
        }
    }

    suspend fun renderPdfPage(
        file: File,
        pageIndex: Int,
        targetWidth: Int = 1080
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() == 0L) return@withContext null
        renderMutex.withLock {
            var pfd: ParcelFileDescriptor? = null
            var renderer: PdfRenderer? = null
            var page: PdfRenderer.Page? = null
            try {
                pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                renderer = PdfRenderer(pfd)
                if (pageIndex < 0 || pageIndex >= renderer.pageCount) return@withContext null
                page = renderer.openPage(pageIndex)
                val safeWidth = targetWidth.coerceIn(240, 2048)
                val aspect = if (page.width > 0) page.height.toFloat() / page.width.toFloat() else 1.414f
                val targetHeight = (safeWidth * aspect).roundToInt().coerceAtLeast(1)
                val bitmap = Bitmap.createBitmap(safeWidth, targetHeight, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap
            } catch (_: Exception) {
                null
            } finally {
                try { page?.close() } catch (_: Exception) {}
                try { renderer?.close() } catch (_: Exception) {}
                try { pfd?.close() } catch (_: Exception) {}
            }
        }
    }

    suspend fun generateFirstPageThumbnail(pdfFile: File, thumbFile: File): Boolean =
        withContext(Dispatchers.IO) {
            val bmp = renderPdfPage(pdfFile, 0, targetWidth = 420) ?: return@withContext false
            try {
                thumbFile.parentFile?.mkdirs()
                FileOutputStream(thumbFile).use { out ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
                }
                true
            } catch (_: Exception) {
                false
            } finally {
                bmp.recycle()
            }
        }

    suspend fun loadAndProcessScanBitmap(
        rawPath: String,
        filter: ScanFilter,
        rotationDegrees: Int,
        cropRect: NormalizedCropRect,
        maxDimension: Int = MAX_SCAN_BITMAP_DIM
    ): Bitmap? = withContext(Dispatchers.IO) {
        val decoded = decodeSampledBitmap(rawPath, maxDimension) ?: return@withContext null
        val exifRotated = applyExifOrientation(decoded, rawPath)
        val userRotated = if (rotationDegrees % 360 != 0) {
            val matrix = Matrix().apply { postRotate((rotationDegrees % 360).toFloat()) }
            val rotated = Bitmap.createBitmap(
                exifRotated, 0, 0, exifRotated.width, exifRotated.height, matrix, true
            )
            if (rotated !== exifRotated) exifRotated.recycle()
            rotated
        } else {
            exifRotated
        }

        val cropped = if (!cropRect.isFull()) {
            val l = (cropRect.left.coerceIn(0f, 0.95f) * userRotated.width).roundToInt()
            val t = (cropRect.top.coerceIn(0f, 0.95f) * userRotated.height).roundToInt()
            val r = (cropRect.right.coerceIn(0.05f, 1f) * userRotated.width).roundToInt()
            val b = (cropRect.bottom.coerceIn(0.05f, 1f) * userRotated.height).roundToInt()
            val w = max(20, r - l).coerceAtMost(userRotated.width - l)
            val h = max(20, b - t).coerceAtMost(userRotated.height - t)
            val cropBmp = Bitmap.createBitmap(userRotated, l, t, w, h)
            if (cropBmp !== userRotated) userRotated.recycle()
            cropBmp
        } else {
            userRotated
        }

        if (filter == ScanFilter.ORIGINAL) {
            return@withContext cropped
        }

        val filtered = applyColorFilter(cropped, filter)
        if (filtered !== cropped) cropped.recycle()
        filtered
    }

    private fun applyColorFilter(source: Bitmap, filter: ScanFilter): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val cm = when (filter) {
            ScanFilter.ORIGINAL -> ColorMatrix()
            ScanFilter.GRAYSCALE -> ColorMatrix().apply {
                setSaturation(0f)
                val contrast = 1.15f
                val translate = (-0.5f * contrast + 0.5f) * 255f
                postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            contrast, 0f, 0f, 0f, translate,
                            0f, contrast, 0f, 0f, translate,
                            0f, 0f, contrast, 0f, translate,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            ScanFilter.MAGIC_SCAN -> ColorMatrix().apply {
                // Crisp document paper whiten + ink punch
                setSaturation(1.12f)
                val contrast = 1.42f
                val translate = (-0.5f * contrast + 0.5f) * 255f + 18f
                postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            contrast, 0f, 0f, 0f, translate,
                            0f, contrast, 0f, 0f, translate,
                            0f, 0f, contrast, 0f, translate,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            ScanFilter.BW_DOCUMENT -> ColorMatrix().apply {
                setSaturation(0f)
                val contrast = 2.4f
                val translate = (-0.5f * contrast + 0.5f) * 255f + 16f
                postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            contrast, 0f, 0f, 0f, translate,
                            0f, contrast, 0f, 0f, translate,
                            0f, 0f, contrast, 0f, translate,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
        }
        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    suspend fun createPdfFromScannedPages(
        pages: List<ScannedPageDraft>,
        outputFile: File
    ): Int = withContext(Dispatchers.IO) {
        val pdfDocument = PdfDocument()
        val tempFile = File(outputFile.parentFile, "${outputFile.name}.tmp")
        var renderedCount = 0
        try {
            pages.forEachIndexed { index, draft ->
                val bmp = loadAndProcessScanBitmap(
                    rawPath = draft.rawImagePath,
                    filter = draft.filter,
                    rotationDegrees = draft.rotationDegrees,
                    cropRect = draft.cropRect,
                    maxDimension = MAX_SCAN_BITMAP_DIM
                ) ?: return@forEachIndexed

                // Fit page aspect nicely (portrait A4 or landscape A4 matching image orientation)
                val isLandscape = bmp.width > bmp.height * 1.15f
                val pageW = if (isLandscape) A4_HEIGHT else A4_WIDTH
                val pageH = if (isLandscape) A4_WIDTH else A4_HEIGHT

                val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, index + 1).create()
                val page = pdfDocument.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                val margin = 28f
                val availW = pageW - margin * 2
                val availH = pageH - margin * 2
                val scale = min(availW / bmp.width.toFloat(), availH / bmp.height.toFloat())
                val drawW = bmp.width * scale
                val drawH = bmp.height * scale
                val left = (pageW - drawW) / 2f
                val top = (pageH - drawH) / 2f

                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(bmp, null, RectF(left, top, left + drawW, top + drawH), paint)
                pdfDocument.finishPage(page)
                bmp.recycle()
                renderedCount++
            }

            if (renderedCount == 0) return@withContext 0
            tempFile.parentFile?.mkdirs()
            FileOutputStream(tempFile).use { out ->
                pdfDocument.writeTo(out)
            }
            if (outputFile.exists()) outputFile.delete()
            tempFile.renameTo(outputFile)
            renderedCount
        } finally {
            pdfDocument.close()
            if (tempFile.exists()) tempFile.delete()
        }
    }

    suspend fun createPdfFromWrittenPages(
        pages: List<WrittenPageContent>,
        paperStyle: PaperStyle,
        bodyFontSizeSp: Float,
        outputFile: File
    ): Int = withContext(Dispatchers.IO) {
        val pdfDocument = PdfDocument()
        val tempFile = File(outputFile.parentFile, "${outputFile.name}.tmp")
        var pageCounter = 0

        try {
            pages.forEach { content ->
                val writtenPages = drawWrittenContentPaginated(
                    pdfDocument = pdfDocument,
                    startPageNumber = pageCounter + 1,
                    content = content,
                    paperStyle = paperStyle,
                    bodyFontSizeSp = bodyFontSizeSp
                )
                pageCounter += writtenPages
            }
            if (pageCounter == 0) {
                // Ensure at least one blank styled page
                val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, 1).create()
                val page = pdfDocument.startPage(pageInfo)
                drawPaperBackground(page.canvas, A4_WIDTH, A4_HEIGHT, paperStyle)
                pdfDocument.finishPage(page)
                pageCounter = 1
            }

            tempFile.parentFile?.mkdirs()
            FileOutputStream(tempFile).use { out ->
                pdfDocument.writeTo(out)
            }
            if (outputFile.exists()) outputFile.delete()
            tempFile.renameTo(outputFile)
            pageCounter
        } finally {
            pdfDocument.close()
            if (tempFile.exists()) tempFile.delete()
        }
    }

    private fun drawWrittenContentPaginated(
        pdfDocument: PdfDocument,
        startPageNumber: Int,
        content: WrittenPageContent,
        paperStyle: PaperStyle,
        bodyFontSizeSp: Float
    ): Int {
        val marginX = 96
        val marginTop = 104
        val marginBottom = 96
        val contentWidth = A4_WIDTH - marginX * 2
        val maxContentBottom = A4_HEIGHT - marginBottom

        val headingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = (bodyFontSizeSp * 2.8f).coerceIn(36f, 64f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1F2937")
            textSize = (bodyFontSizeSp * 1.95f).coerceIn(24f, 44f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B7280")
            textSize = 22f
            textAlign = Paint.Align.RIGHT
        }

        val headingText = content.heading.trim()
        val bodyText = content.body

        val bodyLayout = buildStaticLayout(bodyText, bodyPaint, contentWidth, 10f, 1.18f)

        var currentLine = 0
        var pagesAdded = 0

        do {
            val pageNumber = startPageNumber + pagesAdded
            val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNumber).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas = page.canvas

            drawPaperBackground(canvas, A4_WIDTH, A4_HEIGHT, paperStyle)

            var cursorY = marginTop.toFloat()

            if (pagesAdded == 0 && headingText.isNotEmpty()) {
                val headingLayout = buildStaticLayout(headingText, headingPaint, contentWidth, 6f, 1.1f)
                canvas.save()
                canvas.translate(marginX.toFloat(), cursorY)
                headingLayout.draw(canvas)
                canvas.restore()
                cursorY += headingLayout.height + 28f

                // Subtle editorial accent divider under heading
                val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#1E3A8A")
                    strokeWidth = 3f
                }
                canvas.drawLine(marginX.toFloat(), cursorY - 12f, marginX + 140f, cursorY - 12f, dividerPaint)
            }

            if (bodyText.isNotEmpty() && currentLine < bodyLayout.lineCount) {
                val startYInLayout = bodyLayout.getLineTop(currentLine)
                val availableHeight = (maxContentBottom - cursorY).toInt().coerceAtLeast(60)
                var endLine = currentLine
                while (endLine < bodyLayout.lineCount) {
                    val lineBottom = bodyLayout.getLineBottom(endLine) - startYInLayout
                    if (lineBottom > availableHeight && endLine > currentLine) {
                        break
                    }
                    endLine++
                }
                val startOffset = bodyLayout.getLineStart(currentLine)
                val endOffset = bodyLayout.getLineEnd(endLine - 1)
                val slice = bodyText.substring(startOffset, endOffset)
                val sliceLayout = buildStaticLayout(slice, bodyPaint, contentWidth, 10f, 1.18f)
                canvas.save()
                canvas.translate(marginX.toFloat(), cursorY)
                sliceLayout.draw(canvas)
                canvas.restore()
                currentLine = endLine
            }

            canvas.drawText(
                "Page $pageNumber",
                (A4_WIDTH - marginX).toFloat(),
                (A4_HEIGHT - 40).toFloat(),
                footerPaint
            )

            pdfDocument.finishPage(page)
            pagesAdded++
        } while (bodyText.isNotEmpty() && currentLine < bodyLayout.lineCount)

        return pagesAdded
    }

    private fun drawPaperBackground(canvas: Canvas, width: Int, height: Int, style: PaperStyle) {
        canvas.drawColor(Color.WHITE)
        when (style) {
            PaperStyle.PLAIN -> Unit
            PaperStyle.LINED -> {
                val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#DCE6F5")
                    strokeWidth = 2f
                }
                val marginPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#FCA5A5")
                    strokeWidth = 2.5f
                }
                var y = 110f
                while (y < height - 70f) {
                    canvas.drawLine(64f, y, (width - 64).toFloat(), y, linePaint)
                    y += 46f
                }
                canvas.drawLine(86f, 70f, 86f, (height - 70).toFloat(), marginPaint)
            }
            PaperStyle.GRID -> {
                val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#E5E7EB")
                    strokeWidth = 1.5f
                }
                val step = 42f
                var x = 60f
                while (x <= width - 60f) {
                    canvas.drawLine(x, 60f, x, (height - 60).toFloat(), gridPaint)
                    x += step
                }
                var y = 60f
                while (y <= height - 60f) {
                    canvas.drawLine(60f, y, (width - 60).toFloat(), y, gridPaint)
                    y += step
                }
            }
        }
    }

    suspend fun saveAnnotatedPdf(
        sourceFile: File,
        outputFile: File,
        annotationsByPage: Map<Int, PageAnnotations>,
        deletedPages: Set<Int> = emptySet(),
        appendedWrittenPages: List<WrittenPageContent> = emptyList(),
        appendedPaperStyle: PaperStyle = PaperStyle.PLAIN,
        appendedScanPaths: List<String> = emptyList()
    ): Int = withContext(Dispatchers.IO) {
        val pdfDocument = PdfDocument()
        val tempFile = File(outputFile.parentFile, "${outputFile.name}.tmp")
        var outPageNumber = 0

        try {
            val totalSourcePages = getPdfPageCount(sourceFile)
            for (pageIndex in 0 until totalSourcePages) {
                if (pageIndex in deletedPages) continue
                val rendered = renderPdfPage(sourceFile, pageIndex, targetWidth = 1440) ?: continue
                outPageNumber++
                val pageW = rendered.width
                val pageH = rendered.height
                val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, outPageNumber).create()
                val page = pdfDocument.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                canvas.drawBitmap(rendered, 0f, 0f, null)
                rendered.recycle()

                val pageAnnotations = annotationsByPage[pageIndex]
                if (pageAnnotations != null && !pageAnnotations.isEmpty) {
                    drawAnnotationsOnCanvas(canvas, pageW.toFloat(), pageH.toFloat(), pageAnnotations)
                }
                pdfDocument.finishPage(page)
            }

            // Append newly scanned images if added during editing
            for (imgPath in appendedScanPaths) {
                val bmp = loadAndProcessScanBitmap(
                    rawPath = imgPath,
                    filter = ScanFilter.MAGIC_SCAN,
                    rotationDegrees = 0,
                    cropRect = NormalizedCropRect(0f, 0f, 1f, 1f)
                ) ?: continue
                outPageNumber++
                val isLandscape = bmp.width > bmp.height * 1.15f
                val pageW = if (isLandscape) A4_HEIGHT else A4_WIDTH
                val pageH = if (isLandscape) A4_WIDTH else A4_HEIGHT
                val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, outPageNumber).create()
                val page = pdfDocument.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                val margin = 28f
                val scale = min((pageW - margin * 2) / bmp.width, (pageH - margin * 2) / bmp.height)
                val drawW = bmp.width * scale
                val drawH = bmp.height * scale
                val left = (pageW - drawW) / 2f
                val top = (pageH - drawH) / 2f
                canvas.drawBitmap(
                    bmp,
                    null,
                    RectF(left, top, left + drawW, top + drawH),
                    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                )
                pdfDocument.finishPage(page)
                bmp.recycle()
            }

            // Append newly written pages
            for (written in appendedWrittenPages) {
                val added = drawWrittenContentPaginated(
                    pdfDocument = pdfDocument,
                    startPageNumber = outPageNumber + 1,
                    content = written,
                    paperStyle = appendedPaperStyle,
                    bodyFontSizeSp = 16f
                )
                outPageNumber += added
            }

            if (outPageNumber == 0) return@withContext 0
            tempFile.parentFile?.mkdirs()
            FileOutputStream(tempFile).use { out ->
                pdfDocument.writeTo(out)
            }
            if (outputFile.exists()) outputFile.delete()
            tempFile.renameTo(outputFile)
            outPageNumber
        } finally {
            pdfDocument.close()
            if (tempFile.exists()) tempFile.delete()
        }
    }

    private fun drawAnnotationsOnCanvas(
        canvas: Canvas,
        width: Float,
        height: Float,
        annotations: PageAnnotations
    ) {
        // 1. Highlighters first (behind pen & text)
        annotations.strokes.filter { it.isHighlighter }.forEach { stroke ->
            drawStroke(canvas, width, height, stroke)
        }
        // 2. Pen strokes
        annotations.strokes.filter { !it.isHighlighter }.forEach { stroke ->
            drawStroke(canvas, width, height, stroke)
        }
        // 3. Signatures
        annotations.signatures.forEach { sig ->
            val left = (sig.center.x - sig.widthFraction / 2f) * width
            val top = (sig.center.y - sig.heightFraction / 2f) * height
            val sigW = sig.widthFraction * width
            val sigH = sig.heightFraction * height
            val sigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = sig.colorArgb
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                strokeWidth = (width * 0.0045f).coerceAtLeast(3f)
            }
            sig.strokes.forEach { strokePts ->
                if (strokePts.isNotEmpty()) {
                    val path = Path()
                    path.moveTo(left + strokePts[0].x * sigW, top + strokePts[0].y * sigH)
                    for (i in 1 until strokePts.size) {
                        path.lineTo(left + strokePts[i].x * sigW, top + strokePts[i].y * sigH)
                    }
                    if (strokePts.size == 1) {
                        canvas.drawCircle(
                            left + strokePts[0].x * sigW,
                            top + strokePts[0].y * sigH,
                            sigPaint.strokeWidth / 2f,
                            sigPaint
                        )
                    } else {
                        canvas.drawPath(path, sigPaint)
                    }
                }
            }
        }
        // 4. Text annotations
        annotations.texts.forEach { item ->
            val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = item.colorArgb
                textSize = (item.fontSizeSp / 400f) * width
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            }
            val startX = (item.position.x * width).coerceIn(16f, width - 48f)
            val startY = (item.position.y * height).coerceIn(16f, height - 32f)
            val maxTextWidth = (width - startX - 24f).toInt().coerceAtLeast(120)
            val layout = buildStaticLayout(item.text, textPaint, maxTextWidth, 4f, 1.1f)
            canvas.save()
            canvas.translate(startX, startY)
            layout.draw(canvas)
            canvas.restore()
        }
    }

    private fun buildStaticLayout(
        text: CharSequence,
        paint: TextPaint,
        width: Int,
        spacingAdd: Float,
        spacingMult: Float
    ): StaticLayout {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            StaticLayout.Builder
                .obtain(text, 0, text.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(spacingAdd, spacingMult)
                .build()
        } else {
            @Suppress("DEPRECATION")
            StaticLayout(text, paint, width, Layout.Alignment.ALIGN_NORMAL, spacingMult, spacingAdd, true)
        }
    }

    private fun drawStroke(canvas: Canvas, width: Float, height: Float, stroke: StrokeAnnotation) {
        if (stroke.points.isEmpty()) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stroke.colorArgb
            if (stroke.isHighlighter) {
                alpha = 96
            }
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = (stroke.strokeWidthFraction * width).coerceAtLeast(2.5f)
        }
        if (stroke.points.size == 1) {
            val pt = stroke.points[0]
            paint.style = Paint.Style.FILL
            canvas.drawCircle(pt.x * width, pt.y * height, paint.strokeWidth / 2f, paint)
            return
        }
        val path = Path()
        path.moveTo(stroke.points[0].x * width, stroke.points[0].y * height)
        for (i in 1 until stroke.points.size) {
            val prev = stroke.points[i - 1]
            val curr = stroke.points[i]
            val midX = ((prev.x + curr.x) / 2f) * width
            val midY = ((prev.y + curr.y) / 2f) * height
            path.quadTo(prev.x * width, prev.y * height, midX, midY)
        }
        val last = stroke.points.last()
        path.lineTo(last.x * width, last.y * height)
        canvas.drawPath(path, paint)
    }

    private fun decodeSampledBitmap(path: String, reqMaxDim: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, opts)
        val rawW = opts.outWidth
        val rawH = opts.outHeight
        if (rawW <= 0 || rawH <= 0) return null
        var inSampleSize = 1
        while ((rawW / inSampleSize) > reqMaxDim * 1.5f || (rawH / inSampleSize) > reqMaxDim * 1.5f) {
            inSampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(path, decodeOpts) ?: return null
        val largest = max(decoded.width, decoded.height)
        if (largest <= reqMaxDim) return decoded
        val scale = reqMaxDim.toFloat() / largest.toFloat()
        val scaled = Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * scale).roundToInt().coerceAtLeast(1),
            (decoded.height * scale).roundToInt().coerceAtLeast(1),
            true
        )
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    private fun applyExifOrientation(bitmap: Bitmap, path: String): Bitmap {
        val orientation = try {
            ExifInterface(path).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }
}
