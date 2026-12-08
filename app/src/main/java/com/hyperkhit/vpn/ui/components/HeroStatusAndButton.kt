package com.hyperkhit.vpn.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyperkhit.vpn.R
import com.hyperkhit.vpn.model.ConnectionState
import com.hyperkhit.vpn.ui.theme.HyperKhitTheme
import com.hyperkhit.vpn.ui.theme.JetBrainsMonoFamily
import com.hyperkhit.vpn.ui.theme.PureWhite
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
fun ConnectionStatusIndicator(
  state: ConnectionState,
  isFindingFastest: Boolean,
  connectedSinceMillis: Long?,
  animationsEnabled: Boolean,
) {
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary

  val (pillBg, dotColor, label) =
    when {
      state == ConnectionState.CONNECTED ->
        Triple(colors.connectedSoft, colors.connected, stringResource(R.string.status_connected))
      state == ConnectionState.DISCONNECTING ->
        Triple(colors.warningSoft, colors.warning, stringResource(R.string.status_disconnecting))
      isFindingFastest ->
        Triple(colors.softAccentBg, colors.warning, stringResource(R.string.status_finding_fastest))
      state == ConnectionState.CONNECTING ->
        Triple(colors.softAccentBg, primaryBlue, stringResource(R.string.status_connecting))
      state == ConnectionState.ERROR ->
        Triple(colors.dangerSoft, colors.danger, stringResource(R.string.status_error))
      else ->
        Triple(colors.softAccentBg, colors.textSecondary, stringResource(R.string.status_disconnected))
    }

  val activePulse =
    animationsEnabled &&
      (state == ConnectionState.CONNECTED ||
        state == ConnectionState.CONNECTING ||
        state == ConnectionState.DISCONNECTING ||
        isFindingFastest)

  Surface(
    shape = RoundedCornerShape(50),
    color = pillBg,
    border = BorderStroke(1.dp, dotColor.copy(alpha = 0.30f)),
    modifier = Modifier.testTag("connection_status_pill"),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      PulsingStatusDot(dotColor = dotColor, animate = activePulse)
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = if (state == ConnectionState.ERROR) colors.danger else colors.textPrimary,
      )
      if (state == ConnectionState.CONNECTED && connectedSinceMillis != null) {
        ConnectionTimerText(connectedSinceMillis = connectedSinceMillis)
      }
    }
  }
}

@Composable
private fun PulsingStatusDot(dotColor: Color, animate: Boolean) {
  if (animate) {
    val infiniteTransition = rememberInfiniteTransition(label = "status_dot")
    val dotScale by
      infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.25f,
        animationSpec =
          infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
          ),
        label = "dot_scale",
      )
    Box(
      modifier =
        Modifier.size(10.dp)
          .graphicsLayer {
            scaleX = dotScale
            scaleY = dotScale
          }
          .clip(CircleShape)
          .background(dotColor)
    )
  } else {
    Box(
      modifier =
        Modifier.size(10.dp)
          .clip(CircleShape)
          .background(dotColor)
    )
  }
}

@Composable
private fun ConnectionTimerText(connectedSinceMillis: Long) {
  val colors = HyperKhitTheme.colors
  var nowMillis by remember(connectedSinceMillis) { mutableLongStateOf(System.currentTimeMillis()) }
  LaunchedEffect(connectedSinceMillis) {
    while (true) {
      nowMillis = System.currentTimeMillis()
      delay(1_000L)
    }
  }
  val elapsedText = formatElapsedTime((nowMillis - connectedSinceMillis).coerceAtLeast(0L))
  Text(
    text = "• $elapsedText",
    style =
      MaterialTheme.typography.labelLarge.copy(
        fontFamily = JetBrainsMonoFamily,
        fontSize = 13.sp,
        fontFeatureSettings = "tnum",
      ),
    color = colors.connected,
  )
}

