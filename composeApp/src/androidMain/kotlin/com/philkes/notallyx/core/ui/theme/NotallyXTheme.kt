package com.philkes.notallyx.core.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.philkes.notallyx.core.preference.NotallyXPreferences
import com.philkes.notallyx.core.preference.Theme
import com.philkes.notallyx.core.ui.extensions.setLightStatusAndNavBar

/**
 * Main Composable Theme for NotallyX.
 *
 * @param theme Selected theme setting from [NotallyXPreferences] (LIGHT, DARK, SUPER_DARK, or
 *   FOLLOW_SYSTEM).
 * @param dynamicColor Whether to use dynamic system wallpaper colors on Android 12+.
 * @param content The composable content to render within the theme.
 */
@Composable
actual fun NotallyXTheme(
    theme: Theme,
    dynamicColor: Boolean,
    content: @Composable () -> Unit,
) {
    val systemInDark = isSystemInDarkTheme()
    val isDark =
        when (theme) {
            Theme.LIGHT -> false
            Theme.DARK -> true
            Theme.SUPER_DARK -> true
            Theme.FOLLOW_SYSTEM -> systemInDark
        }
    val context = LocalContext.current
    val colorScheme: ColorScheme =
        when {
            theme == Theme.SUPER_DARK -> SuperDarkColorScheme
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            theme == Theme.LIGHT -> LightColorScheme
            theme == Theme.DARK -> DarkColorScheme
            theme == Theme.FOLLOW_SYSTEM -> if (systemInDark) DarkColorScheme else LightColorScheme
            else -> LightColorScheme
        }

    val view = LocalView.current
    if (!view.isInEditMode) {
        DisposableEffect(view, isDark) {
            val window = (view.context as? Activity)?.window
            window?.setLightStatusAndNavBar(!isDark, view)
            onDispose {}
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = NotallyXTypography,
        content = content,
    )
}

@Composable
actual fun NotallyXTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    NotallyXTheme(
        theme = if (darkTheme) Theme.DARK else Theme.LIGHT,
        dynamicColor = false,
        content = content,
    )
}
