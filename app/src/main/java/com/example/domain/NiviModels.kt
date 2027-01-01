package com.example.domain

enum class NiviTab(val label: String) {
  INICIO("INICIO"),
  OFERTAS("OFERTAS"),
  VIAJES("VIAJES"),
  GESTION("GESTIÓN"),
}

enum class ShiftStatus(val label: String) {
  SIN_INICIAR("SIN INICIAR"),
  CONECTADO("CONECTADO"),
  PAUSADO("EN PAUSA"),
  FINALIZADO("FINALIZADA"),
}

enum class Modality(val label: String, val requiresFareInput: Boolean) {
  PON_TU_PRECIO("Pon tu Precio", false),
  EXPRESS("Express", true),
  ENTREGA("Entrega", true),
  MAS_RAPIDO("Más rápido", true),
}

enum class PaymentMethod(val label: String) {
  EFECTIVO("EFECTIVO"),
  TARJETA("TARJETA"),
}

enum class QuickDestinationTarget(val label: String) {
  NUCLEO("Núcleo"),
  PERIFERIA("Periferia"),
  CDMX("CDMX"),
}

enum class TariffContext(val label: String) {
  BASE("BASE"),
  DINAMICA("DINÁMICA"),
  SUPER("SÚPER"),
  FORANEA("FORÁNEA"),
}

enum class ProfitTier(val label: String, val hourlyMxn: Double, val perMinMxn: Double) {
  MINIMA("Mínima", 100.0, 1.67),
  ESTANDAR("Estándar", 200.0, 3.33),
  PICO("Pico", 300.0, 5.00),
}

enum class CertaintyTag(val badge: String) {
  RESPALDADA("[RESPALDADA]"),
  PREDICTIVA("[PREDICTIVA]"),
  INFO_INSUFICIENTE("[INFO INSUFICIENTE]"),
}

enum class ZoneType(val label: String) {
  NUCLEO("Polígono Central"),
  FRIA_BORDE("Zona Fría / Borde"),
  FORANEA("Territorio No Estudiado"),
}

enum class OfferVerdict(val label: String) {
  VERDE("ACEPTA"),
  AMBAR("CONTRAOFERTA"),
  ROJO("RECHAZA"),
}

enum class TripStage(val label: String) {
  IDLE("SIN VIAJE"),
  RUMBO_RECOGER("RUMBO A RECOGER"),
  ESPERA_PASAJERO("ESPERA PASAJERO"),
  EN_VIAJE("EN RECORRIDO"),
}

enum class TripLocationAccuracy(val label: String) {
  PENDIENTE("Sin calificar"),
  CORRECTO("Correcto"),
  INCORRECTO("Incorrecto"),
}

data class GeoCell(
  val id: String,
  val name: String,
  val municipality: String,
  val zoneType: ZoneType,
  val centerLat: Double,
  val centerLon: Double,
  val radiusKm: Double,
  val demandSummary: String,
)

data class TimeBlock(
  val id: String,
  val name: String,
  val startMinuteOfDay: Int,
  val endMinuteOfDay: Int,
  val suggestedContext: TariffContext,
  val demandLevel: String,
  val description: String,
  val isHighTariffWindow: Boolean,
)

enum class OperationalEngineState(val badgeLabel: String) {
  DESCONECTADO("🟡 DESCONECTADO · Pre-turno"),
  EN_LINEA_RADAR("🟢 EN LÍNEA · Radar Activo"),
  OFERTA_ENTRANTE("⚡ OFERTA ENTRANTE · <5s"),
  EN_RUTA_MONITOREO("🚗 EN RUTA · Monitoreo"),
  RECTA_FINAL("🏁 RECTA FINAL · -4 a -1 min"),
  FUERA_DE_ZONA_RETORNO("🧭 PERIFERIA · Modo Retorno"),
}

data class PredictiveStateDirective(
  val state: OperationalEngineState,
  val certaintyTag: CertaintyTag,
  val whatToDo: String,
  val whereToGo: String,
  val whatToExpect: String,
  val spokenGuidance: String,
  val shortBadge: String,
  val fingerprint: String,
)

data class IdleGuidanceDirective(
  val actionWhatToDo: String,
  val whereToGo: String,
  val shortPillLabel: String,
  val voiceSummary: String,
  val fingerprint: String = "",
  val whatToExpect: String = "",
  val certaintyTag: CertaintyTag = CertaintyTag.RESPALDADA,
)

