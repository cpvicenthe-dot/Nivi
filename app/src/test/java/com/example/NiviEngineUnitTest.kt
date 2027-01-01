package com.example

import com.example.data.local.TripRecordEntity
import com.example.domain.ActiveTripState
import com.example.domain.CALIBRACION_HISTORICA_VICENTE
import com.example.domain.CertaintyTag
import com.example.domain.ChalcoGeography
import com.example.domain.Modality
import com.example.domain.OfferDraft
import com.example.domain.OfferVerdict
import com.example.domain.OperationalEngineState
import com.example.domain.PaymentMethod
import com.example.domain.PhasedBonusConfig
import com.example.domain.QuickDestinationTarget
import com.example.domain.ShiftRuntimeState
import com.example.domain.ShiftStatus
import com.example.domain.TariffContext
import com.example.domain.TripCompletionStatus
import com.example.domain.TripLocationAccuracy
import com.example.domain.TripStage
import com.example.domain.ZoneType
import com.example.engine.HistoricalTimeCalibrationEngine
import com.example.engine.NiviVoiceSpeaker
import com.example.engine.OfferEvaluator
import com.example.engine.TariffClockAndSurveillanceEngine
import com.example.ui.components.NiviFormatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import kotlin.math.ceil

class NiviEngineUnitTest {

  @Test
  fun ponTuPrecio_cardAppliesExactFiscalDivisorRoundedUp() {
    val draft = OfferDraft(
      modality = Modality.PON_TU_PRECIO,
      paymentMethod = PaymentMethod.TARJETA,
      context = TariffContext.BASE,
      pickupMinText = "4",
      tripMinText = "11",
      pickupKmText = "1.2",
      tripKmText = "4.0",
    )
    val eval = OfferEvaluator.evaluate(
      draft = draft,
      currentZoneType = ZoneType.NUCLEO,
      currentHourlyRate = 210.0,
      activeTrip = null,
      nowMs = 1_700_000_000_000L,
    )
    assertEquals(15.0, eval.minTotal, 0.01)
    assertEquals(5.2, eval.kmTotal, 0.01)
    val expectedCounter = ceil(eval.targetCashFare * 1.25)
    assertEquals(expectedCounter, eval.suggestedCounterFare, 0.01)
    assertEquals(eval.suggestedCounterFare * 0.899, eval.netLiquidFare, 0.01)
    assertEquals(OfferVerdict.AMBAR, eval.verdict)
  }

  @Test
  fun expressCard_neverGreenBelowMinimumFloor() {
    // 20 min total -> piso mínimo = 20 * 1.67 = $33.40 neto
    // Si ofrecen $35 tarjeta -> neto = 35 * 0.899 = $31.465 < $33.40 -> debe ser ROJO, nunca VERDE
    val draft = OfferDraft(
      modality = Modality.EXPRESS,
      paymentMethod = PaymentMethod.TARJETA,
      context = TariffContext.BASE,
      pickupMinText = "5",
      tripMinText = "15",
      pickupKmText = "1.0",
      tripKmText = "4.0",
      offeredFareText = "35",
    )
    val eval = OfferEvaluator.evaluate(
      draft = draft,
      currentZoneType = ZoneType.NUCLEO,
      currentHourlyRate = 180.0,
      activeTrip = null,
      nowMs = 1_700_000_000_000L,
    )
    assertNotEquals(OfferVerdict.VERDE, eval.verdict)
    assertEquals(OfferVerdict.ROJO, eval.verdict)
  }

  @Test
  fun chalcoGeography_resolvesNucleoFriaOutsideAndEmulatorFallback() {
    val nucleo = ChalcoGeography.resolveLocation(19.2647, -98.8975)
    assertEquals(ZoneType.NUCLEO, nucleo.cell.zoneType)
    assertTrue(nucleo.isKnownStudiedZone)
    assertFalse(nucleo.isDefaultMexicoFallback)

    val losHeroes = ChalcoGeography.resolveLocation(19.2870, -98.8640)
    assertEquals(ZoneType.FRIA_BORDE, losHeroes.cell.zoneType)
    assertTrue(losHeroes.isKnownStudiedZone)

    // CDMX Zócalo (~29 km < 150 km) -> Zona fuera de polígonos estudiados (Foránea)
    val outside = ChalcoGeography.resolveLocation(19.4326, -99.1332)
    assertEquals(ZoneType.FORANEA, outside.cell.zoneType)
    assertFalse(outside.isKnownStudiedZone)
    assertFalse(outside.isDefaultMexicoFallback)

    // Emulador fuera de México (> 150 km, ej. Mountain View) -> Fallback automático a Chalco Centro
    val emulatorGps = ChalcoGeography.resolveLocation(37.421998, -122.084)
    assertEquals(ZoneType.NUCLEO, emulatorGps.cell.zoneType)
    assertEquals("nucleo_centro_chalco", emulatorGps.cell.id)
    assertTrue(emulatorGps.isDefaultMexicoFallback)
  }

  @Test
  fun calibratedMemoryAndTimeBlocks_matchAuditSchedule() {
    assertEquals(16, CALIBRACION_HISTORICA_VICENTE.nucleoColonias.size)
    assertEquals(11, CALIBRACION_HISTORICA_VICENTE.puntosAncla.size)
    assertEquals(3, CALIBRACION_HISTORICA_VICENTE.corredoresPerifericos.size)
    assertEquals(6, CALIBRACION_HISTORICA_VICENTE.bloquesHorarios.size)

    fun timeAt(hour: Int, minute: Int): Long = Calendar.getInstance().apply {
      set(Calendar.HOUR_OF_DAY, hour)
      set(Calendar.MINUTE, minute)
      set(Calendar.SECOND, 0)
    }.timeInMillis

    assertEquals("madrugada_inversa", TariffClockAndSurveillanceEngine.currentBlock(timeAt(5, 30)).id)
    assertEquals("pico_matutino", TariffClockAndSurveillanceEngine.currentBlock(timeAt(7, 45)).id)
    assertEquals("valle_matutino", TariffClockAndSurveillanceEngine.currentBlock(timeAt(11, 0)).id)
    assertEquals("pico_escolar_comida", TariffClockAndSurveillanceEngine.currentBlock(timeAt(14, 30)).id)
    assertEquals("pico_vespertino", TariffClockAndSurveillanceEngine.currentBlock(timeAt(19, 0)).id)
    assertEquals("noche_cierre_turno", TariffClockAndSurveillanceEngine.currentBlock(timeAt(22, 30)).id)
    assertEquals("noche_cierre_turno", TariffClockAndSurveillanceEngine.currentBlock(timeAt(2, 0)).id)
  }

