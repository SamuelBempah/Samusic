package com.samusic.desktop.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object Ink {
    val Bg = Color(0xFF0A0908)
    val Panel = Color(0xFF12100E)
    val Surface = Color(0xFF1A1714)
    val Raised = Color(0xFF241F1B)
    val Line = Color(0xFF332D27)
    val Text = Color(0xFFF3EDE2)
    val Muted = Color(0xFFA39A8B)
    var Ember by androidx.compose.runtime.mutableStateOf(Color(0xFFFF7A3D))
    val EmberDeep = Color(0xFFD4470C)
    val Cream = Color(0xFFF0DDB0)
    val Mint = Color(0xFF7BE0C3)
}

private fun sans(weight: FontWeight, file: String) = Font(resource = "fonts/$file", weight = weight)

val SansFamily = FontFamily(
    sans(FontWeight.Normal, "samusic_sans_regular.ttf"),
    sans(FontWeight.Medium, "samusic_sans_medium.ttf"),
    sans(FontWeight.SemiBold, "samusic_sans_semibold.ttf"),
    sans(FontWeight.Bold, "samusic_sans_bold.ttf"),
    sans(FontWeight.ExtraBold, "samusic_sans_extrabold.ttf"),
)

val SerifFamily = FontFamily(
    sans(FontWeight.SemiBold, "samusic_serif_semibold.ttf"),
    sans(FontWeight.Bold, "samusic_serif_bold.ttf"),
    sans(FontWeight.ExtraBold, "samusic_serif_extrabold.ttf"),
)

private fun style(size: Int, weight: FontWeight = FontWeight.Normal, family: FontFamily = SansFamily, line: Int = 0, track: Double = 0.0) =
    TextStyle(
        fontFamily = family, fontSize = size.sp, fontWeight = weight,
        lineHeight = if (line > 0) line.sp else TextStyle.Default.lineHeight,
        letterSpacing = track.sp,
    )

private val typography = Typography(
    displayLarge = style(64, FontWeight.ExtraBold, SerifFamily, 68, -1.0),
    displayMedium = style(44, FontWeight.Bold, SerifFamily, 50, -0.5),
    headlineLarge = style(34, FontWeight.Bold, SerifFamily, 40),
    headlineMedium = style(26, FontWeight.Bold, SerifFamily, 32),
    headlineSmall = style(21, FontWeight.SemiBold, SerifFamily, 27),
    titleLarge = style(19, FontWeight.SemiBold),
    titleMedium = style(15, FontWeight.SemiBold),
    titleSmall = style(13, FontWeight.SemiBold),
    bodyLarge = style(15),
    bodyMedium = style(13),
    bodySmall = style(12),
    labelLarge = style(13, FontWeight.SemiBold),
    labelMedium = style(12, FontWeight.Medium),
    labelSmall = style(11, FontWeight.Medium, track = 0.4),
)

@Composable
fun SamusicTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Ink.Ember,
            onPrimary = Color(0xFF1A0B02),
            secondary = Ink.Cream,
            tertiary = Ink.Mint,
            background = Ink.Bg,
            onBackground = Ink.Text,
            surface = Ink.Surface,
            onSurface = Ink.Text,
            surfaceVariant = Ink.Raised,
            onSurfaceVariant = Ink.Muted,
            outline = Ink.Line,
        ),
        typography = typography,
        content = content,
    )
}
