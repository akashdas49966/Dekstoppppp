package com.akash.desktopbrowser.viewmodel

import com.akash.desktopbrowser.model.AppThemeMode
import com.akash.desktopbrowser.model.BrowserSettings
import java.util.Calendar

data class WindowControlsUiState(
    val isCompactLayout: Boolean = false,
    val isFullscreen: Boolean = false,
    val showExitFullscreenChip: Boolean = false,
    val isInPictureInPicture: Boolean = false,
    val isWindowCompactBySystem: Boolean = false
) {
    val shouldUseCompactChrome: Boolean
        get() = isCompactLayout || isWindowCompactBySystem
}

class WindowControlsStateHelper {

    fun toggleFullscreen(current: WindowControlsUiState): WindowControlsUiState {
        val next = !current.isFullscreen
        return current.copy(
            isFullscreen = next,
            showExitFullscreenChip = next
        )
    }

    fun exitFullscreen(current: WindowControlsUiState): WindowControlsUiState =
        current.copy(isFullscreen = false, showExitFullscreenChip = false)

    fun toggleCompactLayout(current: WindowControlsUiState): WindowControlsUiState =
        current.copy(isCompactLayout = !current.isCompactLayout)

    fun onSystemWindowWidthChanged(
        current: WindowControlsUiState,
        widthDp: Int,
        inPictureInPicture: Boolean
    ): WindowControlsUiState =
        current.copy(
            isWindowCompactBySystem = widthDp < 600,
            isInPictureInPicture = inPictureInPicture
        )

    companion object {
        fun nextThemeMode(current: AppThemeMode): AppThemeMode = when (current) {
            AppThemeMode.LIGHT -> AppThemeMode.DARK
            AppThemeMode.DARK -> AppThemeMode.SYSTEM
            AppThemeMode.SYSTEM -> AppThemeMode.LIGHT
        }

        fun isEffectiveDarkTheme(
            settings: BrowserSettings,
            isSystemDark: Boolean,
            isIncognito: Boolean,
            hourOfDay24: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        ): Boolean {
            if (isIncognito) return true
            if (settings.scheduledDarkModeEnabled) {
                val start = settings.darkScheduleStartHour.coerceIn(0, 23)
                val end = settings.darkScheduleEndHour.coerceIn(0, 23)
                val inSchedule = if (start <= end) {
                    hourOfDay24 in start until end
                } else {
                    hourOfDay24 >= start || hourOfDay24 < end
                }
                if (inSchedule) return true
            }
            return when (settings.themeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> isSystemDark
            }
        }
    }
}
