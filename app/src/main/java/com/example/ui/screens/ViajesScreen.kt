package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Queue
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.Modality
import com.example.domain.OperationalEngineState
import com.example.domain.TripLocationAccuracy
import com.example.domain.TripStage
import com.example.ui.NiviMainUiState
import com.example.ui.components.NiviFormatters
import com.example.ui.theme.LocalNiviColors
import kotlin.math.roundToInt

@Composable
fun ViajesScreen(
  state: NiviMainUiState,
  onMarkArrived: () -> Unit,
  onStartTrip: () -> Unit,
  onFinishTrip: (Double?, String?, TripLocationAccuracy?) -> Unit,
  onCancelTrip: (Boolean) -> Unit,
  onGoToOfertasForChained: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val niviColors = LocalNiviColors.current
  val trip = state.activeTrip
  val now = state.nowMs
  val contrastOnBright = if (niviColors.isDark) Color(0xFF0A1014) else Color.White
  var showCancelConfirm by remember { mutableStateOf(false) }
  var showFinishConfirm by remember(trip?.tripId) { mutableStateOf(false) }

  if (trip == null) {
    Column(
      modifier = modifier
        .fillMaxSize()
        .padding(16.dp),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Icon(
        Icons.Default.DirectionsCar,
        contentDescription = null,
        modifier = Modifier.size(56.dp),
        tint = niviColors.cyanAccent,
      )
      Spacer(Modifier.height(12.dp))
      Text(
        text = "🚗 SIN SERVICIO ACTIVO",
        style = MaterialTheme.typography.titleMedium,
      )
      Spacer(Modifier.height(6.dp))
      Text(
        text = "Evalúa y acepta una oferta en la pestaña ⚡ Ofertas para iniciar la cuenta regresiva circular.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      state.idleDirective?.let { directive ->
        Spacer(Modifier.height(14.dp))
        Card(
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.5.dp, niviColors.cyanAccent.copy(alpha = 0.7f)),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("viajes_idle_directive_card"),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Icon(Icons.Default.Bolt, contentDescription = null, tint = niviColors.greenAccent, modifier = Modifier.size(16.dp))
              Text("⚡ QUÉ HACER", style = MaterialTheme.typography.labelSmall, color = niviColors.greenAccent)
            }
            Text(directive.actionWhatToDo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Icon(Icons.Default.LocationOn, contentDescription = null, tint = niviColors.cyanAccent, modifier = Modifier.size(16.dp))
              Text("📍 A DÓNDE IR", style = MaterialTheme.typography.labelSmall, color = niviColors.cyanAccent)
            }
            Text(directive.whereToGo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            if (directive.whatToExpect.isNotBlank()) {
              Text(
                text = "🧠 QUÉ ESPERAR: ${directive.whatToExpect}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
      Spacer(Modifier.height(16.dp))
      Button(
        onClick = onGoToOfertasForChained,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
          .height(54.dp)
          .testTag("go_to_ofertas_button"),
        colors = ButtonDefaults.buttonColors(
          containerColor = niviColors.greenAccent,
          contentColor = contrastOnBright,
        ),
      ) {
        Icon(Icons.Default.AddCircleOutline, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("⚡ IR A EVALUAR OFERTA", style = MaterialTheme.typography.labelLarge)
      }
    }
    return
  }

  // Cronómetro único continuo (NO se reinicia entre etapas)
  val totalServiceElapsedMs = (now - trip.serviceStartMs).coerceAtLeast(0L)

  val pickupElapsedMs = when (trip.stage) {
    TripStage.RUMBO_RECOGER -> (now - trip.pickupStageStartMs).coerceAtLeast(0L)
    else -> (trip.waitStageStartMs - trip.pickupStageStartMs).coerceAtLeast(0L)
  }

  val waitElapsedMs = when (trip.stage) {
    TripStage.RUMBO_RECOGER -> 0L
    TripStage.ESPERA_PASAJERO -> (now - trip.waitStageStartMs).coerceAtLeast(0L)
    TripStage.EN_VIAJE -> (trip.tripStageStartMs - trip.waitStageStartMs).coerceAtLeast(0L)
    TripStage.IDLE -> 0L
  }

  val inTripElapsedMs = when (trip.stage) {
    TripStage.EN_VIAJE -> (now - trip.tripStageStartMs).coerceAtLeast(0L)
    else -> 0L
  }

  val estPickupMs = (trip.estPickupMin * 60_000.0).toLong().coerceAtLeast(60_000L)
  val estTripMs = (trip.estTripMin * 60_000.0).toLong().coerceAtLeast(60_000L)
  val estTotalMs = estPickupMs + estTripMs
  val remainingTotalSignedMs = estTotalMs - totalServiceElapsedMs

  // Cuentas regresivas por etapa
  val pickupCountdownMs = estPickupMs - pickupElapsedMs
  val wait3MinCountdownMs = (3 * 60_000L) - waitElapsedMs
  val wait5MinCountdownMs = (5 * 60_000L) - waitElapsedMs
  val tripCountdownMs = estTripMs - inTripElapsedMs

  val activeStageCountdownMs: Long
  val activeStageLabel: String
  val activeStageAccent: Color
  val activeStageProgress: Float

  when (trip.stage) {
    TripStage.RUMBO_RECOGER -> {
      activeStageCountdownMs = pickupCountdownMs
      activeStageLabel = "CUENTA REGRESIVA RECOGIDA"
      activeStageAccent = when {
        pickupCountdownMs < -60_000L -> niviColors.redAccent
        pickupCountdownMs <= 60_000L -> niviColors.amberAccent
        else -> niviColors.cyanAccent
      }
      activeStageProgress = (pickupElapsedMs.toFloat() / estPickupMs.toFloat()).coerceIn(0f, 1f)
    }
    TripStage.ESPERA_PASAJERO -> {
      activeStageCountdownMs = if (wait3MinCountdownMs >= 0L) wait3MinCountdownMs else wait5MinCountdownMs
      activeStageLabel = if (wait3MinCountdownMs >= 0L) "ESPERA HACIA MARCA 3:00" else "ESPERA HACIA MARCA 5:00"
      activeStageAccent = when {
        wait5MinCountdownMs <= 0L -> niviColors.redAccent
        wait3MinCountdownMs <= 0L -> niviColors.amberAccent
        else -> niviColors.greenAccent
      }
      activeStageProgress = (waitElapsedMs.toFloat() / (5 * 60_000f)).coerceIn(0f, 1f)
    }
    TripStage.EN_VIAJE -> {
      activeStageCountdownMs = tripCountdownMs
      activeStageLabel = "CUENTA REGRESIVA VIAJE"
      activeStageAccent = when {
        tripCountdownMs < 0L -> niviColors.redAccent
        tripCountdownMs <= 90_000L -> niviColors.amberAccent
        else -> niviColors.greenAccent
      }
      activeStageProgress = (inTripElapsedMs.toFloat() / estTripMs.toFloat()).coerceIn(0f, 1f)
    }
    TripStage.IDLE -> {
      activeStageCountdownMs = 0L
      activeStageLabel = "SIN VIAJE"
      activeStageAccent = niviColors.cyanAccent
      activeStageProgress = 0f
    }
  }

  val ringTrackColor = MaterialTheme.colorScheme.surfaceVariant

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // 1. Anillo Circular Canvas + Cronómetro Central Tabular
    item {
      Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, activeStageAccent),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = activeStageAccent.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, activeStageAccent.copy(alpha = 0.55f)),
            ) {
              Text(
                text = trip.stage.label,
                style = MaterialTheme.typography.labelMedium,
                color = activeStageAccent,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              )
            }
            Text(
              text = "${trip.modality.label} · ${trip.paymentMethod.label} · ${trip.context.label}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          // Anillo Circular de Cuenta Regresiva (Canvas)
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(164.dp)
              .testTag("circular_trip_countdown_ring"),
          ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
              val strokePx = 12.dp.toPx()
              drawArc(
                color = ringTrackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
              )
              val remainingSweep = if (activeStageCountdownMs < 0L) {
                360f
              } else {
                360f * (1f - activeStageProgress).coerceIn(0.03f, 1f)
              }
              drawArc(
                color = activeStageAccent,
                startAngle = -90f,
                sweepAngle = remainingSweep,
                useCenter = false,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
              )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text(
                text = activeStageLabel.substringAfter("CUENTA REGRESIVA "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = NiviFormatters.formatCountdownSigned(activeStageCountdownMs),
                style = MaterialTheme.typography.displayMedium.copy(fontSize = 34.sp),
                color = activeStageAccent,
                modifier = Modifier.testTag("active_stage_countdown_text"),
              )
              Text(
                text = NiviFormatters.formatCurrency(trip.netLiquidFare),
                style = MaterialTheme.typography.labelLarge,
                color = niviColors.greenAccent,
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "⏱️ Acumulado: ${NiviFormatters.formatDurationHms(totalServiceElapsedMs)}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = "Resta total: ${NiviFormatters.formatCountdownSigned(remainingTotalSignedMs)}",
              style = MaterialTheme.typography.labelSmall,
              color = if (remainingTotalSignedMs < 0L) niviColors.redAccent else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          // Banner azul de Cola Encadenada (-7 min)
          if (trip.stage == TripStage.EN_VIAJE && trip.queuedTrip == null) {
            val toChainedWindowMs = (tripCountdownMs - 7 * 60_000L).coerceAtLeast(0L)
            val chainedReady = tripCountdownMs <= 7 * 60_000L
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (chainedReady) niviColors.blueCardBg else MaterialTheme.colorScheme.surfaceVariant,
              border = BorderStroke(1.5.dp, if (chainedReady) niviColors.cyanAccent else niviColors.cardBorder),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("chained_7min_banner"),
            ) {
              Text(
                text = if (chainedReady) {
                  "🔵 ENCADENADO ≤7 MIN ACTIVO · Puedes evaluar la siguiente solicitud en cola"
                } else {
                  "🔵 Ventana de encadenado (-7 min) en ${NiviFormatters.formatCountdownSigned(toChainedWindowMs)}"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (chainedReady) niviColors.blueOnCard else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
              )
            }
          }

          if (trip.modality == Modality.PON_TU_PRECIO) {
            Text(
              text = "Pon tu Precio: cambios de ruta solo desde la app del pasajero.",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    // 1b. Monitor Táctico en Tiempo Real (EN RUTA / RECTA FINAL -4 a -1 min)
    state.realTimeState?.let { rt ->
      item {
        val isFinal = rt.state == OperationalEngineState.RECTA_FINAL
        val rtAccent = if (isFinal) niviColors.amberAccent else niviColors.cyanAccent
        val rtBg = if (isFinal) niviColors.amberCardBg else niviColors.blueCardBg
        val rtInk = if (isFinal) niviColors.amberOnCard else niviColors.blueOnCard
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = rtBg),
          border = BorderStroke(1.5.dp, rtAccent),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("viajes_realtime_state_card"),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = rt.shortBadge,
                style = MaterialTheme.typography.labelMedium,
                color = rtInk,
              )
              Text(
                text = rt.certaintyTag.badge,
                style = MaterialTheme.typography.labelSmall,
                color = rtInk.copy(alpha = 0.85f),
              )
            }
            Text(
              text = rt.whatToDo,
              style = MaterialTheme.typography.bodySmall,
              color = rtInk,
            )
            Text(
              text = rt.whereToGo,
              style = MaterialTheme.typography.labelSmall,
              color = rtInk.copy(alpha = 0.9f),
            )
          }
        }
      }
    }

    // 2. Desglose Estimado vs Cuenta Regresiva por Etapa
    item {
      Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, niviColors.cardBorder),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          val pickupColor = when {
            pickupCountdownMs < -60_000L -> niviColors.redAccent
            pickupCountdownMs < 0L -> niviColors.amberAccent
            else -> niviColors.cyanAccent
          }
          StageComparisonRow(
            title = "📍 1. Rumbo a recoger (${"%.1f".format(trip.estPickupKm)} km)",
            estText = "Est: ${trip.estPickupMin.roundToInt()}m · Real: ${NiviFormatters.formatDurationHms(pickupElapsedMs)}",
            countdownText = NiviFormatters.formatCountdownSigned(pickupCountdownMs),
            isActive = trip.stage == TripStage.RUMBO_RECOGER,
            accent = pickupColor,
            tag = "stage_pickup_countdown",
          )

          val waitMinutes = waitElapsedMs / 60_000.0
          val waitAccent = when {
            waitMinutes >= 5.0 -> niviColors.redAccent
            waitMinutes >= 3.0 -> niviColors.amberAccent
            else -> niviColors.greenAccent
          }
          val waitCountdownLabel = "3m ${NiviFormatters.formatCountdownSigned(wait3MinCountdownMs)} · 5m ${NiviFormatters.formatCountdownSigned(wait5MinCountdownMs)}"
          StageComparisonRow(
            title = "⏱️ 2. Espera del pasajero",
            estText = "${trip.arrivalZoneName?.let { "GPS: $it · " } ?: ""}Real: ${NiviFormatters.formatDurationHms(waitElapsedMs)}",
            countdownText = waitCountdownLabel,
            isActive = trip.stage == TripStage.ESPERA_PASAJERO,
            accent = waitAccent,
            tag = "stage_wait_countdown",
          )

          val tripStageAccent = when {
            tripCountdownMs < -60_000L -> niviColors.redAccent
            tripCountdownMs < 0L -> niviColors.amberAccent
            else -> niviColors.greenAccent
          }
          StageComparisonRow(
            title = "🚀 3. Viaje iniciado (${"%.1f".format(trip.estTripKm)} km)",
            estText = "Est: ${trip.estTripMin.roundToInt()}m · Real: ${NiviFormatters.formatDurationHms(inTripElapsedMs)}",
            countdownText = NiviFormatters.formatCountdownSigned(tripCountdownMs),
            isActive = trip.stage == TripStage.EN_VIAJE,
            accent = tripStageAccent,
            tag = "stage_trip_countdown",
          )
        }
      }
    }

    // 3. Botón Gigante Único de Avance de Etapa (72.dp, radio 12.dp)
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when (trip.stage) {
          TripStage.RUMBO_RECOGER -> {
            Button(
              onClick = onMarkArrived,
              modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .testTag("arrived_button"),
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.buttonColors(containerColor = niviColors.amberAccent, contentColor = contrastOnBright),
            ) {
              Icon(Icons.Default.LocationOn, contentDescription = null)
              Spacer(Modifier.width(8.dp))
              Text("📍 LLEGUÉ AL PUNTO", style = MaterialTheme.typography.titleMedium)
            }
          }
          TripStage.ESPERA_PASAJERO -> {
            Button(
              onClick = onStartTrip,
              modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .testTag("start_passenger_trip_button"),
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.buttonColors(
                containerColor = niviColors.greenAccent,
                contentColor = contrastOnBright,
              ),
            ) {
              Icon(Icons.Default.PlayArrow, contentDescription = null)
              Spacer(Modifier.width(8.dp))
              Text("▶️ INICIAR VIAJE", style = MaterialTheme.typography.titleMedium)
            }
          }
          TripStage.EN_VIAJE -> {
            Button(
              onClick = { showFinishConfirm = true },
              modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .testTag("finish_trip_button"),
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.buttonColors(
                containerColor = niviColors.greenAccent,
                contentColor = contrastOnBright,
              ),
            ) {
              Icon(Icons.Default.Flag, contentDescription = null)
              Spacer(Modifier.width(8.dp))
              Text(
                text = if (trip.queuedTrip != null) "🏁 FINALIZAR Y PASAR A ENCADENADO" else "🏁 FINALIZAR VIAJE",
                style = MaterialTheme.typography.titleMedium,
              )
            }
          }
          TripStage.IDLE -> Unit
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (trip.stage == TripStage.EN_VIAJE && trip.queuedTrip == null) {
            OutlinedButton(
              onClick = onGoToOfertasForChained,
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.5.dp, niviColors.cyanAccent),
              colors = ButtonDefaults.outlinedButtonColors(
                containerColor = niviColors.blueCardBg,
                contentColor = niviColors.blueOnCard,
              ),
              modifier = Modifier
                .weight(1f)
                .height(54.dp)
                .testTag("queue_chained_offer_button"),
            ) {
              Icon(Icons.Default.Queue, contentDescription = null, tint = niviColors.blueOnCard)
              Spacer(Modifier.width(6.dp))
              Text("🔵 EVALUAR EN COLA", style = MaterialTheme.typography.labelMedium, color = niviColors.blueOnCard)
            }
          }
          OutlinedButton(
            onClick = { showCancelConfirm = true },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .weight(1f)
              .height(54.dp)
              .testTag("cancel_active_trip_button"),
            border = BorderStroke(1.5.dp, niviColors.redAccent),
            colors = ButtonDefaults.outlinedButtonColors(
              containerColor = niviColors.redCardBg,
              contentColor = niviColors.redOnCard,
            ),
          ) {
            Icon(Icons.Default.Cancel, contentDescription = null, tint = niviColors.redOnCard)
            Spacer(Modifier.width(6.dp))
            Text("🔴 CANCELAR", color = niviColors.redOnCard, style = MaterialTheme.typography.labelMedium)
          }
        }
      }
    }

    // 4. Tarjeta de Solicitud Encadenada en Cola
    trip.queuedTrip?.let { queued ->
      item {
        Card(
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = niviColors.greenCardBg),
          border = BorderStroke(1.5.dp, niviColors.greenAccent),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "🟢 SIGUIENTE EN COLA (ENCADENADA)",
                style = MaterialTheme.typography.titleSmall,
                color = niviColors.greenOnCard,
              )
              Text(
                text = NiviFormatters.formatCurrency(queued.netLiquidFare),
                style = MaterialTheme.typography.titleMedium,
                color = niviColors.greenOnCard,
              )
            }
            Text(
              text = "${queued.modality.label} · ${queued.paymentMethod.label} · ${queued.context.label}",
              style = MaterialTheme.typography.bodySmall,
              color = niviColors.greenOnCard,
            )
            Text(
              text = "T_pendiente: ${"%.1f".format(queued.tPendienteMin)} min · Total: ${"%.0f".format(queued.estPickupMin + queued.estTripMin)} min / ${"%.1f".format(queued.estPickupKm + queued.estTripKm)} km",
              style = MaterialTheme.typography.labelSmall,
              color = niviColors.greenOnCard.copy(alpha = 0.85f),
            )
          }
        }
      }
    }
  }

  if (showCancelConfirm) {
    AlertDialog(
      onDismissRequest = { showCancelConfirm = false },
      title = { Text("¿Cancelar servicio activo?") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("El viaje no sumará ganancias del día. Selecciona cómo afecta tu Tasa de Finalización (TVF):")
          Button(
            onClick = {
              showCancelConfirm = false
              onCancelTrip(true)
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(54.dp)
              .testTag("cancel_no_responsibility_button"),
            colors = ButtonDefaults.buttonColors(
              containerColor = niviColors.amberAccent,
              contentColor = contrastOnBright,
            ),
          ) {
            Text("🛡️ Sin responsabilidad (5m espera / pasajero)")
          }
          OutlinedButton(
            onClick = {
              showCancelConfirm = false
              onCancelTrip(false)
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(54.dp)
              .testTag("cancel_with_responsibility_button"),
            border = BorderStroke(1.5.dp, niviColors.redAccent),
          ) {
            Text("🔴 Con responsabilidad (afecta TVF)", color = niviColors.redAccent)
          }
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(onClick = { showCancelConfirm = false }) { Text("Volver") }
      },
    )
  }

  if (showFinishConfirm) {
    FinishTripAdjustmentDialog(
      agreedGrossFare = trip.agreedGrossFare,
      isCardPayment = trip.paymentMethod == com.example.domain.PaymentMethod.TARJETA,
      hasQueuedTrip = trip.queuedTrip != null,
      onDismiss = { showFinishConfirm = false },
      onConfirm = { adjustedGross, reason, accuracy ->
        showFinishConfirm = false
        onFinishTrip(adjustedGross, reason, accuracy)
      },
    )
  }
}

@Composable
private fun FinishTripAdjustmentDialog(
  agreedGrossFare: Double,
  isCardPayment: Boolean,
  hasQueuedTrip: Boolean,
  onDismiss: () -> Unit,
  onConfirm: (Double?, String?, TripLocationAccuracy?) -> Unit,
) {
  val niviColors = LocalNiviColors.current
  val contrastOnBright = if (niviColors.isDark) Color(0xFF0A1014) else Color.White
  var selectedGross by remember(agreedGrossFare) { mutableDoubleStateOf(agreedGrossFare) }
  var selectedReason by remember { mutableStateOf<String?>(null) }
  var selectedAccuracy by remember { mutableStateOf<TripLocationAccuracy?>(null) }
  val isModified = kotlin.math.abs(selectedGross - agreedGrossFare) >= 0.5
  val estimatedNet = if (isCardPayment) selectedGross * com.example.domain.NiviConstants.CARD_NET_FACTOR else selectedGross

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = if (hasQueuedTrip) "🏁 Confirmar cobro y pasar a encadenado" else "🏁 Confirmar cobro final",
        style = MaterialTheme.typography.titleMedium,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = niviColors.greenCardBg,
          border = BorderStroke(1.5.dp, niviColors.greenAccent),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column {
              Text("💰 Acordado: ${NiviFormatters.formatCurrency(agreedGrossFare)}", style = MaterialTheme.typography.labelSmall, color = niviColors.greenOnCard)
              Text(
                text = "💵 Cobrado: ${NiviFormatters.formatCurrency(selectedGross)}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = niviColors.greenOnCard,
              )
            }
            Column(horizontalAlignment = Alignment.End) {
              Text("💚 NETO REAL", style = MaterialTheme.typography.labelSmall, color = niviColors.greenOnCard)
              Text(
                text = NiviFormatters.formatCurrency(estimatedNet),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = niviColors.greenOnCard,
              )
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf(-5.0 to "-$5", 0.0 to "Exacto", 5.0 to "+$5", 10.0 to "+$10", 15.0 to "+$15").forEach { (delta, label) ->
            val isExactChip = delta == 0.0
            val active = if (isExactChip) !isModified else false
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (active) niviColors.greenCardBg else MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, if (active) niviColors.greenAccent else niviColors.cardBorder),
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                  if (isExactChip) {
                    selectedGross = agreedGrossFare
                    selectedReason = null
                  } else {
                    selectedGross = (selectedGross + delta).coerceAtLeast(15.0)
                  }
                }
                .testTag(
                  when (delta) {
                    0.0 -> "finish_exact_chip"
                    5.0 -> "finish_plus5_chip"
                    10.0 -> "finish_plus10_chip"
                    15.0 -> "finish_plus15_chip"
                    else -> "finish_minus5_chip"
                  }
                ),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Text(
                  text = label,
                  style = MaterialTheme.typography.labelSmall,
                  color = if (active) niviColors.greenOnCard else MaterialTheme.colorScheme.onSurface,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                )
              }
            }
          }
        }

        if (isModified) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            listOf("⏱️ Espera >3m", "🎁 Propina", "📍 Cambio ruta").forEach { reason ->
              val selected = selectedReason == reason
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (selected) niviColors.blueCardBg else MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, if (selected) niviColors.cyanAccent else niviColors.cardBorder),
                modifier = Modifier
                  .weight(1f)
                  .minimumInteractiveComponentSize()
                  .height(48.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .clickable { selectedReason = if (selected) null else reason },
              ) {
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                  Text(
                    text = reason,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) niviColors.blueOnCard else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }

        // Calificación directa en NIVI_MEMORIA_CALIBRADA (👍 Zona Buena vs 👎 Zona Muerta +4m)
        Text(
          text = "🧠 Calificar destino (NIVI_MEMORIA_CALIBRADA):",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          val goodSelected = selectedAccuracy == TripLocationAccuracy.CORRECTO
          val badSelected = selectedAccuracy == TripLocationAccuracy.INCORRECTO
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (goodSelected) niviColors.greenCardBg else MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, if (goodSelected) niviColors.greenAccent else niviColors.cardBorder),
            modifier = Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
              .height(54.dp)
              .clip(RoundedCornerShape(12.dp))
              .clickable {
                selectedAccuracy = if (goodSelected) null else TripLocationAccuracy.CORRECTO
              }
              .testTag("finish_rate_good"),
          ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
              Text(
                text = "👍 Zona Buena",
                style = MaterialTheme.typography.labelMedium,
                color = if (goodSelected) niviColors.greenOnCard else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
              )
            }
          }
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (badSelected) niviColors.redCardBg else MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, if (badSelected) niviColors.redAccent else niviColors.cardBorder),
            modifier = Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
              .height(54.dp)
              .clip(RoundedCornerShape(12.dp))
              .clickable {
                selectedAccuracy = if (badSelected) null else TripLocationAccuracy.INCORRECTO
              }
              .testTag("finish_rate_bad"),
          ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
              Text(
                text = "👎 Muerta (+4m)",
                style = MaterialTheme.typography.labelMedium,
                color = if (badSelected) niviColors.redOnCard else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
              )
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onConfirm(
            if (isModified) selectedGross else null,
            if (isModified) selectedReason else null,
            selectedAccuracy,
          )
        },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
          .height(54.dp)
          .testTag("confirm_finish_trip_button"),
        colors = ButtonDefaults.buttonColors(
          containerColor = niviColors.greenAccent,
          contentColor = contrastOnBright,
        ),
      ) {
        Text("🟢 CONFIRMAR ${NiviFormatters.formatCurrency(selectedGross)}")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.height(48.dp),
      ) { Text("Volver") }
    },
  )
}

@Composable
private fun StageComparisonRow(
  title: String,
  estText: String,
  countdownText: String,
  isActive: Boolean,
  accent: Color,
  tag: String,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = if (isActive) accent.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant,
    border = if (isActive) BorderStroke(1.dp, accent.copy(alpha = 0.7f)) else null,
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          color = if (isActive) accent else MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = estText,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Text(
        text = countdownText,
        style = MaterialTheme.typography.labelMedium,
        color = if (isActive) accent else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag(tag),
      )
    }
  }
}
