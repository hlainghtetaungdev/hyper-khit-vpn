package com.hyperkhit.vpn.xray

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.model.VpnProtocol

object XrayConfigBuilder {

  private val gson = GsonBuilder().setPrettyPrinting().create()
  val DEFAULT_DNS_SERVERS = listOf("1.1.1.1", "8.8.8.8")

  fun buildConfigJson(
    profile: VpnProfile,
    dnsServers: List<String> = DEFAULT_DNS_SERVERS,
    localSocksPort: Int = 10809,
  ): String {
    val root = JsonObject()
    val sanitizedDns = sanitizeDnsServers(dnsServers)

    // Log
    val logObj = JsonObject().apply { addProperty("loglevel", "warning") }
    root.add("log", logObj)

    // Enable Xray outbound traffic statistics
    root.add("stats", JsonObject())
    root.add(
      "policy",
      JsonObject().apply {
        add(
          "system",
          JsonObject().apply {
            addProperty("statsOutboundUplink", true)
            addProperty("statsOutboundDownlink", true)
          },
        )
      },
    )

    // DNS (for SSH TCP-only tunnel, force Xray DNS over TCP so it routes cleanly via SSH)
    val dnsObj =
      JsonObject().apply {
        val servers = JsonArray().apply {
          if (profile.protocol == VpnProtocol.SSH) {
            sanitizedDns.forEach { add("tcp://$it") }
          } else {
            sanitizedDns.forEach { add(it) }
          }
        }
        add("servers", servers)
      }
    root.add("dns", dnsObj)

    // Inbounds: native Xray TUN inbound + local SOCKS5 listener
    val inbounds = JsonArray()
    inbounds.add(buildTunInbound())
    inbounds.add(buildSocksInbound())
    root.add("inbounds", inbounds)

    // Outbounds: primary proxy outbound + direct + blackhole
    val outbounds = JsonArray()
    outbounds.add(buildProxyOutbound(profile, localSocksPort))
    outbounds.add(
      JsonObject().apply {
        addProperty("tag", "direct")
        addProperty("protocol", "freedom")
      }
    )
    outbounds.add(
      JsonObject().apply {
        addProperty("tag", "block")
        addProperty("protocol", "blackhole")
      }
    )
    root.add("outbounds", outbounds)

    // Routing: bypass private subnets directly, route all other traffic via proxy
    val routing =
      JsonObject().apply {
        addProperty("domainStrategy", "IPIfNonMatch")
        val rules = JsonArray()
        rules.add(
          JsonObject().apply {
            addProperty("type", "field")
            val privateIps = JsonArray().apply {
              add("10.0.0.0/8")
              add("172.16.0.0/12")
              add("192.168.0.0/16")
              add("127.0.0.0/8")
              add("169.254.0.0/16")
            }
            add("ip", privateIps)
            addProperty("outboundTag", "direct")
          }
        )
        rules.add(
          JsonObject().apply {
            addProperty("type", "field")
            val inboundTags = JsonArray().apply {
              add("tun-in")
              add("socks-in")
            }
            add("inboundTag", inboundTags)
            addProperty("outboundTag", "proxy")
          }
        )
        add("rules", rules)
      }
    root.add("routing", routing)

    return gson.toJson(root)
  }

  private fun buildTunInbound(): JsonObject {
    return JsonObject().apply {
      addProperty("tag", "tun-in")
      addProperty("protocol", "tun")
      add(
        "settings",
        JsonObject().apply {
          addProperty("name", "xray0")
          addProperty("MTU", 1500)
          addProperty("userLevel", 8)
        },
      )
      add(
        "sniffing",
        JsonObject().apply {
          addProperty("enabled", true)
          val destOverride = JsonArray().apply {
            add("http")
            add("tls")
            add("quic")
          }
          add("destOverride", destOverride)
          addProperty("routeOnly", true)
        },
      )
    }
  }

  private fun buildSocksInbound(): JsonObject {
    return JsonObject().apply {
      addProperty("tag", "socks-in")
      addProperty("port", 10808)
      addProperty("listen", "127.0.0.1")
      addProperty("protocol", "socks")
      add(
        "settings",
        JsonObject().apply {
          addProperty("auth", "noauth")
          addProperty("udp", true)
        },
      )
    }
  }

