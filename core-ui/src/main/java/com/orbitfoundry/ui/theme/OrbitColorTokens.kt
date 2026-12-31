package com.orbitfoundry.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.orbitfoundry.sim.ThemeId

@Immutable
data class OrbitColorTokens(
    val themeId: ThemeId,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val onBackground: Color,
    val onSurface: Color,
    val onSurfaceMuted: Color,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val warningAmber: Color,
    /** Text on [warningAmber] or [secondaryAccent] fills. */
    val onWarm: Color,
    val heatAlert: Color,
    val balanced: Color,
    val holdingCargo: Color,
    val ringLine: Color,
    val starTint: Color,
    val border: Color,
    val isDark: Boolean
)

val DeepSpaceIndigoTokens =
    OrbitColorTokens(
        themeId = ThemeId.DEEP_SPACE_INDIGO,
        background = Color(0xFF0E1326),
        surface = Color(0xFF1C2541),
        surfaceElevated = Color(0xFF253156),
        onBackground = Color(0xFFF1F5F9),
        onSurface = Color(0xFFE8EEF8),
        onSurfaceMuted = Color(0xFFA0AECB),
        primaryAccent = Color(0xFF4EE1E8),
        secondaryAccent = Color(0xFFF2A541),
        warningAmber = Color(0xFFF2A541),
        onWarm = Color(0xFF0E1326),
        heatAlert = Color(0xFFE86F51),
        balanced = Color(0xFF52D18A),
        holdingCargo = Color(0xFF7FA6FF),
        ringLine = Color(0xFF394B7A),
        starTint = Color(0xFFDDE8FF),
        border = Color(0xFF32416C),
        isDark = true
    )

val OledNeonTokens =
    OrbitColorTokens(
        themeId = ThemeId.OLED_NEON,
        background = Color(0xFF000000),
        surface = Color(0xFF12121A),
        surfaceElevated = Color(0xFF1B1B28),
        onBackground = Color(0xFFF8FAFC),
        onSurface = Color(0xFFEBF4FF),
        onSurfaceMuted = Color(0xFF9BA4B5),
        primaryAccent = Color(0xFF00F0D5),
        secondaryAccent = Color(0xFFFF4D94),
        warningAmber = Color(0xFFFFD166),
        onWarm = Color(0xFF000000),
        heatAlert = Color(0xFFFF4D94),
        balanced = Color(0xFF7CF29C),
        holdingCargo = Color(0xFF58A6FF),
        ringLine = Color(0xFF2D2D44),
        starTint = Color(0xFFCCFBF1),
        border = Color(0xFF2E3148),
        isDark = true
    )

val NasaCeramicTokens =
    OrbitColorTokens(
        themeId = ThemeId.NASA_CERAMIC,
        background = Color(0xFFF4F5F7),
        surface = Color(0xFFE2E6EC),
        surfaceElevated = Color(0xFFFFFFFF),
        onBackground = Color(0xFF1E293B),
        onSurface = Color(0xFF2D3748),
        onSurfaceMuted = Color(0xFF5A6778),
        primaryAccent = Color(0xFF2D3748),
        secondaryAccent = Color(0xFFF97316),
        warningAmber = Color(0xFFF97316),
        onWarm = Color(0xFF1E293B),
        heatAlert = Color(0xFFDC2626),
        balanced = Color(0xFF16A34A),
        holdingCargo = Color(0xFF2563EB),
        ringLine = Color(0xFF94A3B8),
        starTint = Color(0xFF64748B),
        border = Color(0xFFCBD5E1),
        isDark = false
    )

val LocalOrbitColors = staticCompositionLocalOf { DeepSpaceIndigoTokens }

private val OrbitTypography =
    Typography(
        titleLarge =
            TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 20.sp,
                lineHeight = 26.sp
            ),
        titleMedium =
            TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                lineHeight = 22.sp
            ),
        bodyMedium =
            TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Normal,
                fontSize = 14.sp,
                lineHeight = 20.sp
            ),
        labelLarge =
            TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                lineHeight = 17.sp
            ),
        labelMedium =
            TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 16.sp
            ),
        labelSmall =
            TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                lineHeight = 14.sp
            )
    )

fun tokensForTheme(themeId: ThemeId): OrbitColorTokens =
    when (themeId) {
        ThemeId.DEEP_SPACE_INDIGO -> DeepSpaceIndigoTokens
        ThemeId.OLED_NEON -> OledNeonTokens
        ThemeId.NASA_CERAMIC -> NasaCeramicTokens
    }

private fun materialSchemeFor(tokens: OrbitColorTokens): ColorScheme =
    if (tokens.isDark) {
        darkColorScheme(
            primary = tokens.primaryAccent,
            onPrimary = tokens.background,
            secondary = tokens.secondaryAccent,
            onSecondary = tokens.onWarm,
            background = tokens.background,
            onBackground = tokens.onBackground,
            surface = tokens.surface,
            onSurface = tokens.onSurface,
            surfaceVariant = tokens.surfaceElevated,
            onSurfaceVariant = tokens.onSurfaceMuted,
            outline = tokens.border
        )
    } else {
        lightColorScheme(
            primary = tokens.primaryAccent,
            onPrimary = Color.White,
            secondary = tokens.secondaryAccent,
            onSecondary = tokens.onWarm,
            background = tokens.background,
            onBackground = tokens.onBackground,
            surface = tokens.surface,
            onSurface = tokens.onSurface,
            surfaceVariant = tokens.surfaceElevated,
            onSurfaceVariant = tokens.onSurfaceMuted,
            outline = tokens.border
        )
    }

@Composable
fun OrbitFoundryTheme(
    themeId: ThemeId = ThemeId.DEEP_SPACE_INDIGO,
    content: @Composable () -> Unit
) {
    val tokens = tokensForTheme(themeId)
    CompositionLocalProvider(LocalOrbitColors provides tokens) {
        MaterialTheme(
            colorScheme = materialSchemeFor(tokens),
            typography = OrbitTypography
        ) {
            // Panels are plain boxes rather than Surfaces, so without this unstyled text falls back to black.
            CompositionLocalProvider(LocalContentColor provides tokens.onSurface, content = content)
        }
    }
}
