package com.example.engine

import com.example.data.local.TripRecordEntity
import com.example.domain.CalibratedDeadTimeCell
import com.example.domain.CertaintyTag
import com.example.domain.ChalcoGeography
import com.example.domain.CommitmentFrequency
import com.example.domain.DeadTimeClassification
import com.example.domain.DestinationRadarInsight
import com.example.domain.ExtraIncomeRecord
import com.example.domain.ExtraIncomeType
import com.example.domain.FinancialCommitment
import com.example.domain.GeoCell
import com.example.domain.Modality
import com.example.domain.NiviConstants
import com.example.domain.PaymentMethod
import com.example.domain.TariffContext
import com.example.domain.TripCompletionStatus
import com.example.domain.TripLocationAccuracy
import com.example.domain.ZoneType
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToInt

object HistorialIngestionAndDeadTimeEngine {

  private const val MAX_CONSECUTIVE_GAP_MIN = 45.0
  private const val DEFAULT_ESTIMATED_TRIP_MIN = 12.0
  private const val INCORRECT_DESTINATION_PENALTY_MIN = 4.0
  private const val MIN_RESPALDADA_SAMPLES = 3

  data class NormalizedZone(
    val zoneKey: String,
    val displayName: String,
    val postalCode: String?,
    val matchedCell: GeoCell?,
  )

  fun cleanOcrTypos(raw: String): String {
    return raw
      .replace(Regex("""\b(chaken|chako|cha1co|chalc0)\b""", RegexOption.IGNORE_CASE), "Chalco")
      .replace(Regex("""\b(pan\s+tu\s+precio|pon\s+tu\s+preclo)\b""", RegexOption.IGNORE_CASE), "Pon tu Precio")
      .replace(Regex("""\b(ixtapalluca|ixtapaluka)\b""", RegexOption.IGNORE_CASE), "Ixtapaluca")
      .replace(Regex("""\b(expres+|exprees)\b""", RegexOption.IGNORE_CASE), "Express")
      .replace(Regex("""\s+"""), " ")
      .trim()
  }

