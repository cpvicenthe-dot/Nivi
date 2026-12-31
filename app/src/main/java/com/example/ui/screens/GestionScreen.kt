package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Warning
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
import com.example.data.local.DailyArchiveEntity
import com.example.data.local.OfferRecordEntity
import com.example.data.local.ShiftLogEntity
import com.example.data.local.TerritorialCellEntity
import com.example.data.local.TripRecordEntity
import com.example.domain.CALIBRACION_HISTORICA_VICENTE
import com.example.domain.CalibratedDeadTimeCell
import com.example.domain.CertaintyTag
import com.example.domain.CommitmentFrequency
import com.example.domain.ExtraIncomeRecord
import com.example.domain.ExtraIncomeType
import com.example.domain.FinancialCommitment
import com.example.domain.IngestionSummary
import com.example.domain.PaymentMethod
import com.example.domain.TimeBlock
import com.example.domain.TimeCalibrationSnapshot
import com.example.domain.TripCompletionStatus
import com.example.domain.TripLocationAccuracy
import com.example.ui.components.DualAccountingExtendedCard
import com.example.ui.components.NiviFormatters
import com.example.ui.components.UniversalIngestionAndDeadTimeCard
import com.example.ui.theme.LocalNiviColors
import kotlin.math.roundToInt

private enum class GestionSection(val label: String) {
  CONTABILIDAD("💰 Contab."),
  VIAJES("🚗 Viajes"),
  OFERTAS("⚡ Solicitudes"),
  TERRITORIO("🧠 Territorio"),
}

