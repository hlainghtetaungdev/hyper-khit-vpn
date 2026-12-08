package com.hyperkhit.vpn.util

import androidx.compose.runtime.Immutable
import java.util.concurrent.ConcurrentHashMap

@Immutable
data class LocationInfo(
  val flag: String,
  val countryName: String,
)

object LocationFlagResolver {

  private const val MAX_CACHE_SIZE = 512
  private val locationCache = ConcurrentHashMap<String, LocationInfo>()

  private val isoCountryNames =
    mapOf(
      "SG" to "Singapore",
      "JP" to "Japan",
      "US" to "United States",
      "TH" to "Thailand",
      "DE" to "Germany",
      "GB" to "United Kingdom",
      "KR" to "South Korea",
      "HK" to "Hong Kong",
      "TW" to "Taiwan",
      "NL" to "Netherlands",
      "FR" to "France",
      "CA" to "Canada",
      "AU" to "Australia",
      "IN" to "India",
      "ID" to "Indonesia",
      "VN" to "Vietnam",
      "MY" to "Malaysia",
      "MM" to "Myanmar",
      "PH" to "Philippines",
      "RU" to "Russia",
      "TR" to "Turkey",
      "AE" to "UAE",
      "CH" to "Switzerland",
      "FI" to "Finland",
      "SE" to "Sweden",
      "NO" to "Norway",
      "PL" to "Poland",
      "IT" to "Italy",
      "ES" to "Spain",
      "BR" to "Brazil",
      "IE" to "Ireland",
      "LU" to "Luxembourg",
    )

  private val keywordToIso: List<Pair<Regex, String>> =
    listOf(
      Regex("\\b(singapore|sgp|sg)\\b", RegexOption.IGNORE_CASE) to "SG",
      Regex("\\b(japan|tokyo|osaka|jpn|jp)\\b", RegexOption.IGNORE_CASE) to "JP",
      Regex(
        "\\b(united\\s*states|usa|us|america|los\\s*angeles|new\\s*york|san\\s*jose|seattle|dallas|chicago|miami|ashburn|silicon\\s*valley)\\b",
        RegexOption.IGNORE_CASE,
      ) to "US",
      Regex("\\b(thailand|bangkok|tha|th)\\b", RegexOption.IGNORE_CASE) to "TH",
      Regex("\\b(germany|frankfurt|berlin|munich|deu|de)\\b", RegexOption.IGNORE_CASE) to "DE",
      Regex("\\b(united\\s*kingdom|uk|gb|london|england|britain)\\b", RegexOption.IGNORE_CASE) to
        "GB",
      Regex("\\b(korea|south\\s*korea|seoul|kor|kr)\\b", RegexOption.IGNORE_CASE) to "KR",
      Regex("\\b(hong\\s*kong|hkg|hk)\\b", RegexOption.IGNORE_CASE) to "HK",
      Regex("\\b(taiwan|taipei|twn|tw)\\b", RegexOption.IGNORE_CASE) to "TW",
      Regex("\\b(netherlands|amsterdam|nld|nl)\\b", RegexOption.IGNORE_CASE) to "NL",
      Regex("\\b(france|paris|fra|fr)\\b", RegexOption.IGNORE_CASE) to "FR",
      Regex("\\b(canada|toronto|vancouver|montreal|can|ca)\\b", RegexOption.IGNORE_CASE) to "CA",
      Regex("\\b(australia|sydney|melbourne|aus|au)\\b", RegexOption.IGNORE_CASE) to "AU",
      Regex("\\b(india|mumbai|delhi|bangalore|ind|in)\\b", RegexOption.IGNORE_CASE) to "IN",
      Regex("\\b(indonesia|jakarta|idn|id)\\b", RegexOption.IGNORE_CASE) to "ID",
      Regex("\\b(vietnam|hanoi|saigon|ho\\s*chi\\s*minh|vnm|vn)\\b", RegexOption.IGNORE_CASE) to
        "VN",
      Regex("\\b(malaysia|kuala\\s*lumpur|mys|my)\\b", RegexOption.IGNORE_CASE) to "MY",
      Regex("\\b(myanmar|yangon|mandalay|burma|mmr|mm)\\b", RegexOption.IGNORE_CASE) to "MM",
      Regex("\\b(philippines|manila|phl|ph)\\b", RegexOption.IGNORE_CASE) to "PH",
      Regex("\\b(russia|moscow|rus|ru)\\b", RegexOption.IGNORE_CASE) to "RU",
      Regex("\\b(turkey|istanbul|tur|tr)\\b", RegexOption.IGNORE_CASE) to "TR",
      Regex("\\b(uae|dubai|emirates|ae)\\b", RegexOption.IGNORE_CASE) to "AE",
      Regex("\\b(switzerland|zurich|geneva|che|ch)\\b", RegexOption.IGNORE_CASE) to "CH",
      Regex("\\b(finland|helsinki|fin|fi)\\b", RegexOption.IGNORE_CASE) to "FI",
      Regex("\\b(sweden|stockholm|swe|se)\\b", RegexOption.IGNORE_CASE) to "SE",
      Regex("\\b(norway|oslo|nor|no)\\b", RegexOption.IGNORE_CASE) to "NO",
      Regex("\\b(poland|warsaw|pol|pl)\\b", RegexOption.IGNORE_CASE) to "PL",
      Regex("\\b(italy|milan|rome|ita|it)\\b", RegexOption.IGNORE_CASE) to "IT",
      Regex("\\b(spain|madrid|esp|es)\\b", RegexOption.IGNORE_CASE) to "ES",
      Regex("\\b(brazil|sao\\s*paulo|bra|br)\\b", RegexOption.IGNORE_CASE) to "BR",
      Regex("\\b(ireland|dublin|irl|ie)\\b", RegexOption.IGNORE_CASE) to "IE",
      Regex("\\b(luxembourg|lux|lu)\\b", RegexOption.IGNORE_CASE) to "LU",
    )

