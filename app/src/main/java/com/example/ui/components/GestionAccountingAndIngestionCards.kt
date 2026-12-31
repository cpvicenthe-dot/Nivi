package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.PlaylistAddCheck
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.TripRecordEntity
import com.example.domain.CalibratedDeadTimeCell
import com.example.domain.CertaintyTag
import com.example.domain.CommitmentFrequency
import com.example.domain.DeadTimeClassification
import com.example.domain.ExtraIncomeRecord
import com.example.domain.ExtraIncomeType
import com.example.domain.FinancialCommitment
import com.example.domain.IngestionSummary
import com.example.domain.TripCompletionStatus
import com.example.engine.TariffClockAndSurveillanceEngine
import com.example.ui.theme.LocalNiviColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DualAccountingExtendedCard(
  todayTrips: List<TripRecordEntity>,
  extraIncomes: List<ExtraIncomeRecord>,
  commitments: List<FinancialCommitment>,
  onAddExtraIncome: (String, Double, ExtraIncomeType) -> Unit,
  onDeleteExtraIncome: (String) -> Unit,
  onAddCommitment: (String, Double, CommitmentFrequency, String) -> Unit,
  onToggleCommitmentPaid: (String) -> Unit,
  onDeleteCommitment: (String) -> Unit,
  onExportCsvClick: () -> Unit,
) {
  val niviColors = LocalNiviColors.current
  val contrastOnBright = if (niviColors.isDark) Color(0xFF0A1014) else Color.White
  var showIncomeDialog by remember { mutableStateOf(false) }
  var showCommitmentDialog by remember { mutableStateOf(false) }

  val tripNetToday = remember(todayTrips) {
    todayTrips.filter { it.tripStatus == TripCompletionStatus.COMPLETADO.name }.sumOf { it.netLiquid }
  }
  val rewardsTotal = remember(extraIncomes) {
    extraIncomes.filter { it.type == ExtraIncomeType.RECOMPENSA }.sumOf { it.amountMxn }
  }
  val externalTotal = remember(extraIncomes) {
    extraIncomes.filter { it.type == ExtraIncomeType.EXTERNO }.sumOf { it.amountMxn }
  }
  val expensesTotal = remember(extraIncomes) {
    extraIncomes.filter { it.type.isExpense }.sumOf { it.amountMxn }
  }
  val consolidatedNet = tripNetToday + rewardsTotal + externalTotal - expensesTotal
  val pendingCommitments = remember(commitments) {
    commitments.filter { !it.isPaid }.sumOf { it.amountMxn }
  }
  val paidCommitments = remember(commitments) {
    commitments.filter { it.isPaid }.sumOf { it.amountMxn }
  }
  val sortedCommitments = remember(commitments) {
    commitments.sortedWith(compareBy<FinancialCommitment> { it.isPaid }.thenBy { it.dueDateKey })
  }

  Card(
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.5.dp, niviColors.cardBorder),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("dual_accounting_extended_card"),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("💰 RECOMPENSAS, GASTOS Y COMPROMISOS", style = MaterialTheme.typography.titleSmall)
        OutlinedButton(
          onClick = onExportCsvClick,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .height(48.dp)
            .testTag("export_csv_button"),
          contentPadding = PaddingValues(horizontal = 10.dp),
        ) {
          Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("📤 Exportar .CSV", style = MaterialTheme.typography.labelSmall)
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Surface(
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(12.dp),
          color = niviColors.greenCardBg,
          border = BorderStroke(1.dp, niviColors.greenAccent.copy(alpha = 0.65f)),
        ) {
          Column(modifier = Modifier.padding(8.dp)) {
            Text("🎁 BONOS 100%", style = MaterialTheme.typography.labelSmall, color = niviColors.greenOnCard, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(NiviFormatters.formatCurrencyDecimal(rewardsTotal), style = MaterialTheme.typography.titleSmall, color = niviColors.greenOnCard)
          }
        }
        Surface(
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(12.dp),
          color = niviColors.blueCardBg,
          border = BorderStroke(1.dp, niviColors.cyanAccent.copy(alpha = 0.65f)),
        ) {
          Column(modifier = Modifier.padding(8.dp)) {
            Text("💵 EXTERNOS", style = MaterialTheme.typography.labelSmall, color = niviColors.blueOnCard, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(NiviFormatters.formatCurrencyDecimal(externalTotal), style = MaterialTheme.typography.titleSmall, color = niviColors.blueOnCard)
          }
        }
        Surface(
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(12.dp),
          color = niviColors.redCardBg,
          border = BorderStroke(1.dp, niviColors.redAccent.copy(alpha = 0.65f)),
        ) {
          Column(modifier = Modifier.padding(8.dp)) {
            Text("⛽ GASTOS", style = MaterialTheme.typography.labelSmall, color = niviColors.redOnCard, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("-${NiviFormatters.formatCurrencyDecimal(expensesTotal)}", style = MaterialTheme.typography.titleSmall, color = niviColors.redOnCard)
          }
        }
      }

      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = niviColors.greenCardBg,
        border = BorderStroke(1.5.dp, niviColors.greenAccent),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            "💰 TOTAL REAL CONSOLIDADO",
            style = MaterialTheme.typography.labelMedium,
            color = niviColors.greenOnCard,
          )
          Text(
            NiviFormatters.formatCurrencyDecimal(consolidatedNet),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = niviColors.greenOnCard,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = { showIncomeDialog = true },
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .weight(1f)
            .height(54.dp)
            .testTag("add_extra_income_button"),
          colors = ButtonDefaults.buttonColors(
            containerColor = niviColors.cyanAccent,
            contentColor = contrastOnBright,
          ),
          contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
          Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("➕ Extra / Gasolina", style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
        OutlinedButton(
          onClick = { showCommitmentDialog = true },
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.5.dp, niviColors.cardBorder),
          modifier = Modifier
            .weight(1f)
            .height(54.dp)
            .testTag("add_commitment_button"),
          contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
          Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("📅 Compromiso", style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
      }

      if (extraIncomes.isNotEmpty()) {
        HorizontalDivider(color = niviColors.cardBorder)
        Text("MOVIMIENTOS (BONOS, EXTRAS Y GASTOS)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        extraIncomes.take(6).forEach { inc ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(inc.title, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
              Text("${inc.type.label} · ${inc.dateKey}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = if (inc.type.isExpense) {
                  "-${NiviFormatters.formatCurrencyDecimal(inc.amountMxn)}"
                } else {
                  "+${NiviFormatters.formatCurrencyDecimal(inc.amountMxn)}"
                },
                style = MaterialTheme.typography.labelLarge,
                color = if (inc.type.isExpense) niviColors.redAccent else niviColors.greenAccent,
              )
              IconButton(onClick = { onDeleteExtraIncome(inc.id) }) {
                Icon(Icons.Default.Delete, contentDescription = "Eliminar movimiento", tint = niviColors.redAccent, modifier = Modifier.size(18.dp))
              }
            }
          }
        }
      }

      HorizontalDivider(color = niviColors.cardBorder)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("COMPROMISOS (${commitments.size})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
          text = "Pend: ${NiviFormatters.formatCurrency(pendingCommitments)} · Pag: ${NiviFormatters.formatCurrency(paidCommitments)}",
          style = MaterialTheme.typography.labelSmall,
          color = if (pendingCommitments > 0.0) niviColors.amberAccent else niviColors.greenAccent,
        )
      }

      if (commitments.isEmpty()) {
        Text(
          text = "Sin compromisos registrados (renta, gasolina, cuenta semanal o único).",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        sortedCommitments.forEach { c ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("commitment_row_${c.id}"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .clickable { onToggleCommitmentPaid(c.id) }
                .padding(vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = if (c.isPaid) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                contentDescription = if (c.isPaid) "Marcar pendiente" else "Marcar pagado",
                tint = if (c.isPaid) niviColors.greenAccent else niviColors.amberAccent,
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = c.title,
                  style = MaterialTheme.typography.bodySmall.copy(
                    textDecoration = if (c.isPaid) TextDecoration.LineThrough else TextDecoration.None,
                  ),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${c.frequency.label} · Vence ${c.dueDateKey}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = NiviFormatters.formatCurrencyDecimal(c.amountMxn),
                style = MaterialTheme.typography.labelLarge,
                color = if (c.isPaid) niviColors.greenAccent else niviColors.amberAccent,
              )
              IconButton(onClick = { onDeleteCommitment(c.id) }) {
                Icon(Icons.Default.Delete, contentDescription = "Eliminar compromiso", tint = niviColors.redAccent, modifier = Modifier.size(18.dp))
              }
            }
          }
        }
      }
    }
  }

  if (showIncomeDialog) {
    AddExtraIncomeDialog(
      onDismiss = { showIncomeDialog = false },
      onSave = { title, amount, type ->
        onAddExtraIncome(title, amount, type)
        showIncomeDialog = false
      },
    )
  }

  if (showCommitmentDialog) {
    AddCommitmentDialog(
      onDismiss = { showCommitmentDialog = false },
      onSave = { title, amount, freq, dueDate ->
        onAddCommitment(title, amount, freq, dueDate)
        showCommitmentDialog = false
      },
    )
  }
}