@Composable
fun GestionScreen(
  currentBlock: TimeBlock,
  todayTrips: List<TripRecordEntity>,
  todayOffers: List<OfferRecordEntity>,
  recentTrips: List<TripRecordEntity>,
  recentOffers: List<OfferRecordEntity>,
  shiftLogs: List<ShiftLogEntity>,
  territorialCells: List<TerritorialCellEntity>,
  dailyArchives: List<DailyArchiveEntity>,
  onRateTripLocation: (Long, String, TripLocationAccuracy) -> Unit,
  onClearCurrentShift: () -> Unit,
  onClearAllHistory: () -> Unit,
  modifier: Modifier = Modifier,
  timeCalibration: TimeCalibrationSnapshot = TimeCalibrationSnapshot(),
  calibratedDeadTimeMemory: List<CalibratedDeadTimeCell> = emptyList(),
  extraIncomes: List<ExtraIncomeRecord> = emptyList(),
  commitments: List<FinancialCommitment> = emptyList(),
  lastIngestionSummary: IngestionSummary? = null,
  onImportFileClick: () -> Unit = {},
  onProcessRawDidiText: (String) -> Unit = {},
  onExportCsvClick: () -> Unit = {},
  onExportJsonBackupClick: () -> Unit = {},
  onAddExtraIncome: (String, Double, ExtraIncomeType) -> Unit = { _, _, _ -> },
  onDeleteExtraIncome: (String) -> Unit = {},
  onAddCommitment: (String, Double, CommitmentFrequency, String) -> Unit = { _, _, _, _ -> },
  onToggleCommitmentPaid: (String) -> Unit = {},
  onDeleteCommitment: (String) -> Unit = {},
) {
  val niviColors = LocalNiviColors.current
  var activeSection by remember { mutableStateOf(GestionSection.CONTABILIDAD) }
  var wipeStep by remember { mutableStateOf(0) } // 0=closed, 1=first confirm, 2=second confirm
  var wipeAllHistoryChoice by remember { mutableStateOf(false) }

  Column(modifier = modifier.fillMaxSize()) {
    // Sub-navegación compacta
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      GestionSection.entries.forEach { sec ->
        val selected = activeSection == sec
        Surface(
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .height(42.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable { activeSection = sec }
            .testTag("gestion_tab_${sec.name.lowercase()}"),
          shape = RoundedCornerShape(14.dp),
          color = if (selected) niviColors.cyanAccent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, if (selected) niviColors.cyanAccent else niviColors.cardBorder),
        ) {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
            Text(
              text = sec.label,
              style = MaterialTheme.typography.labelSmall,
              color = if (selected) niviColors.cyanAccent else MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }

    LazyColumn(
      modifier = Modifier
        .weight(1f)
        .testTag("gestion_list"),
      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      when (activeSection) {
        GestionSection.CONTABILIDAD -> {
          item {
            OperationalQualityCard(
              todayTrips = todayTrips,
              todayOffers = todayOffers,
            )
          }
          item {
            IsolatedAccountingCard(todayTrips = todayTrips)
          }
          item {
            DualAccountingExtendedCard(
              todayTrips = todayTrips,
              extraIncomes = extraIncomes,
              commitments = commitments,
              onAddExtraIncome = onAddExtraIncome,
              onDeleteExtraIncome = onDeleteExtraIncome,
              onAddCommitment = onAddCommitment,
              onToggleCommitmentPaid = onToggleCommitmentPaid,
              onDeleteCommitment = onDeleteCommitment,
              onExportCsvClick = onExportCsvClick,
            )
          }
          if (dailyArchives.isNotEmpty()) {
            item {
              Text(
                text = "CIERRES AUTOMÁTICOS 00:00 HRS",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 4.dp),
              )
            }
            items(dailyArchives, key = { it.dateKey }) { archive ->
              Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, niviColors.cardBorder),
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column {
                    Text(archive.dateKey, style = MaterialTheme.typography.titleSmall)
                    val cancelPart = if (archive.tripsCancelled > 0) " · ${archive.tripsCancelled} canc." else ""
                    Text(
                      "${archive.totalTrips} viajes$cancelPart · ${NiviFormatters.formatDurationHms(archive.connectedMs)}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Column(horizontalAlignment = Alignment.End) {
                    Text(
                      NiviFormatters.formatCurrency(archive.netLiquidTotal),
                      style = MaterialTheme.typography.titleMedium,
                      color = if (archive.goalReached) niviColors.greenAccent else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      "${NiviFormatters.formatCurrency(archive.effectiveHourlyRate)}/h",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }
          item {
            Spacer(Modifier.height(4.dp))
            OutlinedButton(
              onClick = {
                wipeAllHistoryChoice = false
                wipeStep = 1
              },
              modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("wipe_data_button"),
              border = BorderStroke(1.5.dp, niviColors.redAccent),
            ) {
              Icon(Icons.Default.DeleteForever, contentDescription = null, tint = niviColors.redAccent)
              Spacer(Modifier.width(6.dp))
              Text(
                "🗑️ BORRAR JORNADA / LIMPIAR DATOS",
                color = niviColors.redAccent,
                style = MaterialTheme.typography.labelLarge,
              )
            }
          }
        }

        GestionSection.VIAJES -> {
          if (recentTrips.isEmpty()) {
            item { EmptyStateNote("Aún no hay viajes terminados registrados.") }
          } else {
            items(recentTrips, key = { it.id }) { trip ->
              TripHistoryCard(trip = trip, onRate = onRateTripLocation)
            }
          }
        }

        GestionSection.OFERTAS -> {
          if (recentOffers.isEmpty()) {
            item { EmptyStateNote("Aún no hay solicitudes evaluadas.") }
          } else {
            items(recentOffers, key = { it.id }) { offer ->
              OfferHistoryCard(offer = offer)
            }
          }
        }

        GestionSection.TERRITORIO -> {
          item {
            HistoricalTimeCalibrationCard(calibration = timeCalibration)
          }
          item {
            CalibratedMemoryCard(currentBlock = currentBlock)
          }
          item {
            UniversalIngestionAndDeadTimeCard(
              calibratedDeadTimeMemory = calibratedDeadTimeMemory,
              lastIngestionSummary = lastIngestionSummary,
              onImportFileClick = onImportFileClick,
              onProcessRawText = onProcessRawDidiText,
              onExportJsonBackupClick = onExportJsonBackupClick,
            )
          }
          item {
            Text("📍 APRENDIZAJE TERRITORIAL (CHALCO / VALLE / IXTAPALUCA)", style = MaterialTheme.typography.titleSmall)
          }
          items(territorialCells, key = { it.cellId }) { cell ->
            TerritorialCellCard(cell = cell)
          }
          item {
            Text("⏱️ REGISTRO DE JORNADAS Y PAUSAS", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
          }
          if (shiftLogs.isEmpty()) {
            item { EmptyStateNote("Sin eventos de jornada registrados hoy.") }
          } else {
            items(shiftLogs, key = { it.id }) { log ->
              ShiftLogCard(log = log)
            }
          }
        }
      }
    }
  }

  // Doble confirmación para Borrar Jornada / Limpiar Datos
  if (wipeStep == 1) {
    AlertDialog(
      onDismissRequest = { wipeStep = 0 },
      icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = niviColors.amberAccent) },
      title = { Text("Paso 1 de 2: Limpiar Datos") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Elige qué deseas borrar del almacenamiento local:")
          Button(
            onClick = {
              wipeAllHistoryChoice = false
              wipeStep = 2
            },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = niviColors.amberAccent, contentColor = Color.Black),
          ) {
            Text("Borrar SOLO Jornada de Hoy")
          }
          OutlinedButton(
            onClick = {
              wipeAllHistoryChoice = true
              wipeStep = 2
            },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            border = BorderStroke(1.dp, niviColors.redAccent),
          ) {
            Text("Limpiar TODO el Historial Local", color = niviColors.redAccent)
          }
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(onClick = { wipeStep = 0 }) { Text("Cancelar") }
      },
    )
  } else if (wipeStep == 2) {
    AlertDialog(
      onDismissRequest = { wipeStep = 0 },
      icon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = niviColors.redAccent) },
      title = { Text("Paso 2 de 2: Confirmación Final") },
      text = {
        Text(
          if (wipeAllHistoryChoice) {
            "Esta acción eliminará permanentemente todos los viajes, solicitudes, turnos y cierres guardados en este dispositivo."
          } else {
            "Se reiniciarán en cero los viajes, solicitudes y cronómetros de la jornada actual."
          }
        )
      },
      confirmButton = {
        Button(
          onClick = {
            wipeStep = 0
            if (wipeAllHistoryChoice) onClearAllHistory() else onClearCurrentShift()
          },
          modifier = Modifier.testTag("confirm_wipe_final_button"),
          colors = ButtonDefaults.buttonColors(containerColor = niviColors.redAccent),
        ) {
          Text("CONFIRMAR BORRADO")
        }
      },
      dismissButton = {
        TextButton(onClick = { wipeStep = 0 }) { Text("Cancelar") }
      },
    )
  }
}

