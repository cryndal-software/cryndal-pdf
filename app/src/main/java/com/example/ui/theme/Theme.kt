/*
 * Copyright (c) 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = CryndalPrimaryDark,
    onPrimary = CryndalOnPrimaryDark,
    primaryContainer = CryndalPrimaryContainerDark,
    onPrimaryContainer = CryndalOnPrimaryContainerDark,
    secondary = CryndalSecondaryDark,
    onSecondary = CryndalOnSecondaryDark,
    secondaryContainer = CryndalSecondaryContainerDark,
    onSecondaryContainer = CryndalOnSecondaryContainerDark,
    tertiary = CryndalTertiaryDark,
    onTertiary = CryndalOnTertiaryDark,
    tertiaryContainer = CryndalTertiaryContainerDark,
    onTertiaryContainer = CryndalOnTertiaryContainerDark,
    background = CryndalBackgroundDark,
    onBackground = CryndalOnBackgroundDark,
    surface = CryndalSurfaceDark,
    onSurface = CryndalOnSurfaceDark,
    surfaceVariant = CryndalSurfaceVariantDark,
    onSurfaceVariant = CryndalOnSurfaceVariantDark,
    outline = CryndalOutlineDark,
    error = CryndalErrorDark
)

private val LightColorScheme = lightColorScheme(
    primary = CryndalPrimaryLight,
    onPrimary = CryndalOnPrimaryLight,
    primaryContainer = CryndalPrimaryContainerLight,
    onPrimaryContainer = CryndalOnPrimaryContainerLight,
    secondary = CryndalSecondaryLight,
    onSecondary = CryndalOnSecondaryLight,
    secondaryContainer = CryndalSecondaryContainerLight,
    onSecondaryContainer = CryndalOnSecondaryContainerLight,
    tertiary = CryndalTertiaryLight,
    onTertiary = CryndalOnTertiaryLight,
    tertiaryContainer = CryndalTertiaryContainerLight,
    onTertiaryContainer = CryndalOnTertiaryContainerLight,
    background = CryndalBackgroundLight,
    onBackground = CryndalOnBackgroundLight,
    surface = CryndalSurfaceLight,
    onSurface = CryndalOnSurfaceLight,
    surfaceVariant = CryndalSurfaceVariantLight,
    onSurfaceVariant = CryndalOnSurfaceVariantLight,
    outline = CryndalOutlineLight,
    error = CryndalErrorLight
)

val CryndalShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CryndalPdfTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = CryndalTypography,
        shapes = CryndalShapes,
        content = content
    )
}
