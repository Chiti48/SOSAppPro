package com.sosapppro.ui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import com.sosapppro.data.ThemeMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.unit.sp
import com.sosapppro.R

val LocalDarkAppearance = staticCompositionLocalOf { false }
val LocalThemeMode = staticCompositionLocalOf { ThemeMode.SYSTEM }
val LocalSetThemeMode = staticCompositionLocalOf<(ThemeMode) -> Unit> { {} }

val Ink: Color @Composable get() = MaterialTheme.colorScheme.onBackground
val Muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
val BrandPink: Color @Composable get() = MaterialTheme.colorScheme.primaryContainer
val PinkInk: Color @Composable get() = MaterialTheme.colorScheme.primary
val PinkSoft: Color @Composable get() = if (LocalDarkAppearance.current) Color(0xFF30232C) else Color(0xFFFFF0F4)
val OnPink: Color @Composable get() = MaterialTheme.colorScheme.onPrimaryContainer
val Canvas: Color @Composable get() = MaterialTheme.colorScheme.background
val Line: Color @Composable get() = MaterialTheme.colorScheme.outlineVariant
val Coral = Color(0xFFFF2E4C)
val SosAction = Color(0xFFD7193F)
val SosRed: Color @Composable get() = MaterialTheme.colorScheme.error
val RedSoft: Color @Composable get() = MaterialTheme.colorScheme.errorContainer
val ReadyGreen = Color(0xFF00C853)
val SafeGreen: Color @Composable get() = if (LocalDarkAppearance.current) Color(0xFF75DFA1) else Color(0xFF007A35)
val GreenSoft: Color @Composable get() = if (LocalDarkAppearance.current) Color(0xFF17392A) else Color(0xFFE8FAF0)
val WarningOrange = Color(0xFFFF9100)
val Amber: Color @Composable get() = if (LocalDarkAppearance.current) Color(0xFFF4C078) else Color(0xFF945000)
val AmberSoft: Color @Composable get() = if (LocalDarkAppearance.current) Color(0xFF392C19) else Color(0xFFFFF8EB)

private val LightColors = lightColorScheme(
    primary = Color(0xFF8C3655), onPrimary = Color.White, primaryContainer = Color(0xFFFFC0CB), onPrimaryContainer = Color(0xFF4B2332),
    secondary = Color(0xFF8C3655), onSecondary = Color.White, secondaryContainer = Color(0xFFFFC0CB), onSecondaryContainer = Color(0xFF4B2332),
    background = Color(0xFFF7F8FA), onBackground = Color(0xFF142D40), surface = Color.White, onSurface = Color(0xFF142D40),
    surfaceVariant = Color(0xFFF7F8FA), onSurfaceVariant = Color(0xFF566C7B), outline = Color(0xFF8296A3), outlineVariant = Color(0xFFE5E9EE),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF2F4F7), surfaceContainer = Color(0xFFF0F2F5),
    surfaceContainerHigh = Color(0xFFEBEEF2), surfaceContainerHighest = Color(0xFFE5E9EE), surfaceTint = Color.Transparent,
    error = SosAction, onError = Color.White, errorContainer = Color(0xFFFFF0F2), onErrorContainer = SosAction,
)
private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFADC7), onPrimary = Color(0xFF4A1C30), primaryContainer = Color(0xFF503042), onPrimaryContainer = Color(0xFFFFD9E6),
    secondary = Color(0xFFFFADC7), onSecondary = Color(0xFF4A1C30), secondaryContainer = Color(0xFF503042), onSecondaryContainer = Color(0xFFFFD9E6),
    background = Color(0xFF11151B), onBackground = Color(0xFFE8ECF2), surface = Color(0xFF1B2028), onSurface = Color(0xFFE8ECF2),
    surfaceVariant = Color(0xFF232A34), onSurfaceVariant = Color(0xFFAEB9C7), outline = Color(0xFF748295), outlineVariant = Color(0xFF343D49),
    surfaceContainerLowest = Color(0xFF0D1116), surfaceContainerLow = Color(0xFF181D24), surfaceContainer = Color(0xFF222831),
    surfaceContainerHigh = Color(0xFF2A313C), surfaceContainerHighest = Color(0xFF333C48), surfaceTint = Color.Transparent,
    error = Color(0xFFFF8FA3), onError = Color(0xFF560D21), errorContainer = Color(0xFF40212B), onErrorContainer = Color(0xFFFFB6C3),
)

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

@OptIn(ExperimentalTextApi::class)
private val ThaiFont = FontFamily(
    Font(R.font.noto_sans_thai, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.noto_sans_thai, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.noto_sans_thai, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.noto_sans_thai, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)
private fun type(size: Int, height: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = ThaiFont, fontSize = size.sp, lineHeight = height.sp, fontWeight = weight)

@Composable fun SosTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    onThemeChange: (ThemeMode) -> Unit = {},
    content: @Composable () -> Unit,
) {
    val dark = when (mode) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
    val colors = if (dark) DarkColors else LightColors
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        view.context.activity()?.window?.let { window ->
            @Suppress("DEPRECATION")
            window.statusBarColor = colors.background.toArgb()
            @Suppress("DEPRECATION")
            window.navigationBarColor = colors.background.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    CompositionLocalProvider(LocalDarkAppearance provides dark, LocalThemeMode provides mode, LocalSetThemeMode provides onThemeChange) {
    MaterialTheme(
        colorScheme = colors,
        typography = Typography(
            displayLarge = type(40, 52, FontWeight.Bold), displayMedium = type(34, 46, FontWeight.Bold),
            displaySmall = type(30, 42, FontWeight.Bold), headlineLarge = type(28, 40, FontWeight.Bold),
            headlineMedium = type(25, 36, FontWeight.Bold), headlineSmall = type(22, 32, FontWeight.Bold),
            titleLarge = type(20, 30, FontWeight.SemiBold), titleMedium = type(16, 26, FontWeight.SemiBold),
            titleSmall = type(14, 22, FontWeight.SemiBold), bodyLarge = type(16, 26),
            bodyMedium = type(14, 23), bodySmall = type(12, 20),
            labelLarge = type(15, 24, FontWeight.SemiBold), labelMedium = type(12, 20, FontWeight.Medium),
            labelSmall = type(11, 18, FontWeight.Medium),
        ), content = content,
    )
    }
}

@Composable internal fun pinkButtonColors() = ButtonDefaults.buttonColors(
    containerColor = BrandPink, contentColor = OnPink,
)