  fun resolveLocation(name: String, address: String): LocationInfo {
    val cacheKey = "$name\u0000$address"
    locationCache[cacheKey]?.let { return it }

    val computed = computeLocation(name = name, address = address)
    if (locationCache.size >= MAX_CACHE_SIZE) {
      locationCache.clear()
    }
    locationCache[cacheKey] = computed
    return computed
  }

  private fun computeLocation(name: String, address: String): LocationInfo {
    extractExistingFlagEmoji(name)?.let { flag ->
      val iso = flagEmojiToIso(flag)
      val country = iso?.let { isoCountryNames[it] } ?: iso ?: "Other"
      return LocationInfo(flag = flag, countryName = country)
    }

    val normalized =
      "$name $address"
        .replace('_', ' ')
        .replace('-', ' ')
        .replace('.', ' ')
        .replace('|', ' ')
        .replace('[', ' ')
        .replace(']', ' ')
        .replace('(', ' ')
        .replace(')', ' ')

    for ((regex, iso) in keywordToIso) {
      if (regex.containsMatchIn(normalized)) {
        return LocationInfo(
          flag = isoToFlagEmoji(iso),
          countryName = isoCountryNames[iso] ?: iso,
        )
      }
    }

    return LocationInfo(flag = "🌐", countryName = "Other")
  }

  fun resolveFlag(name: String, address: String): String =
    resolveLocation(name = name, address = address).flag

  fun isoToFlagEmoji(isoCode: String): String {
    val clean = isoCode.trim().uppercase()
    if (clean.length != 2 || !clean.all { it in 'A'..'Z' }) return "🌐"
    val first = 0x1F1E6 + (clean[0] - 'A')
    val second = 0x1F1E6 + (clean[1] - 'A')
    return String(Character.toChars(first)) + String(Character.toChars(second))
  }

  private fun flagEmojiToIso(flag: String): String? {
    if (flag.isEmpty()) return null
    val codePoints = mutableListOf<Int>()
    var i = 0
    while (i < flag.length) {
      val cp = flag.codePointAt(i)
      codePoints.add(cp)
      i += Character.charCount(cp)
    }
    if (codePoints.size != 2 || !codePoints.all { it in 0x1F1E6..0x1F1FF }) return null
    val c1 = ('A'.code + (codePoints[0] - 0x1F1E6)).toChar()
    val c2 = ('A'.code + (codePoints[1] - 0x1F1E6)).toChar()
    return "$c1$c2"
  }

  fun extractExistingFlagEmoji(text: String): String? {
    var i = 0
    while (i < text.length) {
      val cp1 = text.codePointAt(i)
      val c1 = Character.charCount(cp1)
      if (cp1 in 0x1F1E6..0x1F1FF && i + c1 < text.length) {
        val cp2 = text.codePointAt(i + c1)
        val c2 = Character.charCount(cp2)
        if (cp2 in 0x1F1E6..0x1F1FF) {
          return text.substring(i, i + c1 + c2)
        }
      }
      i += c1
    }
    return null
  }

  fun countryNameForIso(isoCode: String): String? = isoCountryNames[isoCode.uppercase()]
}
