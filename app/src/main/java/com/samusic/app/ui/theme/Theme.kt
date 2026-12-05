package com.samusic.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.samusic.app.R
import com.samusic.app.data.settings.AppFont

// Apple Music's signature red. No longer the primary accent, but kept for the
// spots (Replay's rank badge) that want that specific red regardless of theme.
val AccentRed = Color(0xFFFA2D48)

/** Samusic's accent palettes: one hot colour on warm ink or paper. */
/** The palette Auto resolves to at this hour: mint mornings, ocean afternoons, ember evenings, rose nights. */
internal fun SamusicPalette.resolved(): SamusicPalette = if (this != SamusicPalette.AUTO) this else {
    when (java.time.LocalTime.now().hour) {
        in 5..11 -> SamusicPalette.MINT
        in 12..16 -> SamusicPalette.OCEAN
        in 17..21 -> SamusicPalette.EMBER
        else -> SamusicPalette.ROSE
    }
}

enum class SamusicPalette(
    val label: String,
    internal val darkPrimary: Long,
    internal val lightPrimary: Long,
    internal val darkSecondary: Long,
    internal val lightSecondary: Long,
    internal val darkTertiary: Long,
    internal val lightTertiary: Long,
) {
    AUTO("Auto", 0xFFFF7A3D, 0xFFD4470C, 0xFFF0DDB0, 0xFF8A6A1F, 0xFF7BE0C3, 0xFF0E8F74),
    EMBER("Ember", 0xFFFF7A3D, 0xFFD4470C, 0xFFF0DDB0, 0xFF8A6A1F, 0xFF7BE0C3, 0xFF0E8F74),
    MINT("Mint", 0xFF5EEAB0, 0xFF0A8F62, 0xFFE6E2A8, 0xFF7A7420, 0xFFFF8A65, 0xFFC4471D),
    ROSE("Rose", 0xFFFF6B9A, 0xFFC2185B, 0xFFFFD3A6, 0xFF9A5B1A, 0xFF9AD4FF, 0xFF1565A8),
    OCEAN("Ocean", 0xFF4FC3FF, 0xFF0A74B8, 0xFFB6F0E0, 0xFF1F7F6A, 0xFFFFB86B, 0xFFB5651D),
}

private fun samusicColors(palette: SamusicPalette, dark: Boolean) = if (dark) {
    darkColorScheme(
        primary = Color(palette.darkPrimary),
        onPrimary = Color(0xFF1A0B02),
        primaryContainer = Color(0xFF2E1E14),
        onPrimaryContainer = Color(0xFFF3EDE2),
        secondary = Color(palette.darkSecondary),
        onSecondary = Color(0xFF1A1405),
        tertiary = Color(palette.darkTertiary),
        onTertiary = Color(0xFF00201A),
        background = Color(0xFF0C0B0A),
        onBackground = Color(0xFFF3EDE2),
        surface = Color(0xFF151311),
        onSurface = Color(0xFFF3EDE2),
        surfaceVariant = Color(0xFF221F1B),
        onSurfaceVariant = Color(0xFFA39A8B),
        outline = Color(0xFF352F28),
    )
} else {
    lightColorScheme(
        primary = Color(palette.lightPrimary),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFF6DCCB),
        onPrimaryContainer = Color(0xFF2B1204),
        secondary = Color(palette.lightSecondary),
        onSecondary = Color.White,
        tertiary = Color(palette.lightTertiary),
        onTertiary = Color.White,
        background = Color(0xFFF6F0E4),
        onBackground = Color(0xFF1A1612),
        surface = Color(0xFFECE4D3),
        onSurface = Color(0xFF1A1612),
        surfaceVariant = Color(0xFFE3DAC6),
        onSurfaceVariant = Color(0xFF6B6254),
        outline = Color(0xFFD6CBB4),
    )
}

/**
 * SF Pro Display, the face Apple Music itself is set in, drawn one weight
 * lighter than it is asked for.
 *
 * Measured against Apple Music's own screens, every weight here came out a
 * cut heavier than the same text there: its titles are Semibold where these
 * asked for Bold, its metadata Medium where these asked for Semibold. The
 * shift is made once, in the family, so it reaches the type scale and every
 * weight set in place alike and keeps the steps between them: Heavy draws
 * Bold, Bold draws Semibold, Semibold draws Medium, Medium draws Regular.
 * Regular stays Regular — no lighter cut is bundled, and Apple's body text is
 * Regular too. A FontWeight in this app therefore names the step it sits at in
 * the scale, not the cut it draws.
 *
 * Compose synthesises nothing, so a weight outside these falls back to the
 * nearest one listed.
 */
val SFProDisplay = FontFamily(
    Font(R.font.samusic_sans_regular, FontWeight.W400),
    Font(R.font.samusic_sans_medium, FontWeight.W500),
    Font(R.font.samusic_sans_semibold, FontWeight.W600),
    Font(R.font.samusic_sans_bold, FontWeight.W700),
    Font(R.font.samusic_sans_extrabold, FontWeight.W800),
)

