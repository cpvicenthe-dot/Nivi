package com.example.domain

import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object ChalcoGeography {
  const val NUCLEO_CHALCO_CENTER_LAT = 19.2647
  const val NUCLEO_CHALCO_CENTER_LON = -98.8975
  const val MAX_MEXICO_FALLBACK_DISTANCE_KM = 150.0
  const val DEFAULT_CHALCO_CENTRO_STREET = "Av. Cuauhtémoc Pte. / Vicente Guerrero, Chalco Centro"

  fun coordCacheKey4Dec(lat: Double, lon: Double): String {
    return "%.4f,%.4f".format(Locale.US, lat, lon)
  }

  fun isOutsideMexicoFallback(lat: Double?, lon: Double?): Boolean {
    if (lat == null || lon == null) return true
    return haversineKm(lat, lon, NUCLEO_CHALCO_CENTER_LAT, NUCLEO_CHALCO_CENTER_LON) > MAX_MEXICO_FALLBACK_DISTANCE_KM
  }

  val predefinedCells: List<GeoCell> = listOf(
    // 1. NÚCLEO DE MÁXIMA ROTACIÓN Y PUNTOS ANCLA ([RESPALDADA], espera estratégica 4-6 min)
    GeoCell(
      id = "nucleo_centro_chalco",
      name = "Chalco Centro / Casco San Juan",
      municipality = "Chalco (CP 56600)",
      zoneType = ZoneType.NUCLEO,
      centerLat = 19.2647,
      centerLon = -98.8975,
      radiusKm = 1.45,
      demandSummary = "Núcleo 56600 (Centro, Conchita, Villas, San Sebastián, Soriana Mercado, Plaza Chalco, IACH, Sec 110).",
    ),
    GeoCell(
      id = "nucleo_plaza_patio_chalco",
      name = "La Bomba / Zona Industrial / Walmart",
      municipality = "Chalco (56600/56500)",
      zoneType = ZoneType.NUCLEO,
      centerLat = 19.2610,
      centerLon = -98.8905,
      radiusKm = 1.35,
      demandSummary = "Anclas Méx-Cuautla: Walmart/Krispy Kreme, La Bomba, HGZ 71 IMSS, Covadonga, Granjas, Tres Marías.",
    ),
    GeoCell(
      id = "nucleo_jacalones_culturas",
      name = "Jacalones / Culturas / Zapata",
      municipality = "Chalco (56604/56607/56608)",
      zoneType = ZoneType.NUCLEO,
      centerLat = 19.2575,
      centerLon = -98.9040,
      radiusKm = 1.45,
      demandSummary = "Rotación intra-núcleo: Jardines, Culturas, Emiliano Zapata, Nueva San Antonio/San Isidro, Unión de Guadalupe, UMF 180/195.",
    ),
    GeoCell(
      id = "nucleo_solidaridad_chalco",
      name = "Eje Solidaridad / Salitrería / 21 de Marzo",
      municipality = "Chalco",
      zoneType = ZoneType.NUCLEO,
      centerLat = 19.2685,
      centerLon = -98.8860,
      radiusKm = 1.25,
      demandSummary = "Corredor de salida rápida: Salitrería, 21 de Marzo, Marco Antonio Sosa Balderas, Sec 104 y 856.",
    ),

    // 2A. CORREDOR IXTAPALUCA / CARRETERA MÉXICO-CUAUTLA (Tolerancia 8 min -> retorno al núcleo)
    GeoCell(
      id = "borde_santa_barbara",
      name = "Santa Bárbara (56530)",
      municipality = "Corredor Ixtapaluca",
      zoneType = ZoneType.FRIA_BORDE,
      centerLat = 19.3075,
      centerLon = -98.8935,
      radiusKm = 1.45,
      demandSummary = "Corredor Ixtapaluca: tránsito lento en carretera, riesgo de retorno vacío tras 8 min.",
    ),
    GeoCell(
      id = "borde_hacienda_palmas",
      name = "Hacienda Las Palmas I y II (56535)",
      municipality = "Corredor Ixtapaluca",
      zoneType = ZoneType.FRIA_BORDE,
      centerLat = 19.3130,
      centerLon = -98.8710,
      radiusKm = 1.5,
      demandSummary = "Fraccionamiento en corredor Méx-Cuautla: exigir retorno dirigido si cumple 8 min sin oferta.",
    ),
    GeoCell(
      id = "borde_geovillas_jesus_maria",
      name = "Geovillas Jesús María / La Venta",
      municipality = "Corredor Ixtapaluca (56586)",
      zoneType = ZoneType.FRIA_BORDE,
      centerLat = 19.3220,
      centerLon = -98.8520,
      radiusKm = 1.65,
      demandSummary = "Borde oriente (Geovillas, La Venta, Hospital Especialidades): exigir FORÁNEA si aleja más.",
    ),
    GeoCell(
      id = "borde_pueblo_nuevo_huixtoco",
      name = "Pueblo Nuevo / San Marcos Huixtoco",
      municipality = "Corredor Ixtapaluca (56644/56643)",
      zoneType = ZoneType.FRIA_BORDE,
      centerLat = 19.2980,
      centerLon = -98.8420,
      radiusKm = 1.75,
      demandSummary = "Portal de la Luz / Huixtoco / San Buenaventura: retorno al núcleo si pasan 8 min sin viaje.",
    ),

    // 2B. CORREDOR SUR / PUEBLOS Y AUTOPISTA
    GeoCell(
      id = "borde_caseta_autopista",
      name = "Caseta Chalco / Autopista Méx-Puebla",
      municipality = "Corredor Sur / Autopista",
      zoneType = ZoneType.FRIA_BORDE,
      centerLat = 19.2755,
      centerLon = -98.8725,
      radiusKm = 1.25,
      demandSummary = "Enlace autopista y Los Héroes Chalco: vigilar salidas largas sin retorno.",
    ),
    GeoCell(
      id = "borde_los_heroes",
      name = "Los Héroes Chalco",
      municipality = "Valle / Chalco",
      zoneType = ZoneType.FRIA_BORDE,
      centerLat = 19.2870,
      centerLon = -98.8640,
      radiusKm = 1.6,
      demandSummary = "Conjunto extenso: espera máxima 8 min antes de volver al núcleo.",
    ),
    GeoCell(
      id = "borde_altamirano_san_lucas",
      name = "San Lucas Amalinalco / Altamirano",
      municipality = "Corredor Sur (56641/56609)",
      zoneType = ZoneType.FRIA_BORDE,
      centerLat = 19.2540,
      centerLon = -98.8660,
      radiusKm = 1.45,
      demandSummary = "Paraje Altamirano / San Lucas / San Gregorio Cuautzingo (56640): retorno dirigido tras 8 min.",
    ),
    GeoCell(
      id = "borde_cuautzingo_cuautlalpan",
      name = "Cuautzingo / San Martín Cuautlalpan",
      municipality = "Corredor Sur (56640/56644)",
      zoneType = ZoneType.FRIA_BORDE,
      centerLat = 19.2360,
      centerLon = -98.8550,
      radiusKm = 1.75,
      demandSummary = "Pueblos sur-oriente: rentables en madrugada inversa 05:00–06:45; frío en tarde.",
    ),
    GeoCell(
      id = "borde_chimalpa",
      name = "San Lorenzo Chimalpa / Atlazalpan",
      municipality = "Corredor Sur (56625/56620)",
      zoneType = ZoneType.FRIA_BORDE,
      centerLat = 19.2430,
      centerLon = -98.9080,
      radiusKm = 1.5,
      demandSummary = "Chimalpa y San Pablo Atlazalpan: baja continuidad fuera de pico matutino.",
    ),
    GeoCell(
      id = "borde_huitzilzingo_ayotzingo",
      name = "Huitzilzingo / Santa Catarina Ayotzingo",
      municipality = "Corredor Sur (56625/56623)",
      zoneType = ZoneType.FRIA_BORDE,
      centerLat = 19.2220,
      centerLon = -98.9180,
      radiusKm = 1.85,
      demandSummary = "Borde sur profundo: exigir protección FORÁNEA si aleja más del núcleo.",
    ),
    GeoCell(
      id = "borde_valle_volcanes",
      name = "Valle de los Volcanes",
      municipality = "Corredor Valle / Chalco",
      zoneType = ZoneType.FRIA_BORDE,
      centerLat = 19.2390,
      centerLon = -98.8840,
      radiusKm = 1.35,
      demandSummary = "Borde sur-oriente: pocas solicitudes de regreso en ventana valle.",
    ),
    GeoCell(
      id = "borde_paseos_chalco",
      name = "Paseos de Chalco",
      municipality = "Corredor Valle / Chalco",
      zoneType = ZoneType.FRIA_BORDE,
      centerLat = 19.2475,
      centerLon = -98.8750,
      radiusKm = 1.35,
      demandSummary = "Salidas fuertes en madrugada inversa (05:00–06:45); fría en valle.",
    ),

    // 2C. CORREDOR VALLE DE CHALCO / TLÁHUAC
    GeoCell(
      id = "borde_providencia_xico",
      name = "Providencia / Xico / María Isabel",
      municipality = "Valle de Chalco (56616/56613/56615)",
      zoneType = ZoneType.FRIA_BORDE,
      centerLat = 19.2775,
      centerLon = -98.9430,
      radiusKm = 2.0,
      demandSummary = "Providencia, San Miguel Xico, María Isabel, Niños Héroes (56610) y Alfredo Baranda: tolerancia 8 min.",
    ),
    GeoCell(
      id = "borde_patio_valle",
      name = "Darío Martínez / Patio Valle",
      municipality = "Valle de Chalco (56619)",
      zoneType = ZoneType.FRIA_BORDE,
      centerLat = 19.2895,
      centerLon = -98.9320,
      radiusKm = 1.6,
      demandSummary = "Certeza media en Valle de Chalco: vigilar límite de 8 min sin oferta.",
    ),
    GeoCell(
      id = "borde_paradero_tlahuac",
      name = "Tláhuac / Paradero (56618)",
      municipality = "Corredor Valle / Tláhuac",
      zoneType = ZoneType.FRIA_BORDE,
      centerLat = 19.2630,
      centerLon = -98.9890,
      radiusKm = 1.95,
      demandSummary = "Borde poniente: exigir tarifa con retorno o viaje puente hacia Chalco.",
    ),
  )

  fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val earthRadiusKm = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2) * sin(dLat / 2) +
      cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
      sin(dLon / 2) * sin(dLon / 2)
    val c = 2 * atan2(sqrt(a), sqrt(1 - a))
    return earthRadiusKm * c
  }

  /**
   * Si el dispositivo/emulador entrega coordenadas fuera de México (> 150 km de Chalco Centro),
   * normaliza automáticamente a Chalco Centro (19.2647, -98.8975) para pruebas de GPS vivo.
   */
  fun normalizeForMexicoFallback(lat: Double, lon: Double): Pair<Double, Double> {
    val dist = haversineKm(lat, lon, NUCLEO_CHALCO_CENTER_LAT, NUCLEO_CHALCO_CENTER_LON)
    return if (dist > MAX_MEXICO_FALLBACK_DISTANCE_KM) {
      NUCLEO_CHALCO_CENTER_LAT to NUCLEO_CHALCO_CENTER_LON
    } else {
      lat to lon
    }
  }

  data class GeoMatch(
    val cell: GeoCell,
    val distanceToCenterKm: Double,
    val distanceToNucleoKm: Double,
    val isKnownStudiedZone: Boolean,
    val isDefaultMexicoFallback: Boolean = false,
  )

  fun resolveLocation(lat: Double?, lon: Double?, manualCellId: String? = null): GeoMatch {
    if (manualCellId != null) {
      val manual = predefinedCells.firstOrNull { it.id == manualCellId }
      if (manual != null) {
        val distNucleo = haversineKm(manual.centerLat, manual.centerLon, NUCLEO_CHALCO_CENTER_LAT, NUCLEO_CHALCO_CENTER_LON)
        return GeoMatch(manual, 0.0, distNucleo, true)
      }
      if (manualCellId == "foranea_externa") {
        val outside = GeoCell(
          id = "foranea_externa",
          name = "Fuera de Zona Estudiada",
          municipality = "Foránea",
          zoneType = ZoneType.FORANEA,
          centerLat = 19.3500,
          centerLon = -98.9800,
          radiusKm = 5.0,
          demandSummary = "Territorio fuera de polígonos estudiados. Exige tarifa Foránea.",
        )
        return GeoMatch(outside, 0.0, 12.0, false)
      }
    }

    if (lat == null || lon == null) {
      // Ubicación por defecto en Chalco Centro cuando aún no llega señal GPS
      val defaultCenter = predefinedCells.first()
      return GeoMatch(
        cell = defaultCenter,
        distanceToCenterKm = 0.0,
        distanceToNucleoKm = 0.0,
        isKnownStudiedZone = true,
        isDefaultMexicoFallback = true,
      )
    }

    val rawDistToChalco = haversineKm(lat, lon, NUCLEO_CHALCO_CENTER_LAT, NUCLEO_CHALCO_CENTER_LON)
    val usedFallback = rawDistToChalco > MAX_MEXICO_FALLBACK_DISTANCE_KM
    val effectiveLat = if (usedFallback) NUCLEO_CHALCO_CENTER_LAT else lat
    val effectiveLon = if (usedFallback) NUCLEO_CHALCO_CENTER_LON else lon

    var bestMatch: GeoCell? = null
    var bestDist = Double.MAX_VALUE
    for (cell in predefinedCells) {
      val dist = haversineKm(effectiveLat, effectiveLon, cell.centerLat, cell.centerLon)
      if (dist <= cell.radiusKm && dist < bestDist) {
        bestDist = dist
        bestMatch = cell
      }
    }

    val distNucleo = haversineKm(effectiveLat, effectiveLon, NUCLEO_CHALCO_CENTER_LAT, NUCLEO_CHALCO_CENTER_LON)
    if (bestMatch != null) {
      return GeoMatch(
        cell = bestMatch,
        distanceToCenterKm = bestDist,
        distanceToNucleoKm = distNucleo,
        isKnownStudiedZone = true,
        isDefaultMexicoFallback = usedFallback,
      )
    }

    val outsideCell = GeoCell(
      id = "foranea_${effectiveLat.toInt()}_${effectiveLon.toInt()}",
      name = "Zona No Estudiada (${"%.2f".format(distNucleo)} km del núcleo)",
      municipality = "Exterior / Foránea",
      zoneType = ZoneType.FORANEA,
      centerLat = effectiveLat,
      centerLon = effectiveLon,
      radiusKm = 1.5,
      demandSummary = "Territorio fuera de Chalco/Valle/Ixtapaluca estudiado; exige protección Foránea.",
    )
    return GeoMatch(outsideCell, 0.0, distNucleo, false, isDefaultMexicoFallback = usedFallback)
  }

  data class ReturnToNucleoHint(
    val distanceKm: Double,
    val directionLabel: String,
    val targetAnchor: String,
    val compactTarget: String,
  )

  fun navigationHintToNucleo(
    lat: Double?,
    lon: Double?,
    cell: GeoCell? = null,
  ): ReturnToNucleoHint {
    val baseLat = lat ?: cell?.centerLat
    val baseLon = lon ?: cell?.centerLon
    if (baseLat == null || baseLon == null) {
      return ReturnToNucleoHint(
        distanceKm = 0.0,
        directionLabel = "en Chalco Centro",
        targetAnchor = "Casco de San Juan / Soriana Mercado / Plaza Chalco",
        compactTarget = "Chalco Centro",
      )
    }
    val (effLat, effLon) = if (cell != null && cell.zoneType == ZoneType.FORANEA && lat == null) {
      cell.centerLat to cell.centerLon
    } else {
      normalizeForMexicoFallback(baseLat, baseLon)
    }
    val distKm = haversineKm(effLat, effLon, NUCLEO_CHALCO_CENTER_LAT, NUCLEO_CHALCO_CENTER_LON)
    val dLat = NUCLEO_CHALCO_CENTER_LAT - effLat
    val dLon = NUCLEO_CHALCO_CENTER_LON - effLon
    val ns = when {
      dLat > 0.008 -> "Norte"
      dLat < -0.008 -> "Sur"
      else -> ""
    }
    val eo = when {
      dLon > 0.008 -> "Oriente"
      dLon < -0.008 -> "Poniente"
      else -> ""
    }
    val dir = listOf(ns, eo).filter { it.isNotEmpty() }.joinToString("-")
    val directionLabel = if (dir.isEmpty()) "hacia el centro" else "rumbo $dir"

    val cellId = cell?.id.orEmpty()
    val targetAnchor = when {
      cellId in setOf(
        "borde_santa_barbara",
        "borde_hacienda_palmas",
        "borde_geovillas_jesus_maria",
        "borde_pueblo_nuevo_huixtoco",
        "borde_los_heroes",
        "borde_caseta_autopista",
      ) || (effLat > 19.272 && effLon > -98.895) ->
        "Walmart / La Bomba / HGZ 71 IMSS (Carr. México-Cuautla)"
      cellId in setOf(
        "borde_providencia_xico",
        "borde_patio_valle",
        "borde_paradero_tlahuac",
      ) || effLon < -98.912 ->
        "Casco de San Juan / Soriana Mercado / Chalco Centro"
      cellId in setOf(
        "borde_altamirano_san_lucas",
        "borde_cuautzingo_cuautlalpan",
        "borde_chimalpa",
        "borde_huitzilzingo_ayotzingo",
        "borde_valle_volcanes",
        "borde_paseos_chalco",
      ) || effLat < 19.252 ->
        "Jardines / Culturas (UMF 180/195) o Chalco Centro"
      else -> "Chalco Centro / Soriana Mercado / Walmart Méx-Cuautla"
    }

    val compactDist = "%.1f km".format(Locale.US, distKm.coerceAtLeast(0.5))
    return ReturnToNucleoHint(
      distanceKm = distKm,
      directionLabel = directionLabel,
      targetAnchor = targetAnchor,
      compactTarget = "Núcleo $compactDist",
    )
  }

  fun directionToNucleoHint(lat: Double?, lon: Double?): String {
    if (lat == null || lon == null) return "Eje central de Chalco"
    val (effLat, effLon) = normalizeForMexicoFallback(lat, lon)
    val dLat = NUCLEO_CHALCO_CENTER_LAT - effLat
    val dLon = NUCLEO_CHALCO_CENTER_LON - effLon
    val ns = when {
      dLat > 0.008 -> "Norte"
      dLat < -0.008 -> "Sur"
      else -> ""
    }
    val eo = when {
      dLon > 0.008 -> "Oriente"
      dLon < -0.008 -> "Poniente"
      else -> ""
    }
    val dir = listOf(ns, eo).filter { it.isNotEmpty() }.joinToString("-")
    return if (dir.isEmpty()) "Chalco Centro / Casco San Juan" else "rumbo $dir hacia Chalco Centro"
  }
}
