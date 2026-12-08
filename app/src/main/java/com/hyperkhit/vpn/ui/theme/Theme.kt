package com.hyperkhit.vpn.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.hyperkhit.vpn.model.ThemeMode

@Immutable
data class HyperKhitSemanticColors(
  val isDark: Boolean,
  val cardSurface: Color,
  val cardElevated: Color,
  val heroGradientTop: Color,
  val heroGradientBottom: Color,
  val textPrimary: Color,
  val textSecondary: Color,
  val borderSubtle: Color,
  val softAccentBg: Color,
  val connected: Color,
  val connectedDeep: Color,
  val connectedSoft: Color,
  val warning: Color,
  val warningSoft: Color,
  val danger: Color,
  val dangerDeep: Color,
  val dangerSoft: Color,
  val favoriteGold: Color,
)

private val LightSemanticColors =
  HyperKhitSemanticColors(
    isDark = false,
    cardSurface = PureWhite,
    cardElevated = PureWhite,
    heroGradientTop = PureWhite,
    heroGradientBottom = Color(0xFFEAF3FF),
    textPrimary = DeepNavy,
    textSecondary = MutedSlate,
    borderSubtle = OutlineIce,
    softAccentBg = SoftIceBlue,
    connected = ConnectedEmerald,
    connectedDeep = Color(0xFF057A55),
    connectedSoft = ConnectedSoft,
    warning = ConnectingAmber,
    warningSoft = ConnectingAmberSoft,
    danger = ErrorCrimson,
    dangerDeep = Color(0xFFB71C1C),
    dangerSoft = ErrorSoft,
    favoriteGold = FavoriteGold,
  )

private val DarkSemanticColors =
  HyperKhitSemanticColors(
    isDark = true,
    cardSurface = DarkSurface,
    cardElevated = DarkSurfaceElevated,
    heroGradientTop = DarkSurfaceElevated,
    heroGradientBottom = DarkSurface,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    borderSubtle = DarkOutline,
    softAccentBg = DarkSoftBlue,
    connected = DarkConnectedEmerald,
    connectedDeep = Color(0xFF059669),
    connectedSoft = DarkConnectedSoft,
    warning = DarkAmber,
    warningSoft = DarkAmberSoft,
    danger = DarkErrorCrimson,
    dangerDeep = Color(0xFFDC2626),
    dangerSoft = DarkErrorSoft,
    favoriteGold = DarkAmber,
  )

val LocalHyperKhitColors = staticCompositionLocalOf { LightSemanticColors }

object HyperKhitTheme {
  val colors: HyperKhitSemanticColors
    @Composable @ReadOnlyComposable get() = LocalHyperKhitColors.current
}

private val HyperKhitLightColorScheme =
  lightColorScheme(
    primary = PrimaryBlue,
    onPrimary = PureWhite,
    primaryContainer = SoftIceBlue,
    onPrimaryContainer = PrimaryBlue,
    secondary = AccentBlue,
    onSecondary = PureWhite,
    secondaryContainer = SoftIceBlue,
    onSecondaryContainer = DeepNavy,
    tertiary = ConnectedEmerald,
    onTertiary = PureWhite,
    background = AppBackground,
    onBackground = DeepNavy,
    surface = PureWhite,
    onSurface = DeepNavy,
    surfaceVariant = SoftIceBlue,
    onSurfaceVariant = MutedSlate,
    outline = OutlineIce,
    outlineVariant = OutlineIce,
    error = ErrorCrimson,
    onError = PureWhite,
    errorContainer = ErrorSoft,
    onErrorContainer = ErrorCrimson,
  )

private val HyperKhitDarkColorScheme =
  darkColorScheme(
    primary = DarkPrimaryBlue,
    onPrimary = DarkBackground,
    primaryContainer = DarkSoftBlue,
    onPrimaryContainer = DarkTextPrimary,
    secondary = DarkAccentBlue,
    onSecondary = PureWhite,
    secondaryContainer = DarkSurfaceElevated,
    onSecondaryContainer = DarkTextPrimary,
    tertiary = DarkConnectedEmerald,
    onTertiary = DarkBackground,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkOutline,
    outlineVariant = DarkOutline,
    error = DarkErrorCrimson,
    onError = DarkBackground,
    errorContainer = DarkErrorSoft,
    onErrorContainer = DarkErrorCrimson,
  )

private val HyperKhitShapes =
  Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
  )

@Composable
fun HyperKhitVpnTheme(
  themeMode: ThemeMode = ThemeMode.SYSTEM,
  content: @Composable () -> Unit,
) {
  val useDarkTheme =
    when (themeMode) {
      ThemeMode.SYSTEM -> isSystemInDarkTheme()
      ThemeMode.LIGHT -> false
      ThemeMode.DARK -> true
    }

  val colorScheme = if (useDarkTheme) HyperKhitDarkColorScheme else HyperKhitLightColorScheme
  val semanticColors = if (useDarkTheme) DarkSemanticColors else LightSemanticColors

  CompositionLocalProvider(LocalHyperKhitColors provides semanticColors) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = HyperKhitTypography,
      shapes = HyperKhitShapes,
      content = content,
    )
  }
}
