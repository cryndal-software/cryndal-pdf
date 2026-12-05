/*
 * Copyright (c) 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.example.ui.reader

import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.pdf.NormalizedPoint
import com.example.pdf.PageAnnotations
import com.example.pdf.SignatureAnnotation
import com.example.pdf.StrokeAnnotation
import com.example.pdf.TextAnnotation
import kotlin.math.roundToInt

private val INK_COLORS = listOf(
    0xFF111827.toInt() to "Black",
    0xFF1E3A8A.toInt() to "Navy",
    0xFFDC2626.toInt() to "Red",
    0xFF059669.toInt() to "Green"
)

private val HIGHLIGHT_COLORS = listOf(
    0xFFFACC15.toInt() to "Yellow",
    0xFF2DD4BF.toInt() to "Teal",
    0xFFF472B6.toInt() to "Pink"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfReaderEditorScreen(
    documentId: Long,
    onNavigateBack: () -> Unit,
    onOpenDocument: (Long) -> Unit,
    viewModel: PdfReaderEditorViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    var zoomScale by remember { mutableFloatStateOf(1f) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showSaveAsDialog by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showSignatureDialog by remember { mutableStateOf(false) }
    var showAddPageSheet by remember { mutableStateOf(false) }
    var showWriteNewPageDialog by remember { mutableStateOf(false) }

    // Text annotation dialog state
    var pendingTextPos by remember { mutableStateOf<NormalizedPoint?>(null) }
    var editingTextItem by remember { mutableStateOf<TextAnnotation?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) viewModel.exportToUri(uri)
    }

    val appendPhotosLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.appendPhotosFromUris(uris)
    }

    LaunchedEffect(documentId) {
        viewModel.loadDocument(documentId)
    }

    LaunchedEffect(state.statusMessage, state.errorMessage) {
        val msg = state.statusMessage ?: state.errorMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessages()
        }
    }

    val currentVisiblePage by remember {
        derivedStateOf { listState.firstVisibleItemIndex }
    }

    BackHandler {
        if (state.isEditMode) {
            if (state.hasUnsavedEdits) showDiscardDialog = true
            else viewModel.exitEditMode(discardChanges = true)
        } else {
            onNavigateBack()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (state.isEditMode) {
                EditorTopBar(
                    state = state,
                    onCancel = {
                        if (state.hasUnsavedEdits) showDiscardDialog = true
                        else viewModel.exitEditMode(discardChanges = true)
                    },
                    onSave = { viewModel.saveEdits(saveAsNewCopy = false) },
                    onSaveAsCopy = { showSaveAsDialog = true }
                )
            } else {
                ReaderTopBar(
                    title = state.document?.title ?: "PDF Reader",
                    subtitle = if (state.pageCount > 0) {
                        "Page ${(currentVisiblePage + 1).coerceAtMost(state.pageCount)} of ${state.pageCount}"
                    } else "",
                    isFavorite = state.document?.isFavorite == true,
                    nightMode = state.nightMode,
                    showOverflowMenu = showOverflowMenu,
                    onToggleOverflow = { showOverflowMenu = it },
                    onBack = onNavigateBack,
                    onEnterEdit = { viewModel.enterEditMode(currentVisiblePage) },
                    onShare = {
                        val shareIntent = viewModel.buildShareIntent()
                        if (shareIntent != null) {
                            context.startActivity(Intent.createChooser(shareIntent, "Share PDF"))
                        }
                    },
                    onToggleNightMode = viewModel::toggleNightMode,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onSaveToDevice = {
                        val name = (state.document?.title ?: "Cryndal_Document") + ".pdf"
                        exportLauncher.launch(name)
                    },
                    onRename = { showRenameDialog = true }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            when {
                state.isLoadingDocument -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                state.pageCount == 0 -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Could not render PDF pages.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                state.isEditMode -> {
                    EditWorkspace(
                        state = state,
                        onPrevPage = {
                            val visible = state.visibleSourcePageIndices
                            val idx = visible.indexOf(state.activeEditPageIndex)
                            if (idx > 0) viewModel.setActiveEditPage(visible[idx - 1])
                        },
                        onNextPage = {
                            val visible = state.visibleSourcePageIndices
                            val idx = visible.indexOf(state.activeEditPageIndex)
                            if (idx in 0 until visible.lastIndex) viewModel.setActiveEditPage(visible[idx + 1])
                        },
                        onSelectTool = { tool ->
                            viewModel.setActiveTool(tool)
                            if (tool == AnnotationTool.SIGN) showSignatureDialog = true
                        },
                        onSelectColor = viewModel::setSelectedColor,
                        onSelectStrokeWidth = viewModel::setPenStrokeFraction,
                        onAddStroke = viewModel::addStrokeToActivePage,
                        onTapForText = { normalizedPoint -> pendingTextPos = normalizedPoint },
                        onTapExistingText = { textItem -> editingTextItem = textItem },
                        onMoveText = viewModel::moveTextAnnotation,
                        onMoveSignature = viewModel::moveSignatureAnnotation,
                        onDeleteSignature = viewModel::deleteSignatureAnnotation,
                        onUndo = viewModel::undoLastOnActivePage,
                        onClearPage = viewModel::clearActivePageAnnotations,
                        onOpenAddPage = { showAddPageSheet = true },
                        onDeletePage = viewModel::deleteActivePage
                    )
                }
                else -> {
                    ReadWorkspace(
                        state = state,
                        listState = listState,
                        zoomScale = zoomScale,
                        onZoomChange = { newScale -> zoomScale = newScale.coerceIn(1f, 2.5f) },
                        onRequestPage = viewModel::requestPageRenderIfNeeded
                    )
                }
            }

            if (state.isSaving) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                            Spacer(modifier = Modifier.width(14.dp))
                            Text("Saving PDF…", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            }
        }
    }

    // Add / Edit Text Dialog
    val activeTextPos = pendingTextPos
    val activeEditingText = editingTextItem
    if (activeTextPos != null || activeEditingText != null) {
        TextAnnotationDialog(
            initialText = activeEditingText?.text ?: "",
            initialColor = activeEditingText?.colorArgb ?: state.selectedColorArgb,
            initialSizeSp = activeEditingText?.fontSizeSp ?: 16f,
            isEditing = activeEditingText != null,
            onDismiss = {
                pendingTextPos = null
                editingTextItem = null
            },
            onDelete = if (activeEditingText != null) {
                {
                    viewModel.deleteTextAnnotation(activeEditingText.id)
                    editingTextItem = null
                }
            } else null,
            onConfirm = { text, colorArgb, sizeSp ->
                if (activeEditingText != null) {
                    viewModel.updateTextAnnotation(activeEditingText.id, text, sizeSp, colorArgb)
                    editingTextItem = null
                } else if (activeTextPos != null) {
                    viewModel.addTextAnnotation(text, activeTextPos, sizeSp, colorArgb)
                    pendingTextPos = null
                }
            }
        )
    }

    // Signature Pad Dialog
    if (showSignatureDialog) {
        SignaturePadDialog(
            savedSignature = state.savedSignature,
            inkColorArgb = state.selectedColorArgb,
            onDismiss = { showSignatureDialog = false },
            onPlaceSaved = {
                viewModel.placeSignatureOnActivePage(state.savedSignature, state.selectedColorArgb)
                showSignatureDialog = false
            },
            onSaveAndPlace = { strokes, saveForLater ->
                viewModel.saveAndPlaceSignature(strokes, state.selectedColorArgb, saveForLater)
                showSignatureDialog = false
            }
        )
    }

    // Add Page Bottom Sheet
    if (showAddPageSheet) {
        ModalBottomSheet(onDismissRequest = { showAddPageSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Append Page to PDF", style = MaterialTheme.typography.titleLarge)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showAddPageSheet = false
                            showWriteNewPageDialog = true
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.NoteAdd, contentDescription = null)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Write a Text Page", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Type notes or heading to append as a new PDF page",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showAddPageSheet = false
                            appendPhotosLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Add Photo / Scan Page", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Import images from your phone and append as pages",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    // Write New Page Dialog
    if (showWriteNewPageDialog) {
        AppendWrittenPageDialog(
            onDismiss = { showWriteNewPageDialog = false },
            onAppend = { heading, body ->
                viewModel.appendWrittenPage(heading, body)
                showWriteNewPageDialog = false
            }
        )
    }

    // Save As Copy Dialog
    if (showSaveAsDialog) {
        var copyTitle by remember { mutableStateOf("${state.document?.title ?: "Document"} (Edited)") }
        AlertDialog(
            onDismissRequest = { showSaveAsDialog = false },
            title = { Text("Save as New PDF") },
            text = {
                OutlinedTextField(
                    value = copyTitle,
                    onValueChange = { copyTitle = it },
                    singleLine = true,
                    label = { Text("New PDF Name") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    showSaveAsDialog = false
                    viewModel.saveEdits(
                        saveAsNewCopy = true,
                        newTitle = copyTitle,
                        onSavedNewCopy = onOpenDocument
                    )
                }) {
                    Text("Save Copy")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveAsDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Rename Dialog
    if (showRenameDialog) {
        var newName by remember { mutableStateOf(state.document?.title ?: "") }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename PDF") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    label = { Text("File Name") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.renameDocument(newName)
                    showRenameDialog = false
                }) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Discard Edits Confirmation
    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Discard unsaved edits?") },
            text = { Text("You have drawings, text, or page changes that haven't been saved to the PDF yet.") },
            confirmButton = {
                TextButton(onClick = {
                    showDiscardDialog = false
                    viewModel.exitEditMode(discardChanges = true)
                }) {
                    Text("Discard", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                Button(onClick = { showDiscardDialog = false }) { Text("Keep Editing") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderTopBar(
    title: String,
    subtitle: String,
    isFavorite: Boolean,
    nightMode: Boolean,
    showOverflowMenu: Boolean,
    onToggleOverflow: (Boolean) -> Unit,
    onBack: () -> Unit,
    onEnterEdit: () -> Unit,
    onShare: () -> Unit,
    onToggleNightMode: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSaveToDevice: () -> Unit,
    onRename: () -> Unit
) {
    TopAppBar(
        title = {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle.isNotEmpty()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        navigationIcon = {
            IconButton(onClick = onBack, modifier = Modifier.testTag("reader_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
        },
        actions = {
            FilledTonalButton(
                onClick = onEnterEdit,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(36.dp)
                    .testTag("reader_edit_button")
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Write", style = MaterialTheme.typography.labelLarge)
            }
            IconButton(onClick = onShare, modifier = Modifier.testTag("reader_share_button")) {
                Icon(Icons.Rounded.Share, contentDescription = "Share PDF")
            }
            Box {
                IconButton(onClick = { onToggleOverflow(true) }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                }
                DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { onToggleOverflow(false) }
                ) {
                    DropdownMenuItem(
                        text = { Text("Save Copy to Phone") },
                        leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                        onClick = {
                            onToggleOverflow(false)
                            onSaveToDevice()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(if (nightMode) "Day Reading Mode" else "Night Reading Mode") },
                        leadingIcon = {
                            Icon(
                                if (nightMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = null
                            )
                        },
                        onClick = {
                            onToggleOverflow(false)
                            onToggleNightMode()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(if (isFavorite) "Remove Star" else "Star Document") },
                        leadingIcon = {
                            Icon(
                                if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                contentDescription = null
                            )
                        },
                        onClick = {
                            onToggleOverflow(false)
                            onToggleFavorite()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Rename PDF") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = {
                            onToggleOverflow(false)
                            onRename()
                        }
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorTopBar(
    state: ReaderEditorUiState,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    onSaveAsCopy: () -> Unit
) {
    TopAppBar(
        title = {
            Column {
                Text("Edit & Write PDF", style = MaterialTheme.typography.titleMedium)
                val extras = state.appendedWrittenPages.size + state.appendedScanPaths.size
                val status = if (extras > 0) "+$extras new page(s)" else "Tap or draw on page"
                Text(
                    text = status,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        },
        navigationIcon = {
            IconButton(onClick = onCancel) {
                Icon(Icons.Rounded.Close, contentDescription = "Exit edit mode")
            }
        },
        actions = {
            TextButton(onClick = onSaveAsCopy) {
                Text("Save Copy")
            }
            Button(
                onClick = onSave,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(36.dp)
                    .padding(end = 8.dp)
                    .testTag("editor_save_button")
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save")
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
    )
}

@Composable
private fun ReadWorkspace(
    state: ReaderEditorUiState,
    listState: androidx.compose.foundation.lazy.LazyListState,
    zoomScale: Float,
    onZoomChange: (Float) -> Unit,
    onRequestPage: (Int) -> Unit
) {
    val nightFilter = remember {
        ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    -0.88f, 0f, 0f, 0f, 235f,
                    0f, -0.88f, 0f, 0f, 235f,
                    0f, 0f, -0.88f, 0f, 235f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val hScroll = rememberScrollState()
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .then(if (zoomScale > 1.05f) Modifier.horizontalScroll(hScroll) else Modifier)
        ) {
            val pageBaseWidth = maxWidth
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .width(pageBaseWidth * zoomScale)
                    .fillMaxSize()
            ) {
                items(state.pageCount) { pageIndex ->
                    LaunchedEffect(pageIndex) {
                        onRequestPage(pageIndex)
                    }
                    val bmp = state.renderedPages[pageIndex]
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        shadowElevation = 3.dp,
                        color = Color.White,
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        onZoomChange(if (zoomScale < 1.4f) 1.8f else 1f)
                                    }
                                )
                            }
                    ) {
                        if (bmp != null) {
                            val aspect = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "PDF Page ${pageIndex + 1}",
                                contentScale = ContentScale.FillWidth,
                                colorFilter = if (state.nightMode) nightFilter else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(aspect)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.707f),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp))
                            }
                        }
                    }
                }
                item { Spacer(modifier = Modifier.height(72.dp)) }
            }
        }

        // Floating Zoom Pill
        Surface(
            shape = RoundedCornerShape(99.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            tonalElevation = 6.dp,
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                IconButton(
                    onClick = { onZoomChange(zoomScale - 0.25f) },
                    enabled = zoomScale > 1f
                ) {
                    Icon(Icons.Rounded.ZoomOut, contentDescription = "Zoom out")
                }
                Text(
                    text = "${(zoomScale * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier
                        .clickable { onZoomChange(1f) }
                        .padding(horizontal = 8.dp)
                )
                IconButton(
                    onClick = { onZoomChange(zoomScale + 0.25f) },
                    enabled = zoomScale < 2.5f
                ) {
                    Icon(Icons.Rounded.ZoomIn, contentDescription = "Zoom in")
                }
            }
        }
    }
}

@Composable
private fun EditWorkspace(
    state: ReaderEditorUiState,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onSelectTool: (AnnotationTool) -> Unit,
    onSelectColor: (Int) -> Unit,
    onSelectStrokeWidth: (Float) -> Unit,
    onAddStroke: (List<NormalizedPoint>) -> Unit,
    onTapForText: (NormalizedPoint) -> Unit,
    onTapExistingText: (TextAnnotation) -> Unit,
    onMoveText: (String, Float, Float) -> Unit,
    onMoveSignature: (String, Float, Float) -> Unit,
    onDeleteSignature: (String) -> Unit,
    onUndo: () -> Unit,
    onClearPage: () -> Unit,
    onOpenAddPage: () -> Unit,
    onDeletePage: () -> Unit
) {
    val visiblePages = state.visibleSourcePageIndices
    val displayPageNumber = (visiblePages.indexOf(state.activeEditPageIndex) + 1).coerceAtLeast(1)
    val bmp = state.renderedPages[state.activeEditPageIndex]
    val annotations = state.annotationsByPage[state.activeEditPageIndex] ?: PageAnnotations()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
        // Page Switcher Header
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onPrevPage,
                        enabled = displayPageNumber > 1
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous page")
                    }
                    Text(
                        text = "Page $displayPageNumber / ${visiblePages.size}",
                        style = MaterialTheme.typography.labelMedium
                    )
                    IconButton(
                        onClick = onNextPage,
                        enabled = displayPageNumber < visiblePages.size
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next page")
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onUndo, enabled = !annotations.isEmpty) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                    }
                    IconButton(onClick = onClearPage, enabled = !annotations.isEmpty) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear page annotations")
                    }
                    if (visiblePages.size > 1) {
                        IconButton(onClick = onDeletePage) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete page",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        // Interactive Page Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            if (bmp != null) {
                val aspect = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    val containerAspect = maxWidth / maxHeight
                    val pageModifier = if (aspect > containerAspect) {
                        Modifier.fillMaxWidth().aspectRatio(aspect)
                    } else {
                        Modifier.fillMaxSize().aspectRatio(aspect, matchHeightConstraintsFirst = true)
                    }

                    Surface(
                        shadowElevation = 4.dp,
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White,
                        modifier = pageModifier
                    ) {
                        AnnotatablePageCanvas(
                            bitmap = bmp,
                            annotations = annotations,
                            activeTool = state.activeTool,
                            penColorArgb = state.selectedColorArgb,
                            highlighterColorArgb = state.highlighterColorArgb,
                            penStrokeFraction = state.penStrokeFraction,
                            onAddStroke = onAddStroke,
                            onTapForText = onTapForText,
                            onTapExistingText = onTapExistingText,
                            onMoveText = onMoveText,
                            onMoveSignature = onMoveSignature,
                            onDeleteSignature = onDeleteSignature
                        )
                    }
                }
            } else {
                CircularProgressIndicator()
            }
        }

        // Contextual Color / Stroke Bar
        if (state.activeTool == AnnotationTool.PEN || state.activeTool == AnnotationTool.HIGHLIGHT) {
            val colors = if (state.activeTool == AnnotationTool.PEN) INK_COLORS else HIGHLIGHT_COLORS
            val activeColor = if (state.activeTool == AnnotationTool.PEN) state.selectedColorArgb else state.highlighterColorArgb
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    colors.forEach { (argb, label) ->
                        val selected = argb == activeColor
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                                .clickable { onSelectColor(argb) }
                        )
                    }
                }
                if (state.activeTool == AnnotationTool.PEN) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0.0035f to "Fine", 0.0065f to "Med", 0.011f to "Bold").forEach { (w, lbl) ->
                            FilterChip(
                                selected = state.penStrokeFraction == w,
                                onClick = { onSelectStrokeWidth(w) },
                                label = { Text(lbl) }
                            )
                        }
                    }
                }
            }
        } else if (state.activeTool == AnnotationTool.TEXT) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Tap anywhere on the page to write text. Drag existing text to move it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        // Main Tool Dock
        HorizontalDivider()
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(AnnotationTool.entries) { tool ->
                    val selected = state.activeTool == tool
                    val icon = when (tool) {
                        AnnotationTool.PEN -> Icons.Rounded.Draw
                        AnnotationTool.HIGHLIGHT -> Icons.Rounded.BorderColor
                        AnnotationTool.TEXT -> Icons.Rounded.TextFields
                        AnnotationTool.SIGN -> Icons.Rounded.Edit
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                        modifier = Modifier
                            .height(48.dp)
                            .clickable { onSelectTool(tool) }
                            .testTag("tool_${tool.name.lowercase()}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        ) {
                            Icon(
                                icon,
                                contentDescription = tool.label,
                                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = tool.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                item {
                    OutlinedButton(
                        onClick = onOpenAddPage,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Page")
                    }
                }
            }
        }
    }
}

@Composable
private fun AnnotatablePageCanvas(
    bitmap: Bitmap,
    annotations: PageAnnotations,
    activeTool: AnnotationTool,
    penColorArgb: Int,
    highlighterColorArgb: Int,
    penStrokeFraction: Float,
    onAddStroke: (List<NormalizedPoint>) -> Unit,
    onTapForText: (NormalizedPoint) -> Unit,
    onTapExistingText: (TextAnnotation) -> Unit,
    onMoveText: (String, Float, Float) -> Unit,
    onMoveSignature: (String, Float, Float) -> Unit,
    onDeleteSignature: (String) -> Unit
) {
    val activeToolState by rememberUpdatedState(activeTool)
    val livePoints = remember { mutableStateListOf<NormalizedPoint>() }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val density = LocalDensity.current

        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "Editable PDF Page",
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize()
        )

        // Drawing + Tap layer
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(activeToolState) {
                    if (activeToolState == AnnotationTool.PEN || activeToolState == AnnotationTool.HIGHLIGHT) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                livePoints.clear()
                                livePoints.add(
                                    NormalizedPoint(
                                        (offset.x / size.width).coerceIn(0f, 1f),
                                        (offset.y / size.height).coerceIn(0f, 1f)
                                    )
                                )
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                livePoints.add(
                                    NormalizedPoint(
                                        (change.position.x / size.width).coerceIn(0f, 1f),
                                        (change.position.y / size.height).coerceIn(0f, 1f)
                                    )
                                )
                            },
                            onDragEnd = {
                                if (livePoints.isNotEmpty()) {
                                    onAddStroke(livePoints.toList())
                                    livePoints.clear()
                                }
                            },
                            onDragCancel = { livePoints.clear() }
                        )
                    } else if (activeToolState == AnnotationTool.TEXT) {
                        detectTapGestures { offset ->
                            onTapForText(
                                NormalizedPoint(
                                    (offset.x / size.width).coerceIn(0.03f, 0.85f),
                                    (offset.y / size.height).coerceIn(0.03f, 0.9f)
                                )
                            )
                        }
                    }
                }
        ) {
            // Committed highlights
            annotations.strokes.filter { it.isHighlighter }.forEach { stroke ->
                drawComposeStroke(stroke)
            }
            // Committed pen strokes
            annotations.strokes.filter { !it.isHighlighter }.forEach { stroke ->
                drawComposeStroke(stroke)
            }
            // Live active stroke
            if (livePoints.isNotEmpty()) {
                val isHl = activeTool == AnnotationTool.HIGHLIGHT
                drawComposeStroke(
                    StrokeAnnotation(
                        points = livePoints.toList(),
                        colorArgb = if (isHl) highlighterColorArgb else penColorArgb,
                        strokeWidthFraction = if (isHl) 0.032f else penStrokeFraction,
                        isHighlighter = isHl
                    )
                )
            }

            // Signature vector drawings
            annotations.signatures.forEach { sig ->
                val left = (sig.center.x - sig.widthFraction / 2f) * size.width
                val top = (sig.center.y - sig.heightFraction / 2f) * size.height
                val sigW = sig.widthFraction * size.width
                val sigH = sig.heightFraction * size.height
                val strokeW = (size.width * 0.0045f).coerceAtLeast(2.5f)
                sig.strokes.forEach { pts ->
                    if (pts.size >= 2) {
                        val path = Path()
                        path.moveTo(left + pts[0].x * sigW, top + pts[0].y * sigH)
                        for (i in 1 until pts.size) {
                            path.lineTo(left + pts[i].x * sigW, top + pts[i].y * sigH)
                        }
                        drawPath(
                            path = path,
                            color = Color(sig.colorArgb),
                            style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                }
            }
        }

        // Draggable Signature hit boxes
        annotations.signatures.forEach { sig ->
            val leftPx = ((sig.center.x - sig.widthFraction / 2f) * boxW).roundToInt()
            val topPx = ((sig.center.y - sig.heightFraction / 2f) * boxH).roundToInt()
            val wDp = with(density) { (sig.widthFraction * boxW).toDp() }
            val hDp = with(density) { (sig.heightFraction * boxH).toDp() }

            Box(
                modifier = Modifier
                    .offset { IntOffset(leftPx, topPx) }
                    .size(wDp, hDp)
                    .border(1.dp, Color(0xFF0D9488).copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                    .pointerInput(sig.id) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            onMoveSignature(sig.id, dragAmount.x / boxW, dragAmount.y / boxH)
                        }
                    }
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .size(20.dp)
                        .align(Alignment.TopEnd)
                        .clickable { onDeleteSignature(sig.id) }
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Remove signature",
                        tint = Color.White,
                        modifier = Modifier.padding(2.dp)
                    )
                }
            }
        }

        // Draggable Text annotation overlays
        annotations.texts.forEach { item ->
            val leftPx = (item.position.x * boxW).roundToInt()
            val topPx = (item.position.y * boxH).roundToInt()
            val scaledSp = (item.fontSizeSp * (boxW / 400f) / density.fontScale / density.density).coerceIn(10f, 36f)

            Box(
                modifier = Modifier
                    .offset { IntOffset(leftPx, topPx) }
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        RoundedCornerShape(4.dp)
                    )
                    .background(Color.White.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                    .pointerInput(item.id) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            onMoveText(item.id, dragAmount.x / boxW, dragAmount.y / boxH)
                        }
                    }
                    .clickable { onTapExistingText(item) }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                Text(
                    text = item.text,
                    color = Color(item.colorArgb),
                    fontSize = scaledSp.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawComposeStroke(stroke: StrokeAnnotation) {
    if (stroke.points.isEmpty()) return
    val baseColor = Color(stroke.colorArgb)
    val color = if (stroke.isHighlighter) baseColor.copy(alpha = 0.38f) else baseColor
    val widthPx = (stroke.strokeWidthFraction * size.width).coerceAtLeast(2.5f)
    if (stroke.points.size == 1) {
        val pt = stroke.points[0]
        drawCircle(color = color, radius = widthPx / 2f, center = Offset(pt.x * size.width, pt.y * size.height))
        return
    }
    val path = Path()
    path.moveTo(stroke.points[0].x * size.width, stroke.points[0].y * size.height)
    for (i in 1 until stroke.points.size) {
        val prev = stroke.points[i - 1]
        val curr = stroke.points[i]
        val midX = ((prev.x + curr.x) / 2f) * size.width
        val midY = ((prev.y + curr.y) / 2f) * size.height
        path.quadraticTo(prev.x * size.width, prev.y * size.height, midX, midY)
    }
    val last = stroke.points.last()
    path.lineTo(last.x * size.width, last.y * size.height)
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = widthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

@Composable
private fun TextAnnotationDialog(
    initialText: String,
    initialColor: Int,
    initialSizeSp: Float,
    isEditing: Boolean,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onConfirm: (String, Int, Float) -> Unit
) {
    var text by remember { mutableStateOf(initialText) }
    var colorArgb by remember { mutableStateOf(initialColor) }
    var sizeSp by remember { mutableFloatStateOf(initialSizeSp) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEditing) "Edit Text on PDF" else "Write Text on PDF") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Text") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Ink:", style = MaterialTheme.typography.labelLarge)
                    INK_COLORS.forEach { (argb, _) ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    width = if (argb == colorArgb) 3.dp else 1.dp,
                                    color = if (argb == colorArgb) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                                .clickable { colorArgb = argb }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(12f to "Small", 16f to "Medium", 22f to "Large").forEach { (sz, lbl) ->
                        FilterChip(
                            selected = sizeSp == sz,
                            onClick = { sizeSp = sz },
                            label = { Text(lbl) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(text, colorArgb, sizeSp) },
                enabled = text.isNotBlank()
            ) {
                Text(if (isEditing) "Update" else "Place Text")
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
private fun SignaturePadDialog(
    savedSignature: List<List<NormalizedPoint>>,
    inkColorArgb: Int,
    onDismiss: () -> Unit,
    onPlaceSaved: () -> Unit,
    onSaveAndPlace: (List<List<NormalizedPoint>>, Boolean) -> Unit
) {
    val strokes = remember { mutableStateListOf<List<NormalizedPoint>>() }
    val currentStroke = remember { mutableStateListOf<NormalizedPoint>() }
    var saveForReuse by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Signature") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (savedSignature.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onPlaceSaved,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Insert Saved Signature")
                    }
                }
                Text(
                    text = "Or draw signature below:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        currentStroke.clear()
                                        currentStroke.add(
                                            NormalizedPoint(
                                                (offset.x / size.width).coerceIn(0f, 1f),
                                                (offset.y / size.height).coerceIn(0f, 1f)
                                            )
                                        )
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        currentStroke.add(
                                            NormalizedPoint(
                                                (change.position.x / size.width).coerceIn(0f, 1f),
                                                (change.position.y / size.height).coerceIn(0f, 1f)
                                            )
                                        )
                                    },
                                    onDragEnd = {
                                        if (currentStroke.isNotEmpty()) {
                                            strokes.add(currentStroke.toList())
                                            currentStroke.clear()
                                        }
                                    },
                                    onDragCancel = { currentStroke.clear() }
                                )
                            }
                    ) {
                        val allStrokes = strokes.toList() + listOf(currentStroke.toList())
                        allStrokes.forEach { pts ->
                            if (pts.size >= 2) {
                                val path = Path()
                                path.moveTo(pts[0].x * size.width, pts[0].y * size.height)
                                for (i in 1 until pts.size) {
                                    path.lineTo(pts[i].x * size.width, pts[i].y * size.height)
                                }
                                drawPath(
                                    path = path,
                                    color = Color(inkColorArgb),
                                    style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                        }
                    }
                    if (strokes.isNotEmpty()) {
                        TextButton(
                            onClick = { strokes.clear() },
                            modifier = Modifier.align(Alignment.TopEnd)
                        ) {
                            Text("Clear")
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { saveForReuse = !saveForReuse }
                ) {
                    Checkbox(checked = saveForReuse, onCheckedChange = { saveForReuse = it })
                    Text("Save signature for future PDFs", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSaveAndPlace(strokes.toList(), saveForReuse) },
                enabled = strokes.isNotEmpty()
            ) {
                Text("Place Signature")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AppendWrittenPageDialog(
    onDismiss: () -> Unit,
    onAppend: (String, String) -> Unit
) {
    var heading by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Written Page") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = heading,
                    onValueChange = { heading = it },
                    singleLine = true,
                    label = { Text("Page Heading (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Page Text") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onAppend(heading, body) },
                enabled = heading.isNotBlank() || body.isNotBlank()
            ) {
                Text("Append Page")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
