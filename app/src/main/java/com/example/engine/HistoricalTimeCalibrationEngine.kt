package com.example.engine

import com.example.data.local.TripRecordEntity
import com.example.domain.CertaintyTag
import com.example.domain.TimeCalibrationBlockSummary
import com.example.domain.TimeCalibrationSnapshot
import com.example.domain.TripCompletionStatus

/**
 * Motor determinista de aprendizaje histórico Estimado DiDi vs. Tiempo Real (Reglas #9, #12 y #15).
 * Nunca modifica los registros originales; calcula un factor de tráfico solo cuando existen >= 3 viajes
 * completados válidos para respaldar la muestra.
 */
object HistoricalTimeCalibrationEngine {

  private const val MIN_SAMPLES_REQUIRED = 3
  private const val MIN_DELAY_THRESHOLD = 1.04 // Solo corrige si la demora real media supera +4%
  private const val MAX_APPLIED_FACTOR = 1.45

  private data class Sample(
    val blockId: String,
    val zoneId: String,
    val estTotalMin: Double,
    val actualTotalMin: Double,
    val ratio: Double,
  )

  fun computeSnapshot(
    completedOrAllTrips: List<TripRecordEntity>,
    currentBlockId: String,
    currentZoneId: String,
  ): TimeCalibrationSnapshot {
    val validSamples = completedOrAllTrips.mapNotNull { trip ->
      if (trip.tripStatus != TripCompletionStatus.COMPLETADO.name) return@mapNotNull null
      val estTotalMin = trip.estPickupMin + trip.estTripMin
      val actualTotalMin = trip.totalServiceMs / 60_000.0
      if (estTotalMin < 1.0 || actualTotalMin < 1.0) return@mapNotNull null
      val ratio = (actualTotalMin / estTotalMin).coerceIn(0.75, 2.00)
      val blockId = TariffClockAndSurveillanceEngine.currentBlock(trip.startedAtMs).id
      Sample(
        blockId = blockId,
        zoneId = trip.destinationZoneId,
        estTotalMin = estTotalMin,
        actualTotalMin = actualTotalMin,
        ratio = ratio,
      )
    }

    val totalCount = validSamples.size
    val blockAndZone = validSamples.filter { it.blockId == currentBlockId && it.zoneId == currentZoneId }
    val blockOnly = validSamples.filter { it.blockId == currentBlockId }

    val (chosenSamples, tag, scopeLabel) = when {
      blockAndZone.size >= MIN_SAMPLES_REQUIRED -> Triple(
        blockAndZone,
        CertaintyTag.RESPALDADA,
        "Bloque + Zona",
      )
      blockOnly.size >= MIN_SAMPLES_REQUIRED -> Triple(
        blockOnly,
        CertaintyTag.RESPALDADA,
        "Bloque horario",
      )
      validSamples.size >= MIN_SAMPLES_REQUIRED -> Triple(
        validSamples,
        CertaintyTag.PREDICTIVA,
        "Promedio general",
      )
      else -> Triple(
        emptyList(),
        CertaintyTag.INFO_INSUFICIENTE,
        "Aprendiendo ($totalCount/$MIN_SAMPLES_REQUIRED viajes)",
      )
    }

    val rawRatio = if (chosenSamples.isNotEmpty()) {
      chosenSamples.map { it.ratio }.average()
    } else {
      1.0
    }
    val appliedFactor = if (chosenSamples.size >= MIN_SAMPLES_REQUIRED && rawRatio >= MIN_DELAY_THRESHOLD) {
      rawRatio.coerceIn(1.0, MAX_APPLIED_FACTOR)
    } else {
      1.0
    }

    val summaries = TariffClockAndSurveillanceEngine.timeBlocks.mapNotNull { block ->
      val group = validSamples.filter { it.blockId == block.id }
      if (group.isEmpty()) return@mapNotNull null
      TimeCalibrationBlockSummary(
        blockId = block.id,
        blockName = block.name,
        tripCount = group.size,
        avgEstimatedMin = group.map { it.estTotalMin }.average(),
        avgActualMin = group.map { it.actualTotalMin }.average(),
        ratio = group.map { it.ratio }.average(),
      )
    }

    return TimeCalibrationSnapshot(
      appliedFactor = appliedFactor,
      rawRatio = rawRatio,
      sampleCount = chosenSamples.size,
      totalCompletedSamples = totalCount,
      certaintyTag = tag,
      scopeLabel = scopeLabel,
      blockSummaries = summaries,
    )
  }
}
