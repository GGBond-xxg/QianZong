package com.qianzong.app.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/** BondMail's neutral content palette; optical controls sample actual page content. */
internal fun liquidGlassColors(dark: Boolean) = if (dark) darkColorScheme(
    primary = Color(0xFF409CFF), onPrimary = Color.White,
    primaryContainer = Color(0xFF163A60), onPrimaryContainer = Color(0xFFC5E3FF),
    secondary = Color(0xFF8E8E93), secondaryContainer = Color(0xFF38383A),
    onSecondaryContainer = Color.White, background = Color(0xFF000000),
    onBackground = Color(0xFFF5F5F7), surface = Color(0xFF1C1C1E),
    onSurface = Color(0xFFF5F5F7), onSurfaceVariant = Color(0xFFAEAEB2),
    surfaceVariant = Color(0xFF2C2C2E), outline = Color(0xFF636366),
    outlineVariant = Color(0xFF38383A), error = Color(0xFFFF6961),
    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF1C1C1E),
    surfaceContainer = Color(0xFF242426), surfaceContainerHigh = Color(0xFF2C2C2E),
    surfaceContainerHighest = Color(0xFF38383A), surfaceBright = Color(0xFF2C2C2E),
) else lightColorScheme(
    primary = Color(0xFF007AFF), onPrimary = Color.White,
    primaryContainer = Color(0xFFDDEEFF), onPrimaryContainer = Color(0xFF004488),
    secondary = Color(0xFF636366), secondaryContainer = Color(0xFFE5E5EA),
    onSecondaryContainer = Color(0xFF1C1C1E), background = Color(0xFFF2F2F7),
    onBackground = Color(0xFF1C1C1E), surface = Color.White,
    onSurface = Color(0xFF1C1C1E), onSurfaceVariant = Color(0xFF636366),
    surfaceVariant = Color(0xFFF2F2F7), outline = Color(0xFF8E8E93),
    outlineVariant = Color(0xFFD1D1D6), error = Color(0xFFD92D20),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF2F2F7),
    surfaceContainer = Color(0xFFEFEFF4), surfaceContainerHigh = Color(0xFFE5E5EA),
    surfaceContainerHighest = Color(0xFFD1D1D6), surfaceBright = Color.White,
)