  @Test
  fun surveillanceEngine_coldZone8MinTriggersBackedReturnAnd10MinAutoPausesOnlyWithoutTrip() {
    val now = 1_700_000_600_000L
    val shiftIdle8Min = ShiftRuntimeState(
      dateKey = "2026-12-28",
      status = ShiftStatus.CONECTADO,
      shiftStartMs = now - 30 * 60_000L,
      connectedSegmentStartMs = now - 30 * 60_000L,
      lastActivityOrMoveMs = now - 8 * 60_000L,
      idleStartMs = now - 8 * 60_000L,
      lastGpsLat = 19.2870,
      lastGpsLon = -98.8640, // Los Héroes (FRIA_BORDE)
    )
    val geoCold = ChalcoGeography.resolveLocation(19.2870, -98.8640)
    val res8 = TariffClockAndSurveillanceEngine.evaluateCycle(now, shiftIdle8Min, null, geoCold, 300.0)
    assertFalse(res8.shouldAutoPause)
    assertEquals(CertaintyTag.RESPALDADA, res8.primaryAlert?.tag)
    assertTrue(res8.primaryAlert?.title?.contains("8 min") == true)

    // A los 10 min sin actividad y SIN viaje activo -> auto-pausa
    val shiftIdle10Min = shiftIdle8Min.copy(lastActivityOrMoveMs = now - 10 * 60_000L)
    val res10NoTrip = TariffClockAndSurveillanceEngine.evaluateCycle(now, shiftIdle10Min, null, geoCold, 300.0)
    assertTrue(res10NoTrip.shouldAutoPause)

    // Con viaje activo -> NO debe auto-pausar aunque pasen 10 min
    val activeTrip = ActiveTripState(
      tripId = "t1",
      modality = Modality.PON_TU_PRECIO,
      paymentMethod = PaymentMethod.EFECTIVO,
      context = TariffContext.BASE,
      estPickupMin = 4.0,
      estTripMin = 15.0,
      estPickupKm = 1.0,
      estTripKm = 5.0,
      agreedGrossFare = 70.0,
      retentionOwn = 0.0,
      crossTaxAdjustment = 2.45,
      netLiquidFare = 70.0,
      stage = TripStage.EN_VIAJE,
      serviceStartMs = now - 12 * 60_000L,
      pickupStageStartMs = now - 12 * 60_000L,
    )
    val res10WithTrip = TariffClockAndSurveillanceEngine.evaluateCycle(now, shiftIdle10Min, activeTrip, geoCold, 300.0)
    assertFalse(res10WithTrip.shouldAutoPause)
  }

  @Test
  fun surveillanceEngine_alwaysActiveWhenDisconnectedOrPaused() {
    val peakTime = Calendar.getInstance().apply {
      set(Calendar.HOUR_OF_DAY, 19)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
    }.timeInMillis

    val geoNucleo = ChalcoGeography.resolveLocation(19.2647, -98.8975)
    val disconnected = ShiftRuntimeState(
      dateKey = "2026-12-28",
      status = ShiftStatus.SIN_INICIAR,
    )
    val resDisconnected = TariffClockAndSurveillanceEngine.evaluateCycle(peakTime, disconnected, null, geoNucleo, 0.0)
    assertNotNull(resDisconnected.primaryAlert)
    assertEquals(CertaintyTag.RESPALDADA, resDisconnected.primaryAlert?.tag)
    assertFalse(resDisconnected.shouldAutoPause)

    val paused = disconnected.copy(status = ShiftStatus.PAUSADO)
    val resPaused = TariffClockAndSurveillanceEngine.evaluateCycle(peakTime, paused, null, geoNucleo, 0.0)
    assertNotNull(resPaused.primaryAlert)
    assertTrue(resPaused.primaryAlert!!.title.contains("En pausa"))
  }

  @Test
  fun phasedBonusAndCountdownFormatters_computePhasesAndOvertimeCorrectly() {
    val config = PhasedBonusConfig(
      active = true,
      startMinuteOfDay = 17 * 60 + 30,
      endMinuteOfDay = 22 * 60 + 30,
      phase1Trips = 6,
      phase1RewardMxn = 120.0,
      phase2Trips = 12,
      phase2RewardMxn = 240.0,
      phase3Trips = 18,
      phase3RewardMxn = 380.0,
    )
    val at1930 = Calendar.getInstance().apply {
      set(Calendar.HOUR_OF_DAY, 19)
      set(Calendar.MINUTE, 30)
      set(Calendar.SECOND, 0)
    }.timeInMillis

    // 7 viajes completados -> Fase 1 asegurada ($120), avanzando hacia Fase 2 (12 viajes), quedan 3h (10800s)
    val status = config.evaluate(completedTrips = 7, nowMs = at1930)
    assertTrue(status.inWindow)
    assertEquals(2, status.currentPhase.phaseNumber)
    assertEquals(12, status.currentPhase.targetTrips)
    assertEquals(120.0, status.earnedRewardMxn, 0.01)
    assertEquals(3 * 3600_000L, status.remainingMs)
    assertEquals("03:00:00", NiviFormatters.formatDurationAlwaysHms(status.remainingMs))
    assertEquals(5.0 / 3.0, status.requiredTripsPerHour, 0.01)

    // Cuenta regresiva positiva y negativa ("-01:15")
    assertEquals("02:30", NiviFormatters.formatCountdownSigned(150_000L))
    assertEquals("-01:15", NiviFormatters.formatCountdownSigned(-75_000L))
  }

  @Test
  fun nominatimParsingAnd4DecimalCacheKey_workCorrectly() {
    assertEquals("19.2647,-98.8975", ChalcoGeography.coordCacheKey4Dec(19.2647123, -98.897489))
    assertTrue(ChalcoGeography.isOutsideMexicoFallback(37.422, -122.084))
    assertFalse(ChalcoGeography.isOutsideMexicoFallback(19.2647, -98.8975))

    val sampleJson = """
      {
        "address": {
          "road": "Av. Cuauhtémoc Pte.",
          "neighbourhood": "La Conchita",
          "town": "Chalco"
        }
      }
    """.trimIndent()
    val parsed = com.example.engine.NominatimReverseGeocoder.parseNominatimJson(sampleJson)
    assertEquals("Av. Cuauhtémoc Pte., La Conchita, Chalco", parsed)
  }

