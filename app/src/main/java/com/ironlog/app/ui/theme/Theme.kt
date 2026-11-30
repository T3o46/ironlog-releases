package com.ironlog.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ironlog.app.data.model.AppThemeMode
import com.ironlog.app.domain.PrAchievementType

// Brand & Semantic Palette (Hevy-inspired obsidian + crisp cobalt blue)
val BrandBlue = Color(0xFF2F81F7)
val BrandBlueSoft = Color(0xFF58A6FF)
val EmeraldGreen = Color(0xFF2EA043)
val EmeraldGreenSoft = Color(0xFF3FB950)
val WarmupAmber = Color(0xFFD29922)
val DropSetPurple = Color(0xFFA371F7)
val FailureRed = Color(0xFFF85149)
val ClusterCyan = Color(0xFF39C5CF)
val GoldPr = Color(0xFFF0B429)

fun PrAchievementType.accentColor(): Color = when (this) {
    PrAchievementType.MAX_LOAD -> GoldPr
    PrAchievementType.EST_1RM -> BrandBlue
    PrAchievementType.BEST_SET_VOLUME -> DropSetPurple
    PrAchievementType.SESSION_VOLUME -> EmeraldGreen
}

private val DarkColors = darkColorScheme(
    primary = BrandBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF132A4A),
    onPrimaryContainer = Color(0xFF9ECAFF),
    secondary = EmeraldGreen,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF123020),
    onSecondaryContainer = Color(0xFF7EE787),
    tertiary = DropSetPurple,
    onTertiary = Color.White,
    background = Color(0xFF0D1117),
    onBackground = Color(0xFFE6EDF3),
    surface = Color(0xFF161B22),
    onSurface = Color(0xFFE6EDF3),
    surfaceVariant = Color(0xFF21262D),
    onSurfaceVariant = Color(0xFF8B949E),
    outline = Color(0xFF30363D),
    outlineVariant = Color(0xFF24292F),
    error = FailureRed,
    onError = Color.White
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1A6BE3),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEBFF),
    onPrimaryContainer = Color(0xFF0A2E66),
    secondary = Color(0xFF1F883D),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD8F5DF),
    onSecondaryContainer = Color(0xFF0C3B1A),
    tertiary = Color(0xFF8250DF),
    onTertiary = Color.White,
    background = Color(0xFFF4F6F9),
    onBackground = Color(0xFF111827),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFEBEFF5),
    onSurfaceVariant = Color(0xFF57606A),
    outline = Color(0xFFD0D7DE),
    outlineVariant = Color(0xFFE5E9F0),
    error = Color(0xFFCF222E),
    onError = Color.White
)

private val IronLogTypography = Typography(
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

@Composable
fun IronLogTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    MaterialTheme(
        colorScheme = if (useDark) DarkColors else LightColors,
        typography = IronLogTypography,
        content = content
    )
}
