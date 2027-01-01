package com.example.engine

import com.example.domain.ActiveTripState
import com.example.domain.CertaintyTag
import com.example.domain.Modality
import com.example.domain.NiviConstants
import com.example.domain.OfferDraft
import com.example.domain.OfferEvaluation
import com.example.domain.OfferVerdict
import com.example.domain.PaymentMethod
import com.example.domain.PhasedBonusStatus
import com.example.domain.QuickDestinationTarget
import com.example.domain.TariffContext
import com.example.domain.TripStage
import com.example.domain.ZoneType
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

object OfferEvaluator {

  fun evaluate(
    draft: OfferDraft,
    currentZoneType: ZoneType,
    currentHourlyRate: Double,
    activeTrip: ActiveTripState?,
    nowMs: Long,
    historicalTimeFactor: Double = 1.0,
    historicalSampleCount: Int = 0,
    bonusStatus: PhasedBonusStatus? = null,
    isPeripheryReturnLockActive: Boolean = false,
  ): OfferEvaluation {
    val rawMinTotal = draft.minTotal.coerceAtLeast(0.1)
    val kmTotal = draft.effectiveKmForQuickEval.coerceAtLeast(0.1)
    val tripKmEstimate = draft.effectiveTripKmForTrip
    val effectiveFactor = historicalTimeFactor.coerceIn(1.0, 1.45)
    val calibratedMinTotal = rawMinTotal * effectiveFactor
    val calibratedTripMinEstimate = draft.effectiveTripMinForTrip * effectiveFactor

    // Solo cuando ya va el usuario a bordo (EN_VIAJE) aplica ventana encadenada y T_pendiente = T_solicitud - T_restante_abordo
    var isChained = false
    var pendingChainedMin: Double? = null
    val effectiveEvalMin: Double
    if (activeTrip != null && activeTrip.stage == TripStage.EN_VIAJE) {
      isChained = true
      val estTripActiveMin = activeTrip.estTripMin.coerceAtLeast(1.0)
      val elapsedInTripMin = if (activeTrip.tripStageStartMs > 0L) {
        ((nowMs - activeTrip.tripStageStartMs).coerceAtLeast(0L) / 60_000.0)
      } else {
        0.0
      }
      val tRestanteActual = (estTripActiveMin - elapsedInTripMin).coerceAtLeast(0.0)
      val tPendiente = (calibratedMinTotal - tRestanteActual).coerceAtLeast(calibratedTripMinEstimate * 0.65)
      pendingChainedMin = tPendiente
      effectiveEvalMin = calibratedMinTotal
    } else {
      effectiveEvalMin = calibratedMinTotal
    }

    val isDestinationForanea = draft.destinationTarget != QuickDestinationTarget.NUCLEO ||
      draft.context == TariffContext.FORANEA

    // Tabulador prioritario en MINUTOS TOTALES ($/min -> $/hora real):
    // Si el destino elegido es Periferia o CDMX, sube automáticamente la exigencia a $300/h ($5.00/min).
    val baseContextRate = draft.profitTierOverride?.perMinMxn ?: when (draft.context) {
      TariffContext.BASE -> NiviConstants.PER_MIN_TARGET // $3.33/min ($200/h)
      TariffContext.DINAMICA -> NiviConstants.PER_MIN_DINAMICA // $5.00/min ($300/h)
      TariffContext.SUPER -> NiviConstants.PER_MIN_SUPER // $5.83/min ($350/h)
      TariffContext.FORANEA -> NiviConstants.PER_MIN_DINAMICA // $5.00/min + prima de retorno km
    }
    val contextPerMinRate = when (draft.destinationTarget) {
      QuickDestinationTarget.NUCLEO -> baseContextRate
      QuickDestinationTarget.PERIFERIA,
      QuickDestinationTarget.CDMX -> max(baseContextRate, NiviConstants.PER_MIN_DINAMICA)
    }

    val modalityFactor = if (draft.modality == Modality.MAS_RAPIDO) 1.10 else 1.0
    val timeBasedTarget = effectiveEvalMin * contextPerMinRate * modalityFactor

    // Distancia solo entra como resguardo en FORÁNEA / Periferia / CDMX (retorno vacío) o tramos muy largos/rápidos (>0.75 km/min)
    val isHeavyDistanceHaul = (kmTotal / effectiveEvalMin) > 0.75
    val kmGuardTarget = when {
      draft.destinationTarget == QuickDestinationTarget.CDMX -> (kmTotal + tripKmEstimate * 0.50) * 9.0 * modalityFactor
      isDestinationForanea -> (kmTotal + tripKmEstimate * 0.50) * 8.5 * modalityFactor
      isHeavyDistanceHaul -> kmTotal * 6.5 * modalityFactor
      else -> 0.0
    }

    val targetCashFare = max(timeBasedTarget, kmGuardTarget).coerceAtLeast(NiviConstants.MIN_APP_FLOOR_MXN)
    val roundedTargetCash = targetCashFare.roundToInt().toDouble()

    // En Pon tu Precio con Tarjeta: +25% fijo redondeado al peso superior (Math.ceil(Tarifa_Objetivo * 1.25)).
    // En otras modalidades con Tarjeta: equivalencia fiscal ÷ 0.899.
    val counterFare = if (draft.paymentMethod == PaymentMethod.TARJETA) {
      if (draft.modality == Modality.PON_TU_PRECIO) {
        ceil(roundedTargetCash * NiviConstants.CARD_COUNTER_MULTIPLIER)
      } else {
        ceil(roundedTargetCash / NiviConstants.CARD_COUNTER_DIVISOR)
      }
    } else {
      roundedTargetCash
    }

    val baseTimeFloor = effectiveEvalMin * NiviConstants.PER_MIN_FLOOR
    val minFloorFare = if (isDestinationForanea || isHeavyDistanceHaul) {
      max(baseTimeFloor, kmTotal * 5.5)
    } else {
      baseTimeFloor
    }.coerceAtLeast(NiviConstants.MIN_APP_FLOOR_MXN)

    val certaintyTag = if (currentZoneType == ZoneType.FORANEA && !isDestinationForanea) {
      CertaintyTag.INFO_INSUFICIENTE
    } else {
      CertaintyTag.RESPALDADA
    }

    val hasActiveBonusWindow = bonusStatus != null &&
      bonusStatus.active &&
      !bonusStatus.allCompleted &&
      bonusStatus.inWindow &&
      bonusStatus.remainingTotalTrips > 0

    val proratedBonusPerTrip = if (hasActiveBonusWindow) {
      bonusStatus.avgBonusPerRemainingTripMxn
    } else {
      0.0
    }

    val breaksBonusPace = hasActiveBonusWindow &&
      bonusStatus.remainingTotalBonusMxn > 0.0 &&
      (effectiveEvalMin > bonusStatus.maxMinutesPerTripBudget ||
        (bonusStatus.mandatoryPaceTripsPerHour >= 2.2 && effectiveEvalMin >= 22.0))

    val blocksHighRotationBonusExit = hasActiveBonusWindow &&
      draft.destinationTarget == QuickDestinationTarget.PERIFERIA &&
      (proratedBonusPerTrip >= 12.0 || bonusStatus.mandatoryPaceTripsPerHour >= 2.2)

    val blockedByPeripheryLock = isPeripheryReturnLockActive &&
      draft.destinationTarget != QuickDestinationTarget.NUCLEO

    return if (draft.modality == Modality.PON_TU_PRECIO) {
      evaluatePonTuPrecio(
        draft = draft,
        rawMinTotal = rawMinTotal,
        effectiveEvalMin = effectiveEvalMin,
        kmTotal = kmTotal,
        targetCashFare = roundedTargetCash,
        counterFare = counterFare,
        minFloorFare = minFloorFare,
        contextPerMinRate = contextPerMinRate * modalityFactor,
        certaintyTag = certaintyTag,
        isChained = isChained,
        pendingChainedMin = pendingChainedMin,
        historicalTimeFactor = effectiveFactor,
        historicalSampleCount = historicalSampleCount,
        proratedBonusPerTrip = proratedBonusPerTrip,
        bonusStatus = bonusStatus,
        breaksBonusPace = breaksBonusPace,
        blocksHighRotationBonusExit = blocksHighRotationBonusExit,
        blockedByPeripheryLock = blockedByPeripheryLock,
        nowMs = nowMs,
      )
    } else {
      evaluateFixedOffer(
        draft = draft,
        rawMinTotal = rawMinTotal,
        effectiveEvalMin = effectiveEvalMin,
        kmTotal = kmTotal,
        targetCashFare = roundedTargetCash,
        counterFare = counterFare,
        minFloorFare = minFloorFare,
        contextPerMinRate = contextPerMinRate * modalityFactor,
        currentHourlyRate = currentHourlyRate,
        certaintyTag = certaintyTag,
        isChained = isChained,
        pendingChainedMin = pendingChainedMin,
        historicalTimeFactor = effectiveFactor,
        historicalSampleCount = historicalSampleCount,
        proratedBonusPerTrip = proratedBonusPerTrip,
        bonusStatus = bonusStatus,
        breaksBonusPace = breaksBonusPace,
        blocksHighRotationBonusExit = blocksHighRotationBonusExit,
        blockedByPeripheryLock = blockedByPeripheryLock,
        nowMs = nowMs,
      )
    }
  }