  @Test
  fun triangulationAndCorridorPatterns_integrateWithEngineAnd10MinAlerts() {
    assertEquals(3, CALIBRACION_HISTORICA_VICENTE.triangulacionOperativa.size)
    val t1 = CALIBRACION_HISTORICA_VICENTE.matchTriangulation("nucleo_centro_chalco")
    val t2 = CALIBRACION_HISTORICA_VICENTE.matchTriangulation("nucleo_jacalones_culturas")
    val eje = CALIBRACION_HISTORICA_VICENTE.matchTriangulation("nucleo_plaza_patio_chalco")
    assertEquals("Triángulo 1 — Núcleo Central", t1?.name)
    assertEquals("Triángulo 2 — Extensión Sur-Oriente", t2?.name)
    assertEquals("Eje Troncal Alimentador", eje?.name)

    val corrIxt = CALIBRACION_HISTORICA_VICENTE.matchCorridor("borde_santa_barbara")
    assertEquals("corr_ixtapaluca", corrIxt?.id)

    // 09:55 hrs -> faltan 5 min para Valle Matutino (10:00) -> alerta anticipada -10 min
    val at0955 = Calendar.getInstance().apply {
      set(Calendar.HOUR_OF_DAY, 9)
      set(Calendar.MINUTE, 55)
      set(Calendar.SECOND, 0)
    }.timeInMillis
    val geoNucleo = ChalcoGeography.resolveLocation(19.2647, -98.8975)
    val connected = ShiftRuntimeState(
      dateKey = "2026-12-29",
      status = ShiftStatus.CONECTADO,
      shiftStartMs = at0955 - 60 * 60_000L,
      connectedSegmentStartMs = at0955 - 60 * 60_000L,
      lastActivityOrMoveMs = at0955,
      idleStartMs = at0955,
    )
    val clockRes = TariffClockAndSurveillanceEngine.evaluateCycle(at0955, connected, null, geoNucleo, 400.0)
    assertTrue(clockRes.primaryAlert?.fingerprint?.startsWith("CLOCK_10M:") == true)
    assertTrue(clockRes.primaryAlert?.title?.contains("Valle Matutino") == true)

    // 11:30 hrs (Valle Matutino) en Corredor Ixtapaluca -> autoContext FORANEA
    val at1130 = Calendar.getInstance().apply {
      set(Calendar.HOUR_OF_DAY, 11)
      set(Calendar.MINUTE, 30)
      set(Calendar.SECOND, 0)
    }.timeInMillis
    val geoSantaBarbara = ChalcoGeography.resolveLocation(19.3075, -98.8935)
    assertEquals(TariffContext.FORANEA, TariffClockAndSurveillanceEngine.suggestedContextFor(at1130, geoSantaBarbara))
    val connectedAt1130 = connected.copy(
      connectedSegmentStartMs = at1130 - 30 * 60_000L,
      lastActivityOrMoveMs = at1130,
      idleStartMs = at1130,
    )
    val valleyRes = TariffClockAndSurveillanceEngine.evaluateCycle(at1130, connectedAt1130, null, geoSantaBarbara, 600.0)
    assertTrue(valleyRes.primaryAlert?.message?.contains("FORÁNEA") == true)
  }

  @Test
  fun quickPresetValues_evaluateValidOffersAcrossModalities() {
    val ponTuPrecioDraft = OfferDraft(
      modality = Modality.PON_TU_PRECIO,
      paymentMethod = PaymentMethod.EFECTIVO,
      context = TariffContext.BASE,
      pickupMinText = "4",
      tripMinText = "12",
      pickupKmText = "1.5",
      tripKmText = "4",
    )
    val evalPon = OfferEvaluator.evaluate(
      draft = ponTuPrecioDraft,
      currentZoneType = ZoneType.NUCLEO,
      currentHourlyRate = 200.0,
      activeTrip = null,
      nowMs = 1_700_000_000_000L,
    )
    assertEquals(16.0, evalPon.minTotal, 0.01)
    assertEquals(5.5, evalPon.kmTotal, 0.01)
    assertEquals(OfferVerdict.VERDE, evalPon.verdict)

    val expressDraft = OfferDraft(
      modality = Modality.EXPRESS,
      paymentMethod = PaymentMethod.EFECTIVO,
      context = TariffContext.BASE,
      pickupMinText = "2",
      tripMinText = "8",
      pickupKmText = "0.8",
      tripKmText = "2",
      offeredFareText = "70",
    )
    val evalExpress = OfferEvaluator.evaluate(
      draft = expressDraft,
      currentZoneType = ZoneType.NUCLEO,
      currentHourlyRate = 200.0,
      activeTrip = null,
      nowMs = 1_700_000_000_000L,
    )
    assertEquals(OfferVerdict.VERDE, evalExpress.verdict)
  }

  @Test
  fun chained7MinRule_appliesOnlyWhenUserIsAboardInViaje() {
    val startMs = 1_700_000_000_000L
    val geoNucleo = ChalcoGeography.resolveLocation(19.2647, -98.8975)
    val connected = ShiftRuntimeState(
      dateKey = "2026-12-29",
      status = ShiftStatus.CONECTADO,
      shiftStartMs = startMs - 20 * 60_000L,
      connectedSegmentStartMs = startMs - 20 * 60_000L,
      lastActivityOrMoveMs = startMs,
      idleStartMs = 0L,
    )
    val sampleOffer = OfferDraft(
      modality = Modality.PON_TU_PRECIO,
      paymentMethod = PaymentMethod.EFECTIVO,
      context = TariffContext.BASE,
      pickupMinText = "2",
      tripMinText = "8",
      pickupKmText = "0.5",
      tripKmText = "2.5",
    )

    // 1. Rumbo a recoger (usuario aún NO va a bordo): aunque falten 6 min totales, NO debe activar CHAIN_7MIN ni modo encadenado
    val pickupTrip = ActiveTripState(
      tripId = "t_pickup",
      modality = Modality.PON_TU_PRECIO,
      paymentMethod = PaymentMethod.EFECTIVO,
      context = TariffContext.BASE,
      estPickupMin = 2.0,
      estTripMin = 4.0,
      estPickupKm = 0.5,
      estTripKm = 1.5,
      agreedGrossFare = 45.0,
      retentionOwn = 0.0,
      crossTaxAdjustment = 1.5,
      netLiquidFare = 45.0,
      stage = TripStage.RUMBO_RECOGER,
      serviceStartMs = startMs,
      pickupStageStartMs = startMs,
    )
    val pickupRes = TariffClockAndSurveillanceEngine.evaluateCycle(
      nowMs = startMs + 60_000L,
      shift = connected.copy(lastActivityOrMoveMs = startMs + 60_000L),
      activeTrip = pickupTrip,
      geoMatch = geoNucleo,
      netEarningsToday = 200.0,
    )
    assertFalse(pickupRes.primaryAlert?.fingerprint?.startsWith("CHAIN_7MIN:") == true)
    val pickupEval = OfferEvaluator.evaluate(sampleOffer, ZoneType.NUCLEO, 200.0, pickupTrip, startMs + 60_000L)
    assertFalse(pickupEval.isChainedEval)

    // 2. Usuario ya a bordo (EN_VIAJE, estTripMin = 15.0):
    //    - A los 5 min a bordo (restan 10 min > 7 min) -> aún NO activa alerta CHAIN_7MIN
    //    - A los 9 min a bordo (restan 6 min <= 7 min) -> SÍ activa CHAIN_7MIN y T_pendiente = 10 - 6 = 4.0 min (vs piso 8*0.65=5.2)
    val aboardStartMs = startMs + 3 * 60_000L
    val aboardTrip = pickupTrip.copy(
      tripId = "t_aboard",
      estTripMin = 15.0,
      stage = TripStage.EN_VIAJE,
      waitStageStartMs = startMs + 2 * 60_000L,
      tripStageStartMs = aboardStartMs,
    )
    val at10MinRemaining = TariffClockAndSurveillanceEngine.evaluateCycle(
      nowMs = aboardStartMs + 5 * 60_000L,
      shift = connected.copy(lastActivityOrMoveMs = aboardStartMs + 5 * 60_000L),
      activeTrip = aboardTrip,
      geoMatch = geoNucleo,
      netEarningsToday = 200.0,
    )
    assertFalse(at10MinRemaining.primaryAlert?.fingerprint?.startsWith("CHAIN_7MIN:") == true)

    val at6MinRemaining = TariffClockAndSurveillanceEngine.evaluateCycle(
      nowMs = aboardStartMs + 9 * 60_000L,
      shift = connected.copy(lastActivityOrMoveMs = aboardStartMs + 9 * 60_000L),
      activeTrip = aboardTrip,
      geoMatch = geoNucleo,
      netEarningsToday = 200.0,
    )
    assertTrue(at6MinRemaining.primaryAlert?.fingerprint == "CHAIN_7MIN:t_aboard")
    assertEquals(CertaintyTag.RESPALDADA, at6MinRemaining.primaryAlert?.tag)

    val aboardEval = OfferEvaluator.evaluate(sampleOffer, ZoneType.NUCLEO, 200.0, aboardTrip, aboardStartMs + 9 * 60_000L)
    assertTrue(aboardEval.isChainedEval)
    assertNotNull(aboardEval.pendingChainedMin)
    assertEquals(5.2, aboardEval.pendingChainedMin!!, 0.05) // coerceAtLeast(8.0 * 0.65 = 5.2)
  }

