package com.caprun.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.caprun.app.R

object CapRunColors {
    val BgBase = Color(0xFF111113)
    val SurfaceCard = Color(0xFF1A1A1F)
    val SurfaceElevated = Color(0xFF26262D)
    val SurfaceHighest = Color(0xFF303039)
    val DividerSubtle = Color(0xFF2E2E36)
    val BorderControl = Color(0xFF6E6E7A)
    val BorderElevated = Color(0xFF787886)
    val TextPrimary = Color(0xFFF4F4F5)
    val TextSecondary = Color(0xFFB4B4BC)
    val TextMuted = Color(0xFF94949E)
    val Accent = Color(0xFFFF5A1F)
    val OnAccent = Color(0xFF111113)
    val Error = Color(0xFFFF8A80)
    val ErrorBg = Color(0xFF3B1E1D)
    val Success = Color(0xFF6EE7B7)
    val SuccessBg = Color(0xFF163329)
    val Warning = Color(0xFFFCD34D)
    val WarningBg = Color(0xFF382E14)
    val Scrim = Color(0xCC111113)
}

val BarlowFamily = FontFamily(
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_bold, FontWeight.Bold),
)

val BarlowCondensedFamily = FontFamily(
    Font(R.font.barlow_condensed_medium, FontWeight.Medium),
    Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_condensed_bold, FontWeight.Bold),
)

private val CapRunColorScheme = darkColorScheme(
    primary = CapRunColors.Accent,
    onPrimary = CapRunColors.OnAccent,
    primaryContainer = Color(0xFF3D1D12),
    onPrimaryContainer = Color(0xFFFFB69B),
    secondary = CapRunColors.TextPrimary,
    onSecondary = CapRunColors.BgBase,
    background = CapRunColors.BgBase,
    onBackground = CapRunColors.TextPrimary,
    surface = CapRunColors.SurfaceCard,
    onSurface = CapRunColors.TextPrimary,
    surfaceVariant = CapRunColors.SurfaceElevated,
    onSurfaceVariant = CapRunColors.TextSecondary,
    outline = CapRunColors.BorderControl,
    outlineVariant = CapRunColors.DividerSubtle,
    error = CapRunColors.Error,
    onError = Color(0xFF2B0E0C),
)

val CapRunTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = BarlowFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = BarlowFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = BarlowFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = BarlowFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = BarlowFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = BarlowFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = BarlowFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = BarlowFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = BarlowFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

@Composable
fun CapRunTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CapRunColorScheme,
        typography = CapRunTypography,
        content = content,
    )
}
