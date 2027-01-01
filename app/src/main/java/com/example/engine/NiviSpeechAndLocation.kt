package com.example.engine

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.speech.tts.TextToSpeech
import androidx.core.content.ContextCompat
import com.example.data.local.NiviPrefsStore
import com.example.domain.ChalcoGeography
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class NiviVoiceSpeaker(context: Context) : TextToSpeech.OnInitListener {
  private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
  private var isReady = false
  @Volatile var isEnabled: Boolean = true
  private var pendingPhrase: String? = null

  override fun onInit(status: Int) {
    if (status == TextToSpeech.SUCCESS) {
      val engine = tts ?: return
      val esMx = Locale.forLanguageTag("es-MX")
      val res = engine.setLanguage(esMx)
      if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
        engine.setLanguage(Locale.forLanguageTag("es"))
      }
      engine.setSpeechRate(1.15f)
      isReady = true
      pendingPhrase?.let {
        pendingPhrase = null
        speak(it)
      }
    }
  }

  fun speak(text: String) {
    val clean = sanitizeForSpeech(text)
    if (!isEnabled || clean.isBlank()) return
    if (!isReady) {
      pendingPhrase = clean
      return
    }
    tts?.setSpeechRate(1.15f)
    tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "nivi_${System.currentTimeMillis()}")
  }

  fun stop() {
    tts?.stop()
  }

  fun release() {
    tts?.stop()
    tts?.shutdown()
    tts = null
  }

  companion object {
    private val BRACKET_TAG_REGEX = Regex("""\[[^\]]*\]""")
    private val PER_MIN_VALUE_REGEX = Regex("""\$\s*([0-9]+(?:[.,][0-9]+)?)\s*/\s*min\b""", RegexOption.IGNORE_CASE)
    private val PER_HOUR_VALUE_REGEX = Regex("""\$?\s*([0-9]+(?:[.,][0-9]+)?)\s*(?:MXN\s*)?/\s*h\b""", RegexOption.IGNORE_CASE)
    private val PER_KM_VALUE_REGEX = Regex("""\$\s*([0-9]+(?:[.,][0-9]+)?)\s*/\s*km\b""", RegexOption.IGNORE_CASE)
    private val TRIPS_PER_HOUR_VALUE_REGEX = Regex("""([0-9]+(?:[.,][0-9]+)?)\s*v\s*/\s*h\b""", RegexOption.IGNORE_CASE)
    private val UNIT_PER_MIN_REGEX = Regex("""\$\s*/\s*min\b""", RegexOption.IGNORE_CASE)
    private val UNIT_PER_HOUR_REGEX = Regex("""\$\s*/\s*h\b""", RegexOption.IGNORE_CASE)
    private val UNIT_PER_KM_REGEX = Regex("""\$\s*/\s*km\b""", RegexOption.IGNORE_CASE)
    private val TRIPS_UNIT_REGEX = Regex("""\bv\s*/\s*h\b""", RegexOption.IGNORE_CASE)
    private val KM_PER_HOUR_REGEX = Regex("""\bkm\s*/\s*h\b""", RegexOption.IGNORE_CASE)
    private val CURRENCY_REGEX = Regex("""\$\s*([0-9]+(?:,[0-9]{3})*(?:\.[0-9]+)?)""")
    private val TRIPLE_RATIO_REGEX = Regex("""(\d+)\s*/\s*(\d+)\s*/\s*(\d+)""")
    private val PAIR_RATIO_REGEX = Regex("""(\d+)\s*/\s*(\d+)""")
    private val RANGE_DASH_REGEX = Regex("""(\d+(?::\d+)?)\s*[–—-]\s*(\$?\d+(?::\d+)?)""")
    private val WORD_SLASH_REGEX = Regex("""\s*/\s*""")
    private val EMOJI_OR_SYMBOL_REGEX = Regex("""[\p{So}\p{Cs}·•|]+""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    fun sanitizeForSpeech(raw: String): String {
      if (raw.isBlank()) return ""
      var text = raw
        .replace(BRACKET_TAG_REGEX, " ")
        .replace(EMOJI_OR_SYMBOL_REGEX, " ")
        .replace(PER_MIN_VALUE_REGEX, "$1 pesos por minuto")
        .replace(PER_HOUR_VALUE_REGEX) { match ->
          val full = match.value
          if (full.contains("$") || full.contains("MXN", ignoreCase = true)) {
            "${match.groupValues[1]} pesos por hora"
          } else {
            full
          }
        }
        .replace(PER_KM_VALUE_REGEX, "$1 pesos por kilómetro")
        .replace(TRIPS_PER_HOUR_VALUE_REGEX, "$1 viajes por hora")
        .replace(UNIT_PER_MIN_REGEX, "pesos por minuto")
        .replace(UNIT_PER_HOUR_REGEX, "pesos por hora")
        .replace(UNIT_PER_KM_REGEX, "pesos por kilómetro")
        .replace(TRIPS_UNIT_REGEX, "viajes por hora")
        .replace(KM_PER_HOUR_REGEX, "kilómetros por hora")
        .replace(CURRENCY_REGEX) { match -> "${match.groupValues[1].replace(",", "")} pesos" }
        .replace(TRIPLE_RATIO_REGEX, "$1, $2 y $3")
        .replace(PAIR_RATIO_REGEX, "$1 de $2")
        .replace(RANGE_DASH_REGEX, "$1 a $2")
        .replace(WORD_SLASH_REGEX, ", ")
        .replace("/", " ")
        .replace("\\", " ")
        .replace("–", " ")
        .replace("—", " ")
        .replace(">=", "al menos ")
        .replace("≥", "al menos ")
        .replace("<=", "máximo ")
        .replace("≤", "máximo ")
        .replace("->", " hacia ")
        .replace("→", " hacia ")
        .replace(MULTI_SPACE_REGEX, " ")
        .trim()

      // Máximo 2 oraciones cortas para síntesis de voz táctica a 1.15x (sin cortar decimales como 1.67)
      val sentenceMatches = Regex(""".+?(?:[.!?]+(?=\s|$)|$)""").findAll(text)
        .map { it.value.trim() }
        .filter { it.isNotBlank() }
        .take(2)
        .toList()
      text = if (sentenceMatches.isNotEmpty()) {
        sentenceMatches.joinToString(" ")
      } else {
        text
      }
      return text.replace("/", " ").replace(MULTI_SPACE_REGEX, " ").trim()
    }
  }
}

class NiviLocationTracker(
  private val context: Context,
  private val onLocationChanged: (lat: Double, lon: Double, accuracyM: Float) -> Unit,
) {
  private val locationManager =
    context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

  private var isListening = false

  private val listener = object : LocationListener {
    override fun onLocationChanged(location: Location) {
      onLocationChanged(location.latitude, location.longitude, location.accuracy)
    }

    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}
    @Deprecated("Deprecated in Android API")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
  }

  fun hasPermission(): Boolean {
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
      PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
      PackageManager.PERMISSION_GRANTED
    return fine || coarse
  }

  @SuppressLint("MissingPermission")
  fun start() {
    if (!hasPermission() || isListening) return
    val lm = locationManager ?: return
    isListening = true
    runCatching {
      val lastGps = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
      val lastNet = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
      val bestLast = listOfNotNull(lastGps, lastNet).maxByOrNull { it.time }
      if (bestLast != null) {
        onLocationChanged(bestLast.latitude, bestLast.longitude, bestLast.accuracy)
      }
      if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
        lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 10_000L, 12f, listener, Looper.getMainLooper())
      }
      if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
        lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 15_000L, 25f, listener, Looper.getMainLooper())
      }
    }
  }

  fun stop() {
    if (!isListening) return
    isListening = false
    runCatching { locationManager?.removeUpdates(listener) }
  }
}

/**
 * Geocodificación inversa con OpenStreetMap Nominatim y caché local por coordenada
 * redondeada a 4 decimales (~11 metros) para ahorrar datos y responder instantáneamente.
 */
class NominatimReverseGeocoder(
  private val prefs: NiviPrefsStore,
) {
  private val memoryCache = ConcurrentHashMap<String, String>()

  suspend fun resolveStreet(
    rawLat: Double?,
    rawLon: Double?,
    fallbackCellName: String,
    isManualOverride: Boolean = false,
  ): String {
    if (rawLat == null || rawLon == null) {
      return ChalcoGeography.DEFAULT_CHALCO_CENTRO_STREET
    }
    if (!isManualOverride && ChalcoGeography.isOutsideMexicoFallback(rawLat, rawLon)) {
      return ChalcoGeography.DEFAULT_CHALCO_CENTRO_STREET
    }

    val key = ChalcoGeography.coordCacheKey4Dec(rawLat, rawLon)
    memoryCache[key]?.let { return it }
    prefs.loadCachedStreet(key)?.let { cached ->
      memoryCache[key] = cached
      return cached
    }

    val fetched = withContext(Dispatchers.IO) {
      fetchFromNominatim(rawLat, rawLon)
    }
    if (!fetched.isNullOrBlank()) {
      memoryCache[key] = fetched
      prefs.saveCachedStreet(key, fetched)
      return fetched
    }

    return fallbackCellName
  }

  private fun fetchFromNominatim(lat: Double, lon: Double): String? {
    var conn: HttpURLConnection? = null
    return try {
      val urlStr = String.format(
        Locale.US,
        "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=%.5f&lon=%.5f&zoom=18&addressdetails=1",
        lat,
        lon,
      )
      conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 4000
        readTimeout = 4000
        setRequestProperty("User-Agent", "NiviCopiloto/16.5 (Android)")
        setRequestProperty("Accept-Language", "es-MX,es;q=0.9")
      }
      if (conn.responseCode in 200..299) {
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        parseNominatimJson(body)
      } else {
        null
      }
    } catch (_: Exception) {
      null
    } finally {
      conn?.disconnect()
    }
  }

  companion object {
    fun parseNominatimJson(jsonBody: String): String? {
      return runCatching {
        val addrScope = extractJsonObjectBody(jsonBody, "address") ?: jsonBody
        val road = listOf("road", "pedestrian", "street", "residential", "highway")
          .firstNotNullOfOrNull { key -> extractJsonStringValue(addrScope, key)?.takeIf { it.isNotBlank() } }
        val colony = listOf("neighbourhood", "suburb", "quarter", "city_district", "village")
          .firstNotNullOfOrNull { key -> extractJsonStringValue(addrScope, key)?.takeIf { it.isNotBlank() } }
        val city = listOf("town", "city", "municipality", "county")
          .firstNotNullOfOrNull { key -> extractJsonStringValue(addrScope, key)?.takeIf { it.isNotBlank() } }

        val parts = listOfNotNull(road, colony, city).distinct()
        if (parts.isNotEmpty()) {
          return parts.joinToString(", ")
        }
        val display = extractJsonStringValue(jsonBody, "display_name")
        if (!display.isNullOrBlank()) {
          display.split(",").take(3).joinToString(",") { it.trim() }
        } else {
          null
        }
      }.getOrNull()
    }

    private fun extractJsonObjectBody(json: String, objectKey: String): String? {
      val keyMatch = Regex(""""${Regex.escape(objectKey)}"\s*:\s*\{""").find(json) ?: return null
      var depth = 0
      var inString = false
      var escaped = false
      val start = keyMatch.range.last
      for (i in start until json.length) {
        val c = json[i]
        if (escaped) {
          escaped = false
          continue
        }
        if (c == '\\' && inString) {
          escaped = true
          continue
        }
        if (c == '"') {
          inString = !inString
          continue
        }
        if (!inString) {
          if (c == '{') depth++
          else if (c == '}') {
            depth--
            if (depth == 0) {
              return json.substring(start, i + 1)
            }
          }
        }
      }
      return null
    }

    private fun extractJsonStringValue(json: String, fieldKey: String): String? {
      val regex = Regex(""""${Regex.escape(fieldKey)}"\s*:\s*"((?:[^"\\]|\\.)*)"""")
      val raw = regex.find(json)?.groupValues?.getOrNull(1) ?: return null
      val sb = StringBuilder(raw.length)
      var i = 0
      while (i < raw.length) {
        val c = raw[i]
        if (c == '\\' && i + 1 < raw.length) {
          when (val next = raw[i + 1]) {
            '"' -> sb.append('"')
            '\\' -> sb.append('\\')
            '/' -> sb.append('/')
            'n' -> sb.append(' ')
            'r' -> {}
            't' -> sb.append(' ')
            'u' -> {
              if (i + 5 < raw.length) {
                val hex = raw.substring(i + 2, i + 6)
                val code = hex.toIntOrNull(16)
                if (code != null) {
                  sb.append(code.toChar())
                  i += 4
                }
              }
            }
            else -> sb.append(next)
          }
          i += 2
        } else {
          sb.append(c)
          i++
        }
      }
      return sb.toString().trim()
    }
  }
}
