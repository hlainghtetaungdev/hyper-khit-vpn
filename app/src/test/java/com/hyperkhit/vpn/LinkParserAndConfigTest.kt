package com.hyperkhit.vpn

import com.google.gson.JsonParser
import com.hyperkhit.vpn.bridge.AndroidBridge
import com.hyperkhit.vpn.bridge.WebBridgeConfigParser
import com.hyperkhit.vpn.model.AppSettings
import com.hyperkhit.vpn.model.DiagnosticCheckItem
import com.hyperkhit.vpn.model.DiagnosticStatus
import com.hyperkhit.vpn.model.PingStatus
import com.hyperkhit.vpn.model.ServerCategory
import com.hyperkhit.vpn.model.VpnProtocol
import com.hyperkhit.vpn.network.DiagnosticsRepository
import com.hyperkhit.vpn.network.EncryptedApiDecoder
import com.hyperkhit.vpn.network.SubscriptionRepository
import com.hyperkhit.vpn.parser.LinkParser
import com.hyperkhit.vpn.parser.MecServerParser
import com.hyperkhit.vpn.ssh.PayloadFormatter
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

  @Test
  fun `mec parser parses single object and js array with sequential server names`() {
    val singleJson =
      """
      {
        "host": "hxi.knlvpn.com",
        "port": 80,
        "username": "kkuu",
        "password": "3333",
        "protocol": "ssh",
        "payload": "PUT [host_port] [protocol][crlf]Host: www.mectel.com.mm[crlf][crlf]"
      }
      """
        .trimIndent()

    val singleParsed = MecServerParser.parseMecContent(singleJson)
    assertEquals(1, singleParsed.size)
    val s1 = singleParsed[0]
    assertEquals("Server 1", s1.name)
    assertEquals(VpnProtocol.SSH, s1.protocol)
    assertEquals(ServerCategory.MEC, s1.category)
    assertEquals("hxi.knlvpn.com", s1.address)
    assertEquals(80, s1.port)
    assertEquals("kkuu", s1.userId)
    assertEquals("3333", s1.password)
    assertEquals("PUT [host_port] [protocol][crlf]Host: www.mectel.com.mm[crlf][crlf]", s1.payload)

    val jsPayload =
      """
      // MEC SSH nodes config
      const servers = [
        {
          "host": "hxi.knlvpn.com",
          "port": 80,
          "username": "kkuu",
          "password": "3333",
          "protocol": "ssh",
          "payload": "PUT [host_port] [protocol][crlf]Host: www.mectel.com.mm[crlf][crlf]"
        },
        {
          "host": "hx2.knlvpn.com",
          "port": 80,
          "username": "user2",
          "password": "4444",
          "protocol": "ssh",
          "payload": "GET / HTTP/1.1[crlf]Host: www.mectel.com.mm[crlf][crlf]"
        }
      ];
      export default servers;
      """
        .trimIndent()

    val jsParsed = MecServerParser.parseMecContent(jsPayload)
    assertEquals(2, jsParsed.size)
    assertEquals("Server 1", jsParsed[0].name)
    assertEquals("Server 2", jsParsed[1].name)
    assertTrue(jsParsed.all { it.category == ServerCategory.MEC && it.protocol == VpnProtocol.SSH })
  }

  @Test
  fun `payload formatter replaces host_port protocol and crlf tokens`() {
    val template = "PUT [host_port] [protocol][crlf]Host: www.mectel.com.mm[crlf][crlf]"
    val formatted = PayloadFormatter.format(template, "hxi.knlvpn.com", 80)
    assertEquals("PUT hxi.knlvpn.com:80 HTTP/1.1\r\nHost: www.mectel.com.mm\r\n\r\n", formatted)
  }

  @Test
  fun `xray config builder routes ssh profile through local socks5 and tcp dns`() {
    val mecProfile =
      MecServerParser.parseMecContent(
          """{"host":"hxi.knlvpn.com","port":80,"username":"kkuu","password":"3333","protocol":"ssh","payload":"PUT [host_port] [protocol][crlf]Host: www.mectel.com.mm[crlf][crlf]"}"""
        )
        .first()

    val configJson =
      XrayConfigBuilder.buildConfigJson(
        profile = mecProfile,
        dnsServers = listOf("1.1.1.1", "8.8.8.8"),
        localSocksPort = 12345,
      )
    val parsed = JsonParser.parseString(configJson).asJsonObject
    val dnsServers = parsed.getAsJsonObject("dns").getAsJsonArray("servers")
    assertEquals("tcp://1.1.1.1", dnsServers[0].asString)
    assertEquals("tcp://8.8.8.8", dnsServers[1].asString)

    val outbound = parsed.getAsJsonArray("outbounds")[0].asJsonObject
    assertEquals("socks", outbound.get("protocol").asString)
    val serverObj =
      outbound.getAsJsonObject("settings").getAsJsonArray("servers")[0].asJsonObject
    assertEquals("127.0.0.1", serverObj.get("address").asString)
    assertEquals(12345, serverObj.get("port").asInt)
  }

  @Test
  fun `computeVisibleProfiles isolates All SIM and WiFi from MEC category`() {
    val allSimNode =
      LinkParser.parse(
          "vless://aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee@sg1.example.com:443?type=ws#SG-01"
        )
        .getOrThrow()
    val mecNode =
      MecServerParser.parseMecContent(
          """{"host":"hxi.knlvpn.com","port":80,"username":"kkuu","password":"3333","protocol":"ssh","payload":"PUT [host_port] [protocol][crlf]Host: www.mectel.com.mm[crlf][crlf]"}"""
        )
        .first()

    val all = listOf(allSimNode, mecNode)
    val simVisible =
      MainViewModel.computeVisibleProfiles(
        profiles = all,
        selectedCategory = ServerCategory.ALL_SIM_WIFI,
        searchQuery = "",
        selectedCountry = null,
        sortByFastestPing = false,
        pingMap = emptyMap(),
      )
    assertEquals(listOf(allSimNode.id), simVisible.map { it.id })

    val mecVisible =
      MainViewModel.computeVisibleProfiles(
        profiles = all,
        selectedCategory = ServerCategory.MEC,
        searchQuery = "",
        selectedCountry = "Singapore",
        sortByFastestPing = false,
        pingMap = emptyMap(),
      )
    assertEquals(listOf(mecNode.id), mecVisible.map { it.id })
  }

  @Test
  fun `main subscription api url and 15 min interval are configured and parser supports comma separated and wrapped objects`() {
    assertEquals(
      "https://api.hlainghtetaung.com/vpn-key/api.php",
      SubscriptionRepository.API_URL,
    )
    assertEquals(900_000L, SubscriptionRepository.AUTO_UPDATE_INTERVAL_MS)
    assertEquals("hsuhsumyat", SubscriptionRepository.API_SECRET_KEY)

    val plainSubs =
      """
      vless://aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee@sg1.example.com:443?type=ws&security=tls#SG-01
      ss://YWVzLTI1Ni1nY206cGFzc3dvcmQ=@jp1.example.com:8388#JP-SS
      """
        .trimIndent()
    val bundle1 = SubscriptionRepository.parseSubscriptionToBundle(plainSubs)
    val bundle2 = SubscriptionRepository.parseSubscriptionToBundle(plainSubs)
    assertEquals(2, bundle1.servers.size)
    assertEquals(bundle1.servers.map { it.id }, bundle2.servers.map { it.id })
    assertEquals(VpnProtocol.VLESS, bundle1.servers[0].protocol)
    assertEquals(VpnProtocol.SHADOWSOCKS, bundle1.servers[1].protocol)
    val decodedJsonObj = JsonParser.parseString(bundle1.decodedJson).asJsonObject
    assertEquals(2, decodedJsonObj.getAsJsonArray("servers").size())

    val commaSeparated =
      """
      {"host":"h1.example.com","port":80,"username":"u1","password":"p1","protocol":"ssh","payload":"PUT [host_port] [protocol][crlf][crlf]"},
      {"host":"h2.example.com","port":80,"username":"u2","password":"p2","protocol":"ssh","payload":"PUT [host_port] [protocol][crlf][crlf]"}
      """
        .trimIndent()
    val commaParsed = MecServerParser.parseMecContent(commaSeparated)
    assertEquals(2, commaParsed.size)
    assertEquals(listOf("Server 1", "Server 2"), commaParsed.map { it.name })

    val wrappedMap =
      """
      export default {
        "ssh": {
          "host": "h3.example.com",
          "port": 80,
          "username": "u3",
          "password": "p3",
          "protocol": "ssh",
          "payload": "PUT [host_port] [protocol][crlf][crlf]"
        }
      };
      """
        .trimIndent()
    val wrappedParsed = MecServerParser.parseMecContent(wrappedMap)
    assertEquals(1, wrappedParsed.size)
    assertEquals("Server 1", wrappedParsed[0].name)
    assertEquals("h3.example.com", wrappedParsed[0].address)
  }

  @Test
  fun `web bridge config parser parses vless json vmess ss and ssh payload configs`() {
    val vlessJson =
      """
      {
        "id": "sg_node_1",
        "name": "Singapore 01",
        "protocol": "vless",
        "raw_uri": "vless://aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee@sg.example.com:443?type=ws&security=tls#SG-01"
      }
      """
        .trimIndent()
    val vlessProfile = WebBridgeConfigParser.parse(vlessJson).getOrThrow()
    assertEquals(VpnProtocol.VLESS, vlessProfile.protocol)
    assertEquals("sg_node_1", vlessProfile.id)
    assertEquals("Singapore 01", vlessProfile.name)
    assertEquals("sg.example.com", vlessProfile.address)

    val sshJson =
      """
      {
        "id": "mec_1",
        "name": "Server 1",
        "host": "hxi.knlvpn.com",
        "port": 80,
        "username": "kkuu",
        "password": "3333",
        "protocol": "ssh",
        "payload": "PUT [host_port] [protocol][crlf]Host: www.mectel.com.mm[crlf][crlf]"
      }
      """
        .trimIndent()
    val sshProfile = WebBridgeConfigParser.parse(sshJson).getOrThrow()
    assertEquals(VpnProtocol.SSH, sshProfile.protocol)
    assertEquals(ServerCategory.MEC, sshProfile.category)
    assertEquals("Server 1", sshProfile.name)
    assertEquals("hxi.knlvpn.com", sshProfile.address)
    assertEquals(80, sshProfile.port)
    assertEquals("kkuu", sshProfile.userId)
    assertEquals("3333", sshProfile.password)

    val structuredVless =
      """
      {
        "name": "Tokyo Direct",
        "protocol": "vless",
        "address": "jp.example.com",
        "port": 443,
        "userId": "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee",
        "network": "ws",
        "tls": "tls",
        "path": "/ws"
      }
      """
        .trimIndent()
    val structuredProfile = WebBridgeConfigParser.parse(structuredVless).getOrThrow()
    assertEquals(VpnProtocol.VLESS, structuredProfile.protocol)
    assertEquals("Tokyo Direct", structuredProfile.name)
    assertEquals("tls", structuredProfile.transportSecurity)

    assertTrue(WebBridgeConfigParser.parse("").isFailure)
    assertTrue(WebBridgeConfigParser.parse("""{"protocol":"unknown"}""").isFailure)
  }

  @Test
  fun `android bridge validates external urls and triggers callbacks cleanly`() {
    var connectedHost: String? = null
    var connectError: String? = null
    var disconnected = false
    var openedUrl: String? = null
    var pingPayload: String? = null

    val bridge =
      AndroidBridge(
        onConnectRequested = { connectedHost = it.address },
        onConnectError = { connectError = it },
        onDisconnectRequested = { disconnected = true },
        onGetVpnStatus = { "CONNECTED" },
        onOpenExternalUrl = { openedUrl = it },
        onPingServersRequested = { pingPayload = it },
      )

    bridge.connectVpn(
      """{"host":"hxi.knlvpn.com","port":80,"username":"kkuu","password":"3333","protocol":"ssh","payload":"PUT [host_port] [protocol][crlf][crlf]"}"""
    )
    assertEquals("hxi.knlvpn.com", connectedHost)
    assertEquals("CONNECTED", bridge.getVpnStatus())

    bridge.connectVpn("{bad")
    assertTrue(!connectError.isNullOrBlank())

    bridge.disconnectVpn()
    assertTrue(disconnected)

    bridge.openExternalUrl("https://t.me/hyperkhit")
    assertEquals("https://t.me/hyperkhit", openedUrl)

    // Unsafe schemes must be rejected
    openedUrl = null
    bridge.openExternalUrl("javascript:alert(1)")
    bridge.openExternalUrl("file:///etc/passwd")
    assertEquals(null, openedUrl)

    val pingInput =
      """
      [
        {"id":"101","raw_uri":"vless://aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee@sg1.example.com:443?type=ws#SG"},
        {"id":"202","host":"hxi.knlvpn.com","port":80}
      ]
      """
        .trimIndent()
    bridge.pingServers(pingInput)
    assertEquals(pingInput, pingPayload)

    val targets = WebBridgeConfigParser.parsePingTargets(pingInput)
    assertEquals(2, targets.size)
    assertEquals("101", targets[0].id)
    assertEquals("sg1.example.com", targets[0].host)
    assertEquals(443, targets[0].port)
    assertEquals("202", targets[1].id)
    assertEquals("hxi.knlvpn.com", targets[1].host)
    assertEquals(80, targets[1].port)
  }

  @Test
  fun `encrypted api decoder decrypts base64 xor payload with hsuhsumyat into notifications and servers`() {
    val plainJson =
      """
      {
        "notification": {
          "title": "System Update",
          "message": "Server အသစ်များထည့်သွင်းပြီးပါပြီ",
          "action_url": "https://t.me/hyperkhit",
          "is_active": 1
        },
        "servers": [
          {
            "id": 101,
            "name": "SG VIP 01",
            "protocol": "vless",
            "country": "Singapore",
            "raw_uri": "vless://aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee@sg1.example.com:443?type=ws&security=tls#SG-VIP"
          },
          {
            "id": 202,
            "name": "MEC Tunnel 1",
            "protocol": "ssh",
            "country": "MEC",
            "host": "hxi.knlvpn.com",
            "port": 80,
            "username": "kkuu",
            "password": "3333",
            "payload": "PUT [host_port] [protocol][crlf]Host: www.mectel.com.mm[crlf][crlf]"
          }
        ]
      }
      """
        .trimIndent()

    val plainBytes = plainJson.toByteArray(StandardCharsets.UTF_8)
    val keyBytes = "hsuhsumyat".toByteArray(StandardCharsets.UTF_8)
    val cipherBytes = ByteArray(plainBytes.size)
    for (i in plainBytes.indices) {
      cipherBytes[i] = ((plainBytes[i].toInt() and 0xFF) xor (keyBytes[i % keyBytes.size].toInt() and 0xFF)).toByte()
    }
    val payloadB64 = Base64.getEncoder().encodeToString(cipherBytes)
    val envelope = """{"v":1,"payload":"$payloadB64"}"""

    val bundle = EncryptedApiDecoder.decodeEnvelope(envelope).getOrThrow()
    assertEquals("System Update", bundle.notification?.title)
    assertEquals("Server အသစ်များထည့်သွင်းပြီးပါပြီ", bundle.notification?.message)
    assertEquals("https://t.me/hyperkhit", bundle.notification?.actionUrl)
    assertTrue(bundle.notification?.isActive == true)

    assertEquals(2, bundle.servers.size)
    assertEquals("101", bundle.servers[0].id)
    assertEquals(VpnProtocol.VLESS, bundle.servers[0].protocol)
    assertEquals(ServerCategory.ALL_SIM_WIFI, bundle.servers[0].category)

    assertEquals("202", bundle.servers[1].id)
    assertEquals(VpnProtocol.SSH, bundle.servers[1].protocol)
    assertEquals(ServerCategory.MEC, bundle.servers[1].category)
    assertEquals("hxi.knlvpn.com", bundle.servers[1].address)
    assertEquals("3333", bundle.servers[1].password)
  }

  @Test
  fun `android bridge validates split tunneling packages and custom or adguard dns configs`() {
    var splitEnabled = false
    var splitPackages = emptySet<String>()
    var savedPreset: com.hyperkhit.vpn.model.DnsPreset? = null
    var savedPrimary = ""
    var savedSecondary = ""
    var dnsError: String? = null
    var appsRequested = false

    val sampleSettings =
      AppSettings(
        splitTunnelingEnabled = true,
        bypassedPackages = setOf("com.kbzbank.kbzpay", "mm.com.wavemoney.wavepay"),
        dnsPreset = com.hyperkhit.vpn.model.DnsPreset.ADGUARD,
      )

    val bridge =
      AndroidBridge(
        onConnectRequested = {},
        onConnectError = {},
        onDisconnectRequested = {},
        onGetVpnStatus = { "DISCONNECTED" },
        onOpenExternalUrl = {},
        onGetNetworkSettingsJson = { AndroidBridge.serializeNetworkSettings(sampleSettings) },
        onRequestInstalledApps = { appsRequested = true },
        onSetSplitTunneling = { enabled, pkgs ->
          splitEnabled = enabled
          splitPackages = pkgs
        },
        onSetDnsConfig = { preset, primary, secondary ->
          savedPreset = preset
          savedPrimary = primary
          savedSecondary = secondary
        },
        onDnsValidationError = { dnsError = it },
      )

    val settingsObj = JsonParser.parseString(bridge.getNetworkSettings()).asJsonObject
    assertTrue(settingsObj.get("splitTunnelingEnabled").asBoolean)
    assertEquals("ADGUARD", settingsObj.get("dnsPreset").asString)
    assertEquals("94.140.14.14", settingsObj.getAsJsonArray("effectiveDnsServers")[0].asString)

    bridge.requestInstalledApps()
    assertTrue(appsRequested)

    bridge.setSplitTunnelingConfig(
      true,
      """["com.kbzbank.kbzpay","bad package!","mm.com.wavemoney.wavepay",""]""",
    )
    assertTrue(splitEnabled)
    assertEquals(setOf("com.kbzbank.kbzpay", "mm.com.wavemoney.wavepay"), splitPackages)

    assertTrue(bridge.setDnsConfig("ADGUARD", "", ""))
    assertEquals(com.hyperkhit.vpn.model.DnsPreset.ADGUARD, savedPreset)

    assertFalse(bridge.setDnsConfig("CUSTOM", "999.999.1.1", "8.8.8.8"))
    assertTrue(!dnsError.isNullOrBlank())

    assertTrue(bridge.setDnsConfig("CUSTOM", "94.140.14.14", "1.1.1.1"))
    assertEquals(com.hyperkhit.vpn.model.DnsPreset.CUSTOM, savedPreset)
    assertEquals("94.140.14.14", savedPrimary)
    assertEquals("1.1.1.1", savedSecondary)

    val sshProfile =
      MecServerParser.parseMecContent(
          """{"host":"hxi.knlvpn.com","port":80,"username":"kkuu","password":"3333","protocol":"ssh","payload":"PUT [host_port] [protocol][crlf][crlf]"}"""
        )
        .first()
    val xraySshJson =
      XrayConfigBuilder.buildConfigJson(
        profile = sshProfile,
        dnsServers = sampleSettings.effectiveDnsServers,
        localSocksPort = 10809,
      )
    val xraySshParsed = JsonParser.parseString(xraySshJson).asJsonObject
    val dnsServers = xraySshParsed.getAsJsonObject("dns").getAsJsonArray("servers")
    assertEquals("tcp://94.140.14.14", dnsServers[0].asString)
    assertEquals("tcp://94.140.15.15", dnsServers[1].asString)
  }

  @Test
  fun `mec url constant parses 3 ssh objects sequentially and merges with main subscription`() {
    assertEquals(
      "https://raw.githubusercontent.com/hlainghtetaungdev/mec/refs/heads/main/ssh.js",
      SubscriptionRepository.MEC_API_URL,
    )

    val threeMecPayload =
      """
      {
        "host": "hxi.knlvpn.com",
        "port": 80,
        "username": "kkuu",
        "password": "3333",
        "protocol": "ssh",
        "payload": "PUT [host_port] [protocol][crlf]Host: www.mectel.com.mm[crlf][crlf]"
      },
      {
        "host": "hx2.knlvpn.com",
        "port": 80,
        "username": "user2",
        "password": "4444",
        "protocol": "ssh",
        "payload": "PUT [host_port] [protocol][crlf]Host: www.mectel.com.mm[crlf][crlf]"
      },
      {
        "host": "hx3.knlvpn.com",
        "port": 80,
        "username": "user3",
        "password": "5555",
        "protocol": "ssh",
        "payload": "GET / HTTP/1.1[crlf]Host: www.mectel.com.mm[crlf][crlf]"
      }
      """
        .trimIndent()

    val mecList = SubscriptionRepository.parseMecSubscription(threeMecPayload)
    assertEquals(3, mecList.size)
    assertEquals(listOf("Server 1", "Server 2", "Server 3"), mecList.map { it.name })
    assertTrue(mecList.all { it.safeCategory == ServerCategory.MEC && it.protocol == VpnProtocol.SSH })

    val mainSubs =
      SubscriptionRepository.parseSubscriptionToBundle(
        "vless://aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee@sg1.example.com:443?type=ws#SG-01"
      )
    val merged =
      SubscriptionRepository.mergeMainAndMecResults(
        Result.success(mainSubs),
        Result.success(mecList),
      )
    assertEquals(4, merged.servers.size)
    assertEquals(1, merged.servers.count { it.safeCategory == ServerCategory.ALL_SIM_WIFI })
    assertEquals(3, merged.servers.count { it.safeCategory == ServerCategory.MEC })

    val mergedObj = JsonParser.parseString(merged.decodedJson).asJsonObject
    assertEquals(4, mergedObj.getAsJsonArray("servers").size())
  }

  @Test
  fun `android bridge forwards auto reconnect kill switch ip check and diagnostics`() {
    var autoRec: Boolean? = null
    var killSw: Boolean? = null
    var ipChecked = false
    var diagRan = false

    val settings = AppSettings(autoReconnect = true, killSwitchEnabled = true)
    val bridge =
      AndroidBridge(
        onConnectRequested = {},
        onConnectError = {},
        onDisconnectRequested = {},
        onGetVpnStatus = { "DISCONNECTED" },
        onOpenExternalUrl = {},
        onGetNetworkSettingsJson = { AndroidBridge.serializeNetworkSettings(settings) },
        onSetAutoReconnect = { autoRec = it },
        onSetKillSwitch = { killSw = it },
        onCheckTunnelIp = { ipChecked = true },
        onRunDiagnostics = { diagRan = true },
      )

    val json = JsonParser.parseString(bridge.getNetworkSettings()).asJsonObject
    assertTrue(json.get("autoReconnectEnabled").asBoolean)
    assertTrue(json.get("killSwitchEnabled").asBoolean)

    bridge.setAutoReconnect(true)
    bridge.setKillSwitch(false)
    bridge.checkTunnelIp()
    bridge.runDiagnostics()

    assertEquals(true, autoRec)
    assertEquals(false, killSw)
    assertTrue(ipChecked)
    assertTrue(diagRan)
  }
}
