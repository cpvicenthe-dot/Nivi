package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.TripRecordEntity
import com.example.domain.CertaintyTag
import com.example.domain.ChalcoGeography
import com.example.domain.IdleGuidanceDirective
import com.example.domain.NiviConstants
import com.example.domain.OperationalEngineState
import com.example.domain.PhasedBonusConfig
import com.example.domain.PredictiveStateDirective
import com.example.domain.ShiftStatus
import com.example.domain.SurveillanceAlert
import com.example.domain.TripCompletionStatus
import com.example.domain.ZoneType
import com.example.ui.NiviMainUiState
import com.example.ui.components.FirstUseWelcomeBannerCard
import com.example.ui.components.NiviFormatters
import com.example.ui.theme.LocalNiviColors
import kotlin.math.roundToInt

@Composable
fun InicioScreen(
  state: NiviMainUiState,
  todayTrips: List<TripRecordEntity>,
  onStartConnect: () -> Unit,
  onPause: () -> Unit,
  onResume: () -> Unit,
  onFinish: () -> Unit,
  onRequestLocationPermission: () -> Unit,
  onSelectManualZone: (String?) -> Unit,
  onUpdatePhasedBonusConfig: (PhasedBonusConfig) -> Unit,
  modifier: Modifier = Modifier,
  onOverlayAction: () -> Unit = {},
  onForegroundEngineAction: () -> Unit = {},
  onOpenBatterySettings: () -> Unit = {},
  onSelectGuideStep: (Int) -> Unit = {},
  onOpenFirstUseGuide: () -> Unit = {},
  onDismissFirstUseGuide: () -> Unit = {},
) {
  val niviColors = LocalNiviColors.current
  val now = state.nowMs
  val shift = state.shift
  val contrastOnBright = if (niviColors.isDark) Color(0xFF0A1014) else Color.White

  val completedTrips = remember(todayTrips) {
    todayTrips.filter { it.tripStatus == TripCompletionStatus.COMPLETADO.name }
  }
  val cancelledCount = remember(todayTrips) {
    todayTrips.count { it.tripStatus != TripCompletionStatus.COMPLETADO.name }
  }
  val connectedMs = shift.effectiveConnectedMs(now)
  val pausedMs = shift.effectivePausedMs(now)
  val netToday = remember(completedTrips) { completedTrips.sumOf { it.netLiquid } }
  val grossToday = remember(completedTrips) { completedTrips.sumOf { it.grossShown } }
  val connectedHrs = connectedMs / 3_600_000.0
  val hourlyRate = if (connectedHrs >= 0.016) netToday / connectedHrs else 0.0
  val goalProgress = (netToday / NiviConstants.DAILY_GOAL_MXN).toFloat().coerceIn(0f, 1f)

  val bonusStatus = remember(shift.bonusConfig, completedTrips.size, now) {
    shift.bonusConfig.evaluate(completedTrips = completedTrips.size, nowMs = now)
  }

  var showBonusDialog by remember { mutableStateOf(false) }
  var showZonePicker by remember { mutableStateOf(false) }
  var showAlertHistory by remember { mutableStateOf(false) }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("inicio_list"),
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (!state.hasCompletedFirstUseGuide) {
      item(key = "first_use_welcome_banner") {
        FirstUseWelcomeBannerCard(
          currentStep = state.firstUseGuideStep,
          onSelectStep = onSelectGuideStep,
          onOpenFullGuide = onOpenFirstUseGuide,
          onDismissBanner = onDismissFirstUseGuide,
        )
      }
    }

    // 1. Control de Sesión Maestro (54.dp+, bordes 1.5.dp, reloj tabular)
    item {
      val (statusAccent, statusBg, statusOnBg, statusEmoji) = when (shift.status) {
        ShiftStatus.CONECTADO -> listOf(niviColors.greenAccent, niviColors.greenCardBg, niviColors.greenOnCard, "🟢")
        ShiftStatus.PAUSADO -> listOf(niviColors.amberAccent, niviColors.amberCardBg, niviColors.amberOnCard, "🟠")
        ShiftStatus.FINALIZADO -> listOf(niviColors.redAccent, niviColors.redCardBg, niviColors.redOnCard, "🔴")
        ShiftStatus.SIN_INICIAR -> listOf(niviColors.cardBorder, MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant, "⚪")
      }
      val accentColor = statusAccent as Color
      val badgeBg = statusBg as Color
      val badgeInk = statusOnBg as Color
      val badgeEmoji = statusEmoji as String

      Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, if (shift.status == ShiftStatus.SIN_INICIAR) niviColors.cardBorder else accentColor),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = badgeBg,
              border = BorderStroke(1.dp, accentColor.copy(alpha = 0.7f)),
            ) {
              Text(
                text = "$badgeEmoji ${shift.status.label}",
                style = MaterialTheme.typography.titleSmall,
                color = badgeInk,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              )
            }
            Column(horizontalAlignment = Alignment.End) {
              Text(
                text = NiviFormatters.formatDurationHms(connectedMs),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Autopausas: ${shift.autoPauseCount}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            when (shift.status) {
              ShiftStatus.SIN_INICIAR -> {
                Button(
                  onClick = onStartConnect,
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .testTag("start_shift_button"),
                  colors = ButtonDefaults.buttonColors(
                    containerColor = niviColors.greenAccent,
                    contentColor = contrastOnBright,
                  ),
                ) {
                  Icon(Icons.Default.PlayArrow, contentDescription = null)
                  Spacer(Modifier.width(6.dp))
                  Text("🟢 INICIAR Y CONECTAR", style = MaterialTheme.typography.labelLarge)
                }
              }
              ShiftStatus.CONECTADO -> {
                Button(
                  onClick = onPause,
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .testTag("pause_shift_button"),
                  colors = ButtonDefaults.buttonColors(
                    containerColor = niviColors.amberAccent,
                    contentColor = contrastOnBright,
                  ),
                ) {
                  Icon(Icons.Default.Pause, contentDescription = null)
                  Spacer(Modifier.width(4.dp))
                  Text("🟠 PAUSAR", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                  onClick = onFinish,
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .testTag("finish_shift_button"),
                  border = BorderStroke(1.5.dp, niviColors.redAccent),
                  colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = niviColors.redCardBg,
                    contentColor = niviColors.redOnCard,
                  ),
                ) {
                  Icon(Icons.Default.Stop, contentDescription = null, tint = niviColors.redOnCard)
                  Spacer(Modifier.width(4.dp))
                  Text("🔴 FIN TURNO", color = niviColors.redOnCard, style = MaterialTheme.typography.labelLarge)
                }
              }
              ShiftStatus.PAUSADO -> {
                Button(
                  onClick = onResume,
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .testTag("resume_shift_button"),
                  colors = ButtonDefaults.buttonColors(
                    containerColor = niviColors.greenAccent,
                    contentColor = contrastOnBright,
                  ),
                ) {
                  Icon(Icons.Default.PlayArrow, contentDescription = null)
                  Spacer(Modifier.width(4.dp))
                  Text("🟢 REANUDAR", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                  onClick = onFinish,
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .testTag("finish_shift_button"),
                  border = BorderStroke(1.5.dp, niviColors.redAccent),
                  colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = niviColors.redCardBg,
                    contentColor = niviColors.redOnCard,
                  ),
                ) {
                  Icon(Icons.Default.Stop, contentDescription = null, tint = niviColors.redOnCard)
                  Spacer(Modifier.width(4.dp))
                  Text("🔴 FIN TURNO", color = niviColors.redOnCard, style = MaterialTheme.typography.labelLarge)
                }
              }
              ShiftStatus.FINALIZADO -> {
                Button(
                  onClick = onResume,
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .testTag("reopen_shift_button"),
                  colors = ButtonDefaults.buttonColors(
                    containerColor = niviColors.cyanAccent,
                    contentColor = contrastOnBright,
                  ),
                ) {
                  Icon(Icons.Default.PlayArrow, contentDescription = null)
                  Spacer(Modifier.width(6.dp))
                  Text("🚀 REANUDAR JORNADA", style = MaterialTheme.typography.labelLarge)
                }
              }
            }
          }
        }
      }
    }

    // 1b. Guía Táctica Inmediata (siempre visible incluso desconectado: qué hacer + hacia dónde ir + qué esperar)
    if (state.activeTrip == null) {
      state.idleDirective?.let { directive ->
        item {
          IdleGuidanceDirectiveCard(
            directive = directive,
            realTimeState = state.realTimeState,
            zoneType = state.geoMatch.cell.zoneType,
          )
        }
      }
    }

    // 2. Meta Diaria ($1,367.00 MXN) + Bono por Fases (Barra Segmentada)
    item {
      Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, niviColors.cardBorder),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
          ) {
            Column {
              Text(
                text = "💰 META DIARIA · NETO HOY",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = NiviFormatters.formatCurrency(netToday),
                style = MaterialTheme.typography.displaySmall,
                color = if (netToday >= NiviConstants.DAILY_GOAL_MXN) niviColors.greenAccent else MaterialTheme.colorScheme.onSurface,
              )
              val cancelSuffix = if (cancelledCount > 0) " · $cancelledCount canc." else ""
              val warmupSuffix = if (completedTrips.size < 3) " · Arranque ${completedTrips.size}/3" else ""
              Text(
                text = "Bruto: ${NiviFormatters.formatCurrency(grossToday)} · ${completedTrips.size} viajes$cancelSuffix$warmupSuffix",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Column(horizontalAlignment = Alignment.End) {
              Text(
                text = "⚡ RENDIMIENTO REAL",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              val rateColor = when {
                hourlyRate >= NiviConstants.HOURLY_TARGET_MXN -> niviColors.greenAccent
                hourlyRate >= NiviConstants.HOURLY_FLOOR_MXN -> niviColors.amberAccent
                else -> MaterialTheme.colorScheme.onSurface
              }
              Text(
                text = "${NiviFormatters.formatCurrency(hourlyRate)}/h",
                style = MaterialTheme.typography.headlineSmall,
                color = rateColor,
              )
              Text(
                text = "Meta: $200/h · $1,367/día",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          LinearProgressIndicator(
            progress = { goalProgress },
            modifier = Modifier
              .fillMaxWidth()
              .height(8.dp)
              .clip(RoundedCornerShape(4.dp)),
            color = if (goalProgress >= 1f) niviColors.greenAccent else niviColors.cyanAccent,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            MetricMiniTile(
              label = "⏱️ CONECTADO",
              value = NiviFormatters.formatDurationHms(connectedMs),
              accent = niviColors.greenAccent,
              modifier = Modifier.weight(1f),
            )
            MetricMiniTile(
              label = "⏸️ PAUSAS",
              value = NiviFormatters.formatDurationHms(pausedMs),
              accent = niviColors.amberAccent,
              modifier = Modifier.weight(1f),
            )
          }

          // Bono por Fases con Barra Segmentada y Cuenta Regresiva HH:MM:SS
          val bonusAccent = when {
            !bonusStatus.active -> MaterialTheme.colorScheme.onSurfaceVariant
            bonusStatus.allCompleted -> niviColors.greenAccent
            bonusStatus.inWindow -> niviColors.amberAccent
            bonusStatus.isPending -> niviColors.cyanAccent
            else -> niviColors.redAccent
          }
          Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.5.dp, niviColors.cardBorder),
            modifier = Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(16.dp))
              .clickable { showBonusDialog = true }
              .testTag("bonus_progress_card"),
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(
                    Icons.Default.EmojiEvents,
                    contentDescription = null,
                    tint = bonusAccent,
                    modifier = Modifier.size(16.dp),
                  )
                  Text(
                    text = if (bonusStatus.active) {
                      "🏆 BONO FASE ${bonusStatus.currentPhase.phaseNumber}/${bonusStatus.phases.size} · ${bonusStatus.windowLabel}"
                    } else {
                      "🏆 BONO POR FASES (DESACTIVADO)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = bonusAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Icon(
                  Icons.Default.Edit,
                  contentDescription = "Configurar bono por fases",
                  modifier = Modifier.size(16.dp),
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }

              if (bonusStatus.active) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.Bottom,
                ) {
                  Column {
                    Text(
                      text = "${bonusStatus.completedTrips}/${bonusStatus.currentPhase.targetTrips} viajes · Meta ${NiviFormatters.formatCurrency(bonusStatus.currentPhase.rewardMxn)}",
                      style = MaterialTheme.typography.titleSmall,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      text = "Ventana ${NiviFormatters.formatMinuteOfDay(shift.bonusConfig.startMinuteOfDay)}–${NiviFormatters.formatMinuteOfDay(shift.bonusConfig.endMinuteOfDay)} · Asegurado: ${NiviFormatters.formatCurrency(bonusStatus.earnedRewardMxn)}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Column(horizontalAlignment = Alignment.End) {
                    Text(
                      text = if (bonusStatus.isPending) "INICIA EN" else "RESTA",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                      text = NiviFormatters.formatDurationAlwaysHms(bonusStatus.remainingMs),
                      style = MaterialTheme.typography.titleMedium,
                      color = bonusAccent,
                      modifier = Modifier.testTag("bonus_countdown_text"),
                    )
                  }
                }

                // Barra segmentada por fases (Fase 1, Fase 2, Fase 3)
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bonus_segmented_bar"),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  var prevTarget = 0
                  bonusStatus.phases.forEach { phase ->
                    val span = (phase.targetTrips - prevTarget).coerceAtLeast(1)
                    val segFraction = ((bonusStatus.completedTrips - prevTarget).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                    val reached = bonusStatus.completedTrips >= phase.targetTrips
                    val segColor = if (reached) niviColors.greenAccent else bonusAccent
                    Column(
                      modifier = Modifier.weight(1f),
                      verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                      Box(
                        modifier = Modifier
                          .fillMaxWidth()
                          .height(8.dp)
                          .clip(RoundedCornerShape(4.dp))
                          .background(MaterialTheme.colorScheme.surface)
                      ) {
                        Box(
                          modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(segFraction)
                            .clip(RoundedCornerShape(4.dp))
                            .background(segColor)
                        )
                      }
                      Text(
                        text = "F${phase.phaseNumber}: ${phase.targetTrips}v · ${NiviFormatters.formatCurrency(phase.rewardMxn)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (reached) niviColors.greenAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    prevTarget = phase.targetTrips
                  }
                }

                val paceText = if (bonusStatus.allCompleted) {
                  "Todas las fases completadas. Piso $${NiviConstants.PER_MIN_FLOOR}/min intacto."
                } else {
                  "Ritmo obligatorio: ${"%.1f".format(bonusStatus.mandatoryPaceTripsPerHour)} v/h · +$${bonusStatus.avgBonusPerRemainingTripMxn.roundToInt()}/viaje restante (${bonusStatus.remainingTotalTrips}v · Piso $100/h)"
                }
                Text(
                  text = paceText,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.testTag("bonus_prorated_pace_text"),
                )
              } else {
                Text(
                  text = "Toca para activar bono de hasta 3 fases con horario y cuenta regresiva.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    }

    // 3. Tarjeta Azul Pastel de GPS & Bloque Horario (📍 Calle/Colonia · CP · Triángulo)
    item {
      val triName = com.example.domain.CALIBRACION_HISTORICA_VICENTE
        .matchTriangulation(state.geoMatch.cell.id)
        ?.name
      Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = niviColors.blueCardBg),
        border = BorderStroke(1.5.dp, niviColors.cyanAccent),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.weight(1f),
            ) {
              Icon(
                Icons.Default.Schedule,
                contentDescription = null,
                tint = niviColors.blueOnCard,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "🔵 ${state.currentBlock.name.uppercase()}",
                style = MaterialTheme.typography.titleSmall,
                color = niviColors.blueOnCard,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, niviColors.cyanAccent.copy(alpha = 0.6f)),
            ) {
              Text(
                text = "${state.currentBlock.suggestedContext.label} · ${state.minutesToNextBlock}m",
                style = MaterialTheme.typography.labelSmall,
                color = niviColors.blueOnCard,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
          }

          Text(
            text = "${state.currentBlock.demandLevel} — ${state.currentBlock.description}",
            style = MaterialTheme.typography.bodySmall,
            color = niviColors.blueOnCard.copy(alpha = 0.9f),
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            val zoneColor = when (state.geoMatch.cell.zoneType) {
              ZoneType.NUCLEO -> niviColors.greenAccent
              ZoneType.FRIA_BORDE -> niviColors.amberAccent
              ZoneType.FORANEA -> niviColors.redAccent
            }
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.weight(1f),
            ) {
              Icon(
                imageVector = if (state.hasLocationPermission) Icons.Default.GpsFixed else Icons.Default.GpsOff,
                contentDescription = null,
                tint = niviColors.blueOnCard,
                modifier = Modifier.size(18.dp),
              )
              Column {
                Text(
                  text = "📍 ${state.currentStreetLabel}",
                  style = MaterialTheme.typography.titleSmall,
                  color = niviColors.blueOnCard,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.testTag("gps_real_street_text"),
                )
                val triSuffix = triName?.let { " · $it" } ?: ""
                Text(
                  text = "${state.geoMatch.cell.name} · ${state.geoMatch.cell.zoneType.label}$triSuffix",
                  style = MaterialTheme.typography.labelSmall,
                  color = zoneColor,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }

            Spacer(Modifier.width(8.dp))

            Box {
              OutlinedButton(
                onClick = {
                  if (!state.hasLocationPermission && state.manualCellId == null) {
                    onRequestLocationPermission()
                  }
                  showZonePicker = true
                },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.5.dp, niviColors.cyanAccent),
                colors = ButtonDefaults.outlinedButtonColors(
                  containerColor = MaterialTheme.colorScheme.surface,
                  contentColor = niviColors.blueOnCard,
                ),
                modifier = Modifier
                  .height(48.dp)
                  .testTag("zone_selector_button"),
                contentPadding = PaddingValues(horizontal = 10.dp),
              ) {
                Text(
                  text = if (state.manualCellId != null) "MANUAL" else "GPS VIVO",
                  style = MaterialTheme.typography.labelSmall,
                  color = niviColors.blueOnCard,
                )
              }

              DropdownMenu(
                expanded = showZonePicker,
                onDismissRequest = { showZonePicker = false },
              ) {
                DropdownMenuItem(
                  text = { Text("Usar GPS Real del Dispositivo") },
                  onClick = {
                    onSelectManualZone(null)
                    showZonePicker = false
                  },
                )
                ChalcoGeography.predefinedCells.forEach { cell ->
                  DropdownMenuItem(
                    text = { Text("${cell.name} (${cell.zoneType.label})") },
                    onClick = {
                      onSelectManualZone(cell.id)
                      showZonePicker = false
                    },
                  )
                }
                DropdownMenuItem(
                  text = { Text("Fuera de Zona Estudiada (Foránea)") },
                  onClick = {
                    onSelectManualZone("foranea_externa")
                    showZonePicker = false
                  },
                )
              }
            }
          }
        }
      }
    }

    // 4. Listo para la Calle (Permisos Críticos + Burbuja Sobre DiDi + Motor 24/7)
    item {
      StreetReadinessCard(
        state = state,
        onRequestLocationPermission = onRequestLocationPermission,
        onOverlayAction = onOverlayAction,
        onForegroundEngineAction = onForegroundEngineAction,
        onOpenBatterySettings = onOpenBatterySettings,
      )
    }

    // 5. Panel Vivo del Motor de Vigilancia Permanente (siempre activo incluso desconectado)
    item {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(top = 2.dp, start = 4.dp),
      ) {
        Icon(
          Icons.Default.Radar,
          contentDescription = null,
          tint = niviColors.greenAccent,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = "📡 MOTOR PERMANENTE SIEMPRE ACTIVO (30s)",
          style = MaterialTheme.typography.titleSmall,
        )
      }
    }

    state.surveillanceAlert?.let { activeAlert ->
      item {
        SurveillanceAlertCard(
          alert = activeAlert,
          isPrimary = true,
          showActionLines = state.activeTrip != null,
        )
      }
    }

    val historyAlerts = state.alertFeed.drop(1).take(4)
    if (historyAlerts.isNotEmpty()) {
      item {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, niviColors.cardBorder),
          modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable { showAlertHistory = !showAlertHistory }
            .testTag("alert_history_toggle"),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "📜 Historial de avisos (${historyAlerts.size})",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Icon(
              imageVector = if (showAlertHistory) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
              contentDescription = if (showAlertHistory) "Ocultar historial de avisos" else "Ver historial de avisos",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
      if (showAlertHistory) {
        items(historyAlerts, key = { "${it.id}_${it.timestampMs}" }) { alert ->
          SurveillanceAlertCard(
            alert = alert,
            isPrimary = false,
            showActionLines = false,
          )
        }
      }
    }
  }

  if (showBonusDialog) {
    PhasedBonusConfigDialog(
      current = shift.bonusConfig,
      onDismiss = { showBonusDialog = false },
      onSave = { updated ->
        onUpdatePhasedBonusConfig(updated)
        showBonusDialog = false
      },
    )
  }
}

@Composable
private fun MetricMiniTile(
  label: String,
  value: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
  ) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
      Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Text(value, style = MaterialTheme.typography.titleMedium, color = accent)
    }
  }
}

