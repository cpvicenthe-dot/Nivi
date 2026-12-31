package com.example.engine

import com.example.domain.ActiveTripState
import com.example.domain.CALIBRACION_HISTORICA_VICENTE
import com.example.domain.CalibratedCorridor
import com.example.domain.CalibratedDeadTimeCell
import com.example.domain.CalibratedTriangulationPattern
import com.example.domain.CertaintyTag
import com.example.domain.ChalcoGeography
import com.example.domain.IdleGuidanceDirective
import com.example.domain.NiviConstants
import com.example.domain.OfferEvaluation
import com.example.domain.OperationalEngineState
import com.example.domain.PhasedBonusStatus
import com.example.domain.PredictiveStateDirective
import com.example.domain.ShiftRuntimeState
import com.example.domain.ShiftStatus
import com.example.domain.SurveillanceAlert
import com.example.domain.TariffContext
import com.example.domain.TimeBlock
import com.example.domain.TripStage
import com.example.domain.ZoneType
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

object TariffClockAndSurveillanceEngine {

  val timeBlocks: List<TimeBlock> = listOf(
    TimeBlock(
      id = "nocturno_profundo",
      name = "Nocturno Profundo",
      startMinuteOfDay = 0, // 00:00
      endMinuteOfDay = 299, // 04:59
      suggestedContext = TariffContext.FORANEA,
      demandLevel = "Baja · Bordes aislados",
      description = "00:00–05:00 hrs: exige protección Foránea si sales del núcleo de Chalco.",
      isHighTariffWindow = false,
    ),
    TimeBlock(
      id = "madrugada_inversa",
      name = "Madrugada Inversa",
      startMinuteOfDay = 300, // 05:00
      endMinuteOfDay = 404, // 06:44
      suggestedContext = TariffContext.DINAMICA,
      demandLevel = "Alta Rentabilidad · Salidas desde bordes",
      description = "05:00–06:45 hrs: salidas rentables desde San Martín Xico Nuevo, Cuautlalpan y Paseos hacia Núcleo / Zona Industrial.",
      isHighTariffWindow = true,
    ),
    TimeBlock(
      id = "pico_matutino",
      name = "Pico Matutino / Escuelas y Clínicas",
      startMinuteOfDay = 405, // 06:45
      endMinuteOfDay = 614, // 10:14
      suggestedContext = TariffContext.DINAMICA,
      demandLevel = "Muy Alta · Anclas educativas e IMSS",
      description = "06:45–10:15 hrs: alta rotación hacia HGZ 71, UMF 180/195, Secundarias 110/856/104, IACH e intra-núcleo.",
      isHighTariffWindow = true,
    ),
    TimeBlock(
      id = "valle_matutino",
      name = "Valle Matutino",
      startMinuteOfDay = 615, // 10:15
      endMinuteOfDay = 719, // 11:59
      suggestedContext = TariffContext.BASE,
      demandLevel = "Moderada · Candado periferia activo",
      description = "10:15–12:00 hrs: demanda moderada; activar candado contra salidas vacías a periferia.",
      isHighTariffWindow = false,
    ),
    TimeBlock(
      id = "pico_vespertino",
      name = "Pico Vespertino / Entrada",
      startMinuteOfDay = 720, // 12:00
      endMinuteOfDay = 869, // 14:29
      suggestedContext = TariffContext.SUPER,
      demandLevel = "Máxima Densidad · Encadenados y Recompensas",
      description = "12:00–14:30 hrs: máxima densidad de viajes encadenados y ventana clave de Recompensas en núcleo.",
      isHighTariffWindow = true,
    ),
    TimeBlock(
      id = "ventana_valle",
      name = "Ventana Valle / Transición",
      startMinuteOfDay = 870, // 14:30
      endMinuteOfDay = 1049, // 17:29
      suggestedContext = TariffContext.BASE,
      demandLevel = "Enfriamiento · Protección de retorno",
      description = "14:30–17:30 hrs: enfriamiento de tarifa base; exigir protección de retorno hacia Ixtapaluca, Valle o pueblos.",
      isHighTariffWindow = false,
    ),
    TimeBlock(
      id = "pico_nocturno",
      name = "Pico Nocturno / Caza de Bonos",
      startMinuteOfDay = 1050, // 17:30
      endMinuteOfDay = 1349, // 22:29
      suggestedContext = TariffContext.DINAMICA,
      demandLevel = "Alta Frecuencia · Bonos y Recompensas",
      description = "17:30–22:30 hrs: alta frecuencia Express y Pon tu Precio + Bonos; disciplina en núcleo sobre piso $/min.",
      isHighTariffWindow = true,
    ),
    TimeBlock(
      id = "bloque_nocturno",
      name = "Cierre Nocturno",
      startMinuteOfDay = 1350, // 22:30
      endMinuteOfDay = 1439, // 23:59
      suggestedContext = TariffContext.FORANEA,
      demandLevel = "Media-Baja · Nocturno",
      description = "22:30–00:00 hrs: evitar bordes sin regreso; aplicar cobertura Foránea.",
      isHighTariffWindow = false,
    ),
  )

  fun minuteOfDay(nowMs: Long): Int {
    val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
    return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
  }

  fun currentBlock(nowMs: Long): TimeBlock {
    val min = minuteOfDay(nowMs)
    return timeBlocks.firstOrNull { min in it.startMinuteOfDay..it.endMinuteOfDay } ?: timeBlocks.first()
  }

  fun nextBlock(current: TimeBlock): TimeBlock {
    val idx = timeBlocks.indexOfFirst { it.id == current.id }
    return if (idx < 0) timeBlocks.first() else timeBlocks[(idx + 1) % timeBlocks.size]
  }

  fun minutesUntilNextBlock(current: TimeBlock, nowMs: Long): Int {
    val min = minuteOfDay(nowMs)
    val diff = (current.endMinuteOfDay + 1) - min
    return if (diff > 0) diff else (1440 - min)
  }

  fun suggestedContextFor(nowMs: Long, geoMatch: ChalcoGeography.GeoMatch): TariffContext {
    if (!geoMatch.isKnownStudiedZone || geoMatch.cell.zoneType == ZoneType.FORANEA) {
      return TariffContext.FORANEA
    }
    val block = currentBlock(nowMs)
    if (block.id == "nocturno_profundo" && geoMatch.cell.zoneType == ZoneType.FRIA_BORDE) {
      return TariffContext.FORANEA
    }
    if (block.id == "nocturno_profundo" && geoMatch.cell.zoneType == ZoneType.NUCLEO) {
      return TariffContext.BASE
    }
    if ((block.id == "valle_matutino" || block.id == "ventana_valle") && geoMatch.cell.zoneType == ZoneType.FRIA_BORDE) {
      return TariffContext.FORANEA
    }
    if (block.id == "bloque_nocturno" && geoMatch.cell.zoneType == ZoneType.NUCLEO) {
      return TariffContext.BASE
    }
    return block.suggestedContext
  }

  private fun blockTransitionAdvice(next: TimeBlock): String = when (next.id) {
    "madrugada_inversa" -> "Salidas rentables desde San Martín Xico Nuevo, Cuautlalpan y Paseos hacia Núcleo / Zona Industrial."
    "pico_matutino" -> "Posiciónate en Triángulo 1/2 o Eje Troncal para rebote en anclas educativas e IMSS."
    "valle_matutino" -> "Activa candado contra salidas vacías a periferia; exige FORÁNEA en corredores."
    "pico_vespertino" -> "Máxima densidad de encadenados y Recompensas dentro de Triángulo 1 y Triángulo 2."
    "ventana_valle" -> "Enfriamiento de tarifa base; exige protección de retorno hacia Ixtapaluca, Valle o pueblos."
    "pico_nocturno" -> "Caza de Bonos (Express / Pon tu Precio + Recompensas) manteniendo piso $/min."
    else -> "Evita bordes sin regreso y aplica protección FORÁNEA fuera del núcleo."
  }

