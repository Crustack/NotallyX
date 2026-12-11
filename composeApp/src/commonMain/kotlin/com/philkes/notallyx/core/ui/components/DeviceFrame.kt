package com.philkes.notallyx.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.philkes.notallyx.core.ui.theme.NotallyXTheme

/**
 * Hardware phone frame displaying [screenContent] inside a rounded bezel with status bar,
 * punch-hole camera, and side hardware buttons (without any surrounding marketing background or
 * header text).
 */
@Composable
fun DeviceFrame(
    modifier: Modifier = Modifier,
    deviceFrameColor: Color =
        if (MaterialTheme.colorScheme.background.luminance() < 0.5f) {
            MaterialTheme.colorScheme.background
        } else {
            Color(0xFF1E1E1E)
        },
    statusBarColor: Color = MaterialTheme.colorScheme.surface,
    statusBarContentColor: Color = MaterialTheme.colorScheme.onSurface,
    shadowElevation: Dp = 24.dp,
    screenContent: @Composable () -> Unit,
) {
    val deviceFrameRounding = 48.dp
    val contentRounding = deviceFrameRounding - 10.dp
    val buttonsWidth = 6.dp
    val buttonsRounding = 4.dp

    Box(modifier = modifier) {
        Box(
            modifier =
                Modifier.fillMaxSize()
                    .then(
                        if (shadowElevation > 0.dp) {
                            Modifier.shadow(
                                shadowElevation,
                                RoundedCornerShape(deviceFrameRounding),
                                spotColor = Color.DarkGray,
                            )
                        } else {
                            Modifier
                        }
                    )
                    .background(deviceFrameColor, RoundedCornerShape(deviceFrameRounding))
                    .padding(10.dp)
                    .clip(RoundedCornerShape(contentRounding))
        ) {
            Box(modifier = Modifier.fillMaxSize().background(statusBarColor)) {
                // App Screen Content
                Box(modifier = Modifier.fillMaxSize().padding(top = 40.dp)) { screenContent() }

                // Status Bar
                CompositionLocalProvider(LocalContentColor provides statusBarContentColor) {
                    Row(
                        modifier =
                            Modifier.fillMaxWidth().height(36.dp).padding(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "9:41",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = statusBarContentColor,
                        )

                        DeviceStatusBar(contentColor = statusBarContentColor)
                    }
                }

                // Punch-hole Camera
                Box(
                    modifier =
                        Modifier.align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                            .size(22.dp)
                            .background(Color.Black, CircleShape)
                )
            }
        }

        // Volume Buttons
        Column(
            modifier =
                Modifier.align(Alignment.TopEnd).padding(top = 160.dp).offset(x = buttonsWidth / 2),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier =
                    Modifier.width(buttonsWidth)
                        .height(45.dp)
                        .background(
                            color = deviceFrameColor,
                            shape =
                                RoundedCornerShape(
                                    topEnd = buttonsRounding,
                                    bottomEnd = buttonsRounding,
                                ),
                        )
            )
            Box(
                modifier =
                    Modifier.width(buttonsWidth)
                        .height(45.dp)
                        .background(
                            color = deviceFrameColor,
                            shape =
                                RoundedCornerShape(
                                    topEnd = buttonsRounding,
                                    bottomEnd = buttonsRounding,
                                ),
                        )
            )
        }

        // Power Button
        Box(
            modifier =
                Modifier.align(Alignment.TopEnd)
                    .padding(top = 290.dp)
                    .offset(x = buttonsWidth / 2)
                    .width(buttonsWidth)
                    .height(55.dp)
                    .background(
                        color = deviceFrameColor,
                        shape =
                            RoundedCornerShape(
                                topEnd = buttonsRounding,
                                bottomEnd = buttonsRounding,
                            ),
                    )
        )
    }
}

@Composable
private fun DeviceStatusBar(
    modifier: Modifier = Modifier,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Wi-Fi Fan Icon
        Canvas(modifier = Modifier.size(13.dp, 12.dp)) {
            val w = size.width
            val h = size.height

            val path =
                Path().apply {
                    moveTo(w / 2f, h)
                    lineTo(w * 0.05f, h * 0.25f)
                    quadraticTo(w / 2f, -h * 0.1f, w * 0.95f, h * 0.25f)
                }
            drawPath(path = path, color = contentColor)
        }

        // Mobile Signal Triangle Icon
        Canvas(modifier = Modifier.size(12.dp)) {
            val path =
                Path().apply {
                    moveTo(0f, size.height)
                    lineTo(size.width, size.height)
                    lineTo(size.width, 0f)
                    close()
                }
            drawPath(path = path, color = contentColor)
        }

        // Battery Icon
        Canvas(modifier = Modifier.size(18.dp, 10.dp)) {
            val bodyWidth = size.width - 3.dp.toPx()

            drawRoundRect(
                color = contentColor,
                size = Size(bodyWidth, size.height),
                cornerRadius = CornerRadius(2.dp.toPx()),
                style = Stroke(width = 1.5.dp.toPx()),
            )
            drawRect(
                color = contentColor,
                topLeft = Offset(bodyWidth, size.height / 2 - 2.dp.toPx()),
                size = Size(2.dp.toPx(), 4.dp.toPx()),
            )
            drawRoundRect(
                color = contentColor,
                topLeft = Offset(2.dp.toPx(), 2.dp.toPx()),
                size =
                    Size(
                        (bodyWidth - 4.dp.toPx()) * 0.75f,
                        size.height - 4.dp.toPx(),
                    ),
                cornerRadius = CornerRadius(1.dp.toPx()),
            )
        }
    }
}

@Preview(name = "Light Mode", showBackground = true)
@Composable
private fun DeviceFrameLightPreview() {
    NotallyXTheme(darkTheme = false) {
        DeviceFrame(modifier = Modifier.width(360.dp).height(640.dp)) {}
    }
}

@Preview(name = "Dark Mode", showBackground = true)
@Composable
private fun DeviceFrameDarkPreview() {
    NotallyXTheme(darkTheme = true) {
        DeviceFrame(modifier = Modifier.width(360.dp).height(640.dp)) {}
    }
}