@Composable
private fun OperationalQualityCard(
  todayTrips: List<TripRecordEntity>,
  todayOffers: List<OfferRecordEntity>,
) {
  val niviColors = LocalNiviColors.current
  val countableOffers = remember(todayOffers) { todayOffers.filterNot { it.noResponsibility } }
  val acceptedCount = remember(countableOffers) {
    countableOffers.count { it.actionTaken == "ACEPTADA" || it.actionTaken == "EN_COLA" }
  }
  val taPercent = if (countableOffers.isNotEmpty()) (acceptedCount * 100.0 / countableOffers.size) else null

  val completedCount = remember(todayTrips) {
    todayTrips.count { it.tripStatus == TripCompletionStatus.COMPLETADO.name }
  }
  val cancelledWithRespCount = remember(todayTrips) {
    todayTrips.count { it.tripStatus == TripCompletionStatus.CANCELADO.name }
  }
  val cancelledNoRespCount = remember(todayTrips) {
    todayTrips.count { it.tripStatus == TripCompletionStatus.CANCELADO_SIN_RESP.name }
  }
  val tvfDenom = completedCount + cancelledWithRespCount
  val tvfPercent = if (tvfDenom > 0) (completedCount * 100.0 / tvfDenom) else null

  Card(
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, niviColors.cardBorder),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("operational_quality_card"),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("🛡️ CALIDAD OPERATIVA (HOY)", style = MaterialTheme.typography.titleSmall)
        Text(
          text = "Arranque ${completedCount.coerceAtMost(3)}/3 · $cancelledNoRespCount sin resp.",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Surface(
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
          Column(modifier = Modifier.padding(10.dp)) {
            Text("TA (ACEPTACIÓN)", style = MaterialTheme.typography.labelSmall, color = niviColors.cyanAccent)
            Text(
              text = taPercent?.let { "${it.roundToInt()}%" } ?: "—",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "$acceptedCount/${countableOffers.size} evaluadas",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Surface(
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
          val tvfColor = when {
            tvfPercent == null -> MaterialTheme.colorScheme.onSurface
            tvfPercent >= 95.0 -> niviColors.greenAccent
            tvfPercent >= 88.0 -> niviColors.amberAccent
            else -> niviColors.redAccent
          }
          Column(modifier = Modifier.padding(10.dp)) {
            Text("TVF (FINALIZACIÓN)", style = MaterialTheme.typography.labelSmall, color = tvfColor)
            Text(
              text = tvfPercent?.let { "${it.roundToInt()}%" } ?: "—",
              style = MaterialTheme.typography.titleMedium,
              color = tvfColor,
            )
            Text(
              text = "$completedCount fin · $cancelledWithRespCount canc.",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun IsolatedAccountingCard(todayTrips: List<TripRecordEntity>) {
  val niviColors = LocalNiviColors.current
  val completedTrips = remember(todayTrips) {
    todayTrips.filter { it.tripStatus == TripCompletionStatus.COMPLETADO.name }
  }
  val cashTrips = remember(completedTrips) { completedTrips.filter { it.paymentMethod == PaymentMethod.EFECTIVO.label } }
  val cardTrips = remember(completedTrips) { completedTrips.filter { it.paymentMethod == PaymentMethod.TARJETA.label } }

  val grossTotal = completedTrips.sumOf { it.grossShown }
  val ownRetentionTotal = completedTrips.sumOf { it.ownRetention }
  val crossTaxTotal = completedTrips.sumOf { it.crossTaxAdjustment }
  val netLiquidTotal = completedTrips.sumOf { it.netLiquid }

  Card(
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.5.dp, niviColors.cardBorder),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("💰 CONTABILIDAD DUAL AISLADA (HOY)", style = MaterialTheme.typography.titleSmall)

      AccountingRow("💵 Bruto Mostrado", NiviFormatters.formatCurrencyDecimal(grossTotal), MaterialTheme.colorScheme.onSurface)
      AccountingRow("🏛️ Retención Propia (-10.1% tarjeta)", "-${NiviFormatters.formatCurrencyDecimal(ownRetentionTotal)}", niviColors.redAccent)
      AccountingRow("⚖️ Ajuste Fiscal Cruzado", NiviFormatters.formatCurrencyDecimal(crossTaxTotal), niviColors.amberAccent)
      AccountingRow("🟢 Neto Líquido Real", NiviFormatters.formatCurrencyDecimal(netLiquidTotal), niviColors.greenAccent)

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(12.dp),
          color = niviColors.greenCardBg,
          border = BorderStroke(1.5.dp, niviColors.greenAccent),
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("💰 EFECTIVO (${cashTrips.size})", style = MaterialTheme.typography.labelSmall, color = niviColors.greenOnCard)
            Text(
              text = NiviFormatters.formatCurrency(cashTrips.sumOf { it.netLiquid }),
              style = MaterialTheme.typography.titleLarge,
              color = niviColors.greenOnCard,
            )
            Text("100% en mano", style = MaterialTheme.typography.labelSmall, color = niviColors.greenOnCard.copy(alpha = 0.85f))
          }
        }
        Surface(
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(12.dp),
          color = niviColors.amberCardBg,
          border = BorderStroke(1.5.dp, niviColors.amberAccent),
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("💳 TARJETA (${cardTrips.size})", style = MaterialTheme.typography.labelSmall, color = niviColors.amberOnCard)
            Text(
              text = NiviFormatters.formatCurrency(cardTrips.sumOf { it.netLiquid }),
              style = MaterialTheme.typography.titleLarge,
              color = niviColors.amberOnCard,
            )
            Text("Neto × 0.899", style = MaterialTheme.typography.labelSmall, color = niviColors.amberOnCard.copy(alpha = 0.85f))
          }
        }
      }
    }
  }
}

@Composable
private fun AccountingRow(label: String, value: String, valueColor: Color) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, style = MaterialTheme.typography.labelLarge, color = valueColor)
  }
}