  private fun operationalPatternNote(
    block: TimeBlock,
    geoMatch: ChalcoGeography.GeoMatch,
    triangulation: CalibratedTriangulationPattern?,
    corridor: CalibratedCorridor?,
  ): String {
    if (geoMatch.cell.zoneType == ZoneType.NUCLEO && triangulation != null) {
      val anchors = triangulation.anchorHints.take(2).joinToString(" / ")
      return when (block.id) {
        "valle_matutino" -> "${triangulation.name} · Candado periferia activo; prioriza rebotes en $anchors."
        "ventana_valle" -> "${triangulation.name} · Exige FORÁNEA si sales hacia Ixtapaluca, Valle o pueblos."
        "pico_nocturno" -> "${triangulation.name} · Modo caza de bonos Express/Pon tu Precio sin bajar piso."
        else -> "${triangulation.name} (${triangulation.cycleNote}) · Anclas: $anchors."
      }
    }
    if (geoMatch.cell.zoneType == ZoneType.FRIA_BORDE && corridor != null) {
      return when (block.id) {
        "madrugada_inversa" -> "${corridor.name} · Madrugada Inversa rentable hacia Núcleo / Zona Industrial."
        "valle_matutino", "ventana_valle" -> "${corridor.name} · Hora valle: exige tarifa FORÁNEA y tolerancia máx 8 min."
        else -> "${corridor.name} · ${corridor.rule}"
      }
    }
    return geoMatch.cell.demandSummary
  }

  data class SurveillanceCycleResult(
    val primaryAlert: SurveillanceAlert?,
    val updatedSuggestedContext: TariffContext,
    val shouldAutoPause: Boolean,
    val newIdleStep: Int,
    val idleDirective: IdleGuidanceDirective? = null,
  )

  private data class StrategicNodeHint(
    val nodeLabel: String,
    val spokenNode: String,
    val stayPlace: String,
    val stayAnchors: String,
    val compactZone: String,
    val rotateTarget: String,
    val rotateCompact: String,
    val rotateSpoken: String,
  )

  private fun strategicNodeFor(cellId: String): StrategicNodeHint = when (cellId) {
    "nucleo_centro_chalco" -> StrategicNodeHint(
      nodeLabel = "Centro Chalco / Mercado Acapol / Portal Chalco",
      spokenNode = "Portal Chalco o Mercado Acapol",
      stayPlace = "Casco de San Juan / Mercado Acapol / Portal Chalco (Triángulo 1)",
      stayAnchors = "Soriana Mercado, Mercado Acapol, Plaza Chalco o Sec. 110",
      compactZone = "Centro",
      rotateTarget = "800 m hacia Eje Walmart / La Bomba / HGZ 71 IMSS",
      rotateCompact = "La Bomba",
      rotateSpoken = "La Bomba y Walmart",
    )
    "nucleo_jacalones_culturas" -> StrategicNodeHint(
      nodeLabel = "Jardines / Culturas / Villas Chalco",
      spokenNode = "Chalco Centro o Villas",
      stayPlace = "Jardines / Culturas / Zapata (Triángulo 2)",
      stayAnchors = "UMF 180 / 195 IMSS, Villas o Prim. Ignacio Manuel Altamirano",
      compactZone = "Culturas",
      rotateTarget = "800 m hacia Chalco Centro / Mercado Acapol / Soriana Mercado",
      rotateCompact = "Centro",
      rotateSpoken = "Centro Chalco y Portal Chalco",
    )
    else -> StrategicNodeHint(
      nodeLabel = "La Bomba / Walmart / Villas Chalco",
      spokenNode = "La Bomba o Villas Chalco",
      stayPlace = "La Bomba / Walmart / Villas / Solidaridad (Eje Troncal)",
      stayAnchors = "Walmart / Krispy Kreme, Villas, HGZ 71 IMSS o Sec. 104 / 856",
      compactZone = "La Bomba",
      rotateTarget = "800 m hacia Casco de San Juan / Soriana Mercado o Portal Chalco",
      rotateCompact = "Centro",
      rotateSpoken = "Centro Chalco y Soriana Mercado",
    )
  }

  private fun demandExpectationFor(
    block: TimeBlock,
    geoMatch: ChalcoGeography.GeoMatch,
  ): String = when {
    !geoMatch.isKnownStudiedZone || geoMatch.cell.zoneType == ZoneType.FORANEA ->
      "Zona externa sin historial: riesgo de retorno vacío; tarifa sugerida $75–$120 MXN con protección FORÁNEA."
    geoMatch.cell.zoneType == ZoneType.FRIA_BORDE && block.id == "madrugada_inversa" ->
      "Demanda inversa fuerte hacia Núcleo Chalco / Zona Industrial; tarifa esperada $60–$95 MXN."
    geoMatch.cell.zoneType == ZoneType.FRIA_BORDE ->
      "Baja continuidad y riesgo de arrastre periférico; espera viajes puente $55–$85 MXN o regresa al núcleo."
    block.id == "pico_matutino" ->
      "Alta rotación de viajes cortos escolares e IMSS; promedio esperado $48–$68 MXN ($220–$300/h)."
    block.id == "pico_vespertino" ->
      "Máxima densidad de viajes encadenados y Recompensas; promedio esperado $50–$75 MXN ($260–$350/h)."
    block.id == "pico_nocturno" ->
      "Alta frecuencia Express / Pon tu Precio + Bonos; promedio esperado $55–$80 MXN ($240–$320/h)."
    block.id == "valle_matutino" || block.id == "ventana_valle" ->
      "Hora valle con rotación moderada y riesgo de arrastre periférico; tarifa promedio $45–$65 MXN."
    else ->
      "Demanda nocturna selectiva; cuida retorno al núcleo, promedio esperado $60–$90 MXN."
  }

  private fun formatClockHourMinute(ms: Long): String {
    return SimpleDateFormat("HH:mm", Locale.US).format(Date(ms))
  }

  private fun resolveCertaintyForCell(
    geoMatch: ChalcoGeography.GeoMatch,
    calibratedMemory: List<CalibratedDeadTimeCell>,
  ): CertaintyTag {
    if (!geoMatch.isKnownStudiedZone || geoMatch.cell.zoneType == ZoneType.FORANEA) {
      return CertaintyTag.INFO_INSUFICIENTE
    }
    val memSamples = calibratedMemory
      .filter { it.matchedCellId == geoMatch.cell.id || it.zoneDisplayName.equals(geoMatch.cell.name, ignoreCase = true) }
      .sumOf { it.sampleCount }
    return if (memSamples >= 3 || geoMatch.cell.zoneType == ZoneType.NUCLEO) {
      CertaintyTag.RESPALDADA
    } else {
      CertaintyTag.PREDICTIVA
    }
  }

