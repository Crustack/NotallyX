package com.philkes.notallyx.misc.appstore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.philkes.notallyx.core.ui.components.DeviceFrame
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.core.ui.theme.contentColorFor

/**
 * Marketing screenshot container displaying a headline above a [DeviceFrame] over a themed gradient
 * background, used for App Store / Fastlane promotional screenshots.
 */
@Composable
fun InDeviceScreenshot(
    title: String,
    modifier: Modifier = Modifier,
    backgroundColor: Color = MaterialTheme.colorScheme.primary,
    deviceFrameColor: Color =
        if (MaterialTheme.colorScheme.background.luminance() < 0.5f) {
            MaterialTheme.colorScheme.background
        } else {
            Color(0xFF1E1E1E)
        },
    statusBarColor: Color = MaterialTheme.colorScheme.surface,
    statusBarContentColor: Color = MaterialTheme.colorScheme.onSurface,
    clipBottom: Boolean = true,
    screenContent: @Composable () -> Unit,
) {
    Box(
        modifier =
            modifier
                .then(
                    if (clipBottom) {
                        Modifier.layout { measurable, constraints ->
                                // Measure children with infinite vertical height so they NEVER
                                // squish or stretch
                                val looseConstraints =
                                    constraints.copy(
                                        minHeight = 0,
                                        maxHeight = Constraints.Infinity,
                                    )
                                val placeable = measurable.measure(looseConstraints)

                                // Report only 75% height as the visible frame
                                val clippedHeight = (placeable.height * 0.75f).toInt()

                                layout(placeable.width, clippedHeight) {
                                    // Place top-left without any scaling/stretching
                                    placeable.placeRelative(0, 0)
                                }
                            }
                            .clipToBounds()
                    } else {
                        Modifier
                    }
                )
                .background(
                    brush =
                        Brush.verticalGradient(
                            colors =
                                listOf(
                                    backgroundColor,
                                    backgroundColor.copy(alpha = 0.75f),
                                )
                        )
                )
                .padding(32.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(),
        ) {
            // 1. Marketing Header Text
            Box(
                modifier = Modifier.fillMaxWidth().height(112.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = title,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = contentColorFor(backgroundColor),
                    lineHeight = 36.sp,
                    maxLines = 3,
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            // 2. Hardware Device Frame
            DeviceFrame(
                modifier = Modifier.width(450.dp).height(820.dp),
                deviceFrameColor = deviceFrameColor,
                statusBarColor = statusBarColor,
                statusBarContentColor = statusBarContentColor,
                screenContent = screenContent,
            )
        }
    }
}

@Preview
@Composable
fun InDeviceScreenshotPreview() {
    NotallyXTheme { InDeviceScreenshot("Test") {} }
}