@Composable
private fun TripHistoryCard(
  trip: TripRecordEntity,
  onRate: (Long, String, TripLocationAccuracy) -> Unit,
) {
  val niviColors = LocalNiviColors.current
  val isCancelled = trip.tripStatus != TripCompletionStatus.COMPLETADO.name
  val isNoResp = trip.tripStatus == TripCompletionStatus.CANCELADO_SIN_RESP.name

  Card(
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(
      width = 1.dp,
      color = when {
        isNoResp -> niviColors.amberAccent.copy(alpha = 0.6f)
        isCancelled -> niviColors.redAccent.copy(alpha = 0.6f)
        else -> niviColors.cardBorder
      },
    ),
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "${trip.modality} · ${trip.paymentMethod} (${trip.context})",
          style = MaterialTheme.typography.titleSmall,
        )
        if (isCancelled) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = (if (isNoResp) niviColors.amberAccent else niviColors.redAccent).copy(alpha = 0.16f),
          ) {
            Text(
              text = if (isNoResp) "SIN RESP." else "CANCELADO",
              style = MaterialTheme.typography.labelSmall,
              color = if (isNoResp) niviColors.amberAccent else niviColors.redAccent,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
        } else {
          Text(
            text = NiviFormatters.formatCurrency(trip.netLiquid),
            style = MaterialTheme.typography.titleMedium,
            color = niviColors.greenAccent,
          )
        }
      }
        Text(
          text = "📍 Zona: ${trip.destinationZoneName} · ${NiviFormatters.formatClockTime(trip.finishedAtMs)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = "⏱️ Total ${NiviFormatters.formatDurationHms(trip.totalServiceMs)} · Rec ${NiviFormatters.formatDurationHms(trip.actualPickupMs)} (est ${trip.estPickupMin.roundToInt()}m) · Esp ${NiviFormatters.formatDurationHms(trip.actualWaitMs)}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

      if (!isCancelled) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("📍 Ubicación:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          val isCorrect = trip.locationAccuracy == TripLocationAccuracy.CORRECTO.name
          val isIncorrect = trip.locationAccuracy == TripLocationAccuracy.INCORRECTO.name
          OutlinedButton(
            onClick = { onRate(trip.id, trip.destinationZoneId, TripLocationAccuracy.CORRECTO) },
            modifier = Modifier.height(48.dp),
            border = BorderStroke(1.dp, if (isCorrect) niviColors.greenAccent else niviColors.cardBorder),
          ) {
            Icon(Icons.Default.ThumbUp, contentDescription = "Ubicación correcta", tint = if (isCorrect) niviColors.greenAccent else MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(4.dp))
            Text("👍 Correcto", style = MaterialTheme.typography.labelSmall)
          }
          OutlinedButton(
            onClick = { onRate(trip.id, trip.destinationZoneId, TripLocationAccuracy.INCORRECTO) },
            modifier = Modifier.height(48.dp),
            border = BorderStroke(1.dp, if (isIncorrect) niviColors.redAccent else niviColors.cardBorder),
          ) {
            Icon(Icons.Default.ThumbDown, contentDescription = "Ubicación incorrecta", tint = if (isIncorrect) niviColors.redAccent else MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(4.dp))
            Text("👎 Incorrecto", style = MaterialTheme.typography.labelSmall)
          }
        }
      }
    }
  }
}

