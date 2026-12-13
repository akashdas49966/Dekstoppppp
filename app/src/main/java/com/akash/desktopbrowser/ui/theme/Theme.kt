package com.akash.desktopbrowser.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.akash.desktopbrowser.model.BrowserSettings
import com.akash.desktopbrowser.viewmodel.WindowControlsStateHelper

@Immutable
data class ChromeDesktopPalette(
    val isDark: Boolean,
    val isAmoledBlack: Boolean,
    val isIncognito: Boolean,
    val tabStripBackground: Color,
    val activeTabBackground: Color,
    val inactiveTabHover: Color,
    val toolbarBackground: Color,
    val bookmarkBarBackground: Color,
    val addressBarFill: Color,
    val addressBarBorder: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val accentBlue: Color,
    val dividerColor: Color,
    val secureGreen: Color,
    val dangerRed: Color,
    val surfaceCard: Color,
    val windowControlText: Color
)

private val LightChromePalette = ChromeDesktopPalette(
    isDark = false,
    isAmoledBlack = false,
    isIncognito = false,
    tabStripBackground = Color(0xFFDEE1E6),
    activeTabBackground = Color(0xFFFFFFFF),
    inactiveTabHover = Color(0xFFD0D4DB),
    toolbarBackground = Color(0xFFFFFFFF),
    bookmarkBarBackground = Color(0xFFFFFFFF),
    addressBarFill = Color(0xFFF1F3F4),
    addressBarBorder = Color(0xFFDADCE0),
    primaryText = Color(0xFF202124),
    secondaryText = Color(0xFF5F6368),
    accentBlue = ChromeBlueLight,
    dividerColor = Color(0xFFDADCE0),
    secureGreen = Color(0xFF1E8E3E),
    dangerRed = Color(0xFFD93025),
    surfaceCard = Color(0xFFF8F9FA),
    windowControlText = Color(0xFF3C4043)
)

private val DarkChromePalette = ChromeDesktopPalette(
    isDark = true,
    isAmoledBlack = false,
    isIncognito = false,
    tabStripBackground = Color(0xFF202124),
    activeTabBackground = Color(0xFF35363A),
    inactiveTabHover = Color(0xFF2B2C2F),
    toolbarBackground = Color(0xFF35363A),
    bookmarkBarBackground = Color(0xFF35363A),
    addressBarFill = Color(0xFF202124),
    addressBarBorder = Color(0xFF5F6368),
    primaryText = Color(0xFFE8EAED),
    secondaryText = Color(0xFF9AA0A6),
    accentBlue = ChromeBlueDark,
    dividerColor = Color(0xFF4A4D52),
    secureGreen = Color(0xFF81C995),
    dangerRed = Color(0xFFF28B82),
    surfaceCard = Color(0xFF292A2D),
    windowControlText = Color(0xFFE8EAED)
)

private val AmoledChromePalette = ChromeDesktopPalette(
    isDark = true,
    isAmoledBlack = true,
    isIncognito = false,
    tabStripBackground = AmoledBlack,
    activeTabBackground = AmoledBlack,
    inactiveTabHover = Color(0xFF141517),
    toolbarBackground = AmoledBlack,
    bookmarkBarBackground = AmoledBlack,
    addressBarFill = AmoledElevated,
    addressBarBorder = AmoledOutline,
    primaryText = Color(0xFFF1F3F4),
    secondaryText = Color(0xFF9AA0A6),
    accentBlue = ChromeBlueDark,
    dividerColor = AmoledOutline,
    secureGreen = Color(0xFF81C995),
    dangerRed = Color(0xFFF28B82),
    surfaceCard = AmoledBlack,
    windowControlText = Color(0xFFF1F3F4)
)

private val IncognitoChromePalette = ChromeDesktopPalette(
    isDark = true,
    isAmoledBlack = false,
    isIncognito = true,
    tabStripBackground = Color(0xFF1B1B1D),
    activeTabBackground = Color(0xFF323336),
    inactiveTabHover = Color(0xFF262729),
    toolbarBackground = Color(0xFF323336),
    bookmarkBarBackground = Color(0xFF323336),
    addressBarFill = Color(0xFF1F2022),
    addressBarBorder = Color(0xFF6B6E75),
    primaryText = Color(0xFFF1F3F4),
    secondaryText = Color(0xFFBDC1C6),
    accentBlue = ChromeBlueDark,
    dividerColor = Color(0xFF47494E),
    secureGreen = Color(0xFF81C995),
    dangerRed = Color(0xFFF28B82),
    surfaceCard = Color(0xFF252629),
    windowControlText = Color(0xFFF1F3F4)
)

val LocalChromePalette = staticCompositionLocalOf { LightChromePalette }

private val MaterialLightColors = lightColorScheme(
    primary = ChromeBlueLight,
    onPrimary = Color.White,
    secondary = Color(0xFF5F6368),
    background = LightBackground,
    surface = LightSurface,
    surfaceContainerHigh = LightSurface,
    surfaceVariant = LightSurfaceVariant,
    onBackground = LightOnBackground,
    onSurface = LightOnBackground,
    outline = LightOutline,
    error = LightError
)

private val MaterialDarkColors = darkColorScheme(
    primary = ChromeBlueDark,
    onPrimary = Color(0xFF202124),
    secondary = Color(0xFF9AA0A6),
    background = DarkBackground,
    surface = DarkSurface,
    surfaceContainerHigh = DarkSurface,
    surfaceVariant = DarkSurfaceVariant,
    onBackground = DarkOnBackground,
    onSurface = DarkOnBackground,
    outline = DarkOutline,
    error = DarkError
)

private val MaterialAmoledColors = darkColorScheme(
    primary = ChromeBlueDark,
    onPrimary = Color.Black,
    secondary = Color(0xFF9AA0A6),
    background = AmoledBlack,
    surface = AmoledBlack,
    surfaceContainerHigh = AmoledElevated,
    surfaceVariant = AmoledElevated,
    onBackground = DarkOnBackground,
    onSurface = DarkOnBackground,
    outline = AmoledOutline,
    error = DarkError
)

@Composable
fun AkashDesktopTheme(
    settings: BrowserSettings,
    isIncognito: Boolean,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = WindowControlsStateHelper.isEffectiveDarkTheme(
        settings = settings,
        isSystemDark = systemDark,
        isIncognito = isIncognito
    )
    val useAmoled = useDark && settings.amoledBlackEnabled && !isIncognito

    val chromePalette = when {
        isIncognito -> IncognitoChromePalette
        useAmoled -> AmoledChromePalette
        useDark -> DarkChromePalette
        else -> LightChromePalette
    }

    val colorScheme = when {
        useAmoled -> MaterialAmoledColors
        useDark -> MaterialDarkColors
        else -> MaterialLightColors
    }

    CompositionLocalProvider(LocalChromePalette provides chromePalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AkashTypography,
            content = content
        )
    }
}
