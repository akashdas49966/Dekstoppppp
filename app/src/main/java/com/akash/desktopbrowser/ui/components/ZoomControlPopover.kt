package com.akash.desktopbrowser.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akash.desktopbrowser.model.BrowserConstants
import com.akash.desktopbrowser.ui.theme.LocalChromePalette
import kotlin.math.roundToInt

@Composable
fun ChromeZoomPopoverOverlay(
    visible: Boolean,
    zoomPercent: Int,
    currentHost: String,
    isIncognito: Boolean,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onResetZoom: () -> Unit,
    onSetZoomExact: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = visible, onBack = onDismiss)
    val palette = LocalChromePalette.current
    val animatedZoom by animateIntAsState(
        targetValue = zoomPercent.coerceIn(
            BrowserConstants.MIN_ZOOM_PERCENT,
            BrowserConstants.MAX_ZOOM_PERCENT
        ),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "chrome_zoom_percent"
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(initialScale = 0.94f),
        exit = fadeOut() + scaleOut(targetScale = 0.95f),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.14f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.toolbarBackground,
                shadowElevation = 10.dp,
                tonalElevation = 4.dp,
                border = BorderStroke(1.dp, palette.dividerColor),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 8.dp, end = 12.dp, start = 12.dp)
                    .widthIn(min = 270.dp, max = 330.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("zoom_popover_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.ZoomIn,
                            contentDescription = null,
                            tint = palette.accentBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Page Zoom",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.primaryText
                            )
                            Text(
                                text = when {
                                    currentHost.isBlank() -> "Default browser zoom (50% - 300%)"
                                    isIncognito -> "Temporary for $currentHost (Incognito)"
                                    else -> "Saved for $currentHost"
                                },
                                fontSize = 11.sp,
                                color = palette.secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("zoom_popover_close")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close zoom controls",
                                tint = palette.secondaryText,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = palette.dividerColor.copy(alpha = 0.6f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        FilledTonalIconButton(
                            onClick = onZoomOut,
                            enabled = zoomPercent > BrowserConstants.MIN_ZOOM_PERCENT,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("zoom_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Remove,
                                contentDescription = "Zoom out"
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$animatedZoom%",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.primaryText,
                                modifier = Modifier.testTag("zoom_percent_label")
                            )
                            Text(
                                text = "50% – 300%",
                                fontSize = 10.sp,
                                color = palette.secondaryText
                            )
                        }

                        FilledTonalIconButton(
                            onClick = onZoomIn,
                            enabled = zoomPercent < BrowserConstants.MAX_ZOOM_PERCENT,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("zoom_in_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Zoom in"
                            )
                        }
                    }

                    Slider(
                        value = zoomPercent.coerceIn(
                            BrowserConstants.MIN_ZOOM_PERCENT,
                            BrowserConstants.MAX_ZOOM_PERCENT
                        ).toFloat(),
                        onValueChange = { raw ->
                            val snapped = (raw / 5f).roundToInt() * 5
                            onSetZoomExact(
                                snapped.coerceIn(
                                    BrowserConstants.MIN_ZOOM_PERCENT,
                                    BrowserConstants.MAX_ZOOM_PERCENT
                                )
                            )
                        },
                        valueRange = BrowserConstants.MIN_ZOOM_PERCENT.toFloat()..BrowserConstants.MAX_ZOOM_PERCENT.toFloat(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                            .testTag("zoom_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Pinch or double-tap page to zoom",
                            fontSize = 11.sp,
                            color = palette.secondaryText
                        )
                        TextButton(
                            onClick = onResetZoom,
                            enabled = zoomPercent != BrowserConstants.DEFAULT_ZOOM_PERCENT,
                            modifier = Modifier.testTag("zoom_reset_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.RestartAlt,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Reset (100%)", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