@Composable
private fun StreetReadinessCard(
  state: NiviMainUiState,
  onRequestLocationPermission: () -> Unit,
  onOverlayAction: () -> Unit,
  onForegroundEngineAction: () -> Unit,
  onOpenBatterySettings: () -> Unit,
) {
  val niviColors = LocalNiviColors.current
  val contrastOnBright = if (niviColors.isDark) Color(0xFF0A1014) else Color.White
  val allCoreReady = state.hasLocationPermission && state.hasOverlayPermission && state.isForegroundServiceRunning
  var isExpanded by remember(allCoreReady) { mutableStateOf(!allCoreReady) }

  Card(
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(
      width = 1.dp,
      color = if (allCoreReady) niviColors.greenAccent.copy(alpha = 0.65f) else niviColors.cardBorder,
    ),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("street_readiness_card"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .minimumInteractiveComponentSize()
          .clip(RoundedCornerShape(12.dp))
          .clickable { isExpanded = !isExpanded },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "🛡️ LISTO PARA CALLE · 🚀 MOTOR 24/7",
            style = MaterialTheme.typography.titleSmall,
            color = if (allCoreReady) niviColors.greenAccent else niviColors.cyanAccent,
          )
          if (allCoreReady && !isExpanded) {
            Text(
              text = "GPS, permiso sobre apps y motor en 2do plano activos",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          if (allCoreReady && !isExpanded) {
            OutlinedButton(
              onClick = onOverlayAction,
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, if (state.isOverlayBubbleVisible) niviColors.greenAccent else niviColors.cyanAccent),
              contentPadding = PaddingValues(horizontal = 10.dp),
              modifier = Modifier
                .height(48.dp)
                .testTag("readiness_overlay_button"),
            ) {
              Text(
                text = if (state.isOverlayBubbleVisible) "🫧 OCULTAR BURBUJA" else "🫧 ABRIR BURBUJA",
                style = MaterialTheme.typography.labelSmall,
                color = if (state.isOverlayBubbleVisible) niviColors.greenAccent else niviColors.cyanAccent,
              )
            }
          } else {
            Text(
              text = if (allCoreReady) "🟢 100% LISTO" else "🟠 CONFIGURAR",
              style = MaterialTheme.typography.labelSmall,
              color = if (allCoreReady) niviColors.greenAccent else niviColors.amberAccent,
            )
          }
          Icon(
            imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = if (isExpanded) "Contraer permisos" else "Ajustar permisos",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      if (isExpanded) {
        ReadinessRow(
          title = "📍 GPS Territorial Vivo",
          subtitle = if (state.hasLocationPermission) "Radar Chalco y calle real activos" else "Activa ubicación precisa para alertas",
          isReady = state.hasLocationPermission,
          actionLabel = if (state.hasLocationPermission) "ACTIVO" else "ACTIVAR",
          accent = if (state.hasLocationPermission) niviColors.greenAccent else niviColors.amberAccent,
          contrastColor = contrastOnBright,
          buttonTag = "readiness_gps_button",
          onClick = onRequestLocationPermission,
        )

        val overlaySubtitle = when {
          !state.hasOverlayPermission -> "Permite la burbuja flotante encima de DiDi"
          state.isOverlayBubbleVisible -> "Burbuja flotando encima de otras apps"
          else -> "Permiso concedido · Toca para mostrarla"
        }
        val overlayLabel = when {
          !state.hasOverlayPermission -> "PERMITIR"
          state.isOverlayBubbleVisible -> "OCULTAR"
          else -> "ABRIR"
        }
        ReadinessRow(
          title = "🫧 Burbuja Flotante Sobre DiDi",
          subtitle = overlaySubtitle,
          isReady = state.hasOverlayPermission,
          actionLabel = overlayLabel,
          accent = if (state.isOverlayBubbleVisible) niviColors.greenAccent else niviColors.cyanAccent,
          contrastColor = contrastOnBright,
          buttonTag = "readiness_overlay_button",
          onClick = onOverlayAction,
        )

        ReadinessRow(
          title = "📡 Motor 2do Plano (Notificación)",
          subtitle = if (state.isForegroundServiceRunning) "Cronómetros y voz activos con pantalla ocupada" else "Mantiene timers y alertas fuera de NIVI",
          isReady = state.isForegroundServiceRunning,
          actionLabel = if (state.isForegroundServiceRunning) "ACTIVO" else "INICIAR",
          accent = if (state.isForegroundServiceRunning) niviColors.greenAccent else niviColors.amberAccent,
          contrastColor = contrastOnBright,
          buttonTag = "readiness_foreground_button",
          onClick = onForegroundEngineAction,
        )

        ReadinessRow(
          title = "🔋 Batería Sin Restricciones",
          subtitle = "Pon NIVI en 'Sin restricciones' para turnos largos",
          isReady = false,
          actionLabel = "REVISAR",
          accent = niviColors.cyanAccent,
          contrastColor = contrastOnBright,
          buttonTag = "readiness_battery_button",
          onClick = onOpenBatterySettings,
          isNeutralAction = true,
        )
      }
    }
  }
}

@Composable
private fun ReadinessRow(
  title: String,
  subtitle: String,
  isReady: Boolean,
  actionLabel: String,
  accent: Color,
  contrastColor: Color,
  buttonTag: String,
  onClick: () -> Unit,
  isNeutralAction: Boolean = false,
) {
  val niviColors = LocalNiviColors.current
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(1.dp, niviColors.cardBorder),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 10.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (isNeutralAction || (isReady && actionLabel == "ACTIVO")) {
        OutlinedButton(
          onClick = onClick,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, accent),
          contentPadding = PaddingValues(horizontal = 12.dp),
          modifier = Modifier
            .height(48.dp)
            .testTag(buttonTag),
        ) {
          Text(actionLabel, style = MaterialTheme.typography.labelSmall, color = accent)
        }
      } else {
        Button(
          onClick = onClick,
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 12.dp),
          modifier = Modifier
            .height(48.dp)
            .testTag(buttonTag),
          colors = ButtonDefaults.buttonColors(
            containerColor = accent,
            contentColor = if (accent == niviColors.amberAccent) Color.White else contrastColor,
          ),
        ) {
          Text(actionLabel, style = MaterialTheme.typography.labelSmall)
        }
      }
    }
  }
}

