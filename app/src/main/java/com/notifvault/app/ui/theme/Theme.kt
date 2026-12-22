package com.notifvault.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notifvault.app.R

// plus_jakarta_sans.ttf is a static 400-weight font; declaring only Normal lets
// Compose synthesize SemiBold/Bold cleanly rather than clamping to 400.
val PlusJakartaSansFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
)

// Android's native multi-weight sans-serif provides true 400/500/600/700 glyphs for dense copy.
val BodyFontFamily = FontFamily.SansSerif

@Immutable
data class NoticifaiExtendedColors(
    val cardSurface: Color,
    val cardSurfaceElevated: Color,
    val hairlineBorder: Color,
    val accent: Color,
    val onAccent: Color,
    val accentTintSurface: Color,
    val accentTintContent: Color,
    val dangerSurface: Color,
    val dangerBorder: Color,
    val dangerContent: Color,
)

private val DarkExtendedColors = NoticifaiExtendedColors(
    cardSurface = Color(0xFF0F141C),
    cardSurfaceElevated = Color(0xFF151C27),
    hairlineBorder = Color(0xFF1E2736),
    accent = Color(0xFF60A5FA),
    onAccent = Color(0xFF061B38),
    accentTintSurface = Color(0xFF14243A),
    accentTintContent = Color(0xFF93C5FD),
    // Cool crimson-rose keeps Scam Guard / destructive states unmistakably distinct from blue.
    dangerSurface = Color(0xFF281018),
    dangerBorder = Color(0xFF8C2A3E),
    dangerContent = Color(0xFFFF4D6A),
)

private val PitchBlackExtendedColors = DarkExtendedColors.copy(
    cardSurface = Color(0xFF0A0D12),
    cardSurfaceElevated = Color(0xFF11161F),
    hairlineBorder = Color(0xFF1C2330),
)

private val LightExtendedColors = NoticifaiExtendedColors(
    cardSurface = Color(0xFFFFFFFF),
    cardSurfaceElevated = Color(0xFFEEF1F6),
    hairlineBorder = Color(0xFFDCE2EC),
    accent = Color(0xFF2563EB),
    onAccent = Color.White,
    accentTintSurface = Color(0xFFDBEAFE),
    accentTintContent = Color(0xFF1E40AF),
    dangerSurface = Color(0xFFFFE4E6),
    dangerBorder = Color(0xFFFDA4AF),
    dangerContent = Color(0xFFBE123C),
)

/** Tabular monospace family for timestamps, OTP digits, counts, and encryption specs. */
val MonoFontFamily: FontFamily = FontFamily.Monospace

/** Groups 6+ digit verification codes (e.g. "482910" -> "482 910") for faster visual scanning. */
fun formatOtpSpaced(code: String): String = when {
    code.length == 6 -> "${code.substring(0, 3)} ${code.substring(3)}"
    code.length == 8 -> "${code.substring(0, 4)} ${code.substring(4)}"
    else -> code
}

/** Deterministic muted palette for sender initial badges. */
val NoticifaiAvatarPalette = listOf(
    Color(0xFF1A4E5F),
    Color(0xFF2B4162),
    Color(0xFF3E456B),
    Color(0xFF5A3D5C),
    Color(0xFF1E4E68),
)

val LocalNoticifaiColors = staticCompositionLocalOf { DarkExtendedColors }

private val NoticifaiLight = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF1D4ED8),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEBF0F7),
    onSecondaryContainer = Color(0xFF1E293B),
    tertiary = Color(0xFF0E7490),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFCFFAFE),
    onTertiaryContainer = Color(0xFF164E63),
    background = Color(0xFFF5F7FA),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFF5F7FA),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE6EBF2),
    onSurfaceVariant = Color(0xFF475569),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF1F5F9),
    surfaceContainerHigh = Color(0xFFE9EEF5),
    surfaceContainerHighest = Color(0xFFDCE2EC),
    outline = Color(0xFF64748B),
    outlineVariant = Color(0xFFDCE2EC),
    error = Color(0xFFBE123C),
    onError = Color.White,
    errorContainer = Color(0xFFFFE4E6),
    onErrorContainer = Color(0xFF881337),
)

private val NoticifaiDark = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF061B38),
    primaryContainer = Color(0xFF14243A),
    onPrimaryContainer = Color(0xFFBFDBFE),
    secondary = Color(0xFF93C5FD),
    onSecondary = Color(0xFF08203F),
    secondaryContainer = Color(0xFF1B2330),
    onSecondaryContainer = Color(0xFFDCE3EE),
    tertiary = Color(0xFF7FD1E8),
    onTertiary = Color(0xFF062530),
    tertiaryContainer = Color(0xFF132D38),
    onTertiaryContainer = Color(0xFFCFF3FC),
    background = Color(0xFF080B10),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF080B10),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF171E2A),
    onSurfaceVariant = Color(0xFF8B96A9),
    surfaceContainerLowest = Color(0xFF080B10),
    surfaceContainerLow = Color(0xFF0F141C),
    surfaceContainer = Color(0xFF111620),
    surfaceContainerHigh = Color(0xFF151C27),
    surfaceContainerHighest = Color(0xFF1E2634),
    outline = Color(0xFF535E70),
    outlineVariant = Color(0xFF1E2736),
    error = Color(0xFFFF4D6A),
    onError = Color.White,
    errorContainer = Color(0xFF281018),
    onErrorContainer = Color(0xFFFFD6DE),
)

private val NoticifaiPitchBlack = NoticifaiDark.copy(
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0A0D12),
    surfaceContainer = Color(0xFF0D1118),
    surfaceContainerHigh = Color(0xFF11161F),
    surfaceContainerHighest = Color(0xFF181F2B),
    outlineVariant = Color(0xFF1C2330),
)

val NoticifaiShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

val NoticifaiTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = PlusJakartaSansFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = PlusJakartaSansFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = PlusJakartaSansFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = PlusJakartaSansFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = PlusJakartaSansFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.1).sp,
    ),
    titleSmall = TextStyle(
        fontFamily = PlusJakartaSansFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

@Composable
fun NotificationVaultTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    /** Uses the wallpaper-derived palette on Android 12+ when enabled in Settings. */
    dynamicColor: Boolean = false,
    /** Switches dark mode background to true #000000 for OLED panels. */
    pitchBlack: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val useDynamic = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorScheme = when {
        useDynamic -> if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme && pitchBlack -> NoticifaiPitchBlack
        darkTheme -> NoticifaiDark
        else -> NoticifaiLight
    }

    val extended = if (useDynamic) {
        NoticifaiExtendedColors(
            cardSurface = colorScheme.surfaceContainerLow,
            cardSurfaceElevated = colorScheme.surfaceContainerHigh,
            hairlineBorder = colorScheme.outlineVariant,
            accent = colorScheme.primaryContainer,
            onAccent = colorScheme.onPrimaryContainer,
            accentTintSurface = colorScheme.primaryContainer,
            accentTintContent = colorScheme.onPrimaryContainer,
            dangerSurface = colorScheme.errorContainer,
            dangerBorder = colorScheme.error.copy(alpha = 0.55f),
            dangerContent = colorScheme.error,
        )
    } else if (darkTheme && pitchBlack) {
        PitchBlackExtendedColors
    } else if (darkTheme) {
        DarkExtendedColors
    } else {
        LightExtendedColors
    }

    CompositionLocalProvider(LocalNoticifaiColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = NoticifaiShapes,
            typography = NoticifaiTypography,
            content = content,
        )
    }
}
