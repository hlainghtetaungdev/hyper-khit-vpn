package com.hyperkhit.vpn.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hyperkhit.vpn.R
import com.hyperkhit.vpn.ui.theme.HyperKhitTheme
import com.hyperkhit.vpn.ui.theme.PureWhite

private const val TELEGRAM_CHANNEL_URL = "https://t.me/hyperkhit"
private const val WEBSITE_URL = "https://www.hyperkhit.com"

@Composable
fun PromoWelcomeDialog(
  onDismiss: (dontShowToday: Boolean) -> Unit,
) {
  val uriHandler = LocalUriHandler.current
  var dontShowToday by remember { mutableStateOf(false) }
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary
  val secondaryBlue = MaterialTheme.colorScheme.secondary

  Dialog(
    onDismissRequest = { onDismiss(dontShowToday) },
    properties =
      DialogProperties(
        dismissOnBackPress = true,
        dismissOnClickOutside = false,
        usePlatformDefaultWidth = false,
      ),
  ) {
    Surface(
      modifier =
        Modifier.fillMaxWidth()
          .widthIn(max = 420.dp)
          .padding(horizontal = 20.dp)
          .testTag("promo_welcome_dialog"),
      shape = RoundedCornerShape(28.dp),
      color = colors.cardSurface,
      border = BorderStroke(1.dp, colors.borderSubtle),
      shadowElevation = 10.dp,
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = stringResource(R.string.promo_title),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
          )
          IconButton(
            onClick = { onDismiss(dontShowToday) },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("promo_close_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "Close",
              tint = colors.textSecondary,
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(16.dp),
          color = colors.softAccentBg.copy(alpha = 0.65f),
          border = BorderStroke(1.dp, colors.borderSubtle),
        ) {
          Text(
            text = stringResource(R.string.promo_body),
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
            color = colors.textPrimary,
            modifier = Modifier.padding(14.dp),
          )
        }

        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = { runCatching { uriHandler.openUri(TELEGRAM_CHANNEL_URL) } },
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("promo_telegram_button"),
            shape = RoundedCornerShape(14.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = secondaryBlue,
                contentColor = PureWhite,
              ),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.Send,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = stringResource(R.string.promo_telegram_btn),
              style = MaterialTheme.typography.labelLarge,
            )
          }

          FilledTonalButton(
            onClick = { runCatching { uriHandler.openUri(WEBSITE_URL) } },
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("promo_website_button"),
            shape = RoundedCornerShape(14.dp),
            colors =
              ButtonDefaults.filledTonalButtonColors(
                containerColor = colors.softAccentBg,
                contentColor = primaryBlue,
              ),
          ) {
            Icon(
              imageVector = Icons.Rounded.Language,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = stringResource(R.string.promo_website_btn),
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }

        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .clickable { dontShowToday = !dontShowToday }
              .padding(vertical = 2.dp)
              .testTag("promo_dont_show_row"),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(
            checked = dontShowToday,
            onCheckedChange = { dontShowToday = it },
            colors = CheckboxDefaults.colors(checkedColor = primaryBlue),
          )
          Text(
            text = stringResource(R.string.promo_dont_show_today),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
          )
        }

        TextButton(
          onClick = { onDismiss(dontShowToday) },
          modifier =
            Modifier.align(Alignment.End)
              .heightIn(min = 48.dp)
              .testTag("promo_continue_button"),
        ) {
          Text(
            text = stringResource(R.string.promo_continue_btn),
            style = MaterialTheme.typography.labelLarge,
            color = primaryBlue,
          )
        }
      }
    }
  }
}