  @Test
  fun ponTuPrecio_withEnteredOrAcceptedFareEvaluatesRealNetAndFloor() {
    // 1. Tarifa aceptada en Pon tu Precio con Tarjeta ($80) -> neto 80 * 0.899 = 71.92
    val acceptedCardDraft = OfferDraft(
      modality = Modality.PON_TU_PRECIO,
      paymentMethod = PaymentMethod.TARJETA,
      context = TariffContext.BASE,
      pickupMinText = "4",
      tripMinText = "11",
      pickupKmText = "1.0",
      tripKmText = "4.0",
      offeredFareText = "80",
    )
    val evalGood = OfferEvaluator.evaluate(
      draft = acceptedCardDraft,
      currentZoneType = ZoneType.NUCLEO,
      currentHourlyRate = 200.0,
      activeTrip = null,
      nowMs = 1_700_000_000_000L,
    )
    assertEquals(80.0, evalGood.grossShownFare, 0.01)
    assertEquals(80.0 * 0.899, evalGood.netLiquidFare, 0.01)
    assertEquals(OfferVerdict.VERDE, evalGood.verdict)

    // 2. Si se acepta sola muy barata ($22 para 15 min) -> debe advertir ROJO bajo piso
    val cheapDraft = acceptedCardDraft.copy(
      paymentMethod = PaymentMethod.EFECTIVO,
      offeredFareText = "22",
    )
    val evalCheap = OfferEvaluator.evaluate(
      draft = cheapDraft,
      currentZoneType = ZoneType.NUCLEO,
      currentHourlyRate = 200.0,
      activeTrip = null,
      nowMs = 1_700_000_000_000L,
    )
    assertEquals(22.0, evalCheap.grossShownFare, 0.01)
    assertEquals(OfferVerdict.ROJO, evalCheap.verdict)
  }