  fun buildIdleDirective(
    nowMs: Long,
    shift: ShiftRuntimeState,
    geoMatch: ChalcoGeography.GeoMatch,
    completedTripsToday: Int = 0,
    bonusStatus: PhasedBonusStatus? = null,
    calibratedMemory: List<CalibratedDeadTimeCell> = emptyList(),
  ): IdleGuidanceDirective {
    val block = currentBlock(nowMs)
    val next = nextBlock(block)
    val minsToNext = minutesUntilNextBlock(block, nowMs)
    val cell = geoMatch.cell
    val idleMs = if (shift.idleStartMs > 0L) (nowMs - shift.idleStartMs).coerceAtLeast(0L) else 0L
    val idleMin = idleMs / 60_000.0
    val idleRound = idleMin.roundToInt()
    val expectation = demandExpectationFor(block, geoMatch)
    val certainty = resolveCertaintyForCell(geoMatch, calibratedMemory)
    val streakNote = if (completedTripsToday < 3) {
      "Prioriza racha limpia TVF (${completedTripsToday}/3 sin cancelar). "
    } else ""

    // 1. Fuera de polígonos estudiados / periferia externa
    if (!geoMatch.isKnownStudiedZone || cell.zoneType == ZoneType.FORANEA) {
      val nav = ChalcoGeography.navigationHintToNucleo(shift.lastGpsLat, shift.lastGpsLon, cell)
      val distStr = "%.1f km".format(Locale.US, nav.distanceKm.coerceAtLeast(1.0))
      val action = if (shift.status == ShiftStatus.CONECTADO) {
        "Estás en periferia externa: activa filtro o exige tarifa FORÁNEA solo rumbo a núcleo Chalco."
      } else {
        "Estás desconectado fuera de cobertura calibrada (${cell.name}). Regresa al núcleo o exige FORÁNEA al conectarte."
      }
      val whereToGo = "Conduce ${nav.directionLabel} hacia ${nav.targetAnchor} ($distStr)."
      return IdleGuidanceDirective(
        actionWhatToDo = action,
        whereToGo = whereToGo,
        shortPillLabel = "→ Chalco $distStr",
        voiceSummary = "Estás en periferia en ${cell.name}. Activa filtro o acepta solo viajes rumbo a núcleo Chalco.",
        fingerprint = "DIR:FORANEA:${shift.status.name}:${cell.id}:${block.id}",
        whatToExpect = expectation,
        certaintyTag = CertaintyTag.INFO_INSUFICIENTE,
      )
    }

    // 2. Corredores periféricos / Zona Fría o Borde
    if (cell.zoneType == ZoneType.FRIA_BORDE) {
      val nav = ChalcoGeography.navigationHintToNucleo(shift.lastGpsLat, shift.lastGpsLon, cell)
      val distStr = "%.1f km".format(Locale.US, nav.distanceKm.coerceAtLeast(0.5))
      val clockLead = if (minsToNext in 1..10 && block.id != next.id) {
        "En $minsToNext min inicia ${next.name}. "
      } else ""
      val minOfDay = minuteOfDay(nowMs)
      val isEarlyInversion = minOfDay < 360 || block.id == "madrugada_inversa"

      if (shift.status != ShiftStatus.CONECTADO) {
        if (block.id == "madrugada_inversa") {
          val leadVerb = if (shift.status == ShiftStatus.PAUSADO) {
            "Turno en pausa en Madrugada Inversa: reanuda aquí para cazar salidas al núcleo (máx 8 min)."
          } else {
            "${streakNote}Madrugada Inversa activa: conéctate ya para capturar salidas rentables al núcleo Chalco."
          }
          return IdleGuidanceDirective(
            actionWhatToDo = "$clockLead$leadVerb",
            whereToGo = "Quédate en ${cell.name} esperando salida al Núcleo / Zona Industrial (si pasan 8 min, ve ${nav.directionLabel} a ${nav.targetAnchor}, $distStr).",
            shortPillLabel = "MAD.INV · Borde",
            voiceSummary = "Estás en ${cell.name} en madrugada inversa. Conéctate ahora para agarrar salidas hacia núcleo Chalco.",
            fingerprint = "DIR:FRIA_MADRUGADA:${shift.status.name}:${cell.id}",
            whatToExpect = expectation,
            certaintyTag = CertaintyTag.RESPALDADA,
          )
        }
        val verb = if (shift.status == ShiftStatus.PAUSADO) {
          "Turno en pausa en zona fría (${cell.name}): no reanudes esperando en frío aquí."
        } else {
          "Estás desconectado en periferia (${cell.name}): muévete hacia el núcleo o exige FORÁNEA antes de conectarte."
        }
        return IdleGuidanceDirective(
          actionWhatToDo = "$clockLead$verb",
          whereToGo = "Dirígete ${nav.directionLabel} hacia ${nav.targetAnchor} ($distStr).",
          shortPillLabel = "→ Núcleo $distStr",
          voiceSummary = "Estás desconectado en ${cell.name}. Muévete ${nav.directionLabel} hacia ${nav.targetAnchor} antes de conectarte.",
          fingerprint = "DIR:FRIA_OFFLINE:${shift.status.name}:${cell.id}:${block.id}",
          whatToExpect = expectation,
          certaintyTag = certainty,
        )
      }

      if (isEarlyInversion && idleMin < 8.0) {
        return IdleGuidanceDirective(
          actionWhatToDo = "${clockLead}Demanda inversa antes de 06:45 ($idleRound/8 min): espera salida al Núcleo o activa filtro de regreso.",
          whereToGo = "Quédate en ${cell.name} apuntando hacia Núcleo / Zona Industrial (si cumples 8 min, ve ${nav.directionLabel} a ${nav.targetAnchor}).",
          shortPillLabel = "MAD.INV $idleRound/8m",
          voiceSummary = "Estás en periferia ${cell.name}. Aprovecha demanda inversa rumbo a núcleo Chalco hasta ocho minutos.",
          fingerprint = "DIR:FRIA_CONN_MADRUGADA:${cell.id}",
          whatToExpect = expectation,
          certaintyTag = certainty,
        )
      }

      if (idleMin >= 8.0) {
        return IdleGuidanceDirective(
          actionWhatToDo = "${clockLead}Cumpliste 8 min sin oferta en periferia: sal de inmediato rumbo al núcleo.",
          whereToGo = "Regresa ${nav.directionLabel} hacia ${nav.targetAnchor} ($distStr).",
          shortPillLabel = "SALIR → $distStr",
          voiceSummary = "Ocho minutos en periferia. Regresa ${nav.directionLabel} hacia ${nav.targetAnchor}.",
          fingerprint = "DIR:FRIA_8M:${cell.id}:${block.id}",
          whatToExpect = expectation,
          certaintyTag = CertaintyTag.RESPALDADA,
        )
      }

      val valleyRule = if (block.id == "valle_matutino" || block.id == "ventana_valle") {
        "en hora valle exige contexto FORÁNEA."
      } else {
        "activa filtro o acepta solo viajes rumbo a núcleo Chalco."
      }
      return IdleGuidanceDirective(
        actionWhatToDo = "${clockLead}Espera máx 8 min ($idleRound/8 min) en periferia; $valleyRule",
        whereToGo = "Prepárate para volver ${nav.directionLabel} hacia ${nav.targetAnchor} ($distStr).",
        shortPillLabel = "ESP $idleRound/8m → $distStr",
        voiceSummary = "Estás en periferia ${cell.name}. Activa filtro o acepta solo viajes rumbo a núcleo Chalco.",
        fingerprint = "DIR:FRIA_WAIT:${cell.id}:${block.id}",
        whatToExpect = expectation,
        certaintyTag = certainty,
      )
    }

    // 3. Dentro del Polígono Central (ZoneType.NUCLEO)
    val node = strategicNodeFor(cell.id)
    val clockLead = if (minsToNext in 1..10 && block.id != next.id) {
      "En $minsToNext min inicia ${next.name}. "
    } else ""

    if (shift.status == ShiftStatus.PAUSADO) {
      return IdleGuidanceDirective(
        actionWhatToDo = "${clockLead}Turno en pausa: reanuda solo cuando vayas a aceptar ofertas sobre $${NiviConstants.PER_MIN_FLOOR}/min.",
        whereToGo = "Quédate estacionado en ${node.stayPlace} cerca de ${node.stayAnchors} (sin gastar gasolina).",
        shortPillLabel = "PAUSA · ${node.compactZone}",
        voiceSummary = "Turno en pausa en ${cell.name}. Mantén posición en ${node.spokenNode} sin gastar gasolina.",
        fingerprint = "DIR:NUCLEO_PAUSED:${cell.id}:${block.id}",
        whatToExpect = expectation,
        certaintyTag = certainty,
      )
    }

    if (shift.status != ShiftStatus.CONECTADO) {
      val nextStartMs = nowMs + (minsToNext.coerceAtLeast(1) * 60_000L)
      val targetConnectHour = if (block.isHighTariffWindow || (bonusStatus?.inWindow == true)) {
        formatClockHourMinute(nowMs)
      } else {
        formatClockHourMinute(nextStartMs)
      }
      val bonusLead = if (bonusStatus != null && bonusStatus.active && bonusStatus.isPending) {
        val remH = bonusStatus.remainingMs / 3_600_000L
        val remM = (bonusStatus.remainingMs / 60_000L) % 60L
        "Bono inicia en ${"%02d:%02d".format(Locale.US, remH, remM)} h. "
      } else ""
      val action = when {
        block.isHighTariffWindow ->
          "${clockLead}${bonusLead}${streakNote}Demanda alta activa (${block.name}): conéctate ya para cazar ofertas ≥ $${NiviConstants.PER_MIN_FLOOR}/min."
        minsToNext in 1..15 && next.isHighTariffWindow ->
          "${bonusLead}${streakNote}En $minsToNext min inicia ${next.name}: evita viajes basura y conéctate a las $targetConnectHour."
        else ->
          "${bonusLead}${streakNote}${block.name}: espera cambio de ventana o conéctate a las $targetConnectHour cuidando filtro de periferia."
      }
      val voice = if (block.isHighTariffWindow) {
        "Estás desconectado en ${cell.name}. Conéctate ya hacia ${node.spokenNode} para agarrar demanda limpia."
      } else {
        "Estás desconectado en ${cell.name}. Muévete hacia ${node.spokenNode} y conéctate a las $targetConnectHour para agarrar demanda limpia."
      }
      return IdleGuidanceDirective(
        actionWhatToDo = action,
        whereToGo = "Posiciónate en ${node.stayPlace} cerca de ${node.stayAnchors} con motor apagado.",
        shortPillLabel = if (block.isHighTariffWindow) "CONÉCTATE · ${node.compactZone}" else "LISTO $targetConnectHour · ${node.compactZone}",
        voiceSummary = voice,
        fingerprint = "DIR:NUCLEO_OFFLINE:${shift.status.name}:${cell.id}:${block.id}",
        whatToExpect = expectation,
        certaintyTag = if (block.isHighTariffWindow) CertaintyTag.RESPALDADA else CertaintyTag.PREDICTIVA,
      )
    }

    if (idleMin >= 6.0) {
      return IdleGuidanceDirective(
        actionWhatToDo = "${clockLead}Celda fría ($idleRound min sin oferta): desplázate 800 m sin dar vueltas exploratorias.",
        whereToGo = "Muévete al eje principal: ${node.rotateTarget}.",
        shortPillLabel = "ROTAR → ${node.rotateCompact}",
        voiceSummary = "Celda fría en ${cell.name}, desplázate ochocientos metros hacia ${node.rotateSpoken}. Evita quedarte en punto muerto.",
        fingerprint = "DIR:NUCLEO_ROTATE6:${cell.id}:${block.id}",
        whatToExpect = expectation,
        certaintyTag = CertaintyTag.RESPALDADA,
      )
    }

    val strategyTip = when {
      completedTripsToday < 3 -> "completa tu racha limpia TVF (${completedTripsToday}/3) sin cancelar."
      block.id == "pico_nocturno" -> "caza Express y Pon tu Precio + Bonos sin bajar de $${NiviConstants.PER_MIN_FLOOR}/min."
      block.id == "pico_vespertino" -> "caza encadenados y Recompensas en triángulo central."
      block.id == "valle_matutino" || block.id == "ventana_valle" -> "mantén candado periferia y exige FORÁNEA si te sacan."
      else -> "acepta viajes rentables sobre $${NiviConstants.PER_MIN_FLOOR}/min."
    }
    val waitStepTag = if (idleMin >= 4.0) "WAIT4" else "STAY"
    val waitPrefix = if (idleMin >= 4.0) "Espera estratégica ($idleRound/6 min)" else "Celda activa ($idleRound/6 min)"
    return IdleGuidanceDirective(
      actionWhatToDo = "$clockLead$waitPrefix con motor apagado: $strategyTip",
      whereToGo = "Quédate en ${node.stayPlace} cerca de ${node.stayAnchors}.",
      shortPillLabel = if (idleMin >= 4.0) "ESP $idleRound/6m · ${node.compactZone}" else "QUÉDATE · ${node.compactZone}",
      voiceSummary = "Celda activa en ${cell.name}, mantén posición sin gastar gasolina. Caza viajes cortos en ${node.spokenNode}.",
      fingerprint = "DIR:NUCLEO_${waitStepTag}:${cell.id}:${block.id}",
      whatToExpect = expectation,
      certaintyTag = CertaintyTag.RESPALDADA,
    )
  }

