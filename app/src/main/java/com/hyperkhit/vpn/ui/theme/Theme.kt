package com.hyperkhit.vpn.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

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

private val HyperKhitShapes =
  Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
  )

@Composable
fun HyperKhitVpnTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = HyperKhitLightColorScheme,
    typography = HyperKhitTypography,
    shapes = HyperKhitShapes,
    content = content,
  )
}