@Composable
private fun SurveillanceAlertCard(
  alert: SurveillanceAlert,
  isPrimary: Boolean,
  showActionLines: Boolean,
) {
  val niviColors = LocalNiviColors.current
  val tagColor = when (alert.tag) {
    CertaintyTag.RESPALDADA -> niviColors.greenAccent
    CertaintyTag.PREDICTIVA -> niviColors.cyanAccent
    CertaintyTag.INFO_INSUFICIENTE -> niviColors.amberAccent
  }

  Card(
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(
      containerColor = if (isPrimary) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant,
    ),
    border = BorderStroke(
      width = if (isPrimary) 1.5.dp else 1.dp,
      color = if (isPrimary) tagColor.copy(alpha = 0.7f) else niviColors.cardBorder,
    ),
    modifier = if (isPrimary) Modifier.testTag("primary_surveillance_card") else Modifier,
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = tagColor.copy(alpha = 0.14f),
        ) {
          Text(
            text = alert.tag.badge,
            style = MaterialTheme.typography.labelSmall,
            color = tagColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
        Text(
          text = NiviFormatters.formatClockTime(alert.timestampMs),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Text(
        text = alert.title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = alert.message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (isPrimary && showActionLines && alert.actionWhatToDo.isNotBlank() && alert.whereToGo.isNotBlank()) {
        Text(
          text = "⚡ Qué hacer: ${alert.actionWhatToDo}",
          style = MaterialTheme.typography.labelSmall,
          color = tagColor,
        )
        Text(
          text = "📍 Ir a: ${alert.whereToGo}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
    }
  }
}

@Composable
private fun IdleGuidanceDirectiveCard(
  directive: IdleGuidanceDirective,
  realTimeState: PredictiveStateDirective?,
  zoneType: ZoneType,
) {
  val niviColors = LocalNiviColors.current
  val certainty = realTimeState?.certaintyTag ?: directive.certaintyTag
  val accent = when {
    realTimeState?.state == OperationalEngineState.FUERA_DE_ZONA_RETORNO -> niviColors.redAccent
    zoneType == ZoneType.NUCLEO -> niviColors.greenAccent
    zoneType == ZoneType.FRIA_BORDE -> niviColors.amberAccent
    else -> niviColors.redAccent
  }
  val certaintyColor = when (certainty) {
    CertaintyTag.RESPALDADA -> niviColors.greenAccent
    CertaintyTag.PREDICTIVA -> niviColors.cyanAccent
    CertaintyTag.INFO_INSUFICIENTE -> niviColors.amberAccent
  }
  val stateTitle = realTimeState?.state?.badgeLabel ?: "GUÍA TÁCTICA 24/7"
  val whatToDoText = realTimeState?.whatToDo ?: directive.actionWhatToDo
  val whereToGoText = realTimeState?.whereToGo ?: directive.whereToGo
  val whatToExpectText = realTimeState?.whatToExpect?.takeIf { it.isNotBlank() } ?: directive.whatToExpect

  Card(
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.5.dp, accent.copy(alpha = 0.78f)),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("inicio_directive_card"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.DirectionsRun,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = stateTitle,
            style = MaterialTheme.typography.titleSmall,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("operational_state_badge"),
          )
        }
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = certaintyColor.copy(alpha = 0.14f),
        ) {
          Text(
            text = certainty.badge,
            style = MaterialTheme.typography.labelSmall,
            color = certaintyColor,
            modifier = Modifier
              .padding(horizontal = 8.dp, vertical = 4.dp)
              .testTag("directive_certainty_badge"),
            maxLines = 1,
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Icon(
            imageVector = Icons.Default.Bolt,
            contentDescription = "Qué hacer",
            tint = accent,
            modifier = Modifier.size(18.dp),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "⚡ QUÉ HACER · ${directive.shortPillLabel}",
              style = MaterialTheme.typography.labelSmall,
              color = accent,
            )
            Text(
              text = whatToDoText,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }

      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Icon(
            imageVector = Icons.Default.LocationOn,
            contentDescription = "Hacia dónde ir",
            tint = niviColors.cyanAccent,
            modifier = Modifier.size(18.dp),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "📍 A DÓNDE IR",
              style = MaterialTheme.typography.labelSmall,
              color = niviColors.cyanAccent,
            )
            Text(
              text = whereToGoText,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }

      if (whatToExpectText.isNotBlank()) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = niviColors.blueCardBg,
          border = BorderStroke(1.dp, niviColors.cyanAccent.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
          ) {
            Icon(
              imageVector = Icons.Default.Radar,
              contentDescription = "Qué esperar",
              tint = niviColors.blueOnCard,
              modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "🧠 QUÉ ESPERAR",
                style = MaterialTheme.typography.labelSmall,
                color = niviColors.blueOnCard,
              )
              Text(
                text = whatToExpectText,
                style = MaterialTheme.typography.bodySmall,
                color = niviColors.blueOnCard,
                modifier = Modifier.testTag("what_to_expect_text"),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun PhasedBonusConfigDialog(
  current: PhasedBonusConfig,
  onDismiss: () -> Unit,
  onSave: (PhasedBonusConfig) -> Unit,
) {
  var isEnabled by remember { mutableStateOf(current.active) }
  var isIncremental by remember { mutableStateOf(current.isIncrementalStages) }
  var startTimeText by remember { mutableStateOf(NiviFormatters.formatMinuteOfDay(current.startMinuteOfDay)) }
  var endTimeText by remember { mutableStateOf(NiviFormatters.formatMinuteOfDay(current.endMinuteOfDay)) }

  var p1TripsText by remember { mutableStateOf(current.phase1Trips.toString()) }
  var p1RewardText by remember { mutableStateOf(current.phase1RewardMxn.roundToInt().toString()) }
  var p2TripsText by remember { mutableStateOf(current.phase2Trips.toString()) }
  var p2RewardText by remember { mutableStateOf(current.phase2RewardMxn.roundToInt().toString()) }
  var p3TripsText by remember { mutableStateOf(current.phase3Trips.toString()) }
  var p3RewardText by remember { mutableStateOf(current.phase3RewardMxn.roundToInt().toString()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("🏆 Bono por Fases y Horario") },
    text = {
      Column(
        modifier = Modifier
          .verticalScroll(rememberScrollState())
          .testTag("phased_bonus_dialog"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Activar seguimiento")
          Switch(checked = isEnabled, onCheckedChange = { isEnabled = it })
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Etapas incrementales", style = MaterialTheme.typography.bodyMedium)
            Text(
              text = if (isIncremental) "Suma cada etapa (ej. 10 / 1 / 1 -> 12 viajes)" else "Metas acumuladas (ej. 6 / 12 / 18)",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(
            checked = isIncremental,
            onCheckedChange = { isIncremental = it },
            modifier = Modifier.testTag("bonus_incremental_switch"),
          )
        }
        OutlinedButton(
          onClick = {
            isEnabled = true
            isIncremental = true
            p1TripsText = "10"
            p1RewardText = "80"
            p2TripsText = "1"
            p2RewardText = "90"
            p3TripsText = "1"
            p3RewardText = "70"
          },
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("bonus_preset_10_1_1_button"),
        ) {
          Text("⚡ Cargar DiDi 10 / 1 / 1 ($80 / $90 / $70)")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = startTimeText,
            onValueChange = { if (it.length <= 5) startTimeText = it },
            label = { Text("Inicio (HH:MM)") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = endTimeText,
            onValueChange = { if (it.length <= 5) endTimeText = it },
            label = { Text("Fin (HH:MM)") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        PhaseRowInputs(
          label = if (isIncremental) "Etapa 1 (+v)" else "Fase 1",
          tripsText = p1TripsText,
          rewardText = p1RewardText,
          onTripsChange = { p1TripsText = it.filter(Char::isDigit) },
          onRewardChange = { p1RewardText = it.filter(Char::isDigit) },
        )
        PhaseRowInputs(
          label = if (isIncremental) "Etapa 2 (+v)" else "Fase 2",
          tripsText = p2TripsText,
          rewardText = p2RewardText,
          onTripsChange = { p2TripsText = it.filter(Char::isDigit) },
          onRewardChange = { p2RewardText = it.filter(Char::isDigit) },
        )
        PhaseRowInputs(
          label = if (isIncremental) "Etapa 3 (+v)" else "Fase 3",
          tripsText = p3TripsText,
          rewardText = p3RewardText,
          onTripsChange = { p3TripsText = it.filter(Char::isDigit) },
          onRewardChange = { p3RewardText = it.filter(Char::isDigit) },
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val startMin = parseMinuteOfDayOrDefault(startTimeText, current.startMinuteOfDay)
          val endMin = parseMinuteOfDayOrDefault(endTimeText, current.endMinuteOfDay)
          onSave(
            PhasedBonusConfig(
              active = isEnabled,
              startMinuteOfDay = startMin,
              endMinuteOfDay = endMin,
              phase1Trips = (p1TripsText.toIntOrNull() ?: current.phase1Trips).coerceAtLeast(1),
              phase1RewardMxn = (p1RewardText.toDoubleOrNull() ?: current.phase1RewardMxn).coerceAtLeast(0.0),
              phase2Trips = p2TripsText.toIntOrNull() ?: current.phase2Trips,
              phase2RewardMxn = p2RewardText.toDoubleOrNull() ?: current.phase2RewardMxn,
              phase3Trips = p3TripsText.toIntOrNull() ?: current.phase3Trips,
              phase3RewardMxn = p3RewardText.toDoubleOrNull() ?: current.phase3RewardMxn,
              isIncrementalStages = isIncremental,
            )
          )
        },
        modifier = Modifier.testTag("bonus_dialog_save_button"),
      ) {
        Text("Guardar")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancelar") }
    },
  )
}

@Composable
private fun PhaseRowInputs(
  label: String,
  tripsText: String,
  rewardText: String,
  onTripsChange: (String) -> Unit,
  onRewardChange: (String) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    OutlinedTextField(
      value = tripsText,
      onValueChange = onTripsChange,
      label = { Text("$label Viajes") },
      singleLine = true,
      modifier = Modifier.weight(1f),
    )
    OutlinedTextField(
      value = rewardText,
      onValueChange = onRewardChange,
      label = { Text("$ MXN") },
      singleLine = true,
      modifier = Modifier.weight(1f),
    )
  }
}

private fun parseMinuteOfDayOrDefault(raw: String, fallback: Int): Int {
  val parts = raw.trim().split(":")
  if (parts.size == 2) {
    val h = parts[0].toIntOrNull()
    val m = parts[1].toIntOrNull()
    if (h != null && m != null && h in 0..23 && m in 0..59) {
      return h * 60 + m
    }
  }
  return fallback
}