  @Test
  fun idleDirective_alwaysGuidesWhatToDoAndWhereToGo_acrossAllNonTripStates() {
    fun atHour(hour: Int, minute: Int = 0): Long = Calendar.getInstance().apply {
      set(Calendar.HOUR_OF_DAY, hour)
      set(Calendar.MINUTE, minute)
      set(Calendar.SECOND, 0)
    }.timeInMillis

    val geoNucleo = ChalcoGeography.resolveLocation(19.2647, -98.8975) // Chalco Centro
    val geoFriaIxt = ChalcoGeography.resolveLocation(19.3075, -98.8935) // Santa Bárbara
    val geoOutside = ChalcoGeography.resolveLocation(19.4326, -99.1332) // CDMX (Foránea)

    val disconnectedNucleo = ShiftRuntimeState(dateKey = "2026-12-29", status = ShiftStatus.SIN_INICIAR)
    val resDiscNucleo = TariffClockAndSurveillanceEngine.evaluateCycle(
      nowMs = atHour(19),
      shift = disconnectedNucleo,
      activeTrip = null,
      geoMatch = geoNucleo,
      netEarningsToday = 0.0,
    )
    assertNotNull(resDiscNucleo.idleDirective)
    assertTrue(resDiscNucleo.idleDirective!!.actionWhatToDo.isNotBlank())
    assertTrue(resDiscNucleo.idleDirective!!.whereToGo.contains("Centro Chalco") || resDiscNucleo.idleDirective!!.whereToGo.contains("Mercado Acapol"))

    val pausedNucleo = disconnectedNucleo.copy(status = ShiftStatus.PAUSADO)
    val resPaused = TariffClockAndSurveillanceEngine.evaluateCycle(atHour(15), pausedNucleo, null, geoNucleo, 300.0)
    assertNotNull(resPaused.idleDirective)
    assertTrue(resPaused.idleDirective!!.actionWhatToDo.contains("pausa", ignoreCase = true))
    assertTrue(resPaused.idleDirective!!.whereToGo.isNotBlank())

    val finishedOutside = disconnectedNucleo.copy(
      status = ShiftStatus.FINALIZADO,
      lastGpsLat = 19.4326,
      lastGpsLon = -99.1332,
    )
    val resFinOut = TariffClockAndSurveillanceEngine.evaluateCycle(atHour(20), finishedOutside, null, geoOutside, 800.0)
    assertNotNull(resFinOut.idleDirective)
    assertTrue(resFinOut.idleDirective!!.actionWhatToDo.contains("FORÁNEA"))
    assertTrue(resFinOut.idleDirective!!.whereToGo.contains("rumbo"))

    // CONECTADO en Núcleo: < 4 min quédate; >= 6 min rota a nodo alterno
    val tNow = atHour(19)
    val connNucleoStay = ShiftRuntimeState(
      dateKey = "2026-12-29",
      status = ShiftStatus.CONECTADO,
      shiftStartMs = tNow - 30 * 60_000L,
      connectedSegmentStartMs = tNow - 30 * 60_000L,
      lastActivityOrMoveMs = tNow - 2 * 60_000L,
      idleStartMs = tNow - 2 * 60_000L,
      lastGpsLat = 19.2647,
      lastGpsLon = -98.8975,
    )
    val resStay = TariffClockAndSurveillanceEngine.evaluateCycle(tNow, connNucleoStay, null, geoNucleo, 400.0)
    assertNotNull(resStay.idleDirective)
    assertTrue(resStay.idleDirective!!.shortPillLabel.contains("QUÉDATE"))
    assertTrue(resStay.idleDirective!!.whereToGo.contains("Centro Chalco") || resStay.idleDirective!!.whereToGo.contains("Mercado Acapol"))

    val connNucleoRotate = connNucleoStay.copy(idleStartMs = tNow - 7 * 60_000L, lastActivityOrMoveMs = tNow - 2 * 60_000L)
    val resRotate = TariffClockAndSurveillanceEngine.evaluateCycle(tNow, connNucleoRotate, null, geoNucleo, 400.0)
    assertNotNull(resRotate.idleDirective)
    assertTrue(resRotate.idleDirective!!.shortPillLabel.contains("ROTAR"))
    assertTrue(resRotate.idleDirective!!.whereToGo.contains("La Bomba") || resRotate.idleDirective!!.whereToGo.contains("Cuauhtémoc"))

    // CONECTADO en Zona Fría: < 8 min vs >= 8 min -> retorno dirigido con distancia y ancla
    val connFriaWait = connNucleoStay.copy(
      lastGpsLat = 19.3075,
      lastGpsLon = -98.8935,
      idleStartMs = tNow - 3 * 60_000L,
    )
    val resFriaWait = TariffClockAndSurveillanceEngine.evaluateCycle(tNow, connFriaWait, null, geoFriaIxt, 400.0)
    assertNotNull(resFriaWait.idleDirective)
    assertTrue(resFriaWait.idleDirective!!.actionWhatToDo.contains("8 min"))
    assertTrue(resFriaWait.idleDirective!!.whereToGo.contains("km"))

    val connFria8m = connFriaWait.copy(idleStartMs = tNow - 8 * 60_000L, lastActivityOrMoveMs = tNow - 8 * 60_000L)
    val resFria8m = TariffClockAndSurveillanceEngine.evaluateCycle(tNow, connFria8m, null, geoFriaIxt, 400.0)
    assertNotNull(resFria8m.idleDirective)
    assertTrue(resFria8m.idleDirective!!.shortPillLabel.contains("SALIR"))
    assertTrue(resFria8m.idleDirective!!.whereToGo.contains("km"))
  }

  @Test
  fun pickupAbove8Minutes_requiresFullCompensationElseRed() {
    // Recogida 10 min (> 8 min), viaje 10 min = 20 min totales, 4.0 km -> meta BASE = $67
    val underpaidLongPickup = OfferDraft(
      modality = Modality.EXPRESS,
      paymentMethod = PaymentMethod.EFECTIVO,
      context = TariffContext.BASE,
      pickupMinText = "10",
      tripMinText = "10",
      pickupKmText = "1.5",
      tripKmText = "2.5",
      offeredFareText = "45", // sobre piso ($33.40), pero debajo de meta ($67)
    )
    val evalUnder = OfferEvaluator.evaluate(
      draft = underpaidLongPickup,
      currentZoneType = ZoneType.NUCLEO,
      currentHourlyRate = 180.0,
      activeTrip = null,
      nowMs = 1_700_000_000_000L,
    )
    assertEquals(OfferVerdict.ROJO, evalUnder.verdict)

    // Si la tarifa sí paga el tiempo+km completos ($75 >= $67) -> VERDE
    val wellPaidLongPickup = underpaidLongPickup.copy(offeredFareText = "75")
    val evalPaid = OfferEvaluator.evaluate(
      draft = wellPaidLongPickup,
      currentZoneType = ZoneType.NUCLEO,
      currentHourlyRate = 180.0,
      activeTrip = null,
      nowMs = 1_700_000_000_000L,
    )
    assertEquals(OfferVerdict.VERDE, evalPaid.verdict)
  }

  @Test
  fun masRapidoAndTotalMinutesPriority_matchUserRule() {
    // Prioridad en MINUTOS TOTALES ($3.33/min BASE): 12 min y 4.5 km -> manda 12 * 3.33 = $40 (y NO $45 por km)
    val urbanMinutePriority = OfferDraft(
      modality = Modality.PON_TU_PRECIO,
      paymentMethod = PaymentMethod.EFECTIVO,
      context = TariffContext.BASE,
      totalMinText = "12",
      totalKmText = "4.5",
    )
    val evalUrban = OfferEvaluator.evaluate(urbanMinutePriority, ZoneType.NUCLEO, 200.0, null, 1_700_000_000_000L)
    assertEquals(40.0, evalUrban.targetCashFare, 0.01)

    // Resguardo de kilometraje solo en tramo carretero rápido (> 0.75 km/min): 10 min y 8.5 km -> 8.5 * 6.5 = $55
    val highwayGuard = OfferDraft(
      modality = Modality.PON_TU_PRECIO,
      paymentMethod = PaymentMethod.EFECTIVO,
      context = TariffContext.BASE,
      totalMinText = "10",
      totalKmText = "8.5",
    )
    val evalHighway = OfferEvaluator.evaluate(highwayGuard, ZoneType.NUCLEO, 200.0, null, 1_700_000_000_000L)
    assertEquals(55.0, evalHighway.targetCashFare, 0.01)

    // MÁS RÁPIDO exige +10% sobre el tabulador (15 min -> 15 * 3.33 * 1.10 = 54.95 -> $55)
    val masRapido = OfferDraft(
      modality = Modality.MAS_RAPIDO,
      paymentMethod = PaymentMethod.EFECTIVO,
      context = TariffContext.BASE,
      totalMinText = "15",
      totalKmText = "4.0",
      offeredFareText = "56",
    )
    val evalRapido = OfferEvaluator.evaluate(masRapido, ZoneType.NUCLEO, 200.0, null, 1_700_000_000_000L)
    assertEquals(55.0, evalRapido.targetCashFare, 0.01)
    assertEquals(OfferVerdict.VERDE, evalRapido.verdict)
  }