  private fun stripAccents(input: String): String {
    val norm = Normalizer.normalize(input, Normalizer.Form.NFD)
    return norm.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "").lowercase(Locale.US)
  }

  fun normalizeZone(rawZoneText: String): NormalizedZone {
    val cleaned = cleanOcrTypos(rawZoneText).ifBlank { "Chalco Centro, 56600 Chalco" }
    val cpMatch = Regex("""\b(56\d{3})\b""").find(cleaned)
    val postalCode = cpMatch?.groupValues?.getOrNull(1)
    val norm = stripAccents(cleaned)

    val matchedCell: GeoCell? = when {
      norm.contains("zapata") || norm.contains("jacalones") || norm.contains("culturas") ||
        norm.contains("jardines") || norm.contains("san antonio") || norm.contains("san isidro") ||
        norm.contains("guadalupe") || norm.contains("agrarista") || norm.contains("fraternidad") ||
        postalCode in setOf("56604", "56605", "56606", "56607", "56608") ->
        ChalcoGeography.predefinedCells.firstOrNull { it.id == "nucleo_jacalones_culturas" }
      norm.contains("bomba") || norm.contains("walmart") || norm.contains("industrial") ||
        norm.contains("covadonga") || norm.contains("granjas") || norm.contains("tres marias") ||
        postalCode == "56500" ->
        ChalcoGeography.predefinedCells.firstOrNull { it.id == "nucleo_plaza_patio_chalco" }
      norm.contains("solidaridad") || norm.contains("salitreria") || norm.contains("21 de marzo") ->
        ChalcoGeography.predefinedCells.firstOrNull { it.id == "nucleo_solidaridad_chalco" }
      norm.contains("casco") || norm.contains("conchita") || norm.contains("centro") ||
        norm.contains("portal chalco") || norm.contains("villas") || norm.contains("san sebastian") ||
        norm.contains("san francisco") || norm.contains("bosques") || postalCode == "56600" ->
        ChalcoGeography.predefinedCells.firstOrNull { it.id == "nucleo_centro_chalco" }
      norm.contains("santa barbara") || postalCode == "56530" ->
        ChalcoGeography.predefinedCells.firstOrNull { it.id == "borde_santa_barbara" }
      norm.contains("palmas") || postalCode == "56535" ->
        ChalcoGeography.predefinedCells.firstOrNull { it.id == "borde_hacienda_palmas" }
      norm.contains("geovillas") || norm.contains("jesus maria") || norm.contains("la venta") ||
        postalCode == "56586" ->
        ChalcoGeography.predefinedCells.firstOrNull { it.id == "borde_geovillas_jesus_maria" }
      norm.contains("pueblo nuevo") || norm.contains("huixtoco") || postalCode == "56643" ->
        ChalcoGeography.predefinedCells.firstOrNull { it.id == "borde_pueblo_nuevo_huixtoco" }
      norm.contains("cuautlalpan") || norm.contains("cuautzingo") || postalCode in setOf("56640", "56644") ->
        ChalcoGeography.predefinedCells.firstOrNull { it.id == "borde_cuautzingo_cuautlalpan" }
      norm.contains("san lucas") || norm.contains("altamirano") || postalCode in setOf("56641", "56609") ->
        ChalcoGeography.predefinedCells.firstOrNull { it.id == "borde_altamirano_san_lucas" }
      norm.contains("chimalpa") || norm.contains("atlazalpan") || postalCode == "56620" ->
        ChalcoGeography.predefinedCells.firstOrNull { it.id == "borde_chimalpa" }
      norm.contains("huitzilzingo") || norm.contains("ayotzingo") || norm.contains("xico nuevo") ||
        postalCode in setOf("56623", "56624", "56625") ->
        ChalcoGeography.predefinedCells.firstOrNull { it.id == "borde_huitzilzingo_ayotzingo" }
      norm.contains("heroes") ->
        ChalcoGeography.predefinedCells.firstOrNull { it.id == "borde_los_heroes" }
      norm.contains("volcanes") ->
        ChalcoGeography.predefinedCells.firstOrNull { it.id == "borde_valle_volcanes" }
      norm.contains("paseos") ->
        ChalcoGeography.predefinedCells.firstOrNull { it.id == "borde_paseos_chalco" }
      norm.contains("dario martinez") || norm.contains("patio valle") || postalCode == "56619" ->
        ChalcoGeography.predefinedCells.firstOrNull { it.id == "borde_patio_valle" }
      norm.contains("tlahuac") || postalCode == "56618" ->
        ChalcoGeography.predefinedCells.firstOrNull { it.id == "borde_paradero_tlahuac" }
      norm.contains("providencia") || norm.contains("xico") || norm.contains("maria isabel") ||
        norm.contains("cerro del marques") || norm.contains("ninos heroes") ||
        postalCode in setOf("56610", "56613", "56614", "56615", "56616", "56617") ->
        ChalcoGeography.predefinedCells.firstOrNull { it.id == "borde_providencia_xico" }
      norm.contains("caseta") || norm.contains("autopista") ->
        ChalcoGeography.predefinedCells.firstOrNull { it.id == "borde_caseta_autopista" }
      else -> null
    }

    val primaryColonia = cleaned.substringBefore(",").trim().ifBlank { cleaned }
    val slug = stripAccents(primaryColonia)
      .replace(Regex("[^a-z0-9]+"), "_")
      .trim('_')
      .ifBlank { postalCode ?: "zona" }
    val zoneKey = when {
      postalCode != null -> "${slug}_$postalCode"
      matchedCell != null -> matchedCell.id
      else -> slug
    }
    val display = if (postalCode != null && !primaryColonia.contains(postalCode)) {
      "$primaryColonia ($postalCode)"
    } else {
      cleaned
    }
    return NormalizedZone(
      zoneKey = zoneKey,
      displayName = display,
      postalCode = postalCode,
      matchedCell = matchedCell,
    )
  }

  fun parseCsv(csvText: String): List<TripRecordEntity> {
    val lines = csvText
      .replace("\r\n", "\n")
      .replace("\r", "\n")
      .split("\n")
      .map { it.trim() }
      .filter { it.isNotBlank() }
    if (lines.isEmpty()) return emptyList()

    val firstRow = splitCsvLine(lines.first()).map { stripAccents(it) }
    val hasHeader = firstRow.any {
      it.contains("fecha") || it.contains("tarifa") || it.contains("destino") || it.contains("modalidad")
    }
    val headerMap = if (hasHeader) {
      firstRow.withIndex().associate { (idx, name) -> name to idx }
    } else {
      emptyMap()
    }
    val dataLines = if (hasHeader) lines.drop(1) else lines

    return dataLines.mapNotNull { line ->
      val cols = splitCsvLine(line)
      if (cols.size < 4) return@mapNotNull null

      fun col(vararg aliases: String, fallbackIdx: Int): String {
        for (alias in aliases) {
          val matchIdx = headerMap.entries.firstOrNull { it.key.contains(alias) }?.value
          if (matchIdx != null && matchIdx in cols.indices) return cols[matchIdx].trim()
        }
        return cols.getOrNull(fallbackIdx)?.trim().orEmpty()
      }

      val startStr = col("fecha_inicio", "inicio", "fecha", fallbackIdx = 0)
      val endStr = col("fecha_fin", "fin", fallbackIdx = 1)
      val minsStr = col("minutos", "duracion", fallbackIdx = 2)
      val destStr = col("destino", "zona", fallbackIdx = 4)
      val fareStr = col("tarifa", "neta", "monto", fallbackIdx = 5)
      val payStr = col("metodo", "pago", fallbackIdx = 6)
      val modStr = col("modalidad", fallbackIdx = 7)
      val statusStr = col("estado", "status", fallbackIdx = 8)
      val ratingStr = col("calificacion", "ubicacion", fallbackIdx = 9)

      val startMs = parseTimestampMs(startStr) ?: return@mapNotNull null
      val parsedMins = minsStr.replace(Regex("[^0-9.]"), "").toDoubleOrNull()
      val endMs = parseTimestampMs(endStr)
        ?: (startMs + ((parsedMins ?: DEFAULT_ESTIMATED_TRIP_MIN) * 60_000.0).toLong())
      val durationMin = ((endMs - startMs).coerceAtLeast(60_000L) / 60_000.0)
        .let { if (parsedMins != null && parsedMins > 0.0) parsedMins else it }

      val netVal = fareStr.replace(Regex("[^0-9.]"), "").toDoubleOrNull() ?: 0.0
      val payment = parsePaymentMethod(payStr)
      val modality = parseModality(modStr)
      val status = parseCompletionStatus(statusStr)
      val rating = parseRating(ratingStr)
      val normalized = normalizeZone(destStr)

      buildImportedTripEntity(
        startedAtMs = startMs,
        finishedAtMs = endMs.coerceAtLeast(startMs + 60_000L),
        durationMin = durationMin,
        normalizedDest = normalized,
        netFare = netVal,
        payment = payment,
        modality = modality,
        status = status,
        rating = rating,
      )
    }
  }

  fun parseBackupJson(jsonText: String): Pair<List<TripRecordEntity>, List<CalibratedDeadTimeCell>> {
    val trimmed = jsonText.trim()
    if (trimmed.isEmpty()) return emptyList<TripRecordEntity>() to emptyList()
    return runCatching {
      if (trimmed.startsWith("[")) {
        val arr = JSONArray(trimmed)
        parseTripsJsonArray(arr) to emptyList()
      } else {
        val obj = JSONObject(trimmed)
        val tripsArr = obj.optJSONArray("trips") ?: obj.optJSONArray("viajes") ?: JSONArray()
        val parsedMemory = when {
          obj.optJSONArray("NIVI_MEMORIA_CALIBRADA") != null ->
            parseCalibratedMemoryArray(obj.getJSONArray("NIVI_MEMORIA_CALIBRADA"))
          obj.optJSONArray("calibrated_memory") != null ->
            parseCalibratedMemoryArray(obj.getJSONArray("calibrated_memory"))
          obj.optJSONArray("memoria_calibrada") != null ->
            parseCalibratedMemoryArray(obj.getJSONArray("memoria_calibrada"))
          obj.optJSONObject("memoria_calibrada") != null ->
            parseCalibratedMemoryDictionary(obj.getJSONObject("memoria_calibrada"))
          obj.optJSONObject("NIVI_MEMORIA_CALIBRADA") != null ->
            parseCalibratedMemoryDictionary(obj.getJSONObject("NIVI_MEMORIA_CALIBRADA"))
          else -> emptyList()
        }
        parseTripsJsonArray(tripsArr) to parsedMemory
      }
    }.getOrDefault(emptyList<TripRecordEntity>() to emptyList())
  }

  fun mergeCalibratedMemory(
    recomputed: List<CalibratedDeadTimeCell>,
    baseSeed: List<CalibratedDeadTimeCell>,
  ): List<CalibratedDeadTimeCell> {
    if (baseSeed.isEmpty()) return recomputed
    if (recomputed.isEmpty()) return baseSeed
    val recomputedByKey = recomputed.associateBy { "${it.zoneKey}::${it.blockId}" }
    val merged = recomputed.toMutableList()
    for (seedCell in baseSeed) {
      val key = "${seedCell.zoneKey}::${seedCell.blockId}"
      val existing = recomputedByKey[key]
      if (existing == null || seedCell.sampleCount > existing.sampleCount) {
        if (existing != null) {
          merged.remove(existing)
        }
        merged.add(seedCell)
      }
    }
    return merged.sortedWith(
      compareByDescending<CalibratedDeadTimeCell> { it.sampleCount }
        .thenBy { it.avgDeadTimeMin }
    )
  }

  fun parseRawDidiText(rawText: String, fallbackDateKey: String): List<TripRecordEntity> {
    val cleaned = cleanOcrTypos(rawText)
    if (cleaned.isBlank()) return emptyList()

    val blockRegex = Regex("""(?i)(?=viaje\s+completado|viaje\s+cancelado|\d{4}-\d{2}-\d{2}\s+\d{2}:\d{2}|\d{1,2}/\d{1,2}/\d{2,4}\s+\d{1,2}:\d{2})""")
    val rawBlocks = cleaned.split(blockRegex).map { it.trim() }.filter { it.isNotBlank() }
    val blocks = if (rawBlocks.size <= 1) {
      cleaned.split(Regex("""\n{2,}""")).map { it.trim() }.filter { it.isNotBlank() }
    } else {
      rawBlocks
    }

    val results = mutableListOf<TripRecordEntity>()
    var syntheticOffsetMin = 0
    for (block in blocks) {
      val fareMatch = Regex("""\$\s*(\d+(?:\.\d{1,2})?)""").find(block)
      val fareVal = fareMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: continue

      val startMs = extractTimestampFromBlock(block, fallbackDateKey, syntheticOffsetMin)
      syntheticOffsetMin += 18
      val minMatch = Regex("""(\d{1,3})\s*(?:min|minutos|m\b)""", RegexOption.IGNORE_CASE).find(block)
      val durationMin = minMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.coerceIn(2.0, 120.0)
        ?: DEFAULT_ESTIMATED_TRIP_MIN
      val endMs = startMs + (durationMin * 60_000.0).toLong()

      val lower = stripAccents(block)
      val payment = when {
        lower.contains("en linea") || lower.contains("tarjeta") -> PaymentMethod.TARJETA
        else -> PaymentMethod.EFECTIVO
      }
      val modality = parseModality(block)
      val status = if (lower.contains("cancelad")) TripCompletionStatus.CANCELADO else TripCompletionStatus.COMPLETADO
      val rating = parseRating(block)

      val cpSegment = Regex("""([^,\n.;]{3,45}\b56\d{3}\b[^,\n.;]{0,25})""").find(block)?.groupValues?.getOrNull(1)
        ?: Regex("""(?i)(?:destino|hacia|a:)\s*([^\n.;]{4,55})""").find(block)?.groupValues?.getOrNull(1)
        ?: findKnownColonyPhrase(block)
        ?: "Chalco Centro 56600"

      val normalized = normalizeZone(cpSegment)
      results.add(
        buildImportedTripEntity(
          startedAtMs = startMs,
          finishedAtMs = endMs,
          durationMin = durationMin,
          normalizedDest = normalized,
          netFare = fareVal,
          payment = payment,
          modality = modality,
          status = status,
          rating = rating,
        )
      )
    }
    return results
  }

  fun recalibrateDeadTimeMemory(
    allTrips: List<TripRecordEntity>,
    nowMs: Long = System.currentTimeMillis(),
  ): List<CalibratedDeadTimeCell> {
    val completed = allTrips
      .filter { it.tripStatus == TripCompletionStatus.COMPLETADO.name && it.startedAtMs > 0L }
      .sortedBy { it.startedAtMs }

    if (completed.isEmpty()) return emptyList()

    data class Observation(
      val norm: NormalizedZone,
      val blockId: String,
      val blockName: String,
      val deadTimeMin: Double,
      val isIncorrect: Boolean,
    )

    val observations = mutableListOf<Observation>()
    val observedIndices = mutableSetOf<Int>()

    for (i in 0 until completed.lastIndex) {
      val curr = completed[i]
      val next = completed[i + 1]
      val effectiveEndMs = if (curr.finishedAtMs > curr.startedAtMs) {
        curr.finishedAtMs
      } else {
        curr.startedAtMs + (DEFAULT_ESTIMATED_TRIP_MIN * 60_000.0).toLong()
      }
      val gapMin = (next.startedAtMs - effectiveEndMs) / 60_000.0
      if (gapMin in 0.0..MAX_CONSECUTIVE_GAP_MIN) {
        val norm = normalizeZone(curr.destinationZoneName)
        val block = TariffClockAndSurveillanceEngine.currentBlock(curr.startedAtMs)
        val isIncorrect = curr.locationAccuracy == TripLocationAccuracy.INCORRECTO.name
        val adjustedGap = gapMin + if (isIncorrect) INCORRECT_DESTINATION_PENALTY_MIN else 0.0
        observations.add(
          Observation(
            norm = norm,
            blockId = block.id,
            blockName = block.name,
            deadTimeMin = adjustedGap,
            isIncorrect = isIncorrect,
          )
        )
        observedIndices.add(i)
      }
    }

    // Registra también viajes calificados "Incorrecto" sin par consecutivo < 45m para que penalicen inmediatamente esa celda
    completed.forEachIndexed { idx, trip ->
      if (idx !in observedIndices && trip.locationAccuracy == TripLocationAccuracy.INCORRECTO.name) {
        val norm = normalizeZone(trip.destinationZoneName)
        val block = TariffClockAndSurveillanceEngine.currentBlock(trip.startedAtMs)
        val baseEstimate = when (norm.matchedCell?.zoneType) {
          ZoneType.NUCLEO -> 4.5
          ZoneType.FRIA_BORDE -> 8.0
          else -> 9.0
        }
        observations.add(
          Observation(
            norm = norm,
            blockId = block.id,
            blockName = block.name,
            deadTimeMin = baseEstimate + INCORRECT_DESTINATION_PENALTY_MIN,
            isIncorrect = true,
          )
        )
      }
    }

    return observations
      .groupBy { "${it.norm.zoneKey}::${it.blockId}" }
      .values
      .map { group ->
        val first = group.first()
        val avgMin = group.map { it.deadTimeMin }.average()
        val classification = classifyDeadTime(avgMin)
        val tag = when {
          group.size >= MIN_RESPALDADA_SAMPLES -> CertaintyTag.RESPALDADA
          first.norm.matchedCell != null -> CertaintyTag.PREDICTIVA
          else -> CertaintyTag.INFO_INSUFICIENTE
        }
        CalibratedDeadTimeCell(
          zoneKey = first.norm.zoneKey,
          zoneDisplayName = first.norm.displayName,
          postalCode = first.norm.postalCode,
          matchedCellId = first.norm.matchedCell?.id,
          blockId = first.blockId,
          blockName = first.blockName,
          sampleCount = group.size,
          incorrectCount = group.count { it.isIncorrect },
          avgDeadTimeMin = avgMin,
          classification = classification,
          certaintyTag = tag,
          lastUpdatedMs = nowMs,
        )
      }
      .sortedWith(
        compareByDescending<CalibratedDeadTimeCell> { it.sampleCount }
          .thenBy { it.avgDeadTimeMin }
      )
  }

  fun classifyDeadTime(avgDeadTimeMin: Double): DeadTimeClassification = when {
    avgDeadTimeMin <= 5.0 -> DeadTimeClassification.REBOTE_RAPIDO
    avgDeadTimeMin <= 8.0 -> DeadTimeClassification.ESPERA_MODERADA
    else -> DeadTimeClassification.ZONA_FRIA_CRITICA
  }

  fun lookupRadarInsight(
    calibratedMemory: List<CalibratedDeadTimeCell>,
    geoMatch: ChalcoGeography.GeoMatch,
    blockId: String,
  ): DestinationRadarInsight {
    val cell = geoMatch.cell
    val exactBlockMatches = calibratedMemory.filter {
      it.blockId == blockId && (it.matchedCellId == cell.id || it.zoneKey == cell.id)
    }
    val cellMatches = exactBlockMatches.ifEmpty {
      calibratedMemory.filter { it.matchedCellId == cell.id || it.zoneKey == cell.id }
    }

    if (cellMatches.isNotEmpty()) {
      val totalSamples = cellMatches.sumOf { it.sampleCount }
      val weightedAvg = cellMatches.sumOf { it.avgDeadTimeMin * it.sampleCount } / totalSamples.coerceAtLeast(1)
      val cls = classifyDeadTime(weightedAvg)
      val tag = if (totalSamples >= MIN_RESPALDADA_SAMPLES) {
        CertaintyTag.RESPALDADA
      } else {
        CertaintyTag.PREDICTIVA
      }
      val scope = if (exactBlockMatches.isNotEmpty()) "en este horario" else "en tu historial"
      return DestinationRadarInsight(
        zoneName = cell.name,
        classification = cls,
        certaintyTag = tag,
        estimatedDeadTimeMin = weightedAvg,
        sampleCount = totalSamples,
        summaryText = "Tiempo muerto real ~${"%.1f".format(Locale.US, weightedAvg)} min ($totalSamples m. $scope)",
      )
    }

    return when (cell.zoneType) {
      ZoneType.NUCLEO -> DestinationRadarInsight(
        zoneName = cell.name,
        classification = DeadTimeClassification.REBOTE_RAPIDO,
        certaintyTag = CertaintyTag.PREDICTIVA,
        estimatedDeadTimeMin = 5.0,
        sampleCount = 0,
        summaryText = "Patrón Núcleo 4–6 min (aún sin 3 muestras propias en este bloque)",
      )
      ZoneType.FRIA_BORDE -> DestinationRadarInsight(
        zoneName = cell.name,
        classification = DeadTimeClassification.ESPERA_MODERADA,
        certaintyTag = CertaintyTag.PREDICTIVA,
        estimatedDeadTimeMin = 8.0,
        sampleCount = 0,
        summaryText = "Borde periférico · tolerancia máx 8 min o retorno dirigido",
      )
      ZoneType.FORANEA -> DestinationRadarInsight(
        zoneName = cell.name,
        classification = DeadTimeClassification.ZONA_FRIA_CRITICA,
        certaintyTag = CertaintyTag.INFO_INSUFICIENTE,
        estimatedDeadTimeMin = null,
        sampleCount = 0,
        summaryText = "Zona externa sin calibrar · exige protección Foránea y califica al terminar",
      )
    }
  }

  fun exportTripsToCsv(trips: List<TripRecordEntity>): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    val sb = StringBuilder()
    sb.appendLine("fecha_inicio,fecha_fin,minutos_viaje,origen,destino,tarifa_neta,metodo_pago,modalidad,estado,calificacion")
    trips.sortedBy { it.startedAtMs }.forEach { trip ->
      val start = fmt.format(trip.startedAtMs)
      val end = fmt.format(trip.finishedAtMs.coerceAtLeast(trip.startedAtMs))
      val mins = (trip.totalServiceMs / 60_000.0).roundToInt().coerceAtLeast(1)
      val origin = csvEscape(trip.destinationZoneName)
      val dest = csvEscape(trip.destinationZoneName)
      val fare = "%.2f".format(Locale.US, trip.netLiquid)
      val pay = if (trip.paymentMethod.contains("TARJETA", ignoreCase = true)) "TARJETA" else "EFECTIVO"
      val mod = when {
        trip.modality.contains("Pon", ignoreCase = true) -> "PON_TU_PRECIO"
        trip.modality.contains("Entrega", ignoreCase = true) -> "ENTREGA"
        trip.modality.contains("rápido", ignoreCase = true) || trip.modality.contains("rapido", ignoreCase = true) -> "MAS_RAPIDO"
        else -> "EXPRESS"
      }
      val status = when (trip.tripStatus) {
        TripCompletionStatus.COMPLETADO.name -> "completado"
        TripCompletionStatus.CANCELADO_SIN_RESP.name -> "cancelado_sin_resp"
        else -> "cancelado"
      }
      val rating = when (trip.locationAccuracy) {
        TripLocationAccuracy.CORRECTO.name -> "Correcto"
        TripLocationAccuracy.INCORRECTO.name -> "Incorrecto"
        else -> "Pendiente"
      }
      sb.appendLine("$start,$end,$mins,$origin,$dest,$fare,$pay,$mod,$status,$rating")
    }
    return sb.toString()
  }

  fun exportBackupJson(
    trips: List<TripRecordEntity>,
    calibratedMemory: List<CalibratedDeadTimeCell>,
    extraIncomes: List<ExtraIncomeRecord>,
    commitments: List<FinancialCommitment>,
  ): String {
    val root = JSONObject()
    root.put("version", "NIVI_BACKUP_v17.2")
    root.put("exportedAtMs", System.currentTimeMillis())
    root.put("NIVI_MEMORIA_CALIBRADA", serializeCalibratedMemoryArray(calibratedMemory))
    root.put("trips", JSONArray().apply {
      trips.forEach { t ->
        put(
          JSONObject().apply {
            put("dateKey", t.dateKey)
            put("startedAtMs", t.startedAtMs)
            put("finishedAtMs", t.finishedAtMs)
            put("modality", t.modality)
            put("paymentMethod", t.paymentMethod)
            put("context", t.context)
            put("estPickupMin", t.estPickupMin)
            put("estTripMin", t.estTripMin)
            put("totalServiceMs", t.totalServiceMs)
            put("totalKm", t.totalKm)
            put("grossShown", t.grossShown)
            put("ownRetention", t.ownRetention)
            put("netLiquid", t.netLiquid)
            put("destinationZoneId", t.destinationZoneId)
            put("destinationZoneName", t.destinationZoneName)
            put("locationAccuracy", t.locationAccuracy)
            put("tripStatus", t.tripStatus)
          }
        )
      }
    })
    root.put("extraIncomes", serializeExtraIncomes(extraIncomes))
    root.put("commitments", serializeCommitments(commitments))
    return root.toString(2)
  }

  fun serializeCalibratedMemoryArray(list: List<CalibratedDeadTimeCell>): JSONArray {
    return JSONArray().apply {
      list.forEach { cell ->
        put(
          JSONObject().apply {
            put("zoneKey", cell.zoneKey)
            put("zoneDisplayName", cell.zoneDisplayName)
            put("postalCode", cell.postalCode ?: JSONObject.NULL)
            put("matchedCellId", cell.matchedCellId ?: JSONObject.NULL)
            put("blockId", cell.blockId)
            put("blockName", cell.blockName)
            put("sampleCount", cell.sampleCount)
            put("incorrectCount", cell.incorrectCount)
            put("avgDeadTimeMin", cell.avgDeadTimeMin)
            put("classification", cell.classification.name)
            put("certaintyTag", cell.certaintyTag.name)
            put("lastUpdatedMs", cell.lastUpdatedMs)
          }
        )
      }
    }
  }

  fun parseCalibratedMemoryArray(arr: JSONArray): List<CalibratedDeadTimeCell> {
    val list = mutableListOf<CalibratedDeadTimeCell>()
    for (i in 0 until arr.length()) {
      val obj = arr.optJSONObject(i) ?: continue
      val clsName = obj.optString("classification", DeadTimeClassification.ESPERA_MODERADA.name)
      val tagName = obj.optString("certaintyTag", CertaintyTag.PREDICTIVA.name)
      list.add(
        CalibratedDeadTimeCell(
          zoneKey = obj.optString("zoneKey", "zona_$i"),
          zoneDisplayName = obj.optString("zoneDisplayName", "Zona"),
          postalCode = obj.optString("postalCode").takeIf { it.isNotBlank() && it != "null" },
          matchedCellId = obj.optString("matchedCellId").takeIf { it.isNotBlank() && it != "null" },
          blockId = obj.optString("blockId", "pico_matutino"),
          blockName = obj.optString("blockName", "Pico Matutino"),
          sampleCount = obj.optInt("sampleCount", 1),
          incorrectCount = obj.optInt("incorrectCount", 0),
          avgDeadTimeMin = obj.optDouble("avgDeadTimeMin", 5.0),
          classification = runCatching { DeadTimeClassification.valueOf(clsName) }
            .getOrDefault(DeadTimeClassification.ESPERA_MODERADA),
          certaintyTag = runCatching { CertaintyTag.valueOf(tagName) }
            .getOrDefault(CertaintyTag.PREDICTIVA),
          lastUpdatedMs = obj.optLong("lastUpdatedMs", 0L),
        )
      )
    }
    return list
  }

  fun parseCalibratedMemoryDictionary(dict: JSONObject): List<CalibratedDeadTimeCell> {
    val list = mutableListOf<CalibratedDeadTimeCell>()
    val keys = dict.keys()
    while (keys.hasNext()) {
      val compositeKey = keys.next()
      val obj = dict.optJSONObject(compositeKey) ?: continue
      val rawZone = obj.optString("zona", compositeKey.substringBefore("__")).trim()
      val rawBlock = obj.optString("bloque", compositeKey.substringAfter("__", "PICO_MATUTINO")).trim()
      val blockId = rawBlock.lowercase(Locale.US)
      val blockName = TariffClockAndSurveillanceEngine.timeBlocks
        .firstOrNull { it.id == blockId }?.name
        ?: rawBlock.replace('_', ' ').lowercase(Locale.US).replaceFirstChar { it.uppercase() }

      val (displayName, postalCode, matchedCellId) = mapSemanticMacroZone(rawZone)
      val samples = obj.optInt("muestras", 1).coerceAtLeast(1)
      val avg = obj.optDouble("promedioTiempoMuerto", 5.0)
      val clsName = obj.optString("clasificacion", classifyDeadTime(avg).name)
      val cls = runCatching { DeadTimeClassification.valueOf(clsName) }
        .getOrDefault(classifyDeadTime(avg))
      val certaintyRaw = obj.optString("certeza", "").uppercase(Locale.US)
      val certainty = when {
        certaintyRaw.contains("RESPALDADA") -> CertaintyTag.RESPALDADA
        certaintyRaw.contains("PREDICTIVA") -> CertaintyTag.PREDICTIVA
        certaintyRaw.contains("INSUFICIENTE") -> CertaintyTag.INFO_INSUFICIENTE
        samples >= MIN_RESPALDADA_SAMPLES -> CertaintyTag.RESPALDADA
        else -> CertaintyTag.PREDICTIVA
      }
      list.add(
        CalibratedDeadTimeCell(
          zoneKey = rawZone.lowercase(Locale.US),
          zoneDisplayName = displayName,
          postalCode = postalCode,
          matchedCellId = matchedCellId,
          blockId = blockId,
          blockName = blockName,
          sampleCount = samples,
          incorrectCount = if (cls == DeadTimeClassification.ZONA_FRIA_CRITICA) 1 else 0,
          avgDeadTimeMin = avg,
          classification = cls,
          certaintyTag = certainty,
        )
      )
    }
    return list.sortedWith(
      compareByDescending<CalibratedDeadTimeCell> { it.sampleCount }
        .thenBy { it.avgDeadTimeMin }
    )
  }

  private fun mapSemanticMacroZone(rawZone: String): Triple<String, String?, String?> {
    val norm = rawZone.uppercase(Locale.US)
    return when {
      norm.contains("TRIANGULO_1") || norm.contains("CENTRO_56600") ->
        Triple("Triángulo 1 · Centro / Casco (56600)", "56600", "nucleo_centro_chalco")
      norm.contains("JARDINES") || norm.contains("CULTURAS") || norm.contains("56607") ->
        Triple("Triángulo 2 · Jardines / Culturas (56607)", "56607", "nucleo_jacalones_culturas")
      norm.contains("JACALONES") || norm.contains("UNION") || norm.contains("56604") ->
        Triple("Triángulo 2 · Jacalones / Unión (56604)", "56604", "nucleo_jacalones_culturas")
      norm.contains("EJE_TRONCAL") || norm.contains("ALIMENTADOR") ->
        Triple("Eje Troncal Alimentador (56600/56500)", "56600", "nucleo_plaza_patio_chalco")
      norm.contains("VALLE_CHALCO") ->
        Triple("Corredor Valle de Chalco (56610–56617)", "56616", "borde_providencia_xico")
      norm.contains("IXTAPALUCA") || norm.contains("BORDE_IXTAPALUCA") ->
        Triple("Borde Ixtapaluca / Periferia (56530)", "56530", "borde_santa_barbara")
      norm.contains("CORREDOR_SUR") || norm.contains("PUEBLOS") ->
        Triple("Corredor Sur Pueblos / Xico Nuevo", "56625", "borde_huitzilzingo_ayotzingo")
      else -> {
        val z = normalizeZone(rawZone)
        Triple(z.displayName, z.postalCode, z.matchedCell?.id)
      }
    }
  }

  fun serializeExtraIncomes(list: List<ExtraIncomeRecord>): JSONArray {
    return JSONArray().apply {
      list.forEach { item ->
        put(
          JSONObject().apply {
            put("id", item.id)
            put("title", item.title)
            put("amountMxn", item.amountMxn)
            put("type", item.type.name)
            put("dateKey", item.dateKey)
            put("timestampMs", item.timestampMs)
          }
        )
      }
    }
  }

  fun parseExtraIncomes(rawJson: String?): List<ExtraIncomeRecord> {
    if (rawJson.isNullOrBlank()) return emptyList()
    return runCatching {
      val arr = JSONArray(rawJson)
      (0 until arr.length()).mapNotNull { i ->
        val obj = arr.optJSONObject(i) ?: return@mapNotNull null
        ExtraIncomeRecord(
          id = obj.optString("id"),
          title = obj.optString("title"),
          amountMxn = obj.optDouble("amountMxn", 0.0),
          type = runCatching { ExtraIncomeType.valueOf(obj.optString("type")) }.getOrDefault(ExtraIncomeType.EXTERNO),
          dateKey = obj.optString("dateKey"),
          timestampMs = obj.optLong("timestampMs", 0L),
        )
      }
    }.getOrDefault(emptyList())
  }

  fun serializeCommitments(list: List<FinancialCommitment>): JSONArray {
    return JSONArray().apply {
      list.forEach { c ->
        put(
          JSONObject().apply {
            put("id", c.id)
            put("title", c.title)
            put("amountMxn", c.amountMxn)
            put("frequency", c.frequency.name)
            put("dueDateKey", c.dueDateKey)
            put("isPaid", c.isPaid)
          }
        )
      }
    }
  }

  fun parseCommitments(rawJson: String?): List<FinancialCommitment> {
    if (rawJson.isNullOrBlank()) return emptyList()
    return runCatching {
      val arr = JSONArray(rawJson)
      (0 until arr.length()).mapNotNull { i ->
        val obj = arr.optJSONObject(i) ?: return@mapNotNull null
        FinancialCommitment(
          id = obj.optString("id"),
          title = obj.optString("title"),
          amountMxn = obj.optDouble("amountMxn", 0.0),
          frequency = runCatching { CommitmentFrequency.valueOf(obj.optString("frequency")) }
            .getOrDefault(CommitmentFrequency.SEMANAL),
          dueDateKey = obj.optString("dueDateKey"),
          isPaid = obj.optBoolean("isPaid", false),
        )
      }
    }.getOrDefault(emptyList())
  }

  private fun parseTripsJsonArray(arr: JSONArray): List<TripRecordEntity> {
    val list = mutableListOf<TripRecordEntity>()
    for (i in 0 until arr.length()) {
      val obj = arr.optJSONObject(i) ?: continue
      val startedAtMs = when {
        obj.has("startedAtMs") -> obj.optLong("startedAtMs")
        obj.has("fecha_inicio") -> parseTimestampMs(obj.optString("fecha_inicio")) ?: continue
        else -> continue
      }
      val mins = obj.optDouble("minutos_viaje", obj.optDouble("estTripMin", DEFAULT_ESTIMATED_TRIP_MIN))
      val finishedAtMs = when {
        obj.has("finishedAtMs") -> obj.optLong("finishedAtMs")
        obj.has("fecha_fin") -> parseTimestampMs(obj.optString("fecha_fin"))
          ?: (startedAtMs + (mins * 60_000.0).toLong())
        else -> startedAtMs + (mins * 60_000.0).toLong()
      }
      val destRaw = obj.optString("destinationZoneName", obj.optString("destino", "Chalco Centro"))
      val norm = normalizeZone(destRaw)
      val netVal = obj.optDouble("netLiquid", obj.optDouble("tarifa_neta", 0.0))
      val pay = parsePaymentMethod(obj.optString("paymentMethod", obj.optString("metodo_pago", "EFECTIVO")))
      val mod = parseModality(obj.optString("modality", obj.optString("modalidad", "PON_TU_PRECIO")))
      val status = parseCompletionStatus(obj.optString("tripStatus", obj.optString("estado", "COMPLETADO")))
      val rating = parseRating(obj.optString("locationAccuracy", obj.optString("calificacion", "PENDIENTE")))

      list.add(
        buildImportedTripEntity(
          startedAtMs = startedAtMs,
          finishedAtMs = finishedAtMs.coerceAtLeast(startedAtMs + 60_000L),
          durationMin = ((finishedAtMs - startedAtMs).coerceAtLeast(60_000L) / 60_000.0),
          normalizedDest = norm,
          netFare = netVal,
          payment = pay,
          modality = mod,
          status = status,
          rating = rating,
        )
      )
    }
    return list
  }

  private fun buildImportedTripEntity(
    startedAtMs: Long,
    finishedAtMs: Long,
    durationMin: Double,
    normalizedDest: NormalizedZone,
    netFare: Double,
    payment: PaymentMethod,
    modality: Modality,
    status: TripCompletionStatus,
    rating: TripLocationAccuracy,
  ): TripRecordEntity {
    val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(startedAtMs)
    val grossShown = if (payment == PaymentMethod.TARJETA && netFare > 0.0) {
      netFare / NiviConstants.CARD_NET_FACTOR
    } else {
      netFare
    }
    val retention = if (payment == PaymentMethod.TARJETA) grossShown * NiviConstants.CARD_OWN_RETENTION_RATE else 0.0
    val crossTax = if (payment == PaymentMethod.EFECTIVO) grossShown * 0.035 else 0.0
    val totalMs = (finishedAtMs - startedAtMs).coerceAtLeast((durationMin * 60_000.0).toLong()).coerceAtLeast(60_000L)
    val block = TariffClockAndSurveillanceEngine.currentBlock(startedAtMs)
    val estPickupMin = (durationMin * 0.22).coerceIn(2.0, 5.0)
    val estTripMin = (durationMin - estPickupMin).coerceAtLeast(2.0)

    return TripRecordEntity(
      dateKey = dateKey,
      startedAtMs = startedAtMs,
      finishedAtMs = finishedAtMs,
      modality = modality.label,
      paymentMethod = payment.label,
      context = if (normalizedDest.matchedCell?.zoneType == ZoneType.FORANEA) {
        TariffContext.FORANEA.label
      } else {
        block.suggestedContext.label
      },
      estPickupMin = estPickupMin,
      estTripMin = estTripMin,
      actualPickupMs = (estPickupMin * 60_000.0).toLong(),
      actualWaitMs = 0L,
      actualTripMs = (totalMs - (estPickupMin * 60_000.0).toLong()).coerceAtLeast(60_000L),
      totalServiceMs = totalMs,
      totalKm = (durationMin * 0.32).coerceAtLeast(1.0),
      grossShown = grossShown,
      ownRetention = retention,
      crossTaxAdjustment = crossTax,
      netLiquid = netFare,
      destinationZoneId = normalizedDest.matchedCell?.id ?: normalizedDest.zoneKey,
      destinationZoneName = normalizedDest.displayName,
      destinationLat = normalizedDest.matchedCell?.centerLat,
      destinationLon = normalizedDest.matchedCell?.centerLon,
      locationAccuracy = rating.name,
      tripStatus = status.name,
    )
  }

  private fun parseTimestampMs(raw: String): Long? {
    val clean = raw.trim()
    if (clean.isBlank()) return null
    val patterns = listOf(
      "yyyy-MM-dd HH:mm:ss",
      "yyyy-MM-dd HH:mm",
      "yyyy-MM-dd'T'HH:mm:ss",
      "dd/MM/yyyy HH:mm:ss",
      "dd/MM/yyyy HH:mm",
    )
    for (p in patterns) {
      val parsed = runCatching {
        SimpleDateFormat(p, Locale.US).apply { isLenient = false }.parse(clean)?.time
      }.getOrNull()
      if (parsed != null) return parsed
    }
    return null
  }

  private fun extractTimestampFromBlock(block: String, fallbackDateKey: String, offsetMin: Int): Long {
    val fullDateMatch = Regex("""(\d{4}-\d{2}-\d{2}\s+\d{2}:\d{2}(?::\d{2})?|\d{1,2}/\d{1,2}/\d{2,4}\s+\d{1,2}:\d{2})""").find(block)
    if (fullDateMatch != null) {
      parseTimestampMs(fullDateMatch.groupValues[1])?.let { return it }
    }
    val timeMatch = Regex("""(\d{1,2}):(\d{2})(?:\s*(a\.?\s*m\.?|p\.?\s*m\.?))?""", RegexOption.IGNORE_CASE).find(block)
    if (timeMatch != null) {
      var h = timeMatch.groupValues[1].toIntOrNull() ?: 8
      val m = timeMatch.groupValues[2].toIntOrNull() ?: 0
      val ampm = timeMatch.groupValues[3].lowercase(Locale.US)
      if (ampm.contains("p") && h < 12) h += 12
      if (ampm.contains("a") && h == 12) h = 0
      val formatted = "$fallbackDateKey %02d:%02d:00".format(Locale.US, h.coerceIn(0, 23), m.coerceIn(0, 59))
      parseTimestampMs(formatted)?.let { return it }
    }
    val base = parseTimestampMs("$fallbackDateKey 08:00:00") ?: System.currentTimeMillis()
    return base + offsetMin * 60_000L
  }

  private fun findKnownColonyPhrase(block: String): String? {
    val keywords = listOf(
      "Casco de San Juan", "Chalco Centro", "Emiliano Zapata", "La Conchita",
      "Jardines de Chalco", "Culturas de México", "Jacalones", "Unión de Guadalupe",
      "La Bomba", "Santa Bárbara", "Hacienda Las Palmas", "Geovillas",
      "Pueblo Nuevo", "Huixtoco", "Cuautlalpan", "Cuautzingo",
      "Providencia", "San Miguel Xico", "Darío Martínez", "Los Héroes", "Tláhuac",
    )
    return keywords.firstOrNull { block.contains(it, ignoreCase = true) }
  }

  private fun parsePaymentMethod(raw: String): PaymentMethod {
    val norm = stripAccents(raw)
    return if (norm.contains("tarjeta") || norm.contains("linea") || norm.contains("card")) {
      PaymentMethod.TARJETA
    } else {
      PaymentMethod.EFECTIVO
    }
  }

  private fun parseModality(raw: String): Modality {
    val norm = stripAccents(cleanOcrTypos(raw))
    return when {
      norm.contains("pon") || norm.contains("precio") -> Modality.PON_TU_PRECIO
      norm.contains("entrega") -> Modality.ENTREGA
      norm.contains("rapido") -> Modality.MAS_RAPIDO
      else -> Modality.EXPRESS
    }
  }

  private fun parseCompletionStatus(raw: String): TripCompletionStatus {
    val norm = stripAccents(raw)
    return when {
      norm.contains("sin_resp") || norm.contains("sin resp") -> TripCompletionStatus.CANCELADO_SIN_RESP
      norm.contains("cancel") -> TripCompletionStatus.CANCELADO
      else -> TripCompletionStatus.COMPLETADO
    }
  }

  private fun parseRating(raw: String): TripLocationAccuracy {
    val norm = stripAccents(raw)
    return when {
      norm.contains("incorrect") -> TripLocationAccuracy.INCORRECTO
      norm.contains("correct") -> TripLocationAccuracy.CORRECTO
      else -> TripLocationAccuracy.PENDIENTE
    }
  }

  private fun splitCsvLine(line: String): List<String> {
    val result = mutableListOf<String>()
    val current = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < line.length) {
      val c = line[i]
      if (c == '"') {
        if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
          current.append('"')
          i++
        } else {
          inQuotes = !inQuotes
        }
      } else if (c == ',' && !inQuotes) {
        result.add(current.toString())
        current.clear()
      } else {
        current.append(c)
      }
      i++
    }
    result.add(current.toString())
    return result
  }

  private fun csvEscape(value: String): String {
    return if (value.contains(',') || value.contains('"') || value.contains('\n')) {
      "\"${value.replace("\"", "\"\"")}\""
    } else {
      value
    }
  }
}
