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

val PlusJakartaSansFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold),
)

val InterFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold),
)

@Immutable
data class NoticifaiExtendedColors(
    val cardSurface: Color,
    val cardSurfaceElevated: Color,
    val hairlineBorder: Color,
    val electricLime: Color,
    val onElectricLime: Color,
    val limeTintSurface: Color,
    val limeTintContent: Color,
    val dangerSurface: Color,
    val dangerBorder: Color,
    val dangerContent: Color,
)

private val DarkExtendedColors = NoticifaiExtendedColors(
    cardSurface = Color(0xFF14171D),
    cardSurfaceElevated = Color(0xFF1B1F27),
    hairlineBorder = Color(0xFF262C36),
    electricLime = Color(0xFFC4F82A),
    onElectricLime = Color(0xFF0D1106),
    limeTintSurface = Color(0xFF1E2810),
    limeTintContent = Color(0xFFC4F82A),
    dangerSurface = Color(0xFF2B1418),
    dangerBorder = Color(0xFF7F2932),
    dangerContent = Color(0xFFF05252),
)

private val LightExtendedColors = NoticifaiExtendedColors(
    cardSurface = Color(0xFFFFFFFF),
    cardSurfaceElevated = Color(0xFFEEF1F6),
    hairlineBorder = Color(0xFFDCE2EC),
    electricLime = Color(0xFFC4F82A),
    onElectricLime = Color(0xFF131E04),
    limeTintSurface = Color(0xFFEAF7C7),
    limeTintContent = Color(0xFF3F6212),
    dangerSurface = Color(0xFFFEE2E2),
    dangerBorder = Color(0xFFFCA5A5),
    dangerContent = Color(0xFFDC2626),
)

val LocalNoticifaiColors = staticCompositionLocalOf { DarkExtendedColors }

private val NoticifaiLight = lightColorScheme(
    primary = Color(0xFF4D7C0F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC4F82A),
    onPrimaryContainer = Color(0xFF131E04),
    secondary = Color(0xFF3F6212),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEBF0F7),
    onSecondaryContainer = Color(0xFF1E293B),
    tertiary = Color(0xFF2563EB),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDBEAFE),
    onTertiaryContainer = Color(0xFF1E3A8A),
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
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
)

private val NoticifaiDark = darkColorScheme(
    primary = Color(0xFFC4F82A),
    onPrimary = Color(0xFF0D1106),
    primaryContainer = Color(0xFF22300E),
    onPrimaryContainer = Color(0xFFC4F82A),
    secondary = Color(0xFFA3E635),
    onSecondary = Color(0xFF0D1106),
    secondaryContainer = Color(0xFF1F2633),
    onSecondaryContainer = Color(0xFFDCE3EE),
    tertiary = Color(0xFF60A5FA),
    onTertiary = Color(0xFF081A33),
    tertiaryContainer = Color(0xFF1B2942),
    onTertiaryContainer = Color(0xFFDBEAFE),
    background = Color(0xFF0B0D10),
    onBackground = Color(0xFFF2F4F8),
    surface = Color(0xFF0B0D10),
    onSurface = Color(0xFFF2F4F8),
    surfaceVariant = Color(0xFF1F242E),
    onSurfaceVariant = Color(0xFF98A1B3),
    surfaceContainerLowest = Color(0xFF0B0D10),
    surfaceContainerLow = Color(0xFF14171D),
    surfaceContainer = Color(0xFF161A22),
    surfaceContainerHigh = Color(0xFF1B1F27),
    surfaceContainerHighest = Color(0xFF232934),
    outline = Color(0xFF5A6272),
    outlineVariant = Color(0xFF262C36),
    error = Color(0xFFF05252),
    onError = Color.White,
    errorContainer = Color(0xFF2B1418),
    onErrorContainer = Color(0xFFFECACA),
)

val NoticifaiShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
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
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = InterFontFamily,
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
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val useDynamic = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorScheme = when {
        useDynamic -> if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> NoticifaiDark
        else -> NoticifaiLight
    }

    val extended = if (useDynamic) {
        NoticifaiExtendedColors(
            cardSurface = colorScheme.surfaceContainerLow,
            cardSurfaceElevated = colorScheme.surfaceContainerHigh,
            hairlineBorder = colorScheme.outlineVariant,
            electricLime = colorScheme.primaryContainer,
            onElectricLime = colorScheme.onPrimaryContainer,
            limeTintSurface = colorScheme.primaryContainer.copy(alpha = 0.45f),
            limeTintContent = colorScheme.primary,
            dangerSurface = colorScheme.errorContainer,
            dangerBorder = colorScheme.error.copy(alpha = 0.55f),
            dangerContent = colorScheme.error,
        )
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
