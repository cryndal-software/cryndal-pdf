/*
 * Copyright (c) 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.example.pdf

import java.util.UUID

enum class ScanFilter(val label: String) {
    ORIGINAL("Original"),
    MAGIC_SCAN("Magic Scan"),
    BW_DOCUMENT("B&W Doc"),
    GRAYSCALE("Grayscale")
}

enum class PaperStyle(val label: String) {
    PLAIN("Blank"),
    LINED("Lined"),
    GRID("Grid")
}

data class NormalizedPoint(
    val x: Float,
    val y: Float
)

data class NormalizedCropRect(
    val left: Float = 0.04f,
    val top: Float = 0.04f,
    val right: Float = 0.96f,
    val bottom: Float = 0.96f
) {
    fun isFull(): Boolean = left <= 0.01f && top <= 0.01f && right >= 0.99f && bottom >= 0.99f
}

data class ScannedPageDraft(
    val id: String = UUID.randomUUID().toString(),
    val rawImagePath: String,
    val filter: ScanFilter = ScanFilter.MAGIC_SCAN,
    val rotationDegrees: Int = 0,
    val cropRect: NormalizedCropRect = NormalizedCropRect(0f, 0f, 1f, 1f)
)

data class WrittenPageContent(
    val id: String = UUID.randomUUID().toString(),
    val heading: String = "",
    val body: String = ""
)

data class StrokeAnnotation(
    val id: String = UUID.randomUUID().toString(),
    val points: List<NormalizedPoint>,
    val colorArgb: Int,
    val strokeWidthFraction: Float,
    val isHighlighter: Boolean = false
)

data class TextAnnotation(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val position: NormalizedPoint,
    val colorArgb: Int,
    val fontSizeSp: Float = 16f
)

data class SignatureAnnotation(
    val id: String = UUID.randomUUID().toString(),
    val strokes: List<List<NormalizedPoint>>,
    val center: NormalizedPoint,
    val widthFraction: Float = 0.28f,
    val heightFraction: Float = 0.11f,
    val colorArgb: Int
)

data class PageAnnotations(
    val strokes: List<StrokeAnnotation> = emptyList(),
    val texts: List<TextAnnotation> = emptyList(),
    val signatures: List<SignatureAnnotation> = emptyList()
) {
    val isEmpty: Boolean
        get() = strokes.isEmpty() && texts.isEmpty() && signatures.isEmpty()
}
