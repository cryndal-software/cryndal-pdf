/*
 * Copyright (c) 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.example.ui.writer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.pdf.PaperStyle
import com.example.ui.theme.PlusJakartaSansFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfWriterScreen(
    onNavigateBack: () -> Unit,
    onPdfCreated: (Long) -> Unit,
    viewModel: PdfWriterViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val activePage = state.pages.getOrNull(state.activePageIndex)

    LaunchedEffect(state.errorMessage) {
        val msg = state.errorMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearError()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Write PDF", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${state.pages.size} ${if (state.pages.size == 1) "page" else "pages"} • ${state.paperStyle.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (state.pages.size > 1) {
                        IconButton(onClick = viewModel::deleteActivePage) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete page",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Document Title
            OutlinedTextField(
                value = state.title,
                onValueChange = viewModel::updateTitle,
                singleLine = true,
                label = { Text("Document Title") },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("writer_title_input")
            )

            // Paper Style & Font Size Controls
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                itemsIndexed(PaperStyle.entries) { _, style ->
                    FilterChip(
                        selected = state.paperStyle == style,
                        onClick = { viewModel.setPaperStyle(style) },
                        label = { Text(style.label) }
                    )
                }
                val sizes = listOf(13f to "Small", 16f to "Medium", 20f to "Large")
                itemsIndexed(sizes) { _, (sizeVal, sizeLabel) ->
                    FilterChip(
                        selected = state.bodyFontSizeSp == sizeVal,
                        onClick = { viewModel.setBodyFontSize(sizeVal) },
                        label = { Text(sizeLabel) }
                    )
                }
            }

            // Page Tabs
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                itemsIndexed(state.pages) { index, _ ->
                    val selected = index == state.activePageIndex
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .height(36.dp)
                            .clickable { viewModel.selectPage(index) }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        ) {
                            Text(
                                text = "Page ${index + 1}",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                item {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        color = Color.Transparent,
                        modifier = Modifier
                            .height(36.dp)
                            .clickable(onClick = viewModel::addPage)
                            .testTag("writer_add_page_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = "Add page",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Add Page",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Paper Sheet Editor
            if (activePage != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    tonalElevation = 2.dp,
                    shadowElevation = 2.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    val scrollState = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawPaperEditorBackground(state.paperStyle)
                            .verticalScroll(scrollState)
                            .padding(horizontal = 24.dp, vertical = 20.dp)
                    ) {
                        BasicTextField(
                            value = activePage.heading,
                            onValueChange = viewModel::updateActiveHeading,
                            textStyle = TextStyle(
                                fontFamily = PlusJakartaSansFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = (state.bodyFontSizeSp + 6f).sp,
                                color = Color(0xFF111827)
                            ),
                            cursorBrush = SolidColor(Color(0xFF1E3A8A)),
                            decorationBox = { innerTextField ->
                                if (activePage.heading.isEmpty()) {
                                    Text(
                                        text = "Page Heading (optional)",
                                        style = TextStyle(
                                            fontFamily = PlusJakartaSansFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = (state.bodyFontSizeSp + 6f).sp,
                                            color = Color(0xFF9CA3AF)
                                        )
                                    )
                                }
                                innerTextField()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("writer_heading_input")
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .width(64.dp)
                                .height(2.5.dp)
                                .background(Color(0xFF1E3A8A))
                        )
                        Spacer(modifier = Modifier.height(14.dp))

                        BasicTextField(
                            value = activePage.body,
                            onValueChange = viewModel::updateActiveBody,
                            textStyle = TextStyle(
                                fontFamily = PlusJakartaSansFamily,
                                fontWeight = FontWeight.Normal,
                                fontSize = state.bodyFontSizeSp.sp,
                                lineHeight = (state.bodyFontSizeSp * 1.45f).sp,
                                color = Color(0xFF1F2937)
                            ),
                            cursorBrush = SolidColor(Color(0xFF1E3A8A)),
                            decorationBox = { innerTextField ->
                                if (activePage.body.isEmpty()) {
                                    Text(
                                        text = "Start writing your PDF content here…\nLong text automatically flows cleanly onto new PDF pages.",
                                        style = TextStyle(
                                            fontFamily = PlusJakartaSansFamily,
                                            fontSize = state.bodyFontSizeSp.sp,
                                            lineHeight = (state.bodyFontSizeSp * 1.45f).sp,
                                            color = Color(0xFF9CA3AF)
                                        )
                                    )
                                }
                                innerTextField()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(360.dp)
                                .testTag("writer_body_input")
                        )
                    }
                }
            }

            Button(
                onClick = { viewModel.generatePdf(onPdfCreated) },
                enabled = !state.isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .height(52.dp)
                    .testTag("generate_written_pdf_button")
            ) {
                if (state.isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Generating PDF…")
                } else {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Create PDF", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private fun Modifier.drawPaperEditorBackground(style: PaperStyle): Modifier = drawBehind {
    drawRect(Color.White)
    when (style) {
        PaperStyle.PLAIN -> Unit
        PaperStyle.LINED -> {
            val stepPx = 30.dp.toPx()
            val lineColor = Color(0xFFE2E8F0)
            var y = 64.dp.toPx()
            while (y < size.height) {
                drawLine(lineColor, Offset(18.dp.toPx(), y), Offset(size.width - 18.dp.toPx(), y), 1.dp.toPx())
                y += stepPx
            }
            drawLine(
                Color(0xFFFCA5A5),
                Offset(16.dp.toPx(), 0f),
                Offset(16.dp.toPx(), size.height),
                1.5.dp.toPx()
            )
        }
        PaperStyle.GRID -> {
            val stepPx = 26.dp.toPx()
            val gridColor = Color(0xFFF1F5F9)
            var x = 0f
            while (x <= size.width) {
                drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                x += stepPx
            }
            var y = 0f
            while (y <= size.height) {
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                y += stepPx
            }
        }
    }
}
