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
  ): OfferEvaluation {
    val rawMinTotal = draft.minTotal.coerceAtLeast(0.1)
    val kmTotal = draft.kmTotal.coerceAtLeast(0.1)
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

    // Tabulador prioritario en MINUTOS TOTALES ($/min -> $/hora real):
    // Escalón táctil opcional ($100/h, $200/h, $300/h) o bloque automático (BASE $3.33/m, DINÁMICA $5.00/m, SÚPER $5.83/m)
    val contextPerMinRate = draft.profitTierOverride?.perMinMxn ?: when (draft.context) {
      TariffContext.BASE -> NiviConstants.PER_MIN_TARGET // $3.33/min ($200/h)
      TariffContext.DINAMICA -> NiviConstants.PER_MIN_DINAMICA // $5.00/min ($300/h)
      TariffContext.SUPER -> NiviConstants.PER_MIN_SUPER // $5.83/min ($350/h)
      TariffContext.FORANEA -> NiviConstants.PER_MIN_DINAMICA // $5.00/min + prima de retorno km
    }

    val modalityFactor = if (draft.modality == Modality.MAS_RAPIDO) 1.10 else 1.0
    val timeBasedTarget = effectiveEvalMin * contextPerMinRate * modalityFactor

    // Distancia solo entra como resguardo en FORÁNEA (retorno vacío) o tramos muy largos/rápidos (>0.75 km/min = >45 km/h)
    val isHeavyDistanceHaul = (kmTotal / effectiveEvalMin) > 0.75
    val kmGuardTarget = when {
      draft.context == TariffContext.FORANEA -> (kmTotal + tripKmEstimate * 0.50) * 8.5 * modalityFactor
      isHeavyDistanceHaul -> kmTotal * 6.5 * modalityFactor
      else -> 0.0
    }

    val targetCashFare = max(timeBasedTarget, kmGuardTarget).coerceAtLeast(NiviConstants.MIN_APP_FLOOR_MXN)
    val roundedTargetCash = targetCashFare.roundToInt().toDouble()

    // Equivalencia fiscal exacta en TARJETA: ÷ 0.899 (+11.24% redondeado al peso superior)
    val counterFare = if (draft.paymentMethod == PaymentMethod.TARJETA) {
      ceil(roundedTargetCash / NiviConstants.CARD_COUNTER_DIVISOR)
    } else {
      roundedTargetCash
    }

    val baseTimeFloor = effectiveEvalMin * NiviConstants.PER_MIN_FLOOR
    val minFloorFare = if (draft.context == TariffContext.FORANEA || isHeavyDistanceHaul) {
      max(baseTimeFloor, kmTotal * 5.5)
    } else {
      baseTimeFloor
    }.coerceAtLeast(NiviConstants.MIN_APP_FLOOR_MXN)

    val certaintyTag = if (currentZoneType == ZoneType.FORANEA && draft.context != TariffContext.FORANEA) {
      CertaintyTag.INFO_INSUFICIENTE
    } else {
      CertaintyTag.RESPALDADA
    }

    val proratedBonusPerTrip = if (bonusStatus != null && bonusStatus.active && !bonusStatus.allCompleted && (bonusStatus.inWindow || bonusStatus.isPending)) {
      val tripsLeft = (bonusStatus.currentPhase.targetTrips - bonusStatus.completedTrips).coerceAtLeast(1)
      val pendingReward = (bonusStatus.currentPhase.rewardMxn - bonusStatus.earnedRewardMxn).coerceAtLeast(0.0)
      pendingReward / tripsLeft
    } else {
      0.0
    }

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
    val trafficNote = if (historicalTimeFactor >= 1.04) {
      " · Ajuste tráfico +${((historicalTimeFactor - 1.0) * 100.0).roundToInt()}% (${"%.0f".format(effectiveEvalMin)}m reales)"
    } else ""
    val bonusTag = if (proratedBonusPerTrip >= 1.0 && bonusStatus != null) {
      " · Bono +$${proratedBonusPerTrip.roundToInt()}/v"
    } else ""
    val isBonusPaceActive = proratedBonusPerTrip >= 1.0 && effectiveEvalMin <= 18.0

    val verdict: OfferVerdict
    val voicePhrase: String
    val headline: String
    val detail: String

    when {
      excessiveDeadPickup && (!hasEnteredFare || !longPickupCompensated) -> {
        verdict = OfferVerdict.ROJO
        voicePhrase = "RECHAZA: recogida muerta de ${"%.1f".format(draft.pickupKm)} kilómetros rompe promedio de viajes por hora."
        headline = "RECHAZA · Recogida Muerta (${"%.1f".format(draft.pickupKm)} km)"
        detail = "Recogida de $pickupLabel / ${"%.1f".format(draft.pickupKm)} km no compensa. Piso $${minFloorFare.roundToInt()}$trafficNote."
      }
      belowFloorWithEntered -> {
        verdict = OfferVerdict.ROJO
        voicePhrase = "RECHAZA: ${grossShown.roundToInt()} pesos en ${rawMinTotal.roundToInt()} minutos rompe promedio de viajes por hora."
        headline = "RECHAZA · $${"%.2f".format(ratePerMin)}/min ($${ratePerHour.roundToInt()}/h)"
        detail = "Tarifa $${grossShown.roundToInt()} ($${netLiquid.roundToInt()} neto) bajo piso $1.67/min. Piso $${minFloorFare.roundToInt()} · Sug.: $${counterFare.roundToInt()}$trafficNote."
      }
      hasEnteredFare && isLongPickup && !longPickupCompensated -> {
        verdict = OfferVerdict.ROJO
        voicePhrase = "RECHAZA: recogida larga sin pago rompe promedio de viajes por hora."
        headline = "RECHAZA · Recogida $pickupLabel (>8m)"
        detail = "Recogida > 8 min exige al menos $${counterFare.roundToInt()} ($${targetCashFare.roundToInt()} neto) para compensar$trafficNote."
      }
      hasEnteredFare && (grossShown >= counterFare || ratePerMin >= contextPerMinRate) -> {
        verdict = OfferVerdict.VERDE
        voicePhrase = if (isBonusPaceActive) {
          "ACEPTA: ${grossShown.roundToInt()} pesos, ${rawMinTotal.roundToInt()} minutos, ritmo óptimo de bono."
        } else {
          "ACEPTA: ${grossShown.roundToInt()} pesos, ${rawMinTotal.roundToInt()} minutos, ${ratePerHour.roundToInt()} pesos por hora."
        }
        headline = "ACEPTADA $${grossShown.roundToInt()} · $${"%.2f".format(ratePerMin)}/min ($${ratePerHour.roundToInt()}/h)"
        val pickupNote = if (isLongPickup) "Recogida >8m bien pagada. " else ""
        detail = "${pickupNote}Neto $${netLiquid.roundToInt()} en ${"%.0f".format(rawMinTotal)}m/${"%.1f".format(kmTotal)}km · Sug. NIVI: $${counterFare.roundToInt()}$bonusTag$trafficNote."
      }
      hasEnteredFare -> {
        verdict = OfferVerdict.AMBAR
        val reason = if (draft.context == TariffContext.FORANEA) "salida a periferia" else "meta por hora"
        voicePhrase = "CONTRAOFERTA a ${counterFare.roundToInt()} pesos por $reason."
        headline = "ACEPTADA $${grossShown.roundToInt()} · Sug. $${counterFare.roundToInt()}"
        detail = "$${"%.2f".format(ratePerMin)}/min ($${ratePerHour.roundToInt()}/h), debajo de meta ($${counterFare.roundToInt()}). Neto $${netLiquid.roundToInt()}$bonusTag$trafficNote."
      }
      draft.paymentMethod == PaymentMethod.TARJETA -> {
        verdict = OfferVerdict.AMBAR
        val reason = if (draft.context == TariffContext.FORANEA) "salida a periferia y retención en tarjeta" else "retención en tarjeta"
        voicePhrase = "CONTRAOFERTA a ${counterFare.roundToInt()} pesos por $reason."
        headline = "OFERTA $${counterFare.roundToInt()} (TARJETA ÷0.899)"
        val pickupNote = if (isLongPickup) "Recogida >8m: solo si la aceptan en $${counterFare.roundToInt()}. " else ""
        detail = "${pickupNote}Efec. $${targetCashFare.roundToInt()} ÷ 0.899 = $${counterFare.roundToInt()} bruto · $${"%.2f".format(ratePerMin)}/min ($${ratePerHour.roundToInt()}/h)$bonusTag$trafficNote."
      }
      draft.context == TariffContext.FORANEA -> {
        verdict = OfferVerdict.AMBAR
        voicePhrase = "CONTRAOFERTA a ${counterFare.roundToInt()} pesos por salida a periferia."
        headline = "OFERTA $${counterFare.roundToInt()} (FORÁNEA)"
        detail = "Incluye prima de retorno (+50% km). $${"%.2f".format(ratePerMin)}/min ($${ratePerHour.roundToInt()}/h) · Neto $${netLiquid.roundToInt()}$bonusTag$trafficNote."
      }
      isLongPickup -> {
        verdict = OfferVerdict.AMBAR
        voicePhrase = "CONTRAOFERTA a ${counterFare.roundToInt()} pesos por recogida mayor a ocho minutos."
        headline = "OFERTA $${counterFare.roundToInt()} · Recogida $pickupLabel"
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
        detail = "Prioridad minutos ($${ratePerHour.roundToInt()}/h) · ${"%.0f".format(rawMinTotal)} min y ${"%.1f".format(kmTotal)} km (${draft.context.label})$bonusTag$trafficNote."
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
    val bonusAssistedEffective = netReal + (proratedBonusPerTrip * 0.5)
    val meetsTarget = netReal >= targetCashFare &&
      ratePerMin >= contextPerMinRate &&
      (draft.context != TariffContext.FORANEA || netPerKm >= 10.5)
    val bonusPaceGreen = proratedBonusPerTrip >= 5.0 &&
      effectiveEvalMin <= 14.0 &&
      !belowFloor &&
      !isLongPickup &&
      draft.context != TariffContext.FORANEA &&
      bonusAssistedEffective >= targetCashFare &&
      ratePerMin >= NiviConstants.PER_MIN_TARGET * 0.90
    val helpsCurrentHourly = currentHourlyRate > 0.0 && ratePerHour >= currentHourlyRate && !belowFloor
    val trafficNote = if (historicalTimeFactor >= 1.04) {
      " · Ajuste tráfico +${((historicalTimeFactor - 1.0) * 100.0).roundToInt()}%"
    } else ""
    val bonusTag = if (proratedBonusPerTrip >= 1.0 && bonusStatus != null) {
      " · Bono +$${proratedBonusPerTrip.roundToInt()}/v"
    } else ""

    val verdict: OfferVerdict
    val voicePhrase: String
    val headline: String
    val detail: String

    when {
      belowFloor -> {
        verdict = OfferVerdict.ROJO
        voicePhrase = if (draft.context == TariffContext.FORANEA) {
          "RECHAZA: ${grossShown.roundToInt()} pesos hacia periferia rompe promedio de viajes por hora."
        } else {
          "RECHAZA: ${grossShown.roundToInt()} pesos en ${rawMinTotal.roundToInt()} minutos rompe promedio de viajes por hora."
        }
        headline = "RECHAZA · $${"%.2f".format(ratePerMin)}/min ($${ratePerHour.roundToInt()}/h)"
        detail = "Neto $${netReal.roundToInt()} bajo piso ($1.67/min · $${minFloorFare.roundToInt()})$trafficNote."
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
          "${pickupNote}Bruto $${grossShown.roundToInt()} -> Neto (×0.899): $${netReal.roundToInt()} (${"%.1f".format(netPerKm)}/km)$bonusTag$trafficNote."
        } else {
          "${pickupNote}Neto $${netReal.roundToInt()} en ${"%.0f".format(rawMinTotal)}m / ${"%.1f".format(kmTotal)}km ($${"%.1f".format(netPerKm)}/km)$bonusTag$trafficNote."
        }
      }
      else -> {
        verdict = OfferVerdict.AMBAR
        voicePhrase = if (draft.context == TariffContext.FORANEA) {
          "CONTRAOFERTA a ${counterFare.roundToInt()} pesos por salida a periferia."
        } else {
          "RECHAZA: debajo de meta por hora en zona cerrada, espera mejor oferta."
        }
        headline = "ZONA GRIS · $${"%.2f".format(ratePerMin)}/min ($${ratePerHour.roundToInt()}/h)"
        detail = "Neto $${netReal.roundToInt()} sobre piso, debajo de meta ($${targetCashFare.roundToInt()} neto)$bonusTag$trafficNote."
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