  private fun evaluatePonTuPrecio(
    draft: OfferDraft,
    rawMinTotal: Double,
    effectiveEvalMin: Double,
    kmTotal: Double,
    targetCashFare: Double,
    counterFare: Double,
    minFloorFare: Double,
    contextPerMinRate: Double,
    certaintyTag: CertaintyTag,
    isChained: Boolean,
    pendingChainedMin: Double?,
    historicalTimeFactor: Double,
    historicalSampleCount: Int,
    proratedBonusPerTrip: Double,
    bonusStatus: PhasedBonusStatus?,
    breaksBonusPace: Boolean,
    blocksHighRotationBonusExit: Boolean,
    blockedByPeripheryLock: Boolean,
    nowMs: Long,
  ): OfferEvaluation {
    val hasEnteredFare = draft.offeredFare > 0.0
    val grossShown = if (hasEnteredFare) draft.offeredFare else counterFare
    val retentionOwn = if (draft.paymentMethod == PaymentMethod.TARJETA) {
      grossShown * NiviConstants.CARD_OWN_RETENTION_RATE
    } else 0.0
    val crossTax = if (draft.paymentMethod == PaymentMethod.EFECTIVO) {
      grossShown * 0.035 // referencia de ajuste fiscal cruzado
    } else {
      0.0
    }
    val netLiquid = if (draft.paymentMethod == PaymentMethod.TARJETA) {
      grossShown * NiviConstants.CARD_NET_FACTOR
    } else grossShown

    val ratePerMin = netLiquid / effectiveEvalMin
    val ratePerHour = ratePerMin * 60.0
    val netPerKm = netLiquid / kmTotal.coerceAtLeast(0.1)

    val isLongPickup = draft.isLongPickup
    val pickupLabel = if (draft.pickupMin > 0.0) "${"%.0f".format(draft.pickupMin)}m" else ">8m"
    val longPickupCompensated = netLiquid >= targetCashFare && ratePerMin >= contextPerMinRate && netPerKm >= 8.5
    val excessiveDeadPickup = draft.pickupKm > (draft.tripKm * 1.6 + 2.5) && draft.pickupMin > 10.0
    val belowFloorWithEntered = hasEnteredFare && (ratePerMin < NiviConstants.PER_MIN_FLOOR || netLiquid < minFloorFare)
    val isOutOfNucleus = draft.destinationTarget != QuickDestinationTarget.NUCLEO || draft.context == TariffContext.FORANEA
    val trafficNote = if (historicalTimeFactor >= 1.04) {
      " · Ajuste tráfico +${((historicalTimeFactor - 1.0) * 100.0).roundToInt()}% (${"%.0f".format(effectiveEvalMin)}m reales)"
    } else ""
    val bonusTag = if (proratedBonusPerTrip >= 1.0 && bonusStatus != null) {
      " · Bono +$${proratedBonusPerTrip.roundToInt()} por viaje"
    } else ""
    val isBonusPaceActive = proratedBonusPerTrip >= 1.0 && effectiveEvalMin <= 18.0 && !breaksBonusPace

    val verdict: OfferVerdict
    val voicePhrase: String
    val headline: String
    val detail: String

    when {
      blockedByPeripheryLock -> {
        verdict = OfferVerdict.ROJO
        voicePhrase = "RECHAZA: Candado de retorno al núcleo activo. No salgas a ${draft.destinationTarget.label}."
        headline = "RECHAZA · Candado Retorno al Núcleo"
        detail = "Destino ${draft.destinationTarget.label} bloqueado mientras buscas regreso a Chalco, Valle o Ixtapaluca."
      }
      blocksHighRotationBonusExit -> {
        verdict = OfferVerdict.ROJO
        voicePhrase = "RECHAZA: Periferia rompe la alta rotación del bono activo."
        headline = "RECHAZA · Bono de Alta Rotación"
        detail = "Bono activo (+$${proratedBonusPerTrip.roundToInt()} por viaje · ${"%.1f".format(bonusStatus?.mandatoryPaceTripsPerHour ?: 0.0)} vph): evita salir a Periferia."
      }
      excessiveDeadPickup && (!hasEnteredFare || !longPickupCompensated) -> {
        verdict = OfferVerdict.ROJO
        voicePhrase = "RECHAZA: recogida muerta de ${"%.1f".format(draft.pickupKm)} kilómetros rompe promedio de viajes por hora."
        headline = "RECHAZA · Recogida Muerta (${"%.1f".format(draft.pickupKm)} km)"
        detail = "Recogida de $pickupLabel (${"%.1f".format(draft.pickupKm)} km) no compensa. Piso $${minFloorFare.roundToInt()}$trafficNote."
      }
      belowFloorWithEntered -> {
        verdict = OfferVerdict.ROJO
        voicePhrase = "RECHAZA: ${grossShown.roundToInt()} pesos en ${rawMinTotal.roundToInt()} minutos rompe promedio de viajes por hora."
        headline = "RECHAZA · $${"%.2f".format(ratePerMin)} por min ($${ratePerHour.roundToInt()} por h)"
        detail = "Tarifa $${grossShown.roundToInt()} ($${netLiquid.roundToInt()} neto) bajo piso $1.67 por min. Contraoferta sugerida: $${counterFare.roundToInt()}$trafficNote."
      }
      breaksBonusPace -> {
        verdict = OfferVerdict.AMBAR
        voicePhrase = "RECHAZA O CONTRAOFERTA: Viaje largo rompe ritmo de bono."
        headline = "CONTRAOFERTA $${counterFare.roundToInt()} · Riesgo de Bono"
        detail = "${"%.0f".format(effectiveEvalMin)} min supera tope de ${"%.0f".format(bonusStatus?.maxMinutesPerTripBudget ?: 18.0)} min para cumplir ritmo obligatorio (${"%.1f".format(bonusStatus?.mandatoryPaceTripsPerHour ?: 0.0)} vph)$trafficNote."
      }
      hasEnteredFare && isLongPickup && !longPickupCompensated -> {
        verdict = OfferVerdict.ROJO
        voicePhrase = "RECHAZA: recogida larga sin pago rompe promedio de viajes por hora."
        headline = "RECHAZA · Recogida $pickupLabel (>8m)"
        detail = "Recogida > 8 min exige al menos $${counterFare.roundToInt()} ($${targetCashFare.roundToInt()} neto) para compensar$trafficNote."
      }
      hasEnteredFare && (grossShown >= counterFare || ratePerMin >= contextPerMinRate || (proratedBonusPerTrip >= 1.0 && netLiquid + proratedBonusPerTrip >= targetCashFare && draft.destinationTarget == QuickDestinationTarget.NUCLEO)) -> {
        verdict = OfferVerdict.VERDE
        voicePhrase = if (isBonusPaceActive) {
          "ACEPTA: ${grossShown.roundToInt()} pesos, ${rawMinTotal.roundToInt()} minutos, ritmo óptimo de bono."
        } else {
          "ACEPTA: ${grossShown.roundToInt()} pesos, ${rawMinTotal.roundToInt()} minutos, ${ratePerHour.roundToInt()} pesos por hora."
        }
        headline = "ACEPTADA $${grossShown.roundToInt()} · $${"%.2f".format(ratePerMin)}/min ($${ratePerHour.roundToInt()}/h)"
        val pickupNote = if (isLongPickup) "Recogida >8m bien pagada. " else ""
        detail = "${pickupNote}Neto $${netLiquid.roundToInt()} en ${"%.0f".format(rawMinTotal)}m · Sugerida: $${counterFare.roundToInt()}$bonusTag$trafficNote."
      }
      hasEnteredFare -> {
        verdict = OfferVerdict.AMBAR
        val reason = if (isOutOfNucleus) "salida a ${draft.destinationTarget.label}" else "meta por hora"
        voicePhrase = "CONTRAOFERTA a ${counterFare.roundToInt()} pesos por $reason."
        headline = "CONTRAOFERTA a $${counterFare.roundToInt()}"
        detail = "Ofrecida $${grossShown.roundToInt()} ($${ratePerHour.roundToInt()}/h) debajo de meta. Sube a $${counterFare.roundToInt()} (Neto $${netLiquid.roundToInt()})$bonusTag$trafficNote."
      }
      draft.paymentMethod == PaymentMethod.TARJETA -> {
        verdict = OfferVerdict.AMBAR
        val reason = if (isOutOfNucleus) "salida a ${draft.destinationTarget.label} y tarjeta más 25 por ciento" else "tarjeta más 25 por ciento"
        voicePhrase = "CONTRAOFERTA a ${counterFare.roundToInt()} pesos por $reason."
        headline = "CONTRAOFERTA $${counterFare.roundToInt()} (TARJETA +25%)"
        val pickupNote = if (isLongPickup) "Recogida >8m: solo en $${counterFare.roundToInt()}. " else ""
        detail = "${pickupNote}Base $${targetCashFare.roundToInt()} + 25% = $${counterFare.roundToInt()} bruto · Neto est. $${netLiquid.roundToInt()} ($${ratePerHour.roundToInt()}/h)$bonusTag$trafficNote."
      }
      isOutOfNucleus -> {
        verdict = OfferVerdict.AMBAR
        val destLabel = if (draft.destinationTarget == QuickDestinationTarget.CDMX) "CDMX con retorno" else "salida a periferia"
        voicePhrase = "CONTRAOFERTA a ${counterFare.roundToInt()} pesos por $destLabel."
        headline = "CONTRAOFERTA $${counterFare.roundToInt()} (${draft.destinationTarget.label.uppercase()})"
        detail = "Exige $300/h + prima de retorno (+50% km). $${"%.2f".format(ratePerMin)}/min ($${ratePerHour.roundToInt()}/h) · Neto $${netLiquid.roundToInt()}$bonusTag$trafficNote."
      }
      isLongPickup -> {
        verdict = OfferVerdict.AMBAR
        voicePhrase = "CONTRAOFERTA a ${counterFare.roundToInt()} pesos por recogida mayor a ocho minutos."
        headline = "CONTRAOFERTA $${counterFare.roundToInt()} · Recogida $pickupLabel"
        detail = "Supera 8 min de recogida: envíala solo si paga $${counterFare.roundToInt()} ($${"%.2f".format(ratePerMin)}/min · $${ratePerHour.roundToInt()}/h)$bonusTag$trafficNote."
      }
      else -> {
        verdict = OfferVerdict.VERDE
        voicePhrase = if (isBonusPaceActive) {
          "ACEPTA: ${counterFare.roundToInt()} pesos, ${rawMinTotal.roundToInt()} minutos, ritmo óptimo de bono."
        } else {
          "ACEPTA: ${counterFare.roundToInt()} pesos, ${rawMinTotal.roundToInt()} minutos, ${ratePerHour.roundToInt()} pesos por hora."
        }
        headline = "OFERTA $${counterFare.roundToInt()} · $${"%.2f".format(ratePerMin)}/min"
        detail = "Prioridad minutos ($${ratePerHour.roundToInt()}/h) · ${"%.0f".format(rawMinTotal)} min y ${"%.1f".format(kmTotal)} km (${draft.destinationTarget.label})$bonusTag$trafficNote."
      }
    }

    return OfferEvaluation(
      verdict = verdict,
      tag = certaintyTag,
      voicePhrase = voicePhrase,
      headline = headline,
      detail = detail,
      minTotal = rawMinTotal,
      kmTotal = kmTotal,
      targetCashFare = targetCashFare,
      suggestedCounterFare = counterFare,
      grossShownFare = grossShown,
      retentionOwn = retentionOwn,
      crossTaxAdjustment = crossTax,
      netLiquidFare = netLiquid,
      ratePerMin = ratePerMin,
      ratePerHour = ratePerHour,
      isChainedEval = isChained,
      pendingChainedMin = pendingChainedMin,
      timestampMs = nowMs,
      rawMinTotal = rawMinTotal,
      historicalTimeFactor = historicalTimeFactor,
      historicalSampleCount = historicalSampleCount,
    )
  }

