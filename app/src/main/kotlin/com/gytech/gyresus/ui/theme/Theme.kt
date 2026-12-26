package com.gytech.gyresus.ui.theme

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gytech.gyresus.data.AppSettings
import com.gytech.gyresus.data.ButtonSize
import com.gytech.gyresus.data.FontSize
import com.gytech.gyresus.data.ThemeMode

data class GySizes(
    val buttonMinHeight: Dp,
    val iconButtonSize: Dp,
    val cardPadding: Dp,
    val gap: Dp,
)

val LocalGySizes = staticCompositionLocalOf {
    GySizes(buttonMinHeight = 56.dp, iconButtonSize = 48.dp, cardPadding = 16.dp, gap = 12.dp)
}

val LocalHighContrast = staticCompositionLocalOf { false }

object GyBrandColors {
    val TrainingBanner = Color(0xFF7A3200)
    val TrainingBannerHighContrast = Color(0xFF4A1C00)
    val RealBanner = Color(0xFF8E1414)
    val RealBannerHighContrast = Color(0xFF5B0000)
    val DocBanner = Color(0xFF0B4F6C)
    val DocBannerHighContrast = Color(0xFF002C40)
    val Emergency = Color(0xFFB42318)
    val EmergencyHighContrast = Color(0xFF8A0000)
    val OnDark = Color.White
    val Success = Color(0xFF0A6B4E)
    val SuccessDark = Color(0xFF68E0B7)
    val Pacing = Color(0xFF9B3B00)
    val PacingDark = Color(0xFFFFB77C)
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF006575),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB6EBF5),
    onPrimaryContainer = Color(0xFF002028),
    secondary = Color(0xFF4D6267),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD0E7EC),
    onSecondaryContainer = Color(0xFF0A1E22),
    tertiary = Color(0xFF8B4E00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDCBE),
    onTertiaryContainer = Color(0xFF2D1600),
    error = Color(0xFFB42318),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD5),
    onErrorContainer = Color(0xFF410001),
    background = Color(0xFFF6FAFB),
    onBackground = Color(0xFF102328),
    surface = Color(0xFFF6FAFB),
    onSurface = Color(0xFF102328),
    surfaceVariant = Color(0xFFDDE9EC),
    onSurfaceVariant = Color(0xFF3E4E53),
    outline = Color(0xFF6B7C80),
    outlineVariant = Color(0xFFB9C9CD),
    inverseSurface = Color(0xFF26383D),
    inverseOnSurface = Color(0xFFEAF5F7),
    inversePrimary = Color(0xFF6CD6EB),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF62D6EB),
    onPrimary = Color(0xFF002F39),
    primaryContainer = Color(0xFF004D5B),
    onPrimaryContainer = Color(0xFFB6EBF5),
    secondary = Color(0xFFB4CBD0),
    onSecondary = Color(0xFF1C3035),
    secondaryContainer = Color(0xFF33484D),
    onSecondaryContainer = Color(0xFFD0E7EC),
    tertiary = Color(0xFFFFB77C),
    onTertiary = Color(0xFF492700),
    tertiaryContainer = Color(0xFF6A3B00),
    onTertiaryContainer = Color(0xFFFFDCBE),
    error = Color(0xFFFFB4AA),
    onError = Color(0xFF690003),
    errorContainer = Color(0xFF8F120B),
    onErrorContainer = Color(0xFFFFDAD5),
    background = Color(0xFF06181F),
    onBackground = Color(0xFFE8F4F6),
    surface = Color(0xFF06181F),
    onSurface = Color(0xFFE8F4F6),
    surfaceVariant = Color(0xFF263A40),
    onSurfaceVariant = Color(0xFFBECDD1),
    outline = Color(0xFF889A9F),
    outlineVariant = Color(0xFF3F5358),
    inverseSurface = Color(0xFFE8F4F6),
    inverseOnSurface = Color(0xFF1B2D32),
    inversePrimary = Color(0xFF006575),
)

private val LightHighContrast = LightColors.copy(
    primary = Color(0xFF003844),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC9F4FF),
    onPrimaryContainer = Color.Black,
    background = Color.White,
    onBackground = Color.Black,
    surface = Color.White,
    onSurface = Color.Black,
    surfaceVariant = Color(0xFFE9F2F4),
    onSurfaceVariant = Color(0xFF10191C),
    outline = Color.Black,
    outlineVariant = Color(0xFF35474C),
    error = Color(0xFF8A0000),
    onError = Color.White,
    errorContainer = Color(0xFFFFE0DC),
    onErrorContainer = Color.Black,
)

private val DarkHighContrast = DarkColors.copy(
    primary = Color(0xFF8EF4FF),
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF005261),
    onPrimaryContainer = Color.White,
    background = Color.Black,
    onBackground = Color.White,
    surface = Color.Black,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF13262C),
    onSurfaceVariant = Color(0xFFFFFFFF),
    outline = Color.White,
    outlineVariant = Color(0xFFA7BAC0),
    error = Color(0xFFFFB4AA),
    onError = Color.Black,
    errorContainer = Color(0xFFA51A12),
    onErrorContainer = Color.White,
)

private val GyTypography = Typography(
    displayLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black, fontSize = 48.sp, lineHeight = 54.sp),
    headlineLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black, fontSize = 30.sp, lineHeight = 36.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 25.sp, lineHeight = 31.sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 27.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 23.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 17.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 21.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 17.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 15.sp),
)

private val GyShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun GYResusTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = when {
        settings.highContrast && dark -> DarkHighContrast
        settings.highContrast -> LightHighContrast
        dark -> DarkColors
        else -> LightColors
    }
    val fontFactor = when (settings.fontSize) {
        FontSize.STANDARD -> 1f
        FontSize.LARGE -> 1.14f
        FontSize.EXTRA_LARGE -> 1.28f
    }
    val density = LocalDensity.current
    val sizes = when (settings.buttonSize) {
        ButtonSize.COMPACT -> GySizes(48.dp, 48.dp, 12.dp, 8.dp)
        ButtonSize.STANDARD -> GySizes(56.dp, 52.dp, 16.dp, 12.dp)
        ButtonSize.LARGE -> GySizes(64.dp, 58.dp, 18.dp, 14.dp)
    }
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, density.fontScale * fontFactor),
        LocalGySizes provides sizes,
        LocalHighContrast provides settings.highContrast,
    ) {
        MaterialTheme(
            colorScheme = colors,
            typography = GyTypography,
            shapes = GyShapes,
            content = content,
        )
    }
}