  /**
   * Máquina de Estados Táctica en Tiempo Real (6 Estados):
   * 1) DESCONECTADO  2) EN_LINEA_RADAR  3) OFERTA_ENTRANTE
   * 4) EN_RUTA_MONITOREO  5) RECTA_FINAL (-4 a -1 min)  6) FUERA_DE_ZONA_RETORNO
   */
  fun evaluateRealTimeState(
    nowMs: Long,
    shift: ShiftRuntimeState,
    activeTrip: ActiveTripState?,
    currentEvaluation: OfferEvaluation?,
    geoMatch: ChalcoGeography.GeoMatch,
    completedTripsToday: Int = 0,
    bonusStatus: PhasedBonusStatus? = null,
    calibratedMemory: List<CalibratedDeadTimeCell> = emptyList(),
    streetLabel: String? = null,
  ): PredictiveStateDirective {
    val block = currentBlock(nowMs)
    val expectation = demandExpectationFor(block, geoMatch)
    val certainty = resolveCertaintyForCell(geoMatch, calibratedMemory)

    // Estado 3: OFERTA_ENTRANTE (< 5 segundos)
    if (currentEvaluation != null) {
      val verdictAction = when (currentEvaluation.verdict) {
        com.example.domain.OfferVerdict.VERDE -> "ACEPTA ya (${currentEvaluation.grossShownFare.roundToInt()} MXN)"
        com.example.domain.OfferVerdict.AMBAR -> "CONTRAOFERTA $${currentEvaluation.suggestedCounterFare.roundToInt()} MXN"
        com.example.domain.OfferVerdict.ROJO -> "RECHAZA sin perder ritmo"
      }
      return PredictiveStateDirective(
        state = OperationalEngineState.OFERTA_ENTRANTE,
        certaintyTag = currentEvaluation.tag,
        whatToDo = "$verdictAction · ${currentEvaluation.headline}",
        whereToGo = currentEvaluation.detail,
        whatToExpect = expectation,
        spokenGuidance = currentEvaluation.voicePhrase,
        shortBadge = "⚡ ${currentEvaluation.verdict.label} · $${currentEvaluation.ratePerHour.roundToInt()}/h",
        fingerprint = "STATE3:${currentEvaluation.verdict.name}:${currentEvaluation.timestampMs}",
      )
    }

    // Estados 4 y 5: Con servicio activo
    if (activeTrip != null) {
      val estTripMs = (activeTrip.estTripMin * 60_000.0).toLong().coerceAtLeast(60_000L)
      val remainingTripMin = if (activeTrip.stage == TripStage.EN_VIAJE && activeTrip.tripStageStartMs > 0L) {
        ((estTripMs - (nowMs - activeTrip.tripStageStartMs).coerceAtLeast(0L)).coerceAtLeast(0L)) / 60_000.0
      } else {
        activeTrip.estTripMin
      }

      // Estado 5: RECTA FINAL (-4 a -1 min para finalizar viaje con usuario a bordo)
      if (activeTrip.stage == TripStage.EN_VIAJE && remainingTripMin <= 4.0) {
        val tripNumber = completedTripsToday + 1
        val destZone = streetLabel?.takeIf { it.isNotBlank() } ?: geoMatch.cell.name
        val streakText = if (tripNumber <= 3) {
          "Racha limpia $tripNumber/3 sin cancelar."
        } else {
          "Alta rotación esperada al descenso."
        }
        val remMinsText = remainingTripMin.roundToInt().coerceAtLeast(1)
        val peripheryTail = if (geoMatch.cell.zoneType != ZoneType.NUCLEO) {
          " Estás en zona periférica: exige retorno al núcleo."
        } else {
          " Mantén pantalla lista para cola encadenada en $destZone."
        }
        return PredictiveStateDirective(
          state = OperationalEngineState.RECTA_FINAL,
          certaintyTag = certainty,
          whatToDo = "Recta final de viaje #$tripNumber (-$remMinsText min). $streakText",
          whereToGo = if (geoMatch.cell.zoneType != ZoneType.NUCLEO) {
            "Descenso en periferia ($destZone): filtra solo viajes de regreso a Chalco Centro."
          } else {
            "Descenso en $destZone: deja pantalla de Ofertas lista para encadenar sin tiempo muerto."
          },
          whatToExpect = expectation,
          spokenGuidance = "Recta final de viaje $tripNumber.$peripheryTail",
          shortBadge = "🏁 RECTA FINAL -$remMinsText min",
          fingerprint = "STATE5:${activeTrip.tripId}:${geoMatch.cell.id}",
        )
      }

      // Estado 4: EN CAMINO A RECOGIDA / EN VIAJE (Monitoreo de Ruta)
      val inPeripheryOrCold = !geoMatch.isKnownStudiedZone || geoMatch.cell.zoneType != ZoneType.NUCLEO
      val stageText = activeTrip.stage.label
      return if (inPeripheryOrCold) {
        PredictiveStateDirective(
          state = OperationalEngineState.EN_RUTA_MONITOREO,
          certaintyTag = certainty,
          whatToDo = "$stageText hacia periferia (${geoMatch.cell.name}): prepara filtro de retorno al finalizar.",
          whereToGo = "Evita aceptar viajes que alejen más de ${ChalcoGeography.navigationHintToNucleo(shift.lastGpsLat, shift.lastGpsLon, geoMatch.cell).targetAnchor}.",
          whatToExpect = expectation,
          spokenGuidance = "Entrando a zona periférica ${geoMatch.cell.name}, prepara filtro de retorno al finalizar.",
          shortBadge = "⚠️ RUTA PERIFERIA · ${geoMatch.cell.municipality}",
          fingerprint = "STATE4_PERIPH:${activeTrip.tripId}:${activeTrip.stage.name}:${geoMatch.cell.id}",
        )
      } else {
        val streakGuard = if (completedTripsToday < 3) " Cuida racha limpia ${completedTripsToday + 1}/3 sin cancelar." else ""
        PredictiveStateDirective(
          state = OperationalEngineState.EN_RUTA_MONITOREO,
          certaintyTag = CertaintyTag.RESPALDADA,
          whatToDo = "$stageText dentro del núcleo (${geoMatch.cell.name}).$streakGuard",
          whereToGo = "Mantén ritmo limpio en ${streetLabel ?: geoMatch.cell.name} para proteger tu promedio por hora.",
          whatToExpect = expectation,
          spokenGuidance = "Ruta activa en ${geoMatch.cell.name}. Mantén ritmo limpio hacia destino.",
          shortBadge = "🚗 EN RUTA · ${geoMatch.cell.name}",
          fingerprint = "STATE4_NUCLEO:${activeTrip.tripId}:${activeTrip.stage.name}",
        )
      }
    }

    // Sin viaje activo -> construir directiva compartida
    val idleDir = buildIdleDirective(
      nowMs = nowMs,
      shift = shift,
      geoMatch = geoMatch,
      completedTripsToday = completedTripsToday,
      bonusStatus = bonusStatus,
      calibratedMemory = calibratedMemory,
    )

    // Estado 6: FUERA DE ZONA / PERIFERIA (Modo Retorno)
    if (!geoMatch.isKnownStudiedZone || geoMatch.cell.zoneType != ZoneType.NUCLEO) {
      return PredictiveStateDirective(
        state = OperationalEngineState.FUERA_DE_ZONA_RETORNO,
        certaintyTag = idleDir.certaintyTag,
        whatToDo = idleDir.actionWhatToDo,
        whereToGo = idleDir.whereToGo,
        whatToExpect = idleDir.whatToExpect,
        spokenGuidance = idleDir.voiceSummary,
        shortBadge = "🧭 ${idleDir.shortPillLabel}",
        fingerprint = "STATE6:${idleDir.fingerprint}",
      )
    }

    // Estado 1: DESCONECTADO (Reposicionamiento / Pre-arranque)
    if (shift.status != ShiftStatus.CONECTADO) {
      return PredictiveStateDirective(
        state = OperationalEngineState.DESCONECTADO,
        certaintyTag = idleDir.certaintyTag,
        whatToDo = idleDir.actionWhatToDo,
        whereToGo = idleDir.whereToGo,
        whatToExpect = idleDir.whatToExpect,
        spokenGuidance = idleDir.voiceSummary,
        shortBadge = "🟡 PRE-TURNO · ${idleDir.shortPillLabel}",
        fingerprint = "STATE1:${idleDir.fingerprint}",
      )
    }

    // Estado 2: EN LÍNEA - ESPERANDO OFERTA (Radar Activo)
    return PredictiveStateDirective(
      state = OperationalEngineState.EN_LINEA_RADAR,
      certaintyTag = idleDir.certaintyTag,
      whatToDo = idleDir.actionWhatToDo,
      whereToGo = idleDir.whereToGo,
      whatToExpect = idleDir.whatToExpect,
      spokenGuidance = idleDir.voiceSummary,
      shortBadge = "🟢 RADAR · ${idleDir.shortPillLabel}",
      fingerprint = "STATE2:${idleDir.fingerprint}",
    )
  }