data class SurveillanceAlert(
  val id: String,
  val tag: CertaintyTag,
  val title: String,
  val message: String,
  val voicePhrase: String,
  val recommendedContext: TariffContext? = null,
  val fingerprint: String,
  val timestampMs: Long,
  val actionWhatToDo: String = "",
  val whereToGo: String = "",
)

data class OfferDraft(
  val modality: Modality = Modality.EXPRESS,
  val paymentMethod: PaymentMethod = PaymentMethod.EFECTIVO,
  val destinationTarget: QuickDestinationTarget = QuickDestinationTarget.NUCLEO,
  val context: TariffContext = TariffContext.BASE,
  val isNoResponsibility: Boolean = false,
  val isLongPickupOver8Min: Boolean = false,
  val totalMinText: String = "",
  val totalKmText: String = "",
  val pickupMinText: String = "",
  val tripMinText: String = "",
  val pickupKmText: String = "",
  val tripKmText: String = "",
  val offeredFareText: String = "",
  val activeFieldIndex: Int = 0, // 0=$ Tarifa, 1=MinTotales, 2=KmTotales(opc)
  val isManualContextOverride: Boolean = false,
  val profitTierOverride: ProfitTier? = null,
) {
  val pickupMin: Double get() = pickupMinText.toDoubleOrNull() ?: 0.0
  val tripMin: Double get() = tripMinText.toDoubleOrNull() ?: 0.0
  val pickupKm: Double get() = pickupKmText.toDoubleOrNull() ?: 0.0
  val tripKm: Double get() = tripKmText.toDoubleOrNull() ?: 0.0
  val offeredFare: Double get() = offeredFareText.toDoubleOrNull() ?: 0.0

  val minTotal: Double
    get() = if (totalMinText.isNotBlank()) {
      totalMinText.toDoubleOrNull() ?: 0.0
    } else {
      pickupMin + tripMin
    }

  val kmTotal: Double
    get() = if (totalKmText.isNotBlank()) {
      totalKmText.toDoubleOrNull() ?: 0.0
    } else {
      pickupKm + tripKm
    }

  val effectiveKmForQuickEval: Double
    get() = if (kmTotal > 0.0) {
      kmTotal
    } else {
      val mins = minTotal.coerceAtLeast(1.0)
      when (destinationTarget) {
        QuickDestinationTarget.NUCLEO -> (mins * 0.30).coerceAtLeast(1.2)
        QuickDestinationTarget.PERIFERIA -> (mins * 0.45).coerceAtLeast(3.5)
        QuickDestinationTarget.CDMX -> (mins * 0.72).coerceAtLeast(12.0)
      }
    }

  val effectivePickupMinForTrip: Double
    get() = when {
      pickupMinText.isNotBlank() -> pickupMin
      isLongPickupOver8Min -> minOf(9.0, (minTotal * 0.40).coerceAtLeast(1.0))
      else -> (minTotal * 0.25).coerceIn(2.0, 5.0).coerceAtMost((minTotal * 0.45).coerceAtLeast(1.0))
    }

  val effectiveTripMinForTrip: Double
    get() = if (tripMinText.isNotBlank()) {
      tripMin
    } else {
      (minTotal - effectivePickupMinForTrip).coerceAtLeast(1.0)
    }

  val effectivePickupKmForTrip: Double
    get() = if (pickupKmText.isNotBlank()) {
      pickupKm
    } else {
      (effectiveKmForQuickEval * 0.22).coerceAtMost(effectiveKmForQuickEval * 0.45)
    }

  val effectiveTripKmForTrip: Double
    get() = if (tripKmText.isNotBlank()) {
      tripKm
    } else {
      (effectiveKmForQuickEval - effectivePickupKmForTrip).coerceAtLeast(0.1)
    }

  val isLongPickup: Boolean
    get() = isLongPickupOver8Min || pickupMin > NiviConstants.MAX_PICKUP_MINUTES
}

data class OfferEvaluation(
  val verdict: OfferVerdict,
  val tag: CertaintyTag,
  val voicePhrase: String,
  val headline: String,
  val detail: String,
  val minTotal: Double,
  val kmTotal: Double,
  val targetCashFare: Double,
  val suggestedCounterFare: Double,
  val grossShownFare: Double,
  val retentionOwn: Double,
  val crossTaxAdjustment: Double,
  val netLiquidFare: Double,
  val ratePerMin: Double,
  val ratePerHour: Double,
  val isChainedEval: Boolean,
  val pendingChainedMin: Double?,
  val timestampMs: Long,
  val rawMinTotal: Double = minTotal,
  val historicalTimeFactor: Double = 1.0,
  val historicalSampleCount: Int = 0,
)