  @Test
  fun historicalTimeCalibration_learnsOnlyAfter3CompletedTripsAndNeverTouchesCancels() {
    val at1900 = Calendar.getInstance().apply {
      set(Calendar.HOUR_OF_DAY, 19)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
    }.timeInMillis
    val blockId = TariffClockAndSurveillanceEngine.currentBlock(at1900).id
    val zoneId = "nucleo_centro_chalco"

    fun trip(id: Long, estMin: Double, actualMin: Double, status: TripCompletionStatus = TripCompletionStatus.COMPLETADO) =
      TripRecordEntity(
        id = id,
        dateKey = "2026-12-30",
        startedAtMs = at1900,
        finishedAtMs = at1900 + (actualMin * 60_000L).toLong(),
        modality = Modality.PON_TU_PRECIO.label,
        paymentMethod = PaymentMethod.EFECTIVO.label,
        context = TariffContext.DINAMICA.label,
        estPickupMin = estMin * 0.25,
        estTripMin = estMin * 0.75,
        actualPickupMs = (actualMin * 0.25 * 60_000L).toLong(),
        actualWaitMs = 0L,
        actualTripMs = (actualMin * 0.75 * 60_000L).toLong(),
        totalServiceMs = (actualMin * 60_000L).toLong(),
        totalKm = 4.0,
        grossShown = 60.0,
        ownRetention = 0.0,
        crossTaxAdjustment = 2.1,
        netLiquid = 60.0,
        destinationZoneId = zoneId,
        destinationZoneName = "Chalco Centro",
        destinationLat = null,
        destinationLon = null,
        locationAccuracy = TripLocationAccuracy.PENDIENTE.name,
        tripStatus = status.name,
      )

    // 2 completados + 1 cancelado -> aún insuficiente (< 3 válidos), factor = 1.0
    val underSample = listOf(
      trip(1L, 12.0, 15.0),
      trip(2L, 12.0, 15.0),
      trip(3L, 12.0, 22.0, TripCompletionStatus.CANCELADO),
    )
    val snapUnder = HistoricalTimeCalibrationEngine.computeSnapshot(underSample, blockId, zoneId)
    assertEquals(CertaintyTag.INFO_INSUFICIENTE, snapUnder.certaintyTag)
    assertEquals(1.0, snapUnder.appliedFactor, 0.001)
    assertEquals(2, snapUnder.totalCompletedSamples)

    // 3 completados con +25% de demora real -> RESPALDADA y factor ~1.25
    val backedSample = underSample + trip(4L, 12.0, 15.0)
    val snapBacked = HistoricalTimeCalibrationEngine.computeSnapshot(backedSample, blockId, zoneId)
    assertEquals(CertaintyTag.RESPALDADA, snapBacked.certaintyTag)
    assertEquals(1.25, snapBacked.appliedFactor, 0.01)
    assertEquals(3, snapBacked.sampleCount)

    // OfferEvaluator aplica factor sin borrar minTotal original (12 min * 1.25 = 15 min -> 15 * 3.33 = $50)
    val evalCalibrated = OfferEvaluator.evaluate(
      draft = OfferDraft(
        modality = Modality.PON_TU_PRECIO,
        paymentMethod = PaymentMethod.EFECTIVO,
        context = TariffContext.BASE,
        totalMinText = "12",
        totalKmText = "4.0",
      ),
      currentZoneType = ZoneType.NUCLEO,
      currentHourlyRate = 200.0,
      activeTrip = null,
      nowMs = at1900,
      historicalTimeFactor = snapBacked.appliedFactor,
      historicalSampleCount = snapBacked.sampleCount,
    )
    assertEquals(12.0, evalCalibrated.rawMinTotal, 0.01)
    assertEquals(50.0, evalCalibrated.targetCashFare, 0.01)
    assertEquals(1.25, evalCalibrated.historicalTimeFactor, 0.01)
  }

  @Test
  fun peripheryExit2MinAlert_triggersOutsideNucleoWhenRemainingUnder2Min() {
    val startMs = 1_700_000_000_000L
    val geoFria = ChalcoGeography.resolveLocation(19.2870, -98.8640) // Los Héroes (FRIA_BORDE)
    val connected = ShiftRuntimeState(
      dateKey = "2026-12-30",
      status = ShiftStatus.CONECTADO,
      shiftStartMs = startMs - 20 * 60_000L,
      connectedSegmentStartMs = startMs - 20 * 60_000L,
      lastActivityOrMoveMs = startMs,
      lastGpsLat = 19.2870,
      lastGpsLon = -98.8640,
    )
    val tripAlmostDone = ActiveTripState(
      tripId = "t_periphery",
      modality = Modality.PON_TU_PRECIO,
      paymentMethod = PaymentMethod.EFECTIVO,
      context = TariffContext.BASE,
      estPickupMin = 3.0,
      estTripMin = 10.0,
      estPickupKm = 1.0,
      estTripKm = 3.0,
      agreedGrossFare = 55.0,
      retentionOwn = 0.0,
      crossTaxAdjustment = 1.9,
      netLiquidFare = 55.0,
      stage = TripStage.EN_VIAJE,
      serviceStartMs = startMs,
      pickupStageStartMs = startMs,
      waitStageStartMs = startMs + 3 * 60_000L,
      tripStageStartMs = startMs + 4 * 60_000L,
      chainedAlertSpoken = true,
    )
    // A los 8.5 min del viaje de 10 min -> resta 1.5 min <= 2.0 min en zona periférica
    val nowAt8_5Min = tripAlmostDone.tripStageStartMs + 8 * 60_000L + 30_000L
    val res = TariffClockAndSurveillanceEngine.evaluateCycle(
      nowMs = nowAt8_5Min,
      shift = connected.copy(lastActivityOrMoveMs = nowAt8_5Min),
      activeTrip = tripAlmostDone,
      geoMatch = geoFria,
      netEarningsToday = 200.0,
    )
    assertTrue(res.primaryAlert?.fingerprint == "PERIPHERY_EXIT_2M:t_periphery")
  }

