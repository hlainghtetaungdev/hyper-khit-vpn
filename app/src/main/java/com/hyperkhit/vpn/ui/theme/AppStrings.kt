package com.hyperkhit.vpn.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import com.hyperkhit.vpn.model.AppLanguage

@Immutable
data class LocalizedUiStrings(
  val navHome: String,
  val navServers: String,
  val navSettings: String,
  val brandSubtitle: String,
  val yourConnectionIs: String,
  val statusUnprotected: String,
  val statusProtected: String,
  val statusConnecting: String,
  val statusDisconnecting: String,
  val statusFindingFastest: String,
  val statusError: String,
  val actionConnect: String,
  val actionDisconnect: String,
  val actionConnecting: String,
  val actionDisconnecting: String,
  val actionRetry: String,
  val tapToConnect: String,
  val tapToDisconnect: String,
  val selectedServer: String,
  val downloadLabel: String,
  val uploadLabel: String,
  val smartConnectTitle: String,
  val smartConnectSubtitle: String,
  val serversTitle: String,
  val searchServersHint: String,
  val allServersChip: String,
  val favoritesChip: String,
  val fastestServerTitle: String,
  val fastestServerSubtitle: String,
  val availableLocations: String,
  val settingsTitle: String,
  val sectionConnection: String,
  val connectionSettings: String,
  val dnsLabel: String,
  val splitTunneling: String,
  val killSwitch: String,
  val sectionApp: String,
  val themeLabel: String,
  val languageLabel: String,
  val notificationsLabel: String,
  val checkForUpdate: String,
  val sectionAbout: String,
  val aboutLabel: String,
  val privacyPolicyLabel: String,
)

private val EnglishStrings =
  LocalizedUiStrings(
    navHome = "Home",
    navServers = "Servers",
    navSettings = "Settings",
    brandSubtitle = "VPN SERVICE",
    yourConnectionIs = "Your connection is",
    statusUnprotected = "Unprotected",
    statusProtected = "Protected",
    statusConnecting = "Connecting…",
    statusDisconnecting = "Disconnecting…",
    statusFindingFastest = "Finding Fastest…",
    statusError = "Connection Error",
    actionConnect = "Connect",
    actionDisconnect = "Disconnect",
    actionConnecting = "Connecting…",
    actionDisconnecting = "Closing…",
    actionRetry = "Retry",
    tapToConnect = "Tap to connect",
    tapToDisconnect = "Tap to disconnect",
    selectedServer = "Selected Server",
    downloadLabel = "Download",
    uploadLabel = "Upload",
    smartConnectTitle = "Smart Connect",
    smartConnectSubtitle = "Automatically select the best server",
    serversTitle = "Servers",
    searchServersHint = "Search country or server...",
    allServersChip = "All Servers",
    favoritesChip = "Favorites",
    fastestServerTitle = "Fastest Server",
    fastestServerSubtitle = "Automatically recommended",
    availableLocations = "Available Locations",
    settingsTitle = "Settings",
    sectionConnection = "Connection",
    connectionSettings = "Connection Settings",
    dnsLabel = "DNS",
    splitTunneling = "Split Tunneling",
    killSwitch = "Kill Switch",
    sectionApp = "App",
    themeLabel = "Theme",
    languageLabel = "Language",
    notificationsLabel = "Notifications",
    checkForUpdate = "Check for Update",
    sectionAbout = "About",
    aboutLabel = "About",
    privacyPolicyLabel = "Privacy Policy",
  )

private val MyanmarStrings =
  LocalizedUiStrings(
    navHome = "ပင်မ",
    navServers = "ဆာဗာများ",
    navSettings = "ဆက်တင်",
    brandSubtitle = "VPN SERVICE",
    yourConnectionIs = "သင်၏ချိတ်ဆက်မှုမှာ",
    statusUnprotected = "အကာအကွယ်မဲ့",
    statusProtected = "လုံခြုံစွာချိတ်ဆက်ပြီး",
    statusConnecting = "ချိတ်ဆက်နေသည်…",
    statusDisconnecting = "ပိတ်သိမ်းနေသည်…",
    statusFindingFastest = "အမြန်ဆုံးရှာနေသည်…",
    statusError = "ချိတ်ဆက်မှုမအောင်မြင်ပါ",
    actionConnect = "ချိတ်ဆက်မည်",
    actionDisconnect = "ဖြတ်တောက်မည်",
    actionConnecting = "ချိတ်ဆက်နေ…",
    actionDisconnecting = "ပိတ်နေသည်…",
    actionRetry = "ထပ်စမ်းမည်",
    tapToConnect = "ချိတ်ဆက်ရန် နှိပ်ပါ",
    tapToDisconnect = "ဖြတ်တောက်ရန် နှိပ်ပါ",
    selectedServer = "ရွေးချယ်ထားသော ဆာဗာ",
    downloadLabel = "ဒေါင်းလုဒ်",
    uploadLabel = "အပ်လုဒ်",
    smartConnectTitle = "Smart Connect",
    smartConnectSubtitle = "အကောင်းဆုံးဆာဗာကို အလိုအလျောက်ရွေးမည်",
    serversTitle = "ဆာဗာများ",
    searchServersHint = "နိုင်ငံ သို့မဟုတ် ဆာဗာရှာပါ...",
    allServersChip = "ဆာဗာအားလုံး",
    favoritesChip = "အနှစ်သက်ဆုံး",
    fastestServerTitle = "အမြန်ဆုံးဆာဗာ",
    fastestServerSubtitle = "အလိုအလျောက်အကြံပြုထားသည်",
    availableLocations = "ရရှိနိုင်သောတည်နေရာများ",
    settingsTitle = "ဆက်တင်",
    sectionConnection = "ချိတ်ဆက်မှု",
    connectionSettings = "ချိတ်ဆက်မှုဆက်တင်များ",
    dnsLabel = "DNS",
    splitTunneling = "Split Tunneling",
    killSwitch = "Kill Switch",
    sectionApp = "အက်ပ်",
    themeLabel = "အသွင်အပြင်",
    languageLabel = "ဘာသာစကား",
    notificationsLabel = "အသိပေးချက်များ",
    checkForUpdate = "အပ်ဒိတ်စစ်ဆေးမည်",
    sectionAbout = "အကြောင်းအရာ",
    aboutLabel = "အက်ပ်အကြောင်း",
    privacyPolicyLabel = "ကိုယ်ရေးအချက်အလက်မူဝါဒ",
  )

val LocalAppStrings = staticCompositionLocalOf { EnglishStrings }

object AppLocaleStrings {
  val current: LocalizedUiStrings
    @Composable @ReadOnlyComposable get() = LocalAppStrings.current
}

@Composable
fun ProvideAppLocaleStrings(
  language: AppLanguage,
  content: @Composable () -> Unit,
) {
  val strings = if (language == AppLanguage.MYANMAR) MyanmarStrings else EnglishStrings
  CompositionLocalProvider(LocalAppStrings provides strings, content = content)
}