data class TimeCalibrationBlockSummary(
  val blockId: String,
  val blockName: String,
  val tripCount: Int,
  val avgEstimatedMin: Double,
  val avgActualMin: Double,
  val ratio: Double,
)

data class TimeCalibrationSnapshot(
  val appliedFactor: Double = 1.0,
  val rawRatio: Double = 1.0,
  val sampleCount: Int = 0,
  val totalCompletedSamples: Int = 0,
  val certaintyTag: CertaintyTag = CertaintyTag.INFO_INSUFICIENTE,
  val scopeLabel: String = "Aprendiendo (0/3 viajes)",
  val blockSummaries: List<TimeCalibrationBlockSummary> = emptyList(),
)

data class QueuedTripDraft(
  val id: String,
  val modality: Modality,
  val paymentMethod: PaymentMethod,
  val context: TariffContext,
  val estPickupMin: Double,
  val estTripMin: Double,
  val estPickupKm: Double,
  val estTripKm: Double,
  val agreedGrossFare: Double,
  val retentionOwn: Double,
  val crossTaxAdjustment: Double,
  val netLiquidFare: Double,
  val tPendienteMin: Double,
  val queuedAtMs: Long,
)

data class ActiveTripState(
  val tripId: String,
  val modality: Modality,
  val paymentMethod: PaymentMethod,
  val context: TariffContext,
  val estPickupMin: Double,
  val estTripMin: Double,
  val estPickupKm: Double,
  val estTripKm: Double,
  val agreedGrossFare: Double,
  val retentionOwn: Double,
  val crossTaxAdjustment: Double,
  val netLiquidFare: Double,
  val stage: TripStage,
  val serviceStartMs: Long,
  val pickupStageStartMs: Long,
  val waitStageStartMs: Long = 0L,
  val tripStageStartMs: Long = 0L,
  val arrivalLat: Double? = null,
  val arrivalLon: Double? = null,
  val arrivalZoneName: String? = null,
  val wait3MinSpoken: Boolean = false,
  val wait5MinSpoken: Boolean = false,
  val chainedAlertSpoken: Boolean = false,
  val queuedTrip: QueuedTripDraft? = null,
)

data class PhasedBonusPhase(
  val phaseNumber: Int,
  val targetTrips: Int,
  val rewardMxn: Double,
)