  @Test
  fun profitTierOverrideAndGasolineExpenseType_workCorrectly() {
    val picoDraft = OfferDraft(
      modality = Modality.PON_TU_PRECIO,
      paymentMethod = PaymentMethod.EFECTIVO,
      context = TariffContext.BASE,
      totalMinText = "12",
      totalKmText = "4.0",
      profitTierOverride = com.example.domain.ProfitTier.PICO,
    )
    val evalPico = OfferEvaluator.evaluate(
      draft = picoDraft,
      currentZoneType = ZoneType.NUCLEO,
      currentHourlyRate = 200.0,
      activeTrip = null,
      nowMs = 1_700_000_000_000L,
    )
    // 12 min * $5.00/min (Pico $300/h) = $60.00
    assertEquals(60.0, evalPico.targetCashFare, 0.01)

    val minimaDraft = picoDraft.copy(
      profitTierOverride = com.example.domain.ProfitTier.MINIMA,
    )
    val evalMin = OfferEvaluator.evaluate(
      draft = minimaDraft,
      currentZoneType = ZoneType.NUCLEO,
      currentHourlyRate = 200.0,
      activeTrip = null,
      nowMs = 1_700_000_000_000L,
    )
    // 12 min * $1.67/min = 20.04 -> piso absoluto $22.00 MXN
    assertEquals(22.0, evalMin.targetCashFare, 0.01)

    assertTrue(com.example.domain.ExtraIncomeType.GASTO_GASOLINA.isExpense)
    assertFalse(com.example.domain.ExtraIncomeType.RECOMPENSA.isExpense)
    assertFalse(com.example.domain.ExtraIncomeType.EXTERNO.isExpense)
  }

  @Test
  fun predictiveStateMachine_transitionsAcrossAllSixOperationalStatesAndOfflineForecasts() {
    fun atTime(hour: Int, minute: Int = 0): Long = Calendar.getInstance().apply {
      set(Calendar.HOUR_OF_DAY, hour)
      set(Calendar.MINUTE, minute)
      set(Calendar.SECOND, 0)
    }.timeInMillis

    val at1900 = atTime(19, 0)
    val geoNucleo = ChalcoGeography.resolveLocation(19.2647, -98.8975)
    val geoFria = ChalcoGeography.resolveLocation(19.2870, -98.8640)

    // 1. DESCONECTADO: nunca silencioso -> indica qué hacer, a dónde ir (nodo estratégico) y qué esperar
    val disconnected = ShiftRuntimeState(dateKey = "2026-12-31", status = ShiftStatus.SIN_INICIAR)
    val st1 = TariffClockAndSurveillanceEngine.evaluateRealTimeState(
      nowMs = at1900,
      shift = disconnected,
      activeTrip = null,
      currentEvaluation = null,
      geoMatch = geoNucleo,
      completedTripsToday = 1,
    )
    assertEquals(OperationalEngineState.DESCONECTADO, st1.state)
    assertTrue(st1.whatToDo.contains("1/3"))
    assertTrue(st1.whereToGo.contains("Centro Chalco") || st1.whereToGo.contains("Mercado Acapol"))
    assertTrue(st1.whatToExpect.contains("tarjeta", ignoreCase = true) || st1.whatToExpect.contains("demanda", ignoreCase = true))
    assertTrue(st1.spokenGuidance.contains("desconectado", ignoreCase = true))

    // 2. EN_LINEA_RADAR (< 6 min vs >= 6 min -> 800 m)
    val connectedStay = disconnected.copy(
      status = ShiftStatus.CONECTADO,
      shiftStartMs = at1900 - 15 * 60_000L,
      connectedSegmentStartMs = at1900 - 15 * 60_000L,
      idleStartMs = at1900 - 2 * 60_000L,
      lastActivityOrMoveMs = at1900 - 2 * 60_000L,
    )
    val st2Stay = TariffClockAndSurveillanceEngine.evaluateRealTimeState(
      nowMs = at1900,
      shift = connectedStay,
      activeTrip = null,
      currentEvaluation = null,
      geoMatch = geoNucleo,
      completedTripsToday = 3,
    )
    assertEquals(OperationalEngineState.EN_LINEA_RADAR, st2Stay.state)
    assertTrue(st2Stay.whatToDo.contains("motor apagado", ignoreCase = true))

    val connectedRotate = connectedStay.copy(idleStartMs = at1900 - 7 * 60_000L)
    val st2Rotate = TariffClockAndSurveillanceEngine.evaluateRealTimeState(
      nowMs = at1900,
      shift = connectedRotate,
      activeTrip = null,
      currentEvaluation = null,
      geoMatch = geoNucleo,
      completedTripsToday = 3,
    )
    assertEquals(OperationalEngineState.EN_LINEA_RADAR, st2Rotate.state)
    assertTrue(st2Rotate.whereToGo.contains("800 m"))

    // 3. OFERTA_ENTRANTE (< 5s): veredicto binario + bono prorrateado
    val bonus = PhasedBonusConfig(
      active = true,
      startMinuteOfDay = 17 * 60 + 30,
      endMinuteOfDay = 22 * 60 + 30,
      phase1Trips = 6,
      phase1RewardMxn = 120.0,
    ).evaluate(completedTrips = 2, nowMs = at1900)
    val goodOffer = OfferEvaluator.evaluate(
      draft = OfferDraft(
        modality = Modality.EXPRESS,
        paymentMethod = PaymentMethod.EFECTIVO,
        context = TariffContext.DINAMICA,
        totalMinText = "12",
        totalKmText = "3.5",
        offeredFareText = "72",
      ),
      currentZoneType = ZoneType.NUCLEO,
      currentHourlyRate = 240.0,
      activeTrip = null,
      nowMs = at1900,
      bonusStatus = bonus,
    )
    assertTrue(goodOffer.voicePhrase.startsWith("ACEPTA:"))
    assertTrue(goodOffer.voicePhrase.contains("bono", ignoreCase = true))

    val st3 = TariffClockAndSurveillanceEngine.evaluateRealTimeState(
      nowMs = at1900,
      shift = connectedStay,
      activeTrip = null,
      currentEvaluation = goodOffer,
      geoMatch = geoNucleo,
      completedTripsToday = 2,
      bonusStatus = bonus,
    )
    assertEquals(OperationalEngineState.OFERTA_ENTRANTE, st3.state)
    assertTrue(st3.whatToDo.contains("ACEPTA"))

    // 4. EN_RUTA_MONITOREO (alerta preventiva al entrar a periferia)
    val routeTrip = ActiveTripState(
      tripId = "rt_1",
      modality = Modality.EXPRESS,
      paymentMethod = PaymentMethod.EFECTIVO,
      context = TariffContext.BASE,
      estPickupMin = 3.0,
      estTripMin = 12.0,
      estPickupKm = 1.0,
      estTripKm = 4.5,
      agreedGrossFare = 65.0,
      retentionOwn = 0.0,
      crossTaxAdjustment = 2.28,
      netLiquidFare = 65.0,
      stage = TripStage.EN_VIAJE,
      serviceStartMs = at1900 - 6 * 60_000L,
      pickupStageStartMs = at1900 - 6 * 60_000L,
      waitStageStartMs = at1900 - 4 * 60_000L,
      tripStageStartMs = at1900 - 4 * 60_000L, // restan 8 min (> 4 min)
    )
    val st4 = TariffClockAndSurveillanceEngine.evaluateRealTimeState(
      nowMs = at1900,
      shift = connectedStay,
      activeTrip = routeTrip,
      currentEvaluation = null,
      geoMatch = geoFria,
      completedTripsToday = 1,
    )
    assertEquals(OperationalEngineState.EN_RUTA_MONITOREO, st4.state)
    assertTrue(st4.whatToDo.contains("filtro de retorno", ignoreCase = true))

    // 5. RECTA_FINAL (-4 a -1 min para finalizar viaje)
    val finalTrip = routeTrip.copy(tripStageStartMs = at1900 - 9 * 60_000L) // restan 3 min <= 4 min
    val st5 = TariffClockAndSurveillanceEngine.evaluateRealTimeState(
      nowMs = at1900,
      shift = connectedStay,
      activeTrip = finalTrip,
      currentEvaluation = null,
      geoMatch = geoNucleo,
      completedTripsToday = 1,
      streetLabel = "Av. Cuauhtémoc Pte.",
    )
    assertEquals(OperationalEngineState.RECTA_FINAL, st5.state)
    assertTrue(st5.whatToDo.contains("#2"))
    assertTrue(st5.whatToDo.contains("2/3"))
    assertTrue(st5.whereToGo.contains("encadenar", ignoreCase = true))

    // 6. FUERA_DE_ZONA_RETORNO (idle en zona fría / periferia)
    val st6 = TariffClockAndSurveillanceEngine.evaluateRealTimeState(
      nowMs = at1900,
      shift = connectedStay.copy(lastGpsLat = 19.2870, lastGpsLon = -98.8640),
      activeTrip = null,
      currentEvaluation = null,
      geoMatch = geoFria,
      completedTripsToday = 3,
    )
    assertEquals(OperationalEngineState.FUERA_DE_ZONA_RETORNO, st6.state)
    assertTrue(st6.whereToGo.contains("km"))
  }

