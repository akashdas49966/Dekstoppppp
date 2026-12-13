package com.akash.desktopbrowser.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.akash.desktopbrowser.model.BrowserConstants
import com.akash.desktopbrowser.model.SuggestionItem
import com.akash.desktopbrowser.ui.theme.LocalChromePalette
import com.example.R

@Composable
fun AddressBar(
    input: String,
    currentUrl: String,
    searchEngineName: String,
    isBookmarked: Boolean,
    isDesktopMode: Boolean,
    isCompactChrome: Boolean,
    zoomPercent: Int,
    hasSslError: Boolean,
    suggestions: List<SuggestionItem>,
    showSuggestions: Boolean,
    focusRequester: FocusRequester,
    onInputChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onSuggestionSelected: (SuggestionItem) -> Unit,
    onDismissSuggestions: () -> Unit,
    onToggleBookmark: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onZoomClick: () -> Unit,
    onSecurityBadgeClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalChromePalette.current
    val focusManager = LocalFocusManager.current
    var isFocused by remember { mutableStateOf(false) }

    val isHttps = currentUrl.startsWith("https://", ignoreCase = true)
    val isHome = currentUrl == BrowserConstants.HOME_URL || currentUrl.isBlank()

    Box(modifier = modifier) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isCompactChrome) 30.dp else 34.dp),
            shape = RoundedCornerShape(17.dp),
            color = palette.addressBarFill,
            border = BorderStroke(
                width = if (isFocused) 1.5.dp else 1.dp,
                color = if (isFocused) palette.accentBlue else palette.addressBarBorder.copy(alpha = 0.7f)
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isCompactChrome) 8.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clickable(onClick = onSecurityBadgeClick)
                        .testTag("security_badge_button"),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        hasSslError -> Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "SSL certificate error",
                            tint = palette.dangerRed,
                            modifier = Modifier.size(15.dp)
                        )
                        isHome -> Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search or enter URL",
                            tint = palette.secondaryText,
                            modifier = Modifier.size(15.dp)
                        )
                        isHttps -> Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Secure HTTPS connection",
                            tint = palette.secureGreen,
                            modifier = Modifier.size(14.dp)
                        )
                        else -> Icon(
                            imageVector = Icons.Default.Public,
                            contentDescription = "Unencrypted HTTP connection",
                            tint = palette.secondaryText,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                Spacer(Modifier.width(6.dp))

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { isFocused = it.isFocused },
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (input.isEmpty()) {
                        Text(
                            text = stringResource(R.string.address_placeholder, searchEngineName),
                            color = palette.secondaryText,
                            fontSize = if (isCompactChrome) 12.sp else 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = input,
                        onValueChange = onInputChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = palette.primaryText,
                            fontSize = if (isCompactChrome) 12.sp else 13.sp
                        ),
                        cursorBrush = SolidColor(palette.accentBlue),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(
                            onGo = {
                                focusManager.clearFocus()
                                onSubmit(input)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .testTag("address_bar_input")
                    )
                }

                if (input.isNotEmpty() && isFocused) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear address bar",
                        tint = palette.secondaryText,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { onInputChange("") }
                            .testTag("clear_address_button")
                    )
                    Spacer(Modifier.width(6.dp))
                }

                if (zoomPercent != BrowserConstants.DEFAULT_ZOOM_PERCENT) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.accentBlue.copy(alpha = 0.14f),
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .clickable(onClick = onZoomClick)
                            .testTag("zoom_pill_button")
                    ) {
                        Text(
                            text = "$zoomPercent%",
                            color = palette.accentBlue,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                if (!isCompactChrome) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isDesktopMode) palette.accentBlue.copy(alpha = 0.14f) else palette.toolbarBackground,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clickable(onClick = onToggleDesktopMode)
                            .testTag("desktop_mode_toggle_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.DesktopWindows,
                                contentDescription = if (isDesktopMode) "Desktop user agent active" else "Mobile user agent active",
                                tint = if (isDesktopMode) palette.accentBlue else palette.secondaryText,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = if (isDesktopMode) "PC" else "Mob",
                                color = if (isDesktopMode) palette.accentBlue else palette.secondaryText,
                                fontSize = 10.sp
                            )
                        }
                    }
                }

                Icon(
                    imageVector = if (isBookmarked) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = if (isBookmarked) "Remove bookmark" else "Bookmark this page",
                    tint = if (isBookmarked) palette.accentBlue else palette.secondaryText,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable(onClick = onToggleBookmark)
                        .testTag("bookmark_star_button")
                )
            }
        }

        if (showSuggestions && suggestions.isNotEmpty()) {
            Popup(
                alignment = Alignment.TopStart,
                offset = IntOffset(0, 96),
                onDismissRequest = onDismissSuggestions,
                properties = PopupProperties(focusable = false)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.toolbarBackground,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, palette.dividerColor),
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .padding(horizontal = 8.dp)
                ) {
                    Column {
                        suggestions.forEachIndexed { idx, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        focusManager.clearFocus()
                                        onSuggestionSelected(item)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (item.url != null) Icons.Default.Public else Icons.Default.Search,
                                    contentDescription = "Suggestion",
                                    tint = palette.secondaryText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.text,
                                        color = palette.primaryText,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!item.subtitle.isNullOrBlank()) {
                                        Text(
                                            text = item.subtitle,
                                            color = palette.secondaryText,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (idx < suggestions.lastIndex) {
                                HorizontalDivider(color = palette.dividerColor.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
            }
        }
    }
}
