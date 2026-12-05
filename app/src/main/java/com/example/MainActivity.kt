/*
 * Copyright (c) 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.CryndalDatabase
import com.example.data.DocumentRepository
import com.example.ui.about.AboutScreen
import com.example.ui.library.LibraryScreen
import com.example.ui.reader.PdfReaderEditorScreen
import com.example.ui.scanner.ScannerScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.CryndalPdfTheme
import com.example.ui.theme.ThemeViewModel
import com.example.ui.writer.PdfWriterScreen
import com.example.update.UpdateViewModel
import kotlinx.coroutines.launch

object CryndalRoutes {
    const val LIBRARY = "library"
    const val SCANNER_CAMERA = "scanner/camera"
    const val SCANNER_PHOTOS = "scanner/photos"
    const val WRITER = "writer"
    const val ABOUT = "about"
    const val READER_PATTERN = "reader/{docId}"

    fun reader(docId: Long): String = "reader/$docId"
}

class MainActivity : ComponentActivity() {

    private var pendingOpenedDocId by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingPdfIntent(intent)

        setContent {
            val themeViewModel: ThemeViewModel = viewModel()
            val themeMode by themeViewModel.themeMode.collectAsStateWithLifecycle()
            val useDarkTheme = when (themeMode) {
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            CryndalPdfTheme(darkTheme = useDarkTheme) {
                CryndalApp(
                    pendingOpenedDocId = pendingOpenedDocId,
                    onConsumePendingDoc = { pendingOpenedDocId = null },
                    themeMode = themeMode,
                    onSelectThemeMode = themeViewModel::setThemeMode
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingPdfIntent(intent)
    }

    private fun handleIncomingPdfIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val uri: Uri = intent.data ?: return
            lifecycleScope.launch {
                val repo = DocumentRepository(
                    applicationContext,
                    CryndalDatabase.getInstance(applicationContext).documentDao()
                )
                val id = repo.importExternalPdf(uri)
                if (id != null) {
                    pendingOpenedDocId = id
                }
            }
        }
    }
}

@Composable
private fun CryndalApp(
    pendingOpenedDocId: Long?,
    onConsumePendingDoc: () -> Unit,
    themeMode: AppThemeMode,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    updateViewModel: UpdateViewModel = viewModel()
) {
    val navController = rememberNavController()
    val updateState by updateViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        updateViewModel.runStartupBackgroundCheck()
    }

    LaunchedEffect(pendingOpenedDocId) {
        if (pendingOpenedDocId != null) {
            navController.navigate(CryndalRoutes.reader(pendingOpenedDocId))
            onConsumePendingDoc()
        }
    }

    NavHost(
        navController = navController,
        startDestination = CryndalRoutes.LIBRARY
    ) {
        composable(CryndalRoutes.LIBRARY) {
            LibraryScreen(
                updateUiState = updateState,
                onDismissUpdateBanner = updateViewModel::dismissUpdateBanner,
                onOpenAbout = {
                    navController.navigate(CryndalRoutes.ABOUT)
                },
                onOpenScannerCamera = {
                    navController.navigate(CryndalRoutes.SCANNER_CAMERA)
                },
                onOpenScannerPhotos = {
                    navController.navigate(CryndalRoutes.SCANNER_PHOTOS)
                },
                onOpenWriter = {
                    navController.navigate(CryndalRoutes.WRITER)
                },
                onOpenDocument = { docId ->
                    navController.navigate(CryndalRoutes.reader(docId))
                }
            )
        }

        composable(CryndalRoutes.ABOUT) {
            AboutScreen(
                updateViewModel = updateViewModel,
                currentThemeMode = themeMode,
                onSelectThemeMode = onSelectThemeMode,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(CryndalRoutes.SCANNER_CAMERA) {
            ScannerScreen(
                startWithPhotoPicker = false,
                onNavigateBack = { navController.popBackStack() },
                onPdfCreated = { docId ->
                    navController.navigate(CryndalRoutes.reader(docId)) {
                        popUpTo(CryndalRoutes.LIBRARY)
                    }
                }
            )
        }

        composable(CryndalRoutes.SCANNER_PHOTOS) {
            ScannerScreen(
                startWithPhotoPicker = true,
                onNavigateBack = { navController.popBackStack() },
                onPdfCreated = { docId ->
                    navController.navigate(CryndalRoutes.reader(docId)) {
                        popUpTo(CryndalRoutes.LIBRARY)
                    }
                }
            )
        }

        composable(CryndalRoutes.WRITER) {
            PdfWriterScreen(
                onNavigateBack = { navController.popBackStack() },
                onPdfCreated = { docId ->
                    navController.navigate(CryndalRoutes.reader(docId)) {
                        popUpTo(CryndalRoutes.LIBRARY)
                    }
                }
            )
        }

        composable(
            route = CryndalRoutes.READER_PATTERN,
            arguments = listOf(navArgument("docId") { type = NavType.LongType })
        ) { backStackEntry ->
            val docId = backStackEntry.arguments?.getLong("docId") ?: -1L
            PdfReaderEditorScreen(
                documentId = docId,
                onNavigateBack = { navController.popBackStack() },
                onOpenDocument = { newDocId ->
                    navController.navigate(CryndalRoutes.reader(newDocId)) {
                        popUpTo(CryndalRoutes.LIBRARY)
                    }
                }
            )
        }
    }
}