  @Test
  fun ttsSanitizer_removesAllSlashesBracketsAndCapsToTwoSentences() {
    val raw = "[RESPALDADA] 🟢 ACEPTA: $72 en 12 min ($360/h). Centro/Portal 10/1/1 $1.67/min 3/3. Tercera oración extra que no debe leerse."
    val clean = NiviVoiceSpeaker.sanitizeForSpeech(raw)
    assertFalse(clean.contains("/"))
    assertFalse(clean.contains("\\"))
    assertFalse(clean.contains("["))
    assertFalse(clean.contains("RESPALDADA"))
    assertFalse(clean.contains("Tercera oración"))
    assertTrue(clean.contains("360 pesos por hora"))
    assertTrue(clean.contains("1.67 pesos por minuto"))
    assertTrue(clean.contains("10, 1 y 1"))
    assertTrue(clean.contains("3 de 3"))
  }

  @Test
  fun incrementalPhasedBonus_10_1_1_proratesBonusAndWarnsOnLongTrips() {
    val at1800 = Calendar.getInstance().apply {
      set(Calendar.HOUR_OF_DAY, 18)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
    }.timeInMillis
    val config = PhasedBonusConfig(
      active = true,
      isIncrementalStages = true,
      startMinuteOfDay = 17 * 60,
      endMinuteOfDay = 21 * 60, // quedan 3 horas = 180 min
      phase1Trips = 10,
      phase1RewardMxn = 80.0,
      phase2Trips = 1,
      phase2RewardMxn = 90.0,
      phase3Trips = 1,
      phase3RewardMxn = 70.0,
    )
    // 10 + 1 + 1 = 12 viajes totales; $80 + $90 + $70 = $240 MXN acumulados
    val phases = config.enabledPhases()
    assertEquals(10, phases[0].targetTrips)
    assertEquals(11, phases[1].targetTrips)
    assertEquals(12, phases[2].targetTrips)
    assertEquals(80.0, phases[0].rewardMxn, 0.01)
    assertEquals(170.0, phases[1].rewardMxn, 0.01)
    assertEquals(240.0, phases[2].rewardMxn, 0.01)

    // Con 6 viajes completados -> fase 1 aún no liberada, faltan 6 viajes y $240 MXN ($40/viaje, 2.0 v/h)
    val status6 = config.evaluate(completedTrips = 6, nowMs = at1800)
    assertEquals(6, status6.remainingTotalTrips)
    assertEquals(240.0, status6.remainingTotalBonusMxn, 0.01)
    assertEquals(40.0, status6.avgBonusPerRemainingTripMxn, 0.01)
    assertEquals(2.0, status6.mandatoryPaceTripsPerHour, 0.01)

    // Con 10 viajes completados (Fase 1 de $80 ganada) -> faltan 2 viajes y $160 MXN ($80/viaje)
    val status = config.evaluate(completedTrips = 10, nowMs = at1800)
    assertEquals(2, status.remainingTotalTrips)
    assertEquals(160.0, status.remainingTotalBonusMxn, 0.01)
    assertEquals(80.0, status.avgBonusPerRemainingTripMxn, 0.01)
    assertEquals(2.0 / 3.0, status.mandatoryPaceTripsPerHour, 0.01)

    // Viaje largo de 35 min supera presupuesto de 30 min por viaje (status6: 2.0 v/h) -> alerta de voz exacta de ritmo de bono
    val longTrip = OfferEvaluator.evaluate(
      draft = OfferDraft(
        modality = Modality.EXPRESS,
        paymentMethod = PaymentMethod.EFECTIVO,
        context = TariffContext.BASE,
        totalMinText = "35",
        offeredFareText = "120",
      ),
      currentZoneType = ZoneType.NUCLEO,
      currentHourlyRate = 200.0,
      activeTrip = null,
      nowMs = at1800,
      bonusStatus = status6,
    )
    assertEquals(OfferVerdict.ROJO, longTrip.verdict)
    assertEquals("RECHAZA O CONTRAOFERTA: Viaje largo rompe ritmo de bono.", longTrip.voicePhrase)
  }

  @Test
  fun peripheryReturnLock_rejectsNonNucleusTargets() {
    val draft = OfferDraft(
      modality = Modality.EXPRESS,
      paymentMethod = PaymentMethod.EFECTIVO,
      context = TariffContext.BASE,
      totalMinText = "15",
      offeredFareText = "95",
      destinationTarget = QuickDestinationTarget.PERIFERIA,
    )
    val evalLocked = OfferEvaluator.evaluate(
      draft = draft,
      currentZoneType = ZoneType.FRIA_BORDE,
      currentHourlyRate = 200.0,
      activeTrip = null,
      nowMs = 1_700_000_000_000L,
      isPeripheryReturnLockActive = true,
    )
    assertEquals(OfferVerdict.ROJO, evalLocked.verdict)
    assertTrue(evalLocked.headline.contains("Candado Retorno al Núcleo"))
  }
}