  private fun buildProxyOutbound(profile: VpnProfile, localSocksPort: Int): JsonObject {
    val outbound = JsonObject()
    outbound.addProperty("tag", "proxy")

    when (profile.protocol) {
      VpnProtocol.SSH -> {
        outbound.addProperty("protocol", "socks")
        val server =
          JsonObject().apply {
            addProperty("address", "127.0.0.1")
            addProperty("port", localSocksPort)
          }
        outbound.add(
          "settings",
          JsonObject().apply { add("servers", JsonArray().apply { add(server) }) },
        )
        return outbound
      }

      VpnProtocol.VMESS -> {
        outbound.addProperty("protocol", "vmess")
        val user =
          JsonObject().apply {
            addProperty("id", profile.userId)
            addProperty("alterId", profile.alterId)
            addProperty("security", profile.security.ifBlank { "auto" })
          }
        val vnextItem =
          JsonObject().apply {
            addProperty("address", profile.address)
            addProperty("port", profile.port)
            add("users", JsonArray().apply { add(user) })
          }
        outbound.add("settings", JsonObject().apply { add("vnext", JsonArray().apply { add(vnextItem) }) })
      }

      VpnProtocol.VLESS -> {
        outbound.addProperty("protocol", "vless")
        val user =
          JsonObject().apply {
            addProperty("id", profile.userId)
            addProperty("encryption", profile.encryption.ifBlank { "none" })
            if (profile.flow.isNotBlank()) {
              addProperty("flow", profile.flow)
            }
          }
        val vnextItem =
          JsonObject().apply {
            addProperty("address", profile.address)
            addProperty("port", profile.port)
            add("users", JsonArray().apply { add(user) })
          }
        outbound.add("settings", JsonObject().apply { add("vnext", JsonArray().apply { add(vnextItem) }) })
      }

      VpnProtocol.TROJAN -> {
        outbound.addProperty("protocol", "trojan")
        val server =
          JsonObject().apply {
            addProperty("address", profile.address)
            addProperty("port", profile.port)
            addProperty("password", profile.userId)
          }
        outbound.add(
          "settings",
          JsonObject().apply { add("servers", JsonArray().apply { add(server) }) },
        )
      }

      VpnProtocol.SHADOWSOCKS -> {
        outbound.addProperty("protocol", "shadowsocks")
        val server =
          JsonObject().apply {
            addProperty("address", profile.address)
            addProperty("port", profile.port)
            addProperty("method", profile.security)
            addProperty("password", profile.userId)
          }
        outbound.add(
          "settings",
          JsonObject().apply { add("servers", JsonArray().apply { add(server) }) },
        )
      }
    }

    outbound.add("streamSettings", buildStreamSettings(profile))
    return outbound
  }

  private fun buildStreamSettings(profile: VpnProfile): JsonObject {
    val network = profile.network.lowercase().ifBlank { "tcp" }
    val security = profile.transportSecurity.lowercase().ifBlank { "none" }

    return JsonObject().apply {
      addProperty("network", network)
      addProperty("security", security)

      when (security) {
        "tls" -> {
          val tlsObj = JsonObject().apply {
            val serverName = profile.sni.ifBlank { profile.host }.ifBlank { profile.address }
            addProperty("serverName", serverName)
            if (profile.fingerprint.isNotBlank()) {
              addProperty("fingerprint", profile.fingerprint)
            }
            if (profile.alpn.isNotBlank()) {
              val alpnArray = JsonArray()
              profile.alpn.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach {
                alpnArray.add(it)
              }
              if (alpnArray.size() > 0) {
                add("alpn", alpnArray)
              }
            }
          }
          add("tlsSettings", tlsObj)
        }

        "reality" -> {
          val realityObj = JsonObject().apply {
            val serverName = profile.sni.ifBlank { profile.address }
            addProperty("serverName", serverName)
            addProperty("fingerprint", profile.fingerprint.ifBlank { "chrome" })
            addProperty("publicKey", profile.publicKey)
            if (profile.shortId.isNotBlank()) {
              addProperty("shortId", profile.shortId)
            }
            if (profile.spiderX.isNotBlank()) {
              addProperty("spiderX", profile.spiderX)
            }
          }
          add("realitySettings", realityObj)
        }
      }

      when (network) {
        "ws" -> {
          val wsObj = JsonObject().apply {
            addProperty("path", profile.path.ifBlank { "/" })
            if (profile.host.isNotBlank()) {
              add("headers", JsonObject().apply { addProperty("Host", profile.host) })
            }
          }
          add("wsSettings", wsObj)
        }

        "grpc" -> {
          val grpcObj = JsonObject().apply {
            addProperty("serviceName", profile.serviceName.ifBlank { profile.path })
          }
          add("grpcSettings", grpcObj)
        }

        "httpupgrade" -> {
          val huObj = JsonObject().apply {
            addProperty("path", profile.path.ifBlank { "/" })
            if (profile.host.isNotBlank()) {
              addProperty("host", profile.host)
            }
          }
          add("httpupgradeSettings", huObj)
        }

        "xhttp" -> {
          val xhttpObj = JsonObject().apply {
            addProperty("path", profile.path.ifBlank { "/" })
            if (profile.host.isNotBlank()) {
              addProperty("host", profile.host)
            }
          }
          add("xhttpSettings", xhttpObj)
        }

        "h2", "http" -> {
          val httpObj = JsonObject().apply {
            addProperty("path", profile.path.ifBlank { "/" })
            if (profile.host.isNotBlank()) {
              val hostArray = JsonArray()
              profile.host.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach {
                hostArray.add(it)
              }
              add("host", hostArray)
            }
          }
          add("httpSettings", httpObj)
        }

        "tcp" -> {
          if (profile.headerType.equals("http", ignoreCase = true)) {
            val tcpObj = JsonObject().apply {
              add(
                "header",
                JsonObject().apply {
                  addProperty("type", "http")
                  add(
                    "request",
                    JsonObject().apply {
                      val pathArr = JsonArray().apply {
                        add(profile.path.ifBlank { "/" })
                      }
                      add("path", pathArr)
                      if (profile.host.isNotBlank()) {
                        val hostArr = JsonArray().apply { add(profile.host) }
                        add("headers", JsonObject().apply { add("Host", hostArr) })
                      }
                    },
                  )
                },
              )
            }
            add("tcpSettings", tcpObj)
          }
        }
      }
    }
  }

  fun sanitizeDnsServers(dnsServers: List<String>): List<String> {
    val valid =
      dnsServers
        .map { it.trim() }
        .filter { com.hyperkhit.vpn.model.AppSettings.isValidDnsIp(it) }
        .distinct()
    return valid.ifEmpty { DEFAULT_DNS_SERVERS }
  }
}