/** Samusic's headline serif: Fraunces, soft and a little wonky. */
val SamusicSerif = FontFamily(
    Font(R.font.samusic_serif_semibold, FontWeight.W600),
    Font(R.font.samusic_serif_bold, FontWeight.W700),
    Font(R.font.samusic_serif_extrabold, FontWeight.W800),
)

/*
 * Letter spacing measured off Apple Music's own screens: the spacing the
 * bundled Display cut needs, at the weight it draws, to set a line to the
 * width Apple sets it. Apple sets text under 20pt in SF Pro Text, which is
 * spaced looser than Display, so the small sizes open up — about +0.25 to
 * +0.4 at 12 to 14 — and the spacing closes as the size grows, to just under
 * nothing for semibold titles at 18 to 24. The large titles had nothing to
 * measure against and follow the same trend.
 */
private val SamusicTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 34.sp, letterSpacing = (-0.5).sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 30.sp, letterSpacing = (-0.4).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.W700, fontSize = 22.sp, letterSpacing = (-0.25).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.W700, fontSize = 20.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 16.sp, letterSpacing = 0.05.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.W400, fontSize = 16.sp, letterSpacing = 0.2.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.W400, fontSize = 14.sp, letterSpacing = 0.3.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 12.sp, letterSpacing = 0.25.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.W600, fontSize = 11.sp, letterSpacing = 0.3.sp),
).withFamily(SFProDisplay).let { t ->
    // Samusic's voice: headlines set in a serif, everything else in the sans.
    t.copy(
        displayLarge = t.displayLarge.copy(fontFamily = SamusicSerif, fontWeight = FontWeight.W700, letterSpacing = (-0.8).sp),
        headlineLarge = t.headlineLarge.copy(fontFamily = SamusicSerif, fontWeight = FontWeight.W700, letterSpacing = (-0.6).sp),
        headlineMedium = t.headlineMedium.copy(fontFamily = SamusicSerif, fontWeight = FontWeight.W700, letterSpacing = (-0.3).sp),
        titleLarge = t.titleLarge.copy(fontFamily = SamusicSerif, fontWeight = FontWeight.W700, letterSpacing = (-0.2).sp),
    )
}

/**
 * SF Pro Display as the app first shipped it, before [SFProDisplay] moved every
 * weight a cut lighter: each weight draws its own cut, Heavy included. Kept for
 * [AppFont.LEGACY].
 */
val SFProDisplayLegacy = SFProDisplay

// Heavy, tight typography — the original scale [AppFont.LEGACY] restores.
private val LegacyTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 34.sp, letterSpacing = (-0.8).sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 30.sp, letterSpacing = (-0.7).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.W700, fontSize = 22.sp, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.W700, fontSize = 20.sp, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 16.sp, letterSpacing = (-0.2).sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.W400, fontSize = 16.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.W400, fontSize = 14.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 12.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.W600, fontSize = 11.sp),
).withFamily(SFProDisplayLegacy)

/** Applies [family] to every style in the scale, so nothing is left on Roboto. */
private fun Typography.withFamily(family: FontFamily) = Typography(
    displayLarge = displayLarge.copy(fontFamily = family),
    displayMedium = displayMedium.copy(fontFamily = family),
    displaySmall = displaySmall.copy(fontFamily = family),
    headlineLarge = headlineLarge.copy(fontFamily = family),
    headlineMedium = headlineMedium.copy(fontFamily = family),
    headlineSmall = headlineSmall.copy(fontFamily = family),
    titleLarge = titleLarge.copy(fontFamily = family),
    titleMedium = titleMedium.copy(fontFamily = family),
    titleSmall = titleSmall.copy(fontFamily = family),
    bodyLarge = bodyLarge.copy(fontFamily = family),
    bodyMedium = bodyMedium.copy(fontFamily = family),
    bodySmall = bodySmall.copy(fontFamily = family),
    labelLarge = labelLarge.copy(fontFamily = family),
    labelMedium = labelMedium.copy(fontFamily = family),
    labelSmall = labelSmall.copy(fontFamily = family),
)

@Composable
fun SamusicTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    font: AppFont = AppFont.DEFAULT,
    palette: SamusicPalette = SamusicPalette.EMBER,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = remember(darkTheme, palette) { samusicColors(palette.resolved(), darkTheme) },
        typography = when (font) {
            AppFont.DEFAULT -> SamusicTypography
            AppFont.LEGACY -> LegacyTypography
        },
        content = content,
    )
}

/**
 * Draws the status and navigation bar glyphs dark or light.
 *
 * `enableEdgeToEdge()` decides this from the *system* dark-mode setting, which
 * is the wrong input the moment the in-app theme disagrees with it: Light theme
 * on a phone in dark mode left white icons on a white bar, invisible. The bars
 * have to follow the content the app is actually painting. The player supplies
 * its own stable light-icon value and paints contrast behind it; every other
 * surface follows the theme. Hence a parameter rather than reading it here.
 */
@Composable
fun SystemBarIcons(dark: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val window = findWindow(view) ?: return
    SideEffect {
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = dark
            isAppearanceLightNavigationBars = dark
        }
    }
}