  private fun evaluateFixedOffer(
    draft: OfferDraft,
    rawMinTotal: Double,
    effectiveEvalMin: Double,
    kmTotal: Double,
    targetCashFare: Double,
    counterFare: Double,
    minFloorFare: Double,
    contextPerMinRate: Double,
    currentHourlyRate: Double,
    certaintyTag: CertaintyTag,
    isChained: Boolean,
    pendingChainedMin: Double?,
    historicalTimeFactor: Double,
    historicalSampleCount: Int,
    proratedBonusPerTrip: Double,
    bonusStatus: PhasedBonusStatus?,
    breaksBonusPace: Boolean,
    blocksHighRotationBonusExit: Boolean,
    blockedByPeripheryLock: Boolean,
    nowMs: Long,
  ): OfferEvaluation {
    val grossShown = draft.offeredFare.coerceAtLeast(0.0)
    val retentionOwn = if (draft.paymentMethod == PaymentMethod.TARJETA) {
      grossShown * NiviConstants.CARD_OWN_RETENTION_RATE
    } else 0.0
    val netReal = if (draft.paymentMethod == PaymentMethod.TARJETA) {
      grossShown * NiviConstants.CARD_NET_FACTOR
    } else {
      grossShown
    }
    val crossTax = if (draft.paymentMethod == PaymentMethod.EFECTIVO) {
      grossShown * 0.035
    } else 0.0

    val ratePerMin = netReal / effectiveEvalMin
    val ratePerHour = ratePerMin * 60.0
    val netPerKm = netReal / kmTotal.coerceAtLeast(0.1)

    val isLongPickup = draft.isLongPickup
    val pickupLabel = if (draft.pickupMin > 0.0) "${"%.0f".format(draft.pickupMin)}m" else ">8m"
    val belowFloor = ratePerMin < NiviConstants.PER_MIN_FLOOR || netReal < minFloorFare
    val isOutOfNucleus = draft.destinationTarget != QuickDestinationTarget.NUCLEO || draft.context == TariffContext.FORANEA

    // Valor efectivo temporal sumando bono promedio prorrateado por viaje restante
    val bonusAssistedEffective = netReal + proratedBonusPerTrip
    val meetsTarget = netReal >= targetCashFare &&
      ratePerMin >= contextPerMinRate &&
      (!isOutOfNucleus || netPerKm >= 9.0)
    val bonusPaceGreen = proratedBonusPerTrip >= 1.0 &&
      !breaksBonusPace &&
      !belowFloor &&
      !isLongPickup &&
      !isOutOfNucleus &&
      bonusAssistedEffective >= targetCashFare
    val helpsCurrentHourly = currentHourlyRate > 0.0 && ratePerHour >= currentHourlyRate && !belowFloor && !isOutOfNucleus
    val trafficNote = if (historicalTimeFactor >= 1.04) {
      " · Ajuste tráfico +${((historicalTimeFactor - 1.0) * 100.0).roundToInt()}%"
    } else ""
    val bonusTag = if (proratedBonusPerTrip >= 1.0 && bonusStatus != null) {
      " · Bono +$${proratedBonusPerTrip.roundToInt()} por viaje"
    } else ""

    val verdict: OfferVerdict
    val voicePhrase: String
    val headline: String
    val detail: String

    when {
      blockedByPeripheryLock -> {
        verdict = OfferVerdict.ROJO
        voicePhrase = "RECHAZA: Candado de retorno al núcleo activo. No salgas a ${draft.destinationTarget.label}."
        headline = "RECHAZA · Candado Retorno al Núcleo"
        detail = "Destino ${draft.destinationTarget.label} rechazado para priorizar regreso a Chalco, Valle o Ixtapaluca."
      }
      blocksHighRotationBonusExit -> {
        verdict = OfferVerdict.ROJO
        voicePhrase = "RECHAZA: Periferia rompe la alta rotación del bono activo."
        headline = "RECHAZA · Bono de Alta Rotación"
        detail = "Con bono activo (+$${proratedBonusPerTrip.roundToInt()} por viaje), rechaza salidas a Periferia."
      }
      belowFloor -> {
        verdict = OfferVerdict.ROJO
        voicePhrase = if (isOutOfNucleus) {
          "RECHAZA: ${grossShown.roundToInt()} pesos hacia ${draft.destinationTarget.label} rompe promedio de viajes por hora."
        } else {
          "RECHAZA: ${grossShown.roundToInt()} pesos en ${rawMinTotal.roundToInt()} minutos rompe promedio de viajes por hora."
        }
        headline = "RECHAZA · $${"%.2f".format(ratePerMin)}/min ($${ratePerHour.roundToInt()}/h)"
        detail = "Neto $${netReal.roundToInt()} bajo piso ($1.67/min · $${minFloorFare.roundToInt()})$trafficNote."
      }
      breaksBonusPace -> {
        verdict = OfferVerdict.ROJO
        voicePhrase = "RECHAZA O CONTRAOFERTA: Viaje largo rompe ritmo de bono."
        headline = "RECHAZA · Viaje Largo Rompe Bono"
        detail = "${"%.0f".format(effectiveEvalMin)} min rebasa límite de ${"%.0f".format(bonusStatus?.maxMinutesPerTripBudget ?: 18.0)} min para no perder la fase alta (${"%.1f".format(bonusStatus?.mandatoryPaceTripsPerHour ?: 0.0)} vph)$trafficNote."
      }
      isLongPickup && !meetsTarget -> {
        verdict = OfferVerdict.ROJO
        voicePhrase = "RECHAZA: recogida mayor a ocho minutos sin compensar tarifa."
        headline = "RECHAZA · Recogida $pickupLabel (>8m)"
        detail = "Supera 8 min de recogida sin pagar meta ($${targetCashFare.roundToInt()} neto / $${counterFare.roundToInt()})$trafficNote."
      }
      meetsTarget || bonusPaceGreen || (!isLongPickup && ratePerMin >= NiviConstants.PER_MIN_TARGET && helpsCurrentHourly && draft.paymentMethod == PaymentMethod.EFECTIVO && draft.modality != Modality.MAS_RAPIDO) -> {
        verdict = OfferVerdict.VERDE
        voicePhrase = if (proratedBonusPerTrip >= 1.0 && effectiveEvalMin <= 18.0) {
          "ACEPTA: ${grossShown.roundToInt()} pesos, ${rawMinTotal.roundToInt()} minutos, ritmo óptimo de bono."
        } else {
          "ACEPTA: ${grossShown.roundToInt()} pesos, ${rawMinTotal.roundToInt()} minutos, ${ratePerHour.roundToInt()} pesos por hora."
        }
        headline = "ACEPTA · $${"%.2f".format(ratePerMin)}/min ($${ratePerHour.roundToInt()}/h)"
        val pickupNote = if (isLongPickup) "Recogida >8m compensada. " else ""
        detail = if (draft.paymentMethod == PaymentMethod.TARJETA) {
          "${pickupNote}Bruto $${grossShown.roundToInt()} -> Neto (×0.899): $${netReal.roundToInt()}$bonusTag$trafficNote."
        } else {
          "${pickupNote}Neto $${netReal.roundToInt()} en ${"%.0f".format(rawMinTotal)}m (${draft.destinationTarget.label})$bonusTag$trafficNote."
        }
      }
      else -> {
        verdict = OfferVerdict.ROJO
        voicePhrase = if (isOutOfNucleus) {
          "RECHAZA: ${grossShown.roundToInt()} pesos hacia ${draft.destinationTarget.label} no compensa retorno."
        } else {
          "RECHAZA: ${grossShown.roundToInt()} pesos debajo de meta por hora, espera mejor oferta."
        }
        headline = "RECHAZA · $${"%.2f".format(ratePerMin)}/min ($${ratePerHour.roundToInt()}/h)"
        detail = "Neto $${netReal.roundToInt()} debajo de meta ($${targetCashFare.roundToInt()} neto)$bonusTag$trafficNote."
      }
    }

    return OfferEvaluation(
      verdict = verdict,
      tag = certaintyTag,
      voicePhrase = voicePhrase,
      headline = headline,
      detail = detail,
      minTotal = rawMinTotal,
      kmTotal = kmTotal,
      targetCashFare = targetCashFare,
      suggestedCounterFare = counterFare,
      grossShownFare = grossShown,
      retentionOwn = retentionOwn,
      crossTaxAdjustment = crossTax,
      netLiquidFare = netReal,
      ratePerMin = ratePerMin,
      ratePerHour = ratePerHour,
      isChainedEval = isChained,
      pendingChainedMin = pendingChainedMin,
      timestampMs = nowMs,
      rawMinTotal = rawMinTotal,
      historicalTimeFactor = historicalTimeFactor,
      historicalSampleCount = historicalSampleCount,
    )
  }
}
