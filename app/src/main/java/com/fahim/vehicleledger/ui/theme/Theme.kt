package com.fahim.vehicleledger.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/**
 * Hallmark Dusk palette adapted to Jetpack Compose tokens.
 * Dark mode: slate ground, smoked-glass vehicle plates with lit top rim, periwinkle + apricot signals.
 * Light mode: Dusk bone wells, crisp white vehicle plates, deep periwinkle + burnt apricot signals.
 */
@Immutable
data class DuskColors(
    val isDark: Boolean,
    val background: Color,
    val headerSurface: Color,
    val wellSurface: Color,
    val cardSurface: Color,
    val cardInset: Color,
    val inputSurface: Color,
    val border: Color,
    val cardBorder: Color,
    val cardTopHighlight: Color,
    val ink: Color,
    val inkSecondary: Color,
    val muted: Color,
    val primary: Color,
    val onPrimary: Color,
    val income: Color,
    val cost: Color,
    val due: Color,
    val dueCapsule: Color,
    val todayWash: Color,
    val todayRail: Color,
    val badgeBg: Color,
    val badgeInk: Color,
    val danger: Color,
    val dangerContainer: Color,
    val negative: Color,
    val disabledBg: Color
)

private val DuskDark = DuskColors(
    isDark = true,
    background = Color(0xFF141720),
    headerSurface = Color(0xFF191D28),
    wellSurface = Color(0xFF191D28),
    cardSurface = Color(0xFF1F2432),
    cardInset = Color(0xFF181C27),
    inputSurface = Color(0xFF1C212E),
    border = Color(0x1AFFFFFF),
    cardBorder = Color(0x1CFFFFFF),
    cardTopHighlight = Color(0x24FFFFFF),
    ink = Color(0xFFF5F3EE),
    inkSecondary = Color(0xFFD0D5E2),
    muted = Color(0xFF959EB4),
    primary = Color(0xFFB0B8F8),
    onPrimary = Color(0xFF191C36),
    income = Color(0xFFB0B8F8),
    cost = Color(0xFFF2B880),
    due = Color(0xFF7ED4C8),
    dueCapsule = Color(0xFF9CD3A2),
    todayWash = Color(0x36B0B8F8),
    todayRail = Color(0xFFB0B8F8),
    badgeBg = Color(0x24B0B8F8),
    badgeInk = Color(0xFFCFD5FF),
    danger = Color(0xFFF89B9B),
    dangerContainer = Color(0xFF3A1F24),
    negative = Color(0xFFEE7272),
    disabledBg = Color(0xFF171B24)
)

private val DuskLight = DuskColors(
    isDark = false,
    background = Color(0xFFECE9E1),
    headerSurface = Color(0xFFF4F2EC),
    wellSurface = Color(0xFFE4E0D5),
    cardSurface = Color(0xFFFFFFFF),
    cardInset = Color(0xFFF6F4EE),
    inputSurface = Color(0xFFFAF9F5),
    border = Color(0xFFD7D2C5),
    cardBorder = Color(0xFFDCD7CA),
    cardTopHighlight = Color(0xFFFFFFFF),
    ink = Color(0xFF1F2430),
    inkSecondary = Color(0xFF3B4254),
    muted = Color(0xFF656C7E),
    primary = Color(0xFF4E569E),
    onPrimary = Color(0xFFFFFFFF),
    income = Color(0xFF424C9B),
    cost = Color(0xFFB36324),
    due = Color(0xFF1F7A70),
    dueCapsule = Color(0xFF2E7238),
    todayWash = Color(0xFFE3E6FA),
    todayRail = Color(0xFF4E569E),
    badgeBg = Color(0xFFE9EBFA),
    badgeInk = Color(0xFF394187),
    danger = Color(0xFFB43232),
    dangerContainer = Color(0xFFFCEAEA),
    negative = Color(0xFFA82929),
    disabledBg = Color(0xFFEDEAE2)
)

val LocalDuskColors = staticCompositionLocalOf { DuskDark }

object DuskThemeTokens {
    val colors: DuskColors
        @Composable
        get() = LocalDuskColors.current
}

private val LedgerTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.2).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

private val LedgerShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp)
)

@Composable
fun VehicleLedgerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val dusk = if (darkTheme) DuskDark else DuskLight

    val materialScheme = if (darkTheme) {
        darkColorScheme(
            primary = dusk.primary,
            onPrimary = dusk.onPrimary,
            background = dusk.background,
            onBackground = dusk.ink,
            surface = dusk.cardSurface,
            onSurface = dusk.ink,
            surfaceVariant = dusk.wellSurface,
            onSurfaceVariant = dusk.muted,
            outline = dusk.border,
            error = dusk.danger,
            errorContainer = dusk.dangerContainer
        )
    } else {
        lightColorScheme(
            primary = dusk.primary,
            onPrimary = dusk.onPrimary,
            background = dusk.background,
            onBackground = dusk.ink,
            surface = dusk.cardSurface,
            onSurface = dusk.ink,
            surfaceVariant = dusk.wellSurface,
            onSurfaceVariant = dusk.muted,
            outline = dusk.border,
            error = dusk.danger,
            errorContainer = dusk.dangerContainer
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            @Suppress("DEPRECATION")
            window.statusBarColor = dusk.headerSurface.toArgb()
            @Suppress("DEPRECATION")
            window.navigationBarColor = dusk.background.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalDuskColors provides dusk) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = LedgerTypography,
            shapes = LedgerShapes,
            content = content
        )
    }
}