  fun evaluateCycle(
    nowMs: Long,
    shift: ShiftRuntimeState,
    activeTrip: ActiveTripState?,
    geoMatch: ChalcoGeography.GeoMatch,
    netEarningsToday: Double,
    streetLabel: String? = null,
    completedTripsToday: Int = 0,
    bonusStatus: PhasedBonusStatus? = null,
    calibratedMemory: List<CalibratedDeadTimeCell> = emptyList(),
  ): SurveillanceCycleResult {
    val block = currentBlock(nowMs)
    val next = nextBlock(block)
    val minsToNext = minutesUntilNextBlock(block, nowMs)
    val autoContext = suggestedContextFor(nowMs, geoMatch)
    val triangulation = CALIBRACION_HISTORICA_VICENTE.matchTriangulation(geoMatch.cell.id)
    val corridor = CALIBRACION_HISTORICA_VICENTE.matchCorridor(geoMatch.cell.id)
    val patternNote = operationalPatternNote(block, geoMatch, triangulation, corridor)
    val idleDirective = if (activeTrip == null) {
      buildIdleDirective(
        nowMs = nowMs,
        shift = shift,
        geoMatch = geoMatch,
        completedTripsToday = completedTripsToday,
        bonusStatus = bonusStatus,
        calibratedMemory = calibratedMemory,
      )
    } else null

    // Motor Permanente SIEMPRE ACTIVO (incluso en SIN_INICIAR, PAUSADO o FINALIZADO)
    if (shift.status != ShiftStatus.CONECTADO) {
      val dir = ChalcoGeography.directionToNucleoHint(shift.lastGpsLat, shift.lastGpsLon)
      val prefix = if (shift.status == ShiftStatus.PAUSADO) "En pausa · " else ""
      val act = idleDirective?.actionWhatToDo.orEmpty()
      val where = idleDirective?.whereToGo.orEmpty()

      if (!geoMatch.isKnownStudiedZone || geoMatch.cell.zoneType == ZoneType.FORANEA) {
        return SurveillanceCycleResult(
          primaryAlert = SurveillanceAlert(
            id = "always_outside_${geoMatch.cell.id}",
            tag = CertaintyTag.INFO_INSUFICIENTE,
            title = "${prefix}Fuera de Zona Estudiada",
            message = "GPS en ${geoMatch.cell.name}. Muévete $dir o exige tarifa FORÁNEA al conectarte.",
            voicePhrase = "Zona no estudiada. Muévete al núcleo.",
            recommendedContext = TariffContext.FORANEA,
            fingerprint = "ALWAYS_OUTSIDE:${shift.status.name}:${geoMatch.cell.id}:${block.id}",
            timestampMs = nowMs,
            actionWhatToDo = act,
            whereToGo = where,
          ),
          updatedSuggestedContext = TariffContext.FORANEA,
          shouldAutoPause = false,
          newIdleStep = 0,
          idleDirective = idleDirective,
        )
      }

      if (minsToNext in 1..10 && block.id != next.id) {
        val nextRecommendedCtx = if (!next.isHighTariffWindow && geoMatch.cell.zoneType == ZoneType.FRIA_BORDE) {
          TariffContext.FORANEA
        } else {
          next.suggestedContext
        }
        return SurveillanceCycleResult(
          primaryAlert = SurveillanceAlert(
            id = "always_clock_${block.id}_${next.id}",
            tag = CertaintyTag.PREDICTIVA,
            title = "${prefix}En $minsToNext min inicia ${next.name}",
            message = "${blockTransitionAdvice(next)} Contexto sugerido: ${nextRecommendedCtx.label}.",
            voicePhrase = if (next.isHighTariffWindow) "En diez minutos inicia ventana alta. Conéctate." else "En diez minutos cambia el bloque horario.",
            recommendedContext = nextRecommendedCtx,
            fingerprint = "CLOCK_10M:${block.id}->${next.id}",
            timestampMs = nowMs,
            actionWhatToDo = act,
            whereToGo = where,
          ),
          updatedSuggestedContext = nextRecommendedCtx,
          shouldAutoPause = false,
          newIdleStep = 0,
          idleDirective = idleDirective,
        )
      }

      if (block.isHighTariffWindow) {
        val isNucleo = geoMatch.cell.zoneType == ZoneType.NUCLEO
        val title = when {
          isNucleo && triangulation != null -> "${prefix}${triangulation.name} · ${block.name}"
          isNucleo -> "${prefix}Ventana Alta Activa · ${geoMatch.cell.name}"
          block.id == "madrugada_inversa" -> "${prefix}Madrugada Inversa en Borde · ${geoMatch.cell.name}"
          else -> "${prefix}Ventana Alta en Borde Frío"
        }
        val streetNote = streetLabel?.let { " ($it)" } ?: ""
        val msg = when {
          isNucleo -> "${block.name} activo (quedan $minsToNext min)$streetNote. $patternNote"
          block.id == "madrugada_inversa" -> "05:00–06:45 activo en ${geoMatch.cell.name}$streetNote: $patternNote"
          else -> "${block.name} activo, pero estás en ${geoMatch.cell.name}$streetNote. Muévete $dir hacia Triángulo 1 / Núcleo y conéctate."
        }
        return SurveillanceCycleResult(
          primaryAlert = SurveillanceAlert(
            id = "always_high_${block.id}_${geoMatch.cell.id}",
            tag = CertaintyTag.RESPALDADA,
            title = title,
            message = msg,
            voicePhrase = if (isNucleo || block.id == "madrugada_inversa") "Ventana alta activa." else "Muévete al núcleo y conéctate.",
            recommendedContext = autoContext,
            fingerprint = "ALWAYS_HIGH:${shift.status.name}:${block.id}:${geoMatch.cell.id}",
            timestampMs = nowMs,
            actionWhatToDo = act,
            whereToGo = where,
          ),
          updatedSuggestedContext = autoContext,
          shouldAutoPause = false,
          newIdleStep = 0,
          idleDirective = idleDirective,
        )
      }

      val isNucleo = geoMatch.cell.zoneType == ZoneType.NUCLEO
      val nextHighLabel = if (next.isHighTariffWindow) next.name else "próxima ventana alta"
      return SurveillanceCycleResult(
        primaryAlert = SurveillanceAlert(
          id = "always_valley_${block.id}_${geoMatch.cell.id}",
          tag = CertaintyTag.PREDICTIVA,
          title = "${prefix}${block.name} · Faltan $minsToNext min",
          message = "Faltan $minsToNext min para $nextHighLabel. $patternNote ${if (!isNucleo) "Muévete $dir antes del cambio." else ""}".trim(),
          voicePhrase = "",
          recommendedContext = autoContext,
          fingerprint = "ALWAYS_VALLEY:${shift.status.name}:${block.id}:${geoMatch.cell.id}:$minsToNext",
          timestampMs = nowMs,
          actionWhatToDo = act,
          whereToGo = where,
        ),
        updatedSuggestedContext = autoContext,
        shouldAutoPause = false,
        newIdleStep = 0,
        idleDirective = idleDirective,
      )
    }

    val act = idleDirective?.actionWhatToDo.orEmpty()
    val where = idleDirective?.whereToGo.orEmpty()

    // 1. Auto-pausa por inactividad (10 min): ÚNICAMENTE cuando CONECTADO y SIN viaje activo
    val inactivityMs = if (shift.lastActivityOrMoveMs > 0L) (nowMs - shift.lastActivityOrMoveMs).coerceAtLeast(0L) else 0L
    if (activeTrip == null && inactivityMs >= 10 * 60_000L) {
      val fp = "AUTO_PAUSE:${shift.connectedSegmentStartMs}:${shift.autoPauseCount}"
      return SurveillanceCycleResult(
        primaryAlert = SurveillanceAlert(
          id = "autopause_$nowMs",
          tag = CertaintyTag.RESPALDADA,
          title = "Auto-Pausa por Inactividad (10 min)",
          message = "Sin actividad ni desplazamiento en 10 min. NIVI pausó el turno para proteger tu $/h real.",
          voicePhrase = "Diez minutos inactivo. Pausa automática. ${where}",
          recommendedContext = autoContext,
          fingerprint = fp,
          timestampMs = nowMs,
          actionWhatToDo = act,
          whereToGo = where,
        ),
        updatedSuggestedContext = autoContext,
        shouldAutoPause = true,
        newIdleStep = 3,
        idleDirective = idleDirective,
      )
    }

    // 2. Recta Final (-4 a -1 min), Encadenamiento (-7 min), Candado Periférico (-2 min) y Alerta Preventiva en Ruta
    if (activeTrip != null) {
      if (activeTrip.stage == TripStage.EN_VIAJE && activeTrip.tripStageStartMs > 0L) {
        val estTripMs = (activeTrip.estTripMin * 60_000.0).toLong().coerceAtLeast(60_000L)
        val inTripElapsedMs = (nowMs - activeTrip.tripStageStartMs).coerceAtLeast(0L)
        val remainingTripMs = (estTripMs - inTripElapsedMs).coerceAtLeast(0L)
        val remainingTripMin = remainingTripMs / 60_000.0

        if (remainingTripMin <= 2.0 && geoMatch.cell.zoneType != ZoneType.NUCLEO) {
          val nav = ChalcoGeography.navigationHintToNucleo(shift.lastGpsLat, shift.lastGpsLon, geoMatch.cell)
          val fp = "PERIPHERY_EXIT_2M:${activeTrip.tripId}"
          return SurveillanceCycleResult(
            primaryAlert = SurveillanceAlert(
              id = "periph2m_${activeTrip.tripId}",
              tag = CertaintyTag.RESPALDADA,
              title = "Candado Periférico (-2 min al cierre)",
              message = "Finalizando en ${geoMatch.cell.name}. Solo acepta encadenado de regreso (${nav.directionLabel}) o tarifa FORÁNEA.",
              voicePhrase = "Dos minutos para cerrar en periferia. Activa filtro de retorno.",
              recommendedContext = TariffContext.FORANEA,
              fingerprint = fp,
              timestampMs = nowMs,
            ),
            updatedSuggestedContext = TariffContext.FORANEA,
            shouldAutoPause = false,
            newIdleStep = 0,
            idleDirective = null,
          )
        }

        if (activeTrip.queuedTrip == null && remainingTripMin <= 4.0) {
          val tripNum = completedTripsToday + 1
          val destLabel = streetLabel?.takeIf { it.isNotBlank() } ?: geoMatch.cell.name
          val fp = "FINAL_STRETCH_4M:${activeTrip.tripId}"
          return SurveillanceCycleResult(
            primaryAlert = SurveillanceAlert(
              id = "rectafinal_${activeTrip.tripId}",
              tag = CertaintyTag.RESPALDADA,
              title = "Recta Final Viaje #$tripNum (-${remainingTripMin.roundToInt().coerceAtLeast(1)} min)",
              message = "Mantén pantalla lista para cola encadenada en $destLabel y protege racha limpia.",
              voicePhrase = "Recta final de viaje $tripNum. Mantén pantalla lista para cola encadenada en ${geoMatch.cell.name}.",
              recommendedContext = autoContext,
              fingerprint = fp,
              timestampMs = nowMs,
            ),
            updatedSuggestedContext = autoContext,
            shouldAutoPause = false,
            newIdleStep = 0,
            idleDirective = null,
          )
        }

        if (activeTrip.queuedTrip == null && remainingTripMin <= 7.0) {
          val fp = "CHAIN_7MIN:${activeTrip.tripId}"
          return SurveillanceCycleResult(
            primaryAlert = SurveillanceAlert(
              id = "chain_${activeTrip.tripId}",
              tag = CertaintyTag.RESPALDADA,
              title = "Encadenamiento Activo a Bordo (-${remainingTripMin.roundToInt()} min)",
              message = "Usuario a bordo con <= 7 min restantes. Ventana de solicitud encadenada abierta sin tiempo muerto.",
              voicePhrase = "Siete minutos a bordo. Modo encadenado listo.",
              recommendedContext = autoContext,
              fingerprint = fp,
              timestampMs = nowMs,
            ),
            updatedSuggestedContext = autoContext,
            shouldAutoPause = false,
            newIdleStep = 0,
            idleDirective = null,
          )
        }
      }

      if (geoMatch.cell.zoneType != ZoneType.NUCLEO) {
        val fp = "ROUTE_PERIPHERY:${activeTrip.tripId}:${activeTrip.stage.name}:${geoMatch.cell.id}"
        return SurveillanceCycleResult(
          primaryAlert = SurveillanceAlert(
            id = "route_periph_${activeTrip.tripId}",
            tag = if (geoMatch.isKnownStudiedZone) CertaintyTag.RESPALDADA else CertaintyTag.INFO_INSUFICIENTE,
            title = "Alerta de Ruta Periférica · ${geoMatch.cell.name}",
            message = "Entrando a zona periférica ${geoMatch.cell.name}; prepara filtro de retorno al finalizar.",
            voicePhrase = "Entrando a zona periférica ${geoMatch.cell.name}, prepara filtro de retorno al finalizar.",
            recommendedContext = TariffContext.FORANEA,
            fingerprint = fp,
            timestampMs = nowMs,
          ),
          updatedSuggestedContext = TariffContext.FORANEA,
          shouldAutoPause = false,
          newIdleStep = 0,
          idleDirective = null,
        )
      }
    }

    // 3. Gestión de Tiempos Muertos Urgentes ([RESPALDADA] / [INFO INSUFICIENTE], sin viaje activo)
    if (activeTrip == null) {
      val idleMs = if (shift.idleStartMs > 0L) (nowMs - shift.idleStartMs).coerceAtLeast(0L) else 0L
      val idleMin = idleMs / 60_000.0

      if (!geoMatch.isKnownStudiedZone || geoMatch.cell.zoneType == ZoneType.FORANEA) {
        val fp = "OUTSIDE_ZONE:${geoMatch.cell.id}:${block.id}"
        return SurveillanceCycleResult(
          primaryAlert = SurveillanceAlert(
            id = "outside_${geoMatch.cell.id}",
            tag = CertaintyTag.INFO_INSUFICIENTE,
            title = "Fuera de Zona Estudiada",
            message = "Sin patrón histórico en ${geoMatch.cell.name}. Exige protección FORÁNEA y evalúa retorno al núcleo.",
            voicePhrase = idleDirective?.voiceSummary ?: "Zona no estudiada. Protege tarifa foránea.",
            recommendedContext = TariffContext.FORANEA,
            fingerprint = fp,
            timestampMs = nowMs,
            actionWhatToDo = act,
            whereToGo = where,
          ),
          updatedSuggestedContext = TariffContext.FORANEA,
          shouldAutoPause = false,
          newIdleStep = shift.idleNotifiedStep,
          idleDirective = idleDirective,
        )
      }

      if (geoMatch.cell.zoneType == ZoneType.FRIA_BORDE && idleMin >= 8.0) {
        val dir = ChalcoGeography.directionToNucleoHint(shift.lastGpsLat, shift.lastGpsLon)
        val fp = "COLD_8M:${geoMatch.cell.id}"
        val corrLabel = corridor?.name ?: geoMatch.cell.municipality
        val valleyNote = if (block.id == "valle_matutino" || block.id == "ventana_valle") {
          " Exige FORÁNEA en hora valle."
        } else ""
        return SurveillanceCycleResult(
          primaryAlert = SurveillanceAlert(
            id = "cold8_${geoMatch.cell.id}",
            tag = CertaintyTag.RESPALDADA,
            title = "8 min sin oferta en Zona Fría",
            message = "Límite de 8 min alcanzado en ${geoMatch.cell.name} ($corrLabel). Inicia retorno dirigido $dir.$valleyNote",
            voicePhrase = idleDirective?.voiceSummary ?: "Ocho minutos frío. Regresa al núcleo.",
            recommendedContext = if (block.id == "valle_matutino" || block.id == "ventana_valle") TariffContext.FORANEA else autoContext,
            fingerprint = fp,
            timestampMs = nowMs,
            actionWhatToDo = act,
            whereToGo = where,
          ),
          updatedSuggestedContext = autoContext,
          shouldAutoPause = false,
          newIdleStep = 2,
          idleDirective = idleDirective,
        )
      }

      if (geoMatch.cell.zoneType == ZoneType.NUCLEO) {
        val triTitle = triangulation?.name ?: "Polígono Central"
        val triNodes = triangulation?.nodes?.joinToString(" <-> ") ?: "Casco San Juan <-> Emiliano Zapata <-> La Conchita"
        val triAnchors = triangulation?.anchorHints?.take(3)?.joinToString(", ") ?: "Soriana Mercado, Plaza Chalco, HGZ 71"
        if (idleMin >= 6.0) {
          val fp = "NUCLEO_6M:${geoMatch.cell.id}"
          return SurveillanceCycleResult(
            primaryAlert = SurveillanceAlert(
              id = "nucleo6_${geoMatch.cell.id}",
              tag = CertaintyTag.RESPALDADA,
              title = "6 min sin oferta en $triTitle",
              message = "Superaste la ventana 4–6 min en ${geoMatch.cell.name}. Reposiciónate en nodo de $triTitle ($triNodes) cerca de $triAnchors.",
              voicePhrase = idleDirective?.voiceSummary ?: "Seis minutos sin oferta. Reposiciona en triángulo central.",
              recommendedContext = autoContext,
              fingerprint = fp,
              timestampMs = nowMs,
              actionWhatToDo = act,
              whereToGo = where,
            ),
            updatedSuggestedContext = autoContext,
            shouldAutoPause = false,
            newIdleStep = 2,
            idleDirective = idleDirective,
          )
        } else if (idleMin >= 4.0) {
          val fp = "NUCLEO_4M:${geoMatch.cell.id}"
          return SurveillanceCycleResult(
            primaryAlert = SurveillanceAlert(
              id = "nucleo4_${geoMatch.cell.id}",
              tag = CertaintyTag.RESPALDADA,
              title = "Espera Estratégica 4–6 min · $triTitle",
              message = "En ${geoMatch.cell.name} ($triTitle). Mantén motor apagado cerca de $triAnchors sin rodar en vacío.",
              voicePhrase = idleDirective?.voiceSummary ?: "Mantén posición, motor apagado.",
              recommendedContext = autoContext,
              fingerprint = fp,
              timestampMs = nowMs,
              actionWhatToDo = act,
              whereToGo = where,
            ),
            updatedSuggestedContext = autoContext,
            shouldAutoPause = false,
            newIdleStep = 1,
            idleDirective = idleDirective,
          )
        }
      }
    }

    // 4. Reloj Tarifario: aviso automático 10 minutos antes de cambio de bloque calibrado
    if (minsToNext in 1..10 && block.id != next.id) {
      val fp = "CLOCK_10M:${block.id}->${next.id}"
      val nextRecommendedCtx = if (!next.isHighTariffWindow && geoMatch.cell.zoneType == ZoneType.FRIA_BORDE) {
        TariffContext.FORANEA
      } else {
        next.suggestedContext
      }
      val voice = if (next.isHighTariffWindow) "En diez minutos sube tarifa." else "En diez minutos cambia el bloque horario."
      return SurveillanceCycleResult(
        primaryAlert = SurveillanceAlert(
          id = "clock_${block.id}_${next.id}",
          tag = CertaintyTag.PREDICTIVA,
          title = "En $minsToNext min: ${next.name}",
          message = "${blockTransitionAdvice(next)} Contexto auto: ${nextRecommendedCtx.label}.",
          voicePhrase = if (activeTrip == null && idleDirective != null) "$voice ${idleDirective.whereToGo}" else voice,
          recommendedContext = nextRecommendedCtx,
          fingerprint = fp,
          timestampMs = nowMs,
          actionWhatToDo = act,
          whereToGo = where,
        ),
        updatedSuggestedContext = nextRecommendedCtx,
        shouldAutoPause = false,
        newIdleStep = shift.idleNotifiedStep,
        idleDirective = idleDirective,
      )
    }

    // 4b. Monitoreo pasivo en Zona Fría / Corredor Periférico antes de cumplir 8 minutos
    if (activeTrip == null && geoMatch.cell.zoneType == ZoneType.FRIA_BORDE) {
      val idleMs = if (shift.idleStartMs > 0L) (nowMs - shift.idleStartMs).coerceAtLeast(0L) else 0L
      val idleMin = idleMs / 60_000.0
      val fp = "COLD_WAIT:${geoMatch.cell.id}:${block.id}"
      val corrName = corridor?.name ?: geoMatch.cell.municipality
      val certaintyNote = if (block.id == "madrugada_inversa") {
        "$corrName · Madrugada Inversa (05:00–06:45): salidas rentables hacia Núcleo / Zona Industrial."
      } else if (block.id == "valle_matutino" || block.id == "ventana_valle") {
        "$corrName · Hora valle: exigir contexto FORÁNEA."
      } else {
        "$corrName · Borde periférico vigilado."
      }
      return SurveillanceCycleResult(
        primaryAlert = SurveillanceAlert(
          id = "coldwait_${geoMatch.cell.id}",
          tag = if (block.id == "madrugada_inversa") CertaintyTag.RESPALDADA else CertaintyTag.PREDICTIVA,
          title = "Corredor: ${geoMatch.cell.name}",
          message = "$certaintyNote Tolerancia máx 8 min sin oferta (${idleMin.roundToInt()}/8 min).",
          voicePhrase = idleDirective?.voiceSummary.orEmpty(),
          recommendedContext = autoContext,
          fingerprint = fp,
          timestampMs = nowMs,
          actionWhatToDo = act,
          whereToGo = where,
        ),
        updatedSuggestedContext = autoContext,
        shouldAutoPause = false,
        newIdleStep = shift.idleNotifiedStep,
        idleDirective = idleDirective,
      )
    }

    // Estado nominal respaldado / predictivo con triangulación y bloque activo
    val connectedHrs = (shift.effectiveConnectedMs(nowMs) / 3_600_000.0)
    val hourlyRate = if (connectedHrs >= 0.08) netEarningsToday / connectedHrs else 0.0
    val rateNote = if (connectedHrs >= 0.08) {
      "Ritmo actual: $${hourlyRate.roundToInt()}/h vs meta $200/h."
    } else {
      "Bloque ${block.name}: ${block.demandLevel}."
    }

    val tag = if (geoMatch.isKnownStudiedZone) {
      if (geoMatch.cell.zoneType == ZoneType.NUCLEO) CertaintyTag.RESPALDADA else CertaintyTag.PREDICTIVA
    } else {
      CertaintyTag.INFO_INSUFICIENTE
    }

    val streetPrefix = streetLabel?.let { "$it · " } ?: ""
    val nominalTitle = if (triangulation != null) {
      "${triangulation.name} · ${block.name}"
    } else {
      "${geoMatch.cell.name} · ${block.name}"
    }
    return SurveillanceCycleResult(
      primaryAlert = SurveillanceAlert(
        id = "nominal_${geoMatch.cell.id}_${block.id}",
        tag = tag,
        title = nominalTitle,
        message = "$streetPrefix$rateNote $patternNote",
        voicePhrase = if (activeTrip == null) idleDirective?.voiceSummary.orEmpty() else "",
        recommendedContext = autoContext,
        fingerprint = "NOMINAL:${geoMatch.cell.id}:${block.id}:${activeTrip != null}",
        timestampMs = nowMs,
        actionWhatToDo = act,
        whereToGo = where,
      ),
      updatedSuggestedContext = autoContext,
      shouldAutoPause = false,
      newIdleStep = shift.idleNotifiedStep,
      idleDirective = idleDirective,
    )
  }