@Composable
fun AnimatedConnectButton(
  state: ConnectionState,
  enabled: Boolean,
  animationsEnabled: Boolean,
  hapticsEnabled: Boolean,
  onClick: () -> Unit,
) {
  val colors = HyperKhitTheme.colors
  val haptic = LocalHapticFeedback.current
  val primaryBlue = MaterialTheme.colorScheme.primary
  val secondaryBlue = MaterialTheme.colorScheme.secondary

  val buttonScale by
    animateFloatAsState(
      targetValue =
        when {
          !animationsEnabled -> 1f
          state == ConnectionState.CONNECTED -> 1.04f
          state == ConnectionState.CONNECTING -> 0.96f
          state == ConnectionState.DISCONNECTING -> 0.94f
          else -> 1f
        },
      animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
      label = "button_scale",
    )

  val primaryCoreColor by
    animateColorAsState(
      targetValue =
        when (state) {
          ConnectionState.CONNECTED -> colors.connected
          ConnectionState.CONNECTING -> secondaryBlue
          ConnectionState.DISCONNECTING -> colors.warning
          ConnectionState.ERROR -> colors.danger
          ConnectionState.DISCONNECTED -> primaryBlue
        },
      animationSpec = tween(if (animationsEnabled) 280 else 0),
      label = "core_color",
    )
  val secondaryCoreColor by
    animateColorAsState(
      targetValue =
        when (state) {
          ConnectionState.CONNECTED -> colors.connectedDeep
          ConnectionState.CONNECTING -> primaryBlue
          ConnectionState.DISCONNECTING -> Color(0xFFB45309)
          ConnectionState.ERROR -> colors.dangerDeep
          ConnectionState.DISCONNECTED -> secondaryBlue
        },
      animationSpec = tween(if (animationsEnabled) 280 else 0),
      label = "secondary_core_color",
    )

  val haloColor =
    when (state) {
      ConnectionState.CONNECTED -> colors.connected
      ConnectionState.CONNECTING -> secondaryBlue
      ConnectionState.DISCONNECTING -> colors.warning
      ConnectionState.ERROR -> colors.danger
      ConnectionState.DISCONNECTED -> primaryBlue
    }

  Box(
    modifier = Modifier.size(196.dp),
    contentAlignment = Alignment.Center,
  ) {
    when {
      animationsEnabled &&
        (state == ConnectionState.CONNECTED || state == ConnectionState.CONNECTING) -> {
        PulseHaloRing(haloColor = haloColor)
      }
      animationsEnabled && state == ConnectionState.ERROR -> {
        Box(
          modifier =
            Modifier.size(168.dp)
              .clip(CircleShape)
              .background(colors.dangerSoft)
        )
      }
      else -> {
        Box(
          modifier =
            Modifier.size(166.dp)
              .clip(CircleShape)
              .background(
                if (state == ConnectionState.CONNECTED) colors.connectedSoft
                else colors.softAccentBg
              )
        )
      }
    }

    if (
      animationsEnabled &&
        (state == ConnectionState.CONNECTING || state == ConnectionState.DISCONNECTING)
    ) {
      OrbitalArcSpinner(
        color = if (state == ConnectionState.DISCONNECTING) colors.warning else secondaryBlue,
        reverse = state == ConnectionState.DISCONNECTING,
      )
    }

    Box(
      modifier =
        Modifier.size(144.dp)
          .graphicsLayer {
            scaleX = buttonScale
            scaleY = buttonScale
          }
          .shadow(
            elevation = if (state == ConnectionState.CONNECTED) 16.dp else 9.dp,
            shape = CircleShape,
            ambientColor = primaryCoreColor,
            spotColor = primaryCoreColor,
          )
          .clip(CircleShape)
          .background(
            brush = Brush.linearGradient(listOf(primaryCoreColor, secondaryCoreColor)),
            alpha = if (enabled) 1f else 0.55f,
          )
          .clickable(
            enabled = enabled,
            role = Role.Button,
            onClick = {
              if (hapticsEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
              }
              onClick()
            },
          )
          .testTag("connect_toggle_button"),
      contentAlignment = Alignment.Center,
    ) {
      AnimatedContent(
        targetState = state,
        transitionSpec = {
          (fadeIn(tween(180)) + scaleIn(initialScale = 0.92f, animationSpec = tween(180)))
            .togetherWith(
              fadeOut(tween(140)) + scaleOut(targetScale = 0.92f, animationSpec = tween(140))
            )
        },
        label = "button_icon_label",
      ) { currentState ->
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          val icon =
            when (currentState) {
              ConnectionState.CONNECTED -> Icons.Rounded.VerifiedUser
              ConnectionState.CONNECTING -> Icons.Rounded.Shield
              ConnectionState.DISCONNECTING -> Icons.Rounded.Sync
              ConnectionState.ERROR -> Icons.Rounded.ErrorOutline
              ConnectionState.DISCONNECTED -> Icons.Rounded.PowerSettingsNew
            }
          val labelText =
            when (currentState) {
              ConnectionState.CONNECTED -> stringResource(R.string.action_disconnect)
              ConnectionState.CONNECTING -> stringResource(R.string.action_connecting)
              ConnectionState.DISCONNECTING -> stringResource(R.string.action_disconnecting)
              ConnectionState.ERROR -> stringResource(R.string.action_retry)
              ConnectionState.DISCONNECTED -> stringResource(R.string.action_connect)
            }
          Icon(
            imageVector = icon,
            contentDescription = labelText,
            tint = PureWhite,
            modifier = Modifier.size(42.dp),
          )
          Text(
            text = labelText,
            style = MaterialTheme.typography.labelLarge,
            color = PureWhite,
          )
        }
      }
    }
  }
}

@Composable
private fun PulseHaloRing(haloColor: Color) {
  val infiniteTransition = rememberInfiniteTransition(label = "connect_halo")
  val pulseScale by
    infiniteTransition.animateFloat(
      initialValue = 1f,
      targetValue = 1.16f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(1450, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "halo_scale",
    )
  val pulseAlpha by
    infiniteTransition.animateFloat(
      initialValue = 0.34f,
      targetValue = 0.07f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(1450, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "halo_alpha",
    )

  Box(
    modifier =
      Modifier.size(168.dp)
        .graphicsLayer {
          scaleX = pulseScale
          scaleY = pulseScale
          alpha = pulseAlpha
        }
        .clip(CircleShape)
        .background(haloColor)
  )
}

@Composable
private fun OrbitalArcSpinner(color: Color, reverse: Boolean) {
  val infiniteTransition = rememberInfiniteTransition(label = "connect_spinner")
  val spinnerRotation by
    infiniteTransition.animateFloat(
      initialValue = if (reverse) 360f else 0f,
      targetValue = if (reverse) 0f else 360f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(1050, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "spinner_rotation",
    )
  Canvas(
    modifier =
      Modifier.size(162.dp).graphicsLayer { rotationZ = spinnerRotation }
  ) {
    drawArc(
      color = color,
      startAngle = 0f,
      sweepAngle = 115f,
      useCenter = false,
      style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round),
    )
    drawArc(
      color = color.copy(alpha = 0.35f),
      startAngle = 180f,
      sweepAngle = 70f,
      useCenter = false,
      style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round),
    )
  }
}

private fun formatElapsedTime(millis: Long): String {
  val totalSeconds = millis / 1000L
  val hours = totalSeconds / 3600L
  val minutes = (totalSeconds % 3600L) / 60L
  val seconds = totalSeconds % 60L
  return if (hours > 0) {
    String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
  } else {
    String.format(Locale.US, "%02d:%02d", minutes, seconds)
  }
}