@Composable
private fun OfferHistoryCard(offer: OfferRecordEntity) {
  val niviColors = LocalNiviColors.current
  val badgeColor = when (offer.verdict) {
    "ACEPTA" -> niviColors.greenAccent
    "CONTRAOFERTA" -> niviColors.amberAccent
    else -> niviColors.redAccent
  }
  val verdictEmoji = when (offer.verdict) {
    "ACEPTA" -> "🟢"
    "CONTRAOFERTA" -> "🟠"
    else -> "🔴"
  }
  Card(
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, niviColors.cardBorder),
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "$verdictEmoji ${offer.actionTaken} · ${offer.modality} (${offer.paymentMethod})",
          style = MaterialTheme.typography.titleSmall,
          color = badgeColor,
        )
        Text(
          text = NiviFormatters.formatCurrency(offer.netEstimatedFare),
          style = MaterialTheme.typography.labelLarge,
        )
      }
      Text(
        text = "${offer.note} · ${offer.zoneName} ${if (offer.noResponsibility) "· SIN RESP." else ""}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun TerritorialCellCard(cell: TerritorialCellEntity) {
  val niviColors = LocalNiviColors.current
  val avgHourly = if (cell.accumulatedHours > 0.02) cell.accumulatedNetMxn / cell.accumulatedHours else 0.0
  Card(
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, niviColors.cardBorder),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(cell.name, style = MaterialTheme.typography.titleSmall)
        Text(
          text = "${cell.municipality} · ${cell.zoneType}${if (cell.learnedOutside) " (Aprendida)" else ""}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Column(horizontalAlignment = Alignment.End) {
        Text(
          text = "${cell.tripsCompleted} viajes",
          style = MaterialTheme.typography.labelMedium,
        )
        Text(
          text = "✓${cell.correctLocationVotes} / ✕${cell.incorrectLocationVotes} · ${NiviFormatters.formatCurrency(avgHourly)}/h",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun ShiftLogCard(log: ShiftLogEntity) {
  val niviColors = LocalNiviColors.current
  Card(
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, niviColors.cardBorder),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text("${log.eventType} · ${NiviFormatters.formatClockTime(log.timestampMs)}", style = MaterialTheme.typography.titleSmall)
        Text(log.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      Text(
        NiviFormatters.formatCurrency(log.netEarningsSnapshot),
        style = MaterialTheme.typography.labelLarge,
        color = niviColors.greenAccent,
      )
    }
  }
}

@Composable
private fun CalibratedMemoryCard(currentBlock: TimeBlock) {
  val niviColors = LocalNiviColors.current
  var expanded by remember { mutableStateOf(false) }
  val memory = CALIBRACION_HISTORICA_VICENTE

  Card(
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, niviColors.cyanAccent.copy(alpha = 0.7f)),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .minimumInteractiveComponentSize()
          .clickable { expanded = !expanded }
          .padding(horizontal = 12.dp, vertical = 10.dp)
          .testTag("calibrated_memory_toggle"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            Icons.Default.Psychology,
            contentDescription = null,
            tint = niviColors.cyanAccent,
          )
          Column {
            Text(
              text = "🧠 Memoria Base Calibrada (Triangulación y Horarios)",
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "${memory.triangulacionOperativa.size} triangulaciones · ${memory.puntosAncla.size} anclas · ${memory.corredoresPerifericos.size} corredores · ${memory.bloquesHorarios.size} bloques",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        Icon(
          imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
          contentDescription = if (expanded) "Contraer memoria calibrada" else "Expandir memoria calibrada",
          tint = niviColors.cyanAccent,
        )
      }

      AnimatedVisibility(visible = expanded) {
        Column(
          modifier = Modifier
            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
            .testTag("calibrated_memory_content"),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = memory.versionTag,
            style = MaterialTheme.typography.labelSmall,
            color = niviColors.cyanAccent,
          )

          // 0. Triangulación Operativa de Alta Rotación
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = "TRIANGULACIÓN OPERATIVA DE ALTA ROTACIÓN [4–6 MIN]",
                style = MaterialTheme.typography.labelSmall,
                color = niviColors.greenAccent,
              )
              memory.triangulacionOperativa.forEach { tri ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = "${tri.name} (${tri.cycleNote})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = tri.nodes.joinToString(" <-> "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Text(
                    text = "Anclas: ${tri.anchorHints.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = niviColors.cyanAccent,
                  )
                }
              }
            }
          }

          // 1. Nodos principales
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = "NÚCLEO DE MÁXIMA ROTACIÓN [RESPALDADA · 4-6 MIN]",
                style = MaterialTheme.typography.labelSmall,
                color = niviColors.greenAccent,
              )
              Text(
                text = memory.nucleoColonias.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }

          // 2. Puntos Ancla
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = "PUNTOS ANCLA DE ALTA DEMANDA",
                style = MaterialTheme.typography.labelSmall,
                color = niviColors.cyanAccent,
              )
              Text(
                text = memory.puntosAncla.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }

          // 3. Corredores Periféricos
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = "CORREDORES PERIFÉRICOS (MÁX 8 MIN -> RETORNO / FORÁNEA)",
                style = MaterialTheme.typography.labelSmall,
                color = niviColors.amberAccent,
              )
              memory.corredoresPerifericos.forEach { corr ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = corr.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = corr.places.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }

          // 4. Bloques Horarios Calibrados
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = "BLOQUES HORARIOS CALIBRADOS (AVISO -10 MIN)",
                style = MaterialTheme.typography.labelSmall,
                color = niviColors.cyanAccent,
              )
              memory.bloquesHorarios.forEach { blk ->
                val isCurrent = currentBlock.name.contains(blk.name.substringBefore(" /"), ignoreCase = true)
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = "${blk.window} · ${blk.name}",
                      style = MaterialTheme.typography.labelSmall,
                      color = if (isCurrent) niviColors.greenAccent else MaterialTheme.colorScheme.onSurface,
                    )
                    if (isCurrent) {
                      Text(
                        text = "ACTIVO",
                        style = MaterialTheme.typography.labelSmall,
                        color = niviColors.greenAccent,
                      )
                    }
                  }
                  Text(
                    text = blk.strategy,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun HistoricalTimeCalibrationCard(calibration: TimeCalibrationSnapshot) {
  val niviColors = LocalNiviColors.current
  val accent = when (calibration.certaintyTag) {
    CertaintyTag.RESPALDADA -> niviColors.greenAccent
    CertaintyTag.PREDICTIVA -> niviColors.cyanAccent
    CertaintyTag.INFO_INSUFICIENTE -> niviColors.amberAccent
  }
  val adjPercent = ((calibration.appliedFactor - 1.0) * 100.0).roundToInt()

  Card(
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("time_calibration_card"),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "🧠 APRENDIZAJE ESTIMADO VS. REAL",
          style = MaterialTheme.typography.titleSmall,
        )
        Text(
          text = calibration.certaintyTag.badge,
          style = MaterialTheme.typography.labelSmall,
          color = accent,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "${calibration.scopeLabel} · ${calibration.totalCompletedSamples} viajes",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = if (adjPercent >= 4) "+$adjPercent% tráfico aplicado" else "Sin recargo (${"%.2f".format(calibration.rawRatio)}x)",
          style = MaterialTheme.typography.labelMedium,
          color = if (adjPercent >= 4) niviColors.amberAccent else niviColors.greenAccent,
        )
      }

      if (calibration.blockSummaries.isNotEmpty()) {
        calibration.blockSummaries.forEach { summary ->
          val diffPct = ((summary.ratio - 1.0) * 100.0).roundToInt()
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "${summary.blockName} (${summary.tripCount}v)",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "Est ${summary.avgEstimatedMin.roundToInt()}m -> Real ${summary.avgActualMin.roundToInt()}m (${if (diffPct >= 0) "+$diffPct%" else "$diffPct%"})",
              style = MaterialTheme.typography.labelSmall,
              color = if (diffPct >= 4) niviColors.amberAccent else niviColors.greenAccent,
            )
          }
        }
      } else {
        Text(
          text = "Completa 3 viajes para calibrar el tráfico real por horario y zona sin alterar registros originales.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun EmptyStateNote(text: String) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
      Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}
