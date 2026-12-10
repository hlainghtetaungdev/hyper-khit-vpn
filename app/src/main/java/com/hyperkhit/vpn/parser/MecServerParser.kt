package com.hyperkhit.vpn.parser

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.stream.JsonReader
import com.hyperkhit.vpn.model.ServerCategory
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.model.VpnProtocol
import java.io.StringReader

object MecServerParser {

  fun parseMecContent(rawBody: String): List<VpnProfile> {
    val cleaned = rawBody.trim().removePrefix("\uFEFF")
    if (cleaned.isEmpty()) return emptyList()

    val objects = mutableListOf<JsonObject>()
    val jsonSlice = extractJsonPayload(cleaned)
    val parsedRoot = parseLenientJson(jsonSlice)
    if (parsedRoot != null) {
      collectServerObjects(parsedRoot, objects)
    }

    // Fallback: handle comma-separated or whitespace-separated objects without outer [...]
    if (
      objects.size <= 1 &&
        jsonSlice.trimStart().startsWith("{") &&
        jsonSlice.count { it == '{' } > 1
    ) {
      val wrapped = parseLenientJson("[$jsonSlice]")
      if (wrapped != null) {
        val wrappedObjects = mutableListOf<JsonObject>()
        collectServerObjects(wrapped, wrappedObjects)
        if (wrappedObjects.size > objects.size) {
          objects.clear()
          objects.addAll(wrappedObjects)
        }
      }
    }

    // Fallback: handle newline/whitespace-delimited multiple JSON objects (without commas)
    if (objects.size <= 1 && jsonSlice.count { it == '{' } > 1) {
      val streamed = parseMultipleLenientValues(jsonSlice)
      val multiObjects = mutableListOf<JsonObject>()
      streamed.forEach { collectServerObjects(it, multiObjects) }
      if (multiObjects.size > objects.size) {
        objects.clear()
        objects.addAll(multiObjects)
      }
    }

    val profiles = mutableListOf<VpnProfile>()
    val seenLinks = HashSet<String>()

    objects.forEach { obj ->
      val profile = parseSingleServerObject(obj, serverNumber = profiles.size + 1) ?: return@forEach
      if (seenLinks.add(profile.rawLink)) {
        profiles.add(profile)
      }
    }
    return profiles
  }

  private fun parseLenientJson(jsonText: String): JsonElement? =
    runCatching {
      val reader = JsonReader(StringReader(jsonText)).apply { isLenient = true }
      JsonParser.parseReader(reader)
    }.getOrNull()

  private fun parseMultipleLenientValues(jsonText: String): List<JsonElement> {
    val results = mutableListOf<JsonElement>()
    runCatching {
      val reader = JsonReader(StringReader(jsonText)).apply { isLenient = true }
      while (reader.peek() != com.google.gson.stream.JsonToken.END_DOCUMENT) {
        val el = JsonParser.parseReader(reader)
        if (!el.isJsonNull) {
          results.add(el)
        }
      }
    }
    return results
  }

  private fun parseSingleServerObject(obj: JsonObject, serverNumber: Int): VpnProfile? {
    val host = obj.getString("host").ifBlank { obj.getString("address") }.ifBlank { obj.getString("ip") }.trim()
    if (host.isEmpty()) return null

    val port = obj.getInt("port", default = 80)
    if (port !in 1..65535) return null

    val protocolRaw = obj.getString("protocol").trim().lowercase()
    if (protocolRaw.isNotEmpty() && protocolRaw != "ssh" && protocolRaw != "ssh-payload") {
      return null
    }

    val username = obj.getString("username").ifBlank { obj.getString("user") }.trim()
    val password = obj.getString("password").ifBlank { obj.getString("pass") }
    val payload = obj.getString("payload")
    if (username.isEmpty() || payload.isBlank()) return null

    val rawLink = "mec-ssh://$username@$host:$port#${payload.hashCode()}"
    return VpnProfile(
      name = "Server $serverNumber",
      protocol = VpnProtocol.SSH,
      address = host,
      port = port,
      userId = username,
      password = password,
      payload = payload,
      network = "tcp",
      transportSecurity = "none",
      rawLink = rawLink,
      isFromSubscription = true,
      category = ServerCategory.MEC,
    )
  }

  private fun collectServerObjects(element: JsonElement, out: MutableList<JsonObject>) {
    when {
      element.isJsonArray -> {
        element.asJsonArray.forEach { child ->
          if (child.isJsonObject) {
            collectServerObjects(child.asJsonObject, out)
          } else if (child.isJsonArray) {
            collectServerObjects(child, out)
          }
        }
      }
      element.isJsonObject -> {
        val obj = element.asJsonObject
        if (obj.has("host") || obj.has("address") || obj.has("ip")) {
          out.add(obj)
          return
        }
        val containerKeys = listOf("servers", "ssh", "data", "list", "mec", "nodes", "items")
        var foundWrapper = false
        for (key in containerKeys) {
          val child = obj.get(key)
          if (child != null && (child.isJsonArray || child.isJsonObject)) {
            collectServerObjects(child, out)
            foundWrapper = true
          }
        }
        if (!foundWrapper) {
          obj.entrySet().forEach { (_, child) ->
            if (child.isJsonArray || child.isJsonObject) {
              collectServerObjects(child, out)
            }
          }
        }
      }
    }
  }

  /**
   * Extracts JSON from plain JSON or JS files such as:
   * `const servers = [...];`, `var mec = {...};`, `export default [...];`, `module.exports = [...];`
   */
  internal fun extractJsonPayload(raw: String): String {
    val withoutComments =
      raw
        .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
        .lines()
        .joinToString("\n") { line ->
          val trimmed = line.trimStart()
          if (trimmed.startsWith("//")) "" else line
        }
        .trim()

    val firstArray = withoutComments.indexOf('[')
    val firstObj = withoutComments.indexOf('{')
    val startIdx =
      when {
        firstArray >= 0 && firstObj >= 0 -> minOf(firstArray, firstObj)
        firstArray >= 0 -> firstArray
        firstObj >= 0 -> firstObj
        else -> return withoutComments
      }

    val closingChar = if (withoutComments[startIdx] == '[') ']' else '}'
    val endIdx = withoutComments.lastIndexOf(closingChar)
    return if (endIdx > startIdx) {
      withoutComments.substring(startIdx, endIdx + 1)
    } else {
      withoutComments.substring(startIdx)
    }
  }

  private fun JsonObject.getString(key: String): String {
    val el: JsonElement = get(key) ?: return ""
    if (el.isJsonNull) return ""
    return runCatching { el.asString }.getOrDefault("")
  }

  private fun JsonObject.getInt(key: String, default: Int = -1): Int {
    val el: JsonElement = get(key) ?: return default
    if (el.isJsonNull) return default
    return runCatching {
      if (el.asJsonPrimitive.isNumber) el.asInt else el.asString.trim().toInt()
    }.getOrDefault(default)
  }
}
