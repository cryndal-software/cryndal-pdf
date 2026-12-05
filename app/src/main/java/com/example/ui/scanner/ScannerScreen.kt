/*
 * Copyright (c) 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.example.ui.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.R
import com.example.pdf.NormalizedCropRect
import com.example.pdf.ScanFilter
import java.io.File
import kotlin.math.hypot

@Composable
fun ScannerScreen(
    startWithPhotoPicker: Boolean = false,
    onNavigateBack: () -> Unit,
    onPdfCreated: (Long) -> Unit,
    viewModel: ScannerViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importPhotosFromUris(uris)
        } else if (startWithPhotoPicker && state.pages.isEmpty()) {
            onNavigateBack()
        }
    }

    LaunchedEffect(startWithPhotoPicker) {
        if (startWithPhotoPicker && state.pages.isEmpty()) {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        } else if (!startWithPhotoPicker && !hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(state.errorMessage) {
        val msg = state.errorMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearError()
        }
    }

    BackHandler {
        if (state.stage == ScannerStage.REVIEW) {
            viewModel.backToCamera()
        } else {
            onNavigateBack()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { _ ->
        when (state.stage) {
            ScannerStage.CAMERA -> {
                CameraCaptureStage(
                    hasCameraPermission = hasCameraPermission,
                    state = state,
                    onRequestPermission = {
                        permissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    onOpenGallery = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onBack = onNavigateBack,
                    onToggleTorch = viewModel::toggleTorch,
                    onCycleFilter = viewModel::cycleDefaultFilter,
                    onOpenReview = viewModel::openReview,
                    onStartCapture = { viewModel.setCapturing(true) },
                    createOutputFile = viewModel::createCaptureOutputFile,
                    onPhotoCaptured = { file ->
                        viewModel.onPhotoCaptured(file, openReviewImmediately = false)
                    },
                    onCaptureFailed = { viewModel.setCapturing(false) }
                )
            }
            ScannerStage.REVIEW -> {
                ScanReviewStage(
                    state = state,
                    onBackToCamera = viewModel::backToCamera,
                    onAddFromGallery = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onSelectPage = viewModel::selectPage,
                    onRotate = viewModel::rotateSelectedPage,
                    onSelectFilter = viewModel::setSelectedPageFilter,
                    onToggleCropMode = viewModel::toggleCropMode,
                    onUpdateCrop = viewModel::updateCropRect,
                    onApplyCrop = viewModel::applyCrop,
                    onResetCrop = viewModel::resetCrop,
                    onMovePage = viewModel::moveSelectedPage,
                    onDeletePage = viewModel::deleteSelectedPage,
                    onTitleChange = viewModel::updateTitle,
                    onSavePdf = { viewModel.savePdf(onPdfCreated) }
                )
            }
        }
    }
}

@Composable
private fun CameraCaptureStage(
    hasCameraPermission: Boolean,
    state: ScannerUiState,
    onRequestPermission: () -> Unit,
    onOpenGallery: () -> Unit,
    onBack: () -> Unit,
    onToggleTorch: () -> Unit,
    onCycleFilter: () -> Unit,
    onOpenReview: () -> Unit,
    onStartCapture: () -> Unit,
    createOutputFile: () -> File,
    onPhotoCaptured: (File) -> Unit,
    onCaptureFailed: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }

    LaunchedEffect(state.torchEnabled, camera) {
        camera?.cameraControl?.enableTorch(state.torchEnabled)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0D14))
    ) {
        if (hasCameraPermission) {
            val previewView = remember {
                PreviewView(context).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }
            }

            DisposableEffect(lifecycleOwner) {
                val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                val executor = ContextCompat.getMainExecutor(context)
                val listener = Runnable {
                    try {
                        val provider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().apply {
                            surfaceProvider = previewView.surfaceProvider
                        }
                        val capture = ImageCapture.Builder()
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                            .build()
                        provider.unbindAll()
                        val bound = provider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            capture
                        )
                        imageCapture = capture
                        camera = bound
                    } catch (_: Exception) {
                        // Camera may not exist on headless/emulator without camera
                    }
                }
                cameraProviderFuture.addListener(listener, executor)
                onDispose {
                    try {
                        cameraProviderFuture.get().unbindAll()
                    } catch (_: Exception) {}
                }
            }

            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )

            // Document scanner framing guide overlay
            ScannerFramingOverlay(modifier = Modifier.fillMaxSize())
        } else {
            // Friendly permission request & gallery fallback
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f),
                    modifier = Modifier.size(88.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.camera_permission_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.camera_permission_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = onRequestPermission,
                    modifier = Modifier.testTag("grant_camera_button")
                ) {
                    Text(stringResource(R.string.grant_permission))
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onOpenGallery,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Import Photos Instead")
                }
            }
        }

        // Top floating controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.45f)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("scanner_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(99.dp),
                color = Color.Black.copy(alpha = 0.5f),
                modifier = Modifier.clickable(onClick = onCycleFilter)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Scan filter preset",
                        tint = Color(0xFF2DD4BF),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = state.defaultFilter.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.45f)
            ) {
                IconButton(
                    onClick = onToggleTorch,
                    enabled = hasCameraPermission
                ) {
                    Icon(
                        imageVector = if (state.torchEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                        contentDescription = "Toggle flash",
                        tint = if (state.torchEnabled) Color(0xFFFBBF24) else Color.White
                    )
                }
            }
        }

        // Bottom capture bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                    )
                )
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Align paper inside frame & tap shutter",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.8f)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Gallery picker
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(alpha = 0.14f),
                    modifier = Modifier
                        .size(54.dp)
                        .clickable(onClick = onOpenGallery)
                        .testTag("scanner_gallery_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = "Import from photos",
                            tint = Color.White
                        )
                    }
                }

                // Shutter button
                Box(
                    modifier = Modifier
                        .size(78.dp)
                        .clip(CircleShape)
                        .border(3.dp, Color.White, CircleShape)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(if (state.isCapturing) Color(0xFF2DD4BF) else Color.White)
                        .clickable(enabled = hasCameraPermission && !state.isCapturing) {
                            val capture = imageCapture ?: return@clickable
                            onStartCapture()
                            val outFile = createOutputFile()
                            val opts = ImageCapture.OutputFileOptions.Builder(outFile).build()
                            capture.takePicture(
                                opts,
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                        onPhotoCaptured(outFile)
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                        onCaptureFailed()
                                    }
                                }
                            )
                        }
                        .testTag("scanner_shutter_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (state.isCapturing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(26.dp),
                            color = Color(0xFF0A0D14),
                            strokeWidth = 2.5.dp
                        )
                    }
                }

                // Page queue / Review button
                if (state.pages.isNotEmpty()) {
                    BadgedBox(
                        badge = {
                            Badge(containerColor = Color(0xFF0D9488), contentColor = Color.White) {
                                Text("${state.pages.size}")
                            }
                        }
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF1E3A8A),
                            border = BorderStroke(1.5.dp, Color(0xFF2DD4BF)),
                            modifier = Modifier
                                .size(54.dp)
                                .clickable(onClick = onOpenReview)
                                .testTag("scanner_review_button")
                        ) {
                            AsyncImage(
                                model = File(state.pages.last().rawImagePath),
                                contentDescription = "Review scanned pages",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.size(54.dp))
                }
            }
        }
    }
}

@Composable
private fun ScannerFramingOverlay(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "scanLine")
    val beamFraction by infiniteTransition.animateFloat(
        initialValue = 0.14f,
        targetValue = 0.82f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "beamY"
    )

    Canvas(modifier = modifier) {
        val left = size.width * 0.08f
        val right = size.width * 0.92f
        val top = size.height * 0.14f
        val bottom = size.height * 0.78f
        val cornerLen = 34.dp.toPx()
        val strokeW = 3.dp.toPx()
        val bracketColor = Color(0xFF2DD4BF)

        // Subtle dark vignette outside document frame
        val framePaint = Color.Black.copy(alpha = 0.28f)
        drawRect(framePaint, Offset.Zero, Size(size.width, top))
        drawRect(framePaint, Offset(0f, bottom), Size(size.width, size.height - bottom))
        drawRect(framePaint, Offset(0f, top), Size(left, bottom - top))
        drawRect(framePaint, Offset(right, top), Size(size.width - right, bottom - top))

        // Corner brackets
        // Top-left
        drawLine(bracketColor, Offset(left, top), Offset(left + cornerLen, top), strokeW)
        drawLine(bracketColor, Offset(left, top), Offset(left, top + cornerLen), strokeW)
        // Top-right
        drawLine(bracketColor, Offset(right - cornerLen, top), Offset(right, top), strokeW)
        drawLine(bracketColor, Offset(right, top), Offset(right, top + cornerLen), strokeW)
        // Bottom-left
        drawLine(bracketColor, Offset(left, bottom - cornerLen), Offset(left, bottom), strokeW)
        drawLine(bracketColor, Offset(left, bottom), Offset(left + cornerLen, bottom), strokeW)
        // Bottom-right
        drawLine(bracketColor, Offset(right - cornerLen, bottom), Offset(right, bottom), strokeW)
        drawLine(bracketColor, Offset(right, bottom - cornerLen), Offset(right, bottom), strokeW)

        // Subtle animated scan beam
        val beamY = size.height * beamFraction
        drawLine(
            brush = Brush.horizontalGradient(
                listOf(
                    Color.Transparent,
                    Color(0xFF2DD4BF).copy(alpha = 0.65f),
                    Color.Transparent
                ),
                startX = left,
                endX = right
            ),
            start = Offset(left + 8f, beamY),
            end = Offset(right - 8f, beamY),
            strokeWidth = 2.dp.toPx()
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScanReviewStage(
    state: ScannerUiState,
    onBackToCamera: () -> Unit,
    onAddFromGallery: () -> Unit,
    onSelectPage: (Int) -> Unit,
    onRotate: () -> Unit,
    onSelectFilter: (ScanFilter) -> Unit,
    onToggleCropMode: () -> Unit,
    onUpdateCrop: (NormalizedCropRect) -> Unit,
    onApplyCrop: () -> Unit,
    onResetCrop: () -> Unit,
    onMovePage: (Int) -> Unit,
    onDeletePage: () -> Unit,
    onTitleChange: (String) -> Unit,
    onSavePdf: () -> Unit
) {
    val selectedDraft = state.pages.getOrNull(state.selectedIndex)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Review Scan (${state.pages.size} ${if (state.pages.size == 1) "page" else "pages"})",
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackToCamera) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to camera")
                    }
                },
                actions = {
                    IconButton(onClick = onBackToCamera) {
                        Icon(Icons.Rounded.AddAPhoto, contentDescription = "Scan another page")
                    }
                    IconButton(onClick = onAddFromGallery) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Add photos")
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
        ) {
            // Document Title Input
            OutlinedTextField(
                value = state.documentTitle,
                onValueChange = onTitleChange,
                singleLine = true,
                label = { Text("PDF File Name") },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("scan_pdf_title_input")
            )

            // Main Preview + Optional Crop Overlay
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                val bmp = state.previewBitmap
                if (bmp != null) {
                    val aspect = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
                    BoxWithConstraints(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        val containerAspect = maxWidth / maxHeight
                        val imageModifier = if (aspect > containerAspect) {
                            Modifier.fillMaxWidth().aspectRatio(aspect)
                        } else {
                            Modifier.fillMaxSize().aspectRatio(aspect, matchHeightConstraintsFirst = true)
                        }
                        Box(modifier = imageModifier) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Scanned page preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (state.isCropMode && selectedDraft != null) {
                                InteractiveCropOverlay(
                                    cropRect = selectedDraft.cropRect,
                                    onCropChange = onUpdateCrop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
                if (state.isPreviewLoading) {
                    CircularProgressIndicator()
                }
            }

            // Crop Controls or Filter & Page Action Bar
            if (state.isCropMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onResetCrop,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reset")
                    }
                    Button(
                        onClick = onApplyCrop,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Apply Crop")
                    }
                }
            } else {
                // Filter Chips
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    itemsIndexed(ScanFilter.entries) { _, filter ->
                        val selected = selectedDraft?.filter == filter
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectFilter(filter) },
                            label = { Text(filter.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }

                // Tools Row: Crop, Rotate, Move Left/Right, Delete
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onToggleCropMode) {
                        Icon(Icons.Rounded.Crop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Crop")
                    }
                    TextButton(onClick = onRotate) {
                        Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Rotate")
                    }
                    IconButton(
                        onClick = { onMovePage(-1) },
                        enabled = state.selectedIndex > 0
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Move page left")
                    }
                    IconButton(
                        onClick = { onMovePage(1) },
                        enabled = state.selectedIndex < state.pages.lastIndex
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Move page right")
                    }
                    IconButton(onClick = onDeletePage) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete page",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Multi-page thumbnail filmstrip
            if (state.pages.size > 1) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(state.pages) { index, draft ->
                        val isSelected = index == state.selectedIndex
                        Box(
                            modifier = Modifier
                                .size(width = 48.dp, height = 64.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { onSelectPage(index) }
                        ) {
                            AsyncImage(
                                model = File(draft.rawImagePath),
                                contentDescription = "Page ${index + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Surface(
                                color = Color.Black.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(bottomEnd = 6.dp),
                                modifier = Modifier.align(Alignment.TopStart)
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Save PDF CTA
            Button(
                onClick = onSavePdf,
                enabled = !state.isSavingPdf && state.pages.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .height(52.dp)
                    .testTag("save_scanned_pdf_button")
            ) {
                if (state.isSavingPdf) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Building PDF…")
                } else {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Save as PDF (${state.pages.size} ${if (state.pages.size == 1) "Page" else "Pages"})",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

private enum class CropHandle {
    TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT
}

@Composable
private fun InteractiveCropOverlay(
    cropRect: NormalizedCropRect,
    onCropChange: (NormalizedCropRect) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentCrop by rememberUpdatedState(cropRect)
    var activeHandle by remember { mutableStateOf<CropHandle?>(null) }
    val handleRadiusPx = with(LocalDensity.current) { 26.dp.toPx() }

    Canvas(
        modifier = modifier.pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { offset ->
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val tl = Offset(currentCrop.left * w, currentCrop.top * h)
                    val tr = Offset(currentCrop.right * w, currentCrop.top * h)
                    val bl = Offset(currentCrop.left * w, currentCrop.bottom * h)
                    val br = Offset(currentCrop.right * w, currentCrop.bottom * h)
                    val pairs = listOf(
                        CropHandle.TOP_LEFT to tl,
                        CropHandle.TOP_RIGHT to tr,
                        CropHandle.BOTTOM_LEFT to bl,
                        CropHandle.BOTTOM_RIGHT to br
                    )
                    val closest = pairs.minByOrNull { hypot(offset.x - it.second.x, offset.y - it.second.y) }
                    activeHandle = if (closest != null &&
                        hypot(offset.x - closest.second.x, offset.y - closest.second.y) <= handleRadiusPx * 2.2f
                    ) {
                        closest.first
                    } else null
                },
                onDragEnd = { activeHandle = null },
                onDragCancel = { activeHandle = null },
                onDrag = { change, dragAmount ->
                    val handle = activeHandle ?: return@detectDragGestures
                    change.consume()
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val dx = dragAmount.x / w
                    val dy = dragAmount.y / h
                    val minGap = 0.12f
                    val c = currentCrop
                    val next = when (handle) {
                        CropHandle.TOP_LEFT -> c.copy(
                            left = (c.left + dx).coerceIn(0f, c.right - minGap),
                            top = (c.top + dy).coerceIn(0f, c.bottom - minGap)
                        )
                        CropHandle.TOP_RIGHT -> c.copy(
                            right = (c.right + dx).coerceIn(c.left + minGap, 1f),
                            top = (c.top + dy).coerceIn(0f, c.bottom - minGap)
                        )
                        CropHandle.BOTTOM_LEFT -> c.copy(
                            left = (c.left + dx).coerceIn(0f, c.right - minGap),
                            bottom = (c.bottom + dy).coerceIn(c.top + minGap, 1f)
                        )
                        CropHandle.BOTTOM_RIGHT -> c.copy(
                            right = (c.right + dx).coerceIn(c.left + minGap, 1f),
                            bottom = (c.bottom + dy).coerceIn(c.top + minGap, 1f)
                        )
                    }
                    onCropChange(next)
                }
            )
        }
    ) {
        val l = cropRect.left * size.width
        val t = cropRect.top * size.height
        val r = cropRect.right * size.width
        val b = cropRect.bottom * size.height

        // Dim outer cropped area
        val scrim = Color.Black.copy(alpha = 0.45f)
        drawRect(scrim, Offset.Zero, Size(size.width, t))
        drawRect(scrim, Offset(0f, b), Size(size.width, size.height - b))
        drawRect(scrim, Offset(0f, t), Size(l, b - t))
        drawRect(scrim, Offset(r, t), Size(size.width - r, b - t))

        // Crisp crop border
        drawRect(
            color = Color(0xFF2DD4BF),
            topLeft = Offset(l, t),
            size = Size(r - l, b - t),
            style = Stroke(width = 2.5.dp.toPx())
        )

        // Corner handles
        val rHandle = 11.dp.toPx()
        listOf(
            Offset(l, t),
            Offset(r, t),
            Offset(l, b),
            Offset(r, b)
        ).forEach { corner ->
            drawCircle(color = Color.White, radius = rHandle, center = corner)
            drawCircle(color = Color(0xFF0D9488), radius = rHandle - 3.dp.toPx(), center = corner)
        }
    }
}