  fun evaluatePostTripCompletion(
    nowMs: Long,
    geoMatch: ChalcoGeography.GeoMatch,
    netEarningsToday: Double,
    connectedMsToday: Long,
  ): SurveillanceAlert {
    val hours = (connectedMsToday / 3_600_000.0).coerceAtLeast(0.05)
    val hourlyRate = netEarningsToday / hours
    val goalReached = netEarningsToday >= 1367.0
    val nav = ChalcoGeography.navigationHintToNucleo(geoMatch.cell.centerLat, geoMatch.cell.centerLon, geoMatch.cell)

    return when {
      goalReached && hourlyRate >= 200.0 -> SurveillanceAlert(
        id = "posttrip_cut_$nowMs",
        tag = CertaintyTag.RESPALDADA,
        title = "Meta Diaria Superada ($${netEarningsToday.roundToInt()})",
        message = "Meta $1,367 cumplida con $${hourlyRate.roundToInt()}/h en ${geoMatch.cell.name}. Puedes hacer corte limpio.",
        voicePhrase = "Meta cumplida. Puedes hacer corte limpio o cerrar turno aquí.",
        recommendedContext = suggestedContextFor(nowMs, geoMatch),
        fingerprint = "POSTTRIP_CUT:$nowMs",
        timestampMs = nowMs,
        actionWhatToDo = "Meta diaria cumplida ($${netEarningsToday.roundToInt()}): puedes finalizar turno ahora o seguir cazando solo ofertas altas.",
        whereToGo = if (geoMatch.cell.zoneType == ZoneType.NUCLEO) {
          "Estás en ${geoMatch.cell.name}; cierre limpio seguro aquí."
        } else {
          "Si sigues activo, regresa ${nav.directionLabel} hacia ${nav.targetAnchor}."
        },
      )
      geoMatch.cell.zoneType == ZoneType.NUCLEO -> {
        val tri = CALIBRACION_HISTORICA_VICENTE.matchTriangulation(geoMatch.cell.id)
        val anchors = tri?.anchorHints?.take(3)?.joinToString(", ") ?: "Soriana Mercado, Plaza Chalco, HGZ 71"
        SurveillanceAlert(
          id = "posttrip_nucleo_$nowMs",
          tag = CertaintyTag.RESPALDADA,
          title = "Cierre en Núcleo (${geoMatch.cell.name})",
          message = "Destino dentro del Polígono Central ($${hourlyRate.roundToInt()}/h). Permanece en núcleo esperando 4–6 min.",
          voicePhrase = "Buen cierre. Quédate en ${geoMatch.cell.name} cerca de $anchors esperando cuatro a seis minutos.",
          recommendedContext = suggestedContextFor(nowMs, geoMatch),
          fingerprint = "POSTTRIP_NUCLEO:$nowMs",
          timestampMs = nowMs,
          actionWhatToDo = "Quédate estacionado con motor apagado (espera estratégica 4–6 min) cazando la siguiente oferta.",
          whereToGo = "Permanece en ${geoMatch.cell.name} cerca de $anchors.",
        )
      }
      else -> {
        val distStr = "%.1f km".format(Locale.US, nav.distanceKm.coerceAtLeast(0.5))
        SurveillanceAlert(
          id = "posttrip_bridge_$nowMs",
          tag = if (geoMatch.isKnownStudiedZone) CertaintyTag.RESPALDADA else CertaintyTag.INFO_INSUFICIENTE,
          title = "Destino Periférico: ${geoMatch.cell.name}",
          message = "Busca viaje puente de retorno (${nav.directionLabel}) o regresa al núcleo si pasan 8 min sin oferta ($${hourlyRate.roundToInt()}/h).",
          voicePhrase = "Destino periférico en ${geoMatch.cell.name}. Espera máximo ocho minutos por viaje puente o regresa ${nav.directionLabel} hacia ${nav.targetAnchor}.",
          recommendedContext = TariffContext.FORANEA,
          fingerprint = "POSTTRIP_BRIDGE:$nowMs",
          timestampMs = nowMs,
          actionWhatToDo = "Espera máx 8 min por viaje puente de regreso; no aceptes locales que te alejen más sin tarifa FORÁNEA.",
          whereToGo = "Si no sale regreso, conduce ${nav.directionLabel} hacia ${nav.targetAnchor} ($distStr).",
        )
      }
    }
  }
}