@Composable
private fun AddExtraIncomeDialog(
  onDismiss: () -> Unit,
  onSave: (String, Double, ExtraIncomeType) -> Unit,
) {
  val niviColors = LocalNiviColors.current
  var title by remember { mutableStateOf("") }
  var amountText by remember { mutableStateOf("") }
  var selectedType by remember { mutableStateOf(ExtraIncomeType.RECOMPENSA) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Registrar Bono, Extra o Gasto") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
          ExtraIncomeType.entries.forEach { t ->
            val selected = selectedType == t
            val borderClr = if (t.isExpense) niviColors.redAccent else niviColors.cyanAccent
            val bgClr = if (t.isExpense) niviColors.redCardBg else niviColors.blueCardBg
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = if (selected) bgClr else MaterialTheme.colorScheme.surfaceVariant,
              border = BorderStroke(1.dp, if (selected) borderClr else niviColors.cardBorder),
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .clickable { selectedType = t },
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
                Text(t.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
          }
        }
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text(if (selectedType.isExpense) "Concepto (ej. Gasolina Magna)" else "Concepto (ej. Bono Meta DiDi)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("extra_income_title_input"),
        )
        OutlinedTextField(
          value = amountText,
          onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
          label = { Text(if (selectedType.isExpense) "Gasto MXN (se resta)" else "Monto MXN (100% neto)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("extra_income_amount_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val amt = amountText.toDoubleOrNull() ?: return@Button
          if (amt > 0.0) onSave(title, amt, selectedType)
        },
        modifier = Modifier.testTag("save_extra_income_button"),
      ) { Text("Guardar") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancelar") }
    },
  )
}

@Composable
private fun AddCommitmentDialog(
  onDismiss: () -> Unit,
  onSave: (String, Double, CommitmentFrequency, String) -> Unit,
) {
  val niviColors = LocalNiviColors.current
  val defaultDate = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
  var title by remember { mutableStateOf("") }
  var amountText by remember { mutableStateOf("") }
  var dueDate by remember { mutableStateOf(defaultDate) }
  var freq by remember { mutableStateOf(CommitmentFrequency.SEMANAL) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Nuevo Compromiso") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
          CommitmentFrequency.entries.forEach { f ->
            val selected = freq == f
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = if (selected) niviColors.amberAccent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
              border = BorderStroke(1.dp, if (selected) niviColors.amberAccent else niviColors.cardBorder),
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .clickable { freq = f },
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
                Text(f.label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
              }
            }
          }
        }
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("Concepto (ej. Cuenta vehículo)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("commitment_title_input"),
        )
        OutlinedTextField(
          value = amountText,
          onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
          label = { Text("Monto MXN") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("commitment_amount_input"),
        )
        OutlinedTextField(
          value = dueDate,
          onValueChange = { dueDate = it },
          label = { Text("Vence (yyyy-MM-dd)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("commitment_date_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val amt = amountText.toDoubleOrNull() ?: return@Button
          if (amt > 0.0) onSave(title, amt, freq, dueDate)
        },
        modifier = Modifier.testTag("save_commitment_button"),
      ) { Text("Guardar") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancelar") }
    },
  )
}

@Composable
fun UniversalIngestionAndDeadTimeCard(
  calibratedDeadTimeMemory: List<CalibratedDeadTimeCell>,
  lastIngestionSummary: IngestionSummary?,
  onImportFileClick: () -> Unit,
  onProcessRawText: (String) -> Unit,
  onExportJsonBackupClick: () -> Unit,
) {
  val niviColors = LocalNiviColors.current
  val contrastOnBright = if (niviColors.isDark) Color(0xFF0A1014) else Color.White
  var rawText by remember { mutableStateOf("") }
  var selectedBlockFilter by remember { mutableStateOf<String?>(null) }

  val filteredCells = remember(calibratedDeadTimeMemory, selectedBlockFilter) {
    if (selectedBlockFilter == null) calibratedDeadTimeMemory
    else calibratedDeadTimeMemory.filter { it.blockId == selectedBlockFilter }
  }

  Card(
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, niviColors.cyanAccent.copy(alpha = 0.65f)),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("universal_ingestion_card"),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text("🧠 INGESTIÓN UNIVERSAL Y TIEMPO MUERTO", style = MaterialTheme.typography.titleSmall)
      Text(
        text = "100% táctil y sin permisos invasivos: importa historial .CSV / .JSON o pega texto copiado de DiDi para recalibrar tiempos muertos reales.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = onImportFileClick,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .weight(1f)
            .height(54.dp)
            .testTag("import_history_file_button"),
          colors = ButtonDefaults.buttonColors(
            containerColor = niviColors.cyanAccent,
            contentColor = contrastOnBright,
          ),
          contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
          Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("📂 Importar .CSV/.JSON", style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
        OutlinedButton(
          onClick = onExportJsonBackupClick,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.5.dp, niviColors.cardBorder),
          modifier = Modifier
            .weight(1f)
            .height(54.dp)
            .testTag("export_json_backup_button"),
          contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
          Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("💾 Respaldar .JSON", style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
      }

      OutlinedTextField(
        value = rawText,
        onValueChange = { rawText = it },
        label = { Text("📋 Pegar Historial Crudo de DiDi") },
        placeholder = { Text("Ej. Viaje completado 08:15 · Casco de San Juan 56600 · $68.00 · Pon tu Precio · 12 min") },
        minLines = 3,
        maxLines = 5,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("raw_didi_text_input"),
      )

      Button(
        onClick = {
          val textToProcess = rawText.trim()
          if (textToProcess.isNotEmpty()) {
            onProcessRawText(textToProcess)
            rawText = ""
          }
        },
        enabled = rawText.isNotBlank(),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
          .fillMaxWidth()
          .height(54.dp)
          .testTag("process_raw_didi_button"),
        colors = ButtonDefaults.buttonColors(
          containerColor = niviColors.greenAccent,
          contentColor = contrastOnBright,
        ),
      ) {
        Icon(Icons.Default.PlaylistAddCheck, contentDescription = null)
        Spacer(Modifier.width(6.dp))
        Text("⚡ Procesar Texto y Recalibrar", style = MaterialTheme.typography.labelLarge)
      }

      lastIngestionSummary?.let { summary ->
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = niviColors.greenAccent.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, niviColors.greenAccent.copy(alpha = 0.55f)),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("ingestion_summary_banner"),
        ) {
          Text(
            text = "${summary.sourceLabel}: ${summary.importedCount} importados · ${summary.skippedDuplicates} duplicados omitidos · ${summary.calibratedCellsCount} celdas en memoria",
            style = MaterialTheme.typography.labelSmall,
            color = niviColors.greenAccent,
            modifier = Modifier.padding(10.dp),
          )
        }
      }

      HorizontalDivider(color = niviColors.cardBorder)

      Text(
        text = "🧠 NIVI_MEMORIA_CALIBRADA (${calibratedDeadTimeMemory.size} zonas/bloques)",
        style = MaterialTheme.typography.labelMedium,
        color = niviColors.cyanAccent,
      )

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        FilterPillChip(
          label = "Todos",
          selected = selectedBlockFilter == null,
          onClick = { selectedBlockFilter = null },
        )
        TariffClockAndSurveillanceEngine.timeBlocks.forEach { blk ->
          FilterPillChip(
            label = blk.name.substringBefore(" /").trim(),
            selected = selectedBlockFilter == blk.id,
            onClick = { selectedBlockFilter = blk.id },
          )
        }
      }

      if (filteredCells.isEmpty()) {
        Text(
          text = "Aún no hay suficientes pares consecutivos (< 45 min) calibrados. Importa tu .CSV o registra viajes para activar el aprendizaje de tiempo muerto.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        filteredCells.forEach { cell ->
          val (clsColor, clsBg, clsOnBg) = when (cell.classification) {
            DeadTimeClassification.REBOTE_RAPIDO -> Triple(niviColors.greenAccent, niviColors.greenCardBg, niviColors.greenOnCard)
            DeadTimeClassification.ESPERA_MODERADA -> Triple(niviColors.amberAccent, niviColors.amberCardBg, niviColors.amberOnCard)
            DeadTimeClassification.ZONA_FRIA_CRITICA -> Triple(niviColors.redAccent, niviColors.redCardBg, niviColors.redOnCard)
          }
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = clsBg,
            border = BorderStroke(1.5.dp, clsColor),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("calibrated_cell_${cell.zoneKey}"),
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = cell.zoneDisplayName,
                  style = MaterialTheme.typography.titleSmall,
                  color = clsOnBg,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${cell.blockName} · ${cell.sampleCount} m. · ${cell.certaintyTag.badge}",
                  style = MaterialTheme.typography.labelSmall,
                  color = clsOnBg.copy(alpha = 0.85f),
                )
                if (cell.incorrectCount > 0) {
                  Text(
                    text = "Incluye ${cell.incorrectCount} reporte(s) Incorrecto (+4m pen.)",
                    style = MaterialTheme.typography.labelSmall,
                    color = clsOnBg,
                  )
                }
              }
              Column(horizontalAlignment = Alignment.End) {
                Text(
                  text = "${"%.1f".format(Locale.US, cell.avgDeadTimeMin)} min",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  color = clsOnBg,
                )
                val clsEmoji = when (cell.classification) {
                  DeadTimeClassification.REBOTE_RAPIDO -> "🟢"
                  DeadTimeClassification.ESPERA_MODERADA -> "🟠"
                  DeadTimeClassification.ZONA_FRIA_CRITICA -> "🔴"
                }
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                  border = BorderStroke(1.dp, clsColor.copy(alpha = 0.55f)),
                ) {
                  Text(
                    text = "$clsEmoji ${cell.classification.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = clsOnBg,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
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
private fun FilterPillChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
) {
  val niviColors = LocalNiviColors.current
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = if (selected) niviColors.cyanAccent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(1.dp, if (selected) niviColors.cyanAccent else niviColors.cardBorder),
    modifier = Modifier
      .minimumInteractiveComponentSize()
      .height(40.dp)
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick),
  ) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = if (selected) niviColors.cyanAccent else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
      )
    }
  }
}
