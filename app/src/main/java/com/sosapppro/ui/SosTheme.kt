package com.sosapppro.ui

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.unit.sp
import com.sosapppro.R

val Ink = Color(0xFF142D40)
val Muted = Color(0xFF566C7B)
val BrandPink = Color(0xFFFFC0CB)
val PinkInk = Color(0xFF8C3655)
val PinkSoft = Color(0xFFFFF0F4)
val OnPink = Color(0xFF4B2332)
val Canvas = Color(0xFFF7F8FA)
val Line = Color(0xFFE5E9EE)
val Coral = Color(0xFFFF2E4C)
val SosRed = Color(0xFFD7193F)
val RedSoft = Color(0xFFFFF0F2)
val ReadyGreen = Color(0xFF00C853)
val SafeGreen = Color(0xFF007A35)
val GreenSoft = Color(0xFFE8FAF0)
val WarningOrange = Color(0xFFFF9100)
val Amber = Color(0xFF945000)
val AmberSoft = Color(0xFFFFF8EB)

@OptIn(ExperimentalTextApi::class)
private val ThaiFont = FontFamily(
    Font(R.font.noto_sans_thai, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.noto_sans_thai, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.noto_sans_thai, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.noto_sans_thai, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)
private fun type(size: Int, height: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = ThaiFont, fontSize = size.sp, lineHeight = height.sp, fontWeight = weight)

@Composable fun SosTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = PinkInk, onPrimary = Color.White, primaryContainer = BrandPink, onPrimaryContainer = OnPink,
            secondary = PinkInk, onSecondary = Color.White, secondaryContainer = BrandPink, onSecondaryContainer = OnPink,
            background = Canvas, onBackground = Ink, surface = Color.White, onSurface = Ink,
            surfaceVariant = Canvas, onSurfaceVariant = Muted, outline = Color(0xFF8296A3), outlineVariant = Line,
            surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF2F4F7),
            surfaceContainer = Color(0xFFF0F2F5), surfaceContainerHigh = Color(0xFFEBEEF2),
            surfaceContainerHighest = Color(0xFFE5E9EE), surfaceTint = Color.Transparent,
            error = SosRed, onError = Color.White, errorContainer = RedSoft, onErrorContainer = SosRed,
        ),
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

@Composable internal fun pinkButtonColors() = ButtonDefaults.buttonColors(
    containerColor = BrandPink, contentColor = OnPink,
)
