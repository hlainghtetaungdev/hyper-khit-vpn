package com.hyperkhit.vpn

import com.google.gson.JsonParser
import com.hyperkhit.vpn.model.AppSettings
import com.hyperkhit.vpn.model.DiagnosticCheckItem
import com.hyperkhit.vpn.model.DiagnosticStatus
import com.hyperkhit.vpn.model.PingStatus
import com.hyperkhit.vpn.model.VpnProtocol
import com.hyperkhit.vpn.network.DiagnosticsRepository
import com.hyperkhit.vpn.network.SubscriptionRepository
import com.hyperkhit.vpn.parser.LinkParser
import com.hyperkhit.vpn.ui.MainViewModel
import com.hyperkhit.vpn.util.LocationFlagResolver
import com.hyperkhit.vpn.util.TrafficFormatter
import com.hyperkhit.vpn.vpn.HyperKhitVpnService
import com.hyperkhit.vpn.xray.XrayConfigBuilder
import java.nio.charset.StandardCharsets
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkParserAndConfigTest {

  @Test
  fun `parse valid vmess link`() {
    val json =
      """{"v":"2","ps":"Singapore SG-1","add":"sg1.example.com","port":"443","id":"11111111-2222-3333-4444-555555555555","aid":"0","scy":"auto","net":"ws","type":"none","host":"cdn.example.com","path":"/ws","tls":"tls","sni":"cdn.example.com"}"""
    val encoded =
      Base64.getEncoder().encodeToString(json.toByteArray(StandardCharsets.UTF_8))
    val result = LinkParser.parse("vmess://$encoded")

    assertTrue(result.isSuccess)
    val profile = result.getOrThrow()
    assertEquals(VpnProtocol.VMESS, profile.protocol)
    assertEquals("Singapore SG-1", profile.name)
    assertEquals("sg1.example.com", profile.address)
    assertEquals(443, profile.port)
    assertEquals("ws", profile.network)
    assertEquals("tls", profile.transportSecurity)
    assertEquals("/ws", profile.path)
  }

  @Test
  fun `parse valid vless reality link`() {
    val link =
      "vless://aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee@198.51.100.10:443?type=tcp&security=reality&sni=www.microsoft.com&fp=chrome&pbk=publicKey123&sid=abcd&flow=xtls-rprx-vision#Tokyo%20Reality"
    val result = LinkParser.parse(link)

    assertTrue(result.isSuccess)
    val profile = result.getOrThrow()
    assertEquals(VpnProtocol.VLESS, profile.protocol)
    assertEquals("Tokyo Reality", profile.name)
    assertEquals("198.51.100.10", profile.address)
    assertEquals(443, profile.port)
    assertEquals("reality", profile.transportSecurity)
    assertEquals("xtls-rprx-vision", profile.flow)
    assertEquals("publicKey123", profile.publicKey)
  }

  @Test
  fun `parse valid trojan link and build xray config`() {
    val link =
      "trojan://superSecretPass@sg-trojan.example.com:443?type=ws&security=tls&sni=cdn.example.com&path=/tr#Singapore%20Trojan"
    val result = LinkParser.parse(link)

    assertTrue(result.isSuccess)
    val profile = result.getOrThrow()
    assertEquals(VpnProtocol.TROJAN, profile.protocol)
    assertEquals("Singapore Trojan", profile.name)
    assertEquals("sg-trojan.example.com", profile.address)
    assertEquals(443, profile.port)
    assertEquals("superSecretPass", profile.userId)
    assertEquals("tls", profile.transportSecurity)

    val parsed = JsonParser.parseString(XrayConfigBuilder.buildConfigJson(profile)).asJsonObject
    val outbound = parsed.getAsJsonArray("outbounds")[0].asJsonObject
    assertEquals("trojan", outbound.get("protocol").asString)
  }

  @Test
  fun `parse sip002 shadowsocks link`() {
    val creds =
      Base64.getUrlEncoder()
        .withoutPadding()
        .encodeToString("aes-256-gcm:mySecretPass".toByteArray(StandardCharsets.UTF_8))
    val link = "ss://$creds@203.0.113.5:8388#Japan%20SS"
    val result = LinkParser.parse(link)

    assertTrue(result.isSuccess)
    val profile = result.getOrThrow()
    assertEquals(VpnProtocol.SHADOWSOCKS, profile.protocol)
    assertEquals("Japan SS", profile.name)
    assertEquals("203.0.113.5", profile.address)
    assertEquals(8388, profile.port)
    assertEquals("aes-256-gcm", profile.security)
    assertEquals("mySecretPass", profile.userId)
  }

  @Test
  fun `parse legacy shadowsocks link`() {
    val payload =
      Base64.getEncoder()
        .encodeToString("chacha20-ietf-poly1305:p@ssword!@ss.example.net:9001".toByteArray(StandardCharsets.UTF_8))
    val link = "ss://$payload#LegacyNode"
    val result = LinkParser.parse(link)

    assertTrue(result.isSuccess)
    val profile = result.getOrThrow()
    assertEquals(VpnProtocol.SHADOWSOCKS, profile.protocol)
    assertEquals("LegacyNode", profile.name)
    assertEquals("ss.example.net", profile.address)
    assertEquals(9001, profile.port)
    assertEquals("chacha20-ietf-poly1305", profile.security)
    assertEquals("p@ssword!", profile.userId)
  }

  @Test
  fun `reject malformed and unsupported links`() {
    assertTrue(LinkParser.parse("").isFailure)
    assertTrue(LinkParser.parse("http://example.com").isFailure)
    assertTrue(LinkParser.parse("vmess://not_valid_json_or_b64").isFailure)
    assertTrue(LinkParser.parse("vless://missingport@example.com").isFailure)
    assertTrue(LinkParser.parse("ss://invalid").isFailure)
  }

  @Test
  fun `xray config builder generates valid tun outbound custom dns and stats policy json`() {
    val link =
      "vless://aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee@198.51.100.10:443?type=ws&security=tls&sni=cdn.test&host=cdn.test&path=/ray#WSNode"
    val profile = LinkParser.parse(link).getOrThrow()
    val configJson = XrayConfigBuilder.buildConfigJson(profile, listOf("9.9.9.9", "149.112.112.112"))

    val parsed = JsonParser.parseString(configJson).asJsonObject
    assertTrue(parsed.has("inbounds"))
    assertTrue(parsed.has("outbounds"))
    assertTrue(parsed.has("routing"))
    assertTrue(parsed.has("stats"))
    assertTrue(parsed.has("policy"))
    assertTrue(parsed.has("dns"))

    val dnsServers = parsed.getAsJsonObject("dns").getAsJsonArray("servers")
    assertEquals("9.9.9.9", dnsServers[0].asString)
    assertEquals("149.112.112.112", dnsServers[1].asString)

    val systemPolicy =
      parsed.getAsJsonObject("policy").getAsJsonObject("system")
    assertTrue(systemPolicy.get("statsOutboundUplink").asBoolean)
    assertTrue(systemPolicy.get("statsOutboundDownlink").asBoolean)

    val firstInbound = parsed.getAsJsonArray("inbounds")[0].asJsonObject
    assertEquals("tun", firstInbound.get("protocol").asString)
    val firstOutbound = parsed.getAsJsonArray("outbounds")[0].asJsonObject
    assertEquals("vless", firstOutbound.get("protocol").asString)

    // Invalid DNS entries must safely fall back to defaults
    val sanitizedFallback = XrayConfigBuilder.sanitizeDnsServers(listOf("not-an-ip", "999.1.2.3"))
    assertEquals(XrayConfigBuilder.DEFAULT_DNS_SERVERS, sanitizedFallback)
  }

  @Test
  fun `ipv4 validation accepts valid dns and rejects invalid input`() {
    assertTrue(AppSettings.isValidDnsIp("1.1.1.1"))
    assertTrue(AppSettings.isValidDnsIp("94.140.14.14"))
    assertFalse(AppSettings.isValidDnsIp("256.1.1.1"))
    assertFalse(AppSettings.isValidDnsIp("dns.google"))
    assertFalse(AppSettings.isValidDnsIp(""))
  }

  @Test
  fun `subscription parser handles plain text and base64 payloads`() {
    val creds =
      Base64.getUrlEncoder()
        .withoutPadding()
        .encodeToString("aes-256-gcm:pass".toByteArray(StandardCharsets.UTF_8))
    val plainPayload =
      """
      # comment line
      vless://aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee@sg.example.com:443?type=ws&security=tls#SG-01
      ss://$creds@jp.example.com:8388#Tokyo-02
      invalid-line
      """
        .trimIndent()

    val fromPlain = SubscriptionRepository.parseSubscriptionContent(plainPayload)
    assertEquals(2, fromPlain.size)
    assertTrue(fromPlain.all { it.isFromSubscription })
    assertEquals("🇸🇬", fromPlain[0].locationFlag)
    assertEquals("Singapore", fromPlain[0].countryName)
    assertEquals("🇯🇵", fromPlain[1].locationFlag)
    assertEquals("Japan", fromPlain[1].countryName)

    val b64Payload =
      Base64.getEncoder().encodeToString(plainPayload.toByteArray(StandardCharsets.UTF_8))
    val fromBase64 = SubscriptionRepository.parseSubscriptionContent(b64Payload)
    assertEquals(2, fromBase64.size)
  }

  @Test
  fun `location flag resolver resolves both flag and country name deterministically`() {
    val thInfo = LocationFlagResolver.resolveLocation("🇹🇭 Bangkok VIP", "th1.example.com")
    assertEquals("🇹🇭", thInfo.flag)
    assertEquals("Thailand", thInfo.countryName)
    // Cached lookup returns identical result
    assertEquals(thInfo, LocationFlagResolver.resolveLocation("🇹🇭 Bangkok VIP", "th1.example.com"))

    val sgInfo = LocationFlagResolver.resolveLocation("Singapore Ultra", "1.2.3.4")
    assertEquals("🇸🇬", sgInfo.flag)
    assertEquals("Singapore", sgInfo.countryName)

    val usInfo = LocationFlagResolver.resolveLocation("Los Angeles Fast", "us-west.host")
    assertEquals("🇺🇸", usInfo.flag)
    assertEquals("United States", usInfo.countryName)

    val deInfo = LocationFlagResolver.resolveLocation("DE-Frankfurt", "1.1.1.1")
    assertEquals("🇩🇪", deInfo.flag)
    assertEquals("Germany", deInfo.countryName)

    val otherInfo = LocationFlagResolver.resolveLocation("Custom Node 99", "1.2.3.4")
    assertEquals("🌐", otherInfo.flag)
    assertEquals("Other", otherInfo.countryName)
  }

  @Test
  fun `traffic stats parser extracts proxy uplink and downlink only`() {
    val raw = "proxy,uplink,1500;proxy,downlink,8200;direct,uplink,99;block,downlink,12;"
    val (up, down) = HyperKhitVpnService.parseTrafficStatsString(raw)
    assertEquals(1500L, up)
    assertEquals(8200L, down)

    val empty = HyperKhitVpnService.parseTrafficStatsString("")
    assertEquals(0L to 0L, empty)
  }

  @Test
  fun `traffic formatter formats speeds and byte totals cleanly`() {
    assertEquals("512 B/s", TrafficFormatter.formatSpeed(512L))
    assertEquals("2.5 KB/s", TrafficFormatter.formatSpeed(2560L))
    assertEquals("1.50 MB/s", TrafficFormatter.formatSpeed(1_572_864L))

    assertEquals("900 B", TrafficFormatter.formatBytes(900L))
    assertEquals("3.0 KB", TrafficFormatter.formatBytes(3072L))
    assertEquals("12.5 MB", TrafficFormatter.formatBytes(13_107_200L))
    assertEquals("1.50 GB", TrafficFormatter.formatBytes(1_610_612_736L))
  }

  @Test
  fun `country filter favorites filter and fastest ping sort work cleanly`() {
    val sgSlow =
      LinkParser.parse(
          "vless://aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee@sg1.example.com:443?type=ws#SG-Slow"
        )
        .getOrThrow()
    val thFast =
      LinkParser.parse(
          "vless://aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee@th1.example.com:443?type=ws#Thailand-Fast"
        )
        .getOrThrow()
    val sgTimeout =
      LinkParser.parse(
          "vless://aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee@sg2.example.com:443?type=ws#SG-Timeout"
        )
        .getOrThrow()

    val all = listOf(sgSlow, thFast, sgTimeout)
    val pingMap =
      mapOf(
        sgSlow.id to PingStatus.Success(145L),
        thFast.id to PingStatus.Success(42L),
        sgTimeout.id to PingStatus.Timeout,
      )

    val filters = MainViewModel.buildCountryFilters(all)
    assertEquals(2, filters.size)
    assertEquals("Singapore", filters[0].countryName)
    assertEquals(2, filters[0].count)
    assertEquals("Thailand", filters[1].countryName)
    assertEquals(1, filters[1].count)

    val sortedAll =
      MainViewModel.computeVisibleProfiles(
        profiles = all,
        searchQuery = "",
        selectedCountry = null,
        favoritesOnly = false,
        favoriteIds = emptySet(),
        sortByFastestPing = true,
        pingMap = pingMap,
      )
    assertEquals(listOf(thFast.id, sgSlow.id, sgTimeout.id), sortedAll.map { it.id })

    val filteredSg =
      MainViewModel.computeVisibleProfiles(
        profiles = all,
        searchQuery = "sg",
        selectedCountry = "Singapore",
        favoritesOnly = false,
        favoriteIds = emptySet(),
        sortByFastestPing = true,
        pingMap = pingMap,
      )
    assertEquals(listOf(sgSlow.id, sgTimeout.id), filteredSg.map { it.id })

    val filteredFavs =
      MainViewModel.computeVisibleProfiles(
        profiles = all,
        searchQuery = "",
        selectedCountry = null,
        favoritesOnly = true,
        favoriteIds = setOf(sgSlow.id),
        sortByFastestPing = true,
        pingMap = pingMap,
      )
    assertEquals(listOf(sgSlow.id), filteredFavs.map { it.id })
  }

  @Test
  fun `diagnostics masking redacts ip and builds clean summary`() {
    assertEquals("203.0.*.*", DiagnosticsRepository.maskIpForSummary("203.0.113.45"))
    val items =
      listOf(
        DiagnosticCheckItem(
          id = "vpn_permission",
          title = "VPN Permission",
          detail = "System VPN profile authorized",
          status = DiagnosticStatus.PASS,
          latencyMs = 15L,
        )
      )
    val summary = DiagnosticsRepository.buildSanitizedSummary(1_700_000_000_000L, items)
    assertTrue(summary.contains("[PASS] VPN Permission [15ms]: System VPN profile authorized"))
  }
}