data class PhasedBonusConfig(
  val active: Boolean = true,
  val startMinuteOfDay: Int = 17 * 60 + 30, // 17:30
  val endMinuteOfDay: Int = 22 * 60 + 30, // 22:30
  val phase1Trips: Int = 6,
  val phase1RewardMxn: Double = 120.0,
  val phase2Trips: Int = 12,
  val phase2RewardMxn: Double = 240.0,
  val phase3Trips: Int = 18,
  val phase3RewardMxn: Double = 380.0,
  val isIncrementalStages: Boolean = false,
) {
  fun enabledPhases(): List<PhasedBonusPhase> {
    val list = mutableListOf<PhasedBonusPhase>()
    if (isIncrementalStages) {
      var accTrips = 0
      var accReward = 0.0
      if (phase1Trips > 0) {
        accTrips += phase1Trips
        accReward += phase1RewardMxn.coerceAtLeast(0.0)
        list.add(PhasedBonusPhase(1, accTrips, accReward))
      }
      if (phase2Trips > 0) {
        accTrips += phase2Trips
        accReward += phase2RewardMxn.coerceAtLeast(0.0)
        list.add(PhasedBonusPhase(list.size + 1, accTrips, accReward))
      }
      if (phase3Trips > 0) {
        accTrips += phase3Trips
        accReward += phase3RewardMxn.coerceAtLeast(0.0)
        list.add(PhasedBonusPhase(list.size + 1, accTrips, accReward))
      }
    } else {
      if (phase1Trips > 0) list.add(PhasedBonusPhase(1, phase1Trips, phase1RewardMxn))
      if (phase2Trips > phase1Trips) list.add(PhasedBonusPhase(2, phase2Trips, phase2RewardMxn))
      if (phase3Trips > maxOf(phase1Trips, phase2Trips)) list.add(PhasedBonusPhase(3, phase3Trips, phase3RewardMxn))
    }
    return if (list.isEmpty()) listOf(PhasedBonusPhase(1, 6, 120.0)) else list
  }

  fun evaluate(completedTrips: Int, nowMs: Long): PhasedBonusStatus {
    val cal = java.util.Calendar.getInstance().apply { timeInMillis = nowMs }
    val secNow = cal.get(java.util.Calendar.HOUR_OF_DAY) * 3600 +
      cal.get(java.util.Calendar.MINUTE) * 60 +
      cal.get(java.util.Calendar.SECOND)
    val startSec = startMinuteOfDay * 60
    val endSec = endMinuteOfDay * 60

    val inWindow: Boolean
    val isPending: Boolean
    val remainingMs: Long

    if (endSec >= startSec) {
      inWindow = secNow in startSec..endSec
      isPending = secNow < startSec
      remainingMs = when {
        inWindow -> (endSec - secNow) * 1000L
        isPending -> (startSec - secNow) * 1000L
        else -> 0L
      }
    } else {
      // Ventana que cruza medianoche
      inWindow = secNow >= startSec || secNow <= endSec
      isPending = !inWindow
      remainingMs = if (inWindow) {
        if (secNow >= startSec) ((86400 - secNow) + endSec) * 1000L else (endSec - secNow) * 1000L
      } else {
        (startSec - secNow) * 1000L
      }
    }

    val phases = enabledPhases()
    val currentPhase = phases.firstOrNull { completedTrips < it.targetTrips } ?: phases.last()
    val maxPhase = phases.last()
    val earnedReward = phases.lastOrNull { completedTrips >= it.targetTrips }?.rewardMxn ?: 0.0
    val allCompleted = completedTrips >= maxPhase.targetTrips

    val remainingHoursForPace = if (inWindow) {
      (remainingMs / 3_600_000.0).coerceAtLeast(0.083)
    } else {
      val durationSec = if (endSec >= startSec) endSec - startSec else (86400 - startSec + endSec)
      (durationSec / 3600.0).coerceAtLeast(0.5)
    }
    val tripsLeftForPhase = (currentPhase.targetTrips - completedTrips).coerceAtLeast(0)
    val requiredTripsPerHour = if (tripsLeftForPhase > 0) tripsLeftForPhase / remainingHoursForPace else 0.0

    // Motor de Bonos por Fases:
    // Bono promedio por viaje restante = Monto Total Restante / Viajes Faltantes
    // Ritmo obligatorio = Viajes Faltantes / Horas Restantes
    val remainingTotalTrips = (maxPhase.targetTrips - completedTrips).coerceAtLeast(0)
    val remainingTotalBonusMxn = (maxPhase.rewardMxn - earnedReward).coerceAtLeast(0.0)
    val avgBonusPerRemainingTripMxn = if (remainingTotalTrips > 0) {
      remainingTotalBonusMxn / remainingTotalTrips.toDouble()
    } else {
      0.0
    }
    val mandatoryPaceTripsPerHour = if (remainingTotalTrips > 0) {
      remainingTotalTrips.toDouble() / remainingHoursForPace
    } else {
      0.0
    }
    val maxMinutesPerTripBudget = if (mandatoryPaceTripsPerHour > 0.0) {
      (60.0 / mandatoryPaceTripsPerHour).coerceIn(10.0, 45.0)
    } else {
      45.0
    }

    val windowLabel = when {
      allCompleted -> "BONO COMPLETADO"
      inWindow -> "VENTANA ACTIVA"
      isPending -> "INICIA PRONTO"
      else -> "VENTANA CERRADA"
    }

    return PhasedBonusStatus(
      active = active,
      phases = phases,
      currentPhase = currentPhase,
      maxPhase = maxPhase,
      completedTrips = completedTrips,
      earnedRewardMxn = earnedReward,
      allCompleted = allCompleted,
      inWindow = inWindow,
      isPending = isPending,
      remainingMs = remainingMs,
      requiredTripsPerHour = requiredTripsPerHour,
      windowLabel = windowLabel,
      remainingTotalTrips = remainingTotalTrips,
      remainingTotalBonusMxn = remainingTotalBonusMxn,
      avgBonusPerRemainingTripMxn = avgBonusPerRemainingTripMxn,
      mandatoryPaceTripsPerHour = mandatoryPaceTripsPerHour,
      maxMinutesPerTripBudget = maxMinutesPerTripBudget,
    )
  }
}

data class PhasedBonusStatus(
  val active: Boolean,
  val phases: List<PhasedBonusPhase>,
  val currentPhase: PhasedBonusPhase,
  val maxPhase: PhasedBonusPhase,
  val completedTrips: Int,
  val earnedRewardMxn: Double,
  val allCompleted: Boolean,
  val inWindow: Boolean,
  val isPending: Boolean,
  val remainingMs: Long,
  val requiredTripsPerHour: Double,
  val windowLabel: String,
  val remainingTotalTrips: Int = 0,
  val remainingTotalBonusMxn: Double = 0.0,
  val avgBonusPerRemainingTripMxn: Double = 0.0,
  val mandatoryPaceTripsPerHour: Double = 0.0,
  val maxMinutesPerTripBudget: Double = 45.0,
)

data class ShiftRuntimeState(
  val dateKey: String,
  val status: ShiftStatus = ShiftStatus.SIN_INICIAR,
  val shiftStartMs: Long = 0L,
  val connectedAccumulatedMs: Long = 0L,
  val connectedSegmentStartMs: Long = 0L,
  val pausedAccumulatedMs: Long = 0L,
  val pauseSegmentStartMs: Long = 0L,
  val lastActivityOrMoveMs: Long = 0L,
  val lastGpsLat: Double? = null,
  val lastGpsLon: Double? = null,
  val lastGpsAccuracyM: Float? = null,
  val lastGpsUpdatedMs: Long = 0L,
  val idleStartMs: Long = 0L,
  val idleNotifiedStep: Int = 0, // 0=none, 1=4min/6min, 2=8min, 3=10min autopause
  val autoPauseCount: Int = 0,
  val bonusConfig: PhasedBonusConfig = PhasedBonusConfig(),
  val isPeripheryReturnLockActive: Boolean = false,
  val cleanStreakCount: Int = 0,
  val streakResetCount: Int = 0,
) {
  val bonusActive: Boolean get() = bonusConfig.active
  val bonusTargetTrips: Int get() = bonusConfig.enabledPhases().last().targetTrips
  val bonusRewardMxn: Double get() = bonusConfig.enabledPhases().last().rewardMxn

  fun effectiveConnectedMs(nowMs: Long): Long {
    val active = if (status == ShiftStatus.CONECTADO && connectedSegmentStartMs > 0L) {
      (nowMs - connectedSegmentStartMs).coerceAtLeast(0L)
    } else 0L
    return connectedAccumulatedMs + active
  }

  fun effectivePausedMs(nowMs: Long): Long {
    val active = if (status == ShiftStatus.PAUSADO && pauseSegmentStartMs > 0L) {
      (nowMs - pauseSegmentStartMs).coerceAtLeast(0L)
    } else 0L
    return pausedAccumulatedMs + active
  }
}

enum class TripCompletionStatus(val label: String) {
  COMPLETADO("Completado"),
  CANCELADO("Cancelado"),
  CANCELADO_SIN_RESP("Cancelado (Sin resp.)"),
}

object NiviConstants {
  const val APP_VERSION_LABEL = "v17.2"
  const val DAILY_GOAL_MXN = 1367.0
  const val HOURLY_TARGET_MXN = 200.0
  const val HOURLY_FLOOR_MXN = 100.0
  const val HOURLY_DINAMICA_MXN = 300.0
  const val HOURLY_SUPER_MXN = 350.0
  const val HOURLY_MAX_MXN = 350.0

  const val PER_MIN_FLOOR = 1.67
  const val PER_MIN_TARGET = 3.33
  const val PER_MIN_DINAMICA = 5.00
  const val PER_MIN_SUPER = 5.83
  const val PER_MIN_MAX = 5.83

  const val MIN_APP_FLOOR_MXN = 22.0
  const val BASE_KM_FLOOR = 10.0
  const val MAX_PICKUP_MINUTES = 8.0

  const val CARD_OWN_RETENTION_RATE = 0.101 // 2.1% ISR + 8% IVA = 10.1%
  const val CARD_NET_FACTOR = 0.899 // 1 - 0.101
  const val CARD_COUNTER_DIVISOR = 0.899 // Referencia de retención neta
  const val CARD_COUNTER_MULTIPLIER = 1.25 // +25% en Pon tu Precio con Tarjeta
}
