package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.ChalcoGeography
import com.example.domain.DeadTimeClassification
import com.example.domain.DestinationRadarInsight
import com.example.domain.Modality
import com.example.domain.OfferDraft
import com.example.domain.OfferEvaluation
import com.example.domain.OfferVerdict
import com.example.domain.PaymentMethod
import com.example.domain.QuickDestinationTarget
import com.example.domain.TariffContext
import com.example.domain.TripStage
import com.example.ui.NiviMainUiState
import com.example.ui.components.NiviFormatters
import com.example.ui.theme.LocalNiviColors
import kotlin.math.roundToInt

@Composable
fun OfertasScreen(
  state: NiviMainUiState,
  onSelectModality: (Modality) -> Unit,
  onSelectPayment: (PaymentMethod) -> Unit,
  onSelectDestinationTarget: (QuickDestinationTarget) -> Unit,
  onSelectField: (Int) -> Unit,
  onDigit: (String) -> Unit,
  onBackspace: () -> Unit,
  onEvaluateAction: () -> Unit,
  onStartTripFromEval: () -> Unit,
  onClearDraft: () -> Unit,
  onRejectOffer: () -> Unit,
  onEditOffer: () -> Unit,
  modifier: Modifier = Modifier,
  onAdjustAcceptedFare: (Double) -> Unit = {},
  onSetAcceptedFare: (String?) -> Unit = {},
  onSelectRadarZone: (String?) -> Unit = {},
) {
  val niviColors = LocalNiviColors.current
  val draft = state.offerDraft
  val evaluation = state.currentEvaluation
  val contrastOnBright = if (niviColors.isDark) Color(0xFF0A1014) else Color.White

  val peripheralBorderColor = when (evaluation?.verdict) {
    OfferVerdict.VERDE -> niviColors.greenAccent
    OfferVerdict.AMBAR -> niviColors.amberAccent
    OfferVerdict.ROJO -> niviColors.redAccent
    null -> niviColors.cardBorder
  }
  val peripheralBorderWidth = if (evaluation != null) 4.dp else 1.5.dp

  val quickModalities = listOf(Modality.EXPRESS, Modality.PON_TU_PRECIO)

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val needsCompactScroll = maxHeight < 500.dp
    val compactHeight = maxHeight < 540.dp
    val ultraCompact = maxHeight < 450.dp
    val keyHeight = when {
      ultraCompact -> 48.dp
      compactHeight -> 50.dp
      else -> 56.dp
    }
    val rowGap = if (ultraCompact) 4.dp else 7.dp
    val chipHeight = 48.dp

    Surface(
      shape = RoundedCornerShape(18.dp),
      color = MaterialTheme.colorScheme.background,
      border = BorderStroke(peripheralBorderWidth, peripheralBorderColor),
      modifier = Modifier
        .fillMaxSize()
        .padding(4.dp)
        .testTag("ofertas_hud_frame"),
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .then(if (needsCompactScroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
          .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(rowGap),
      ) {
        // Banda táctica superior de 1 línea: Bloque + Radar Destino / Encadenado
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val activeTrip = state.activeTrip
          val statusPillText = if (activeTrip != null && activeTrip.stage == TripStage.EN_VIAJE) {
            "🔵 ENCADENADO (-7m)"
          } else {
            val ctxShort = when (draft.context) {
              TariffContext.BASE -> "BASE $3.33/m"
              TariffContext.DINAMICA -> "PICO $5.00/m"
              TariffContext.SUPER -> "SÚPER $5.83/m"
              TariffContext.FORANEA -> "FORÁNEA +50%"
            }
            "⚡ $ctxShort"
          }
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = niviColors.blueCardBg,
            border = BorderStroke(1.dp, niviColors.cyanAccent.copy(alpha = 0.65f)),
            modifier = Modifier
              .weight(1f)
              .testTag("auto_context_indicator"),
          ) {
            Text(
              text = statusPillText,
              style = MaterialTheme.typography.labelSmall,
              color = niviColors.blueOnCard,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            )
          }

          state.destinationRadar?.let { radar ->
            CompactRadarChip(
              radar = radar,
              currentGpsZoneName = state.geoMatch.cell.name,
              onSelectRadarZone = onSelectRadarZone,
              modifier = Modifier.weight(1f),
            )
          }
        }

        // Control 2: Switch de Pago ([ EFECTIVO ] / [ TARJETA +25% ])
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          PaymentMethod.entries.forEach { pm ->
            val selected = draft.paymentMethod == pm
            val isCard = pm == PaymentMethod.TARJETA
            TacticalSwitchButton(
              label = if (isCard) "💳 TARJETA +25%" else "💵 EFECTIVO",
              selected = selected,
              selectedBorder = if (isCard) niviColors.amberAccent else niviColors.greenAccent,
              selectedBg = if (isCard) niviColors.amberCardBg else niviColors.greenCardBg,
              selectedInk = if (isCard) niviColors.amberOnCard else niviColors.greenOnCard,
              height = chipHeight,
              onClick = { onSelectPayment(pm) },
              modifier = Modifier
                .weight(1f)
                .testTag("payment_${pm.name.lowercase()}"),
            )
          }
        }

        // Control 3: Switch de Modalidad ([ EXPRESS ] / [ PON TU PRECIO ])
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          quickModalities.forEach { mod ->
            val selected = draft.modality == mod
            val modLabel = if (mod == Modality.EXPRESS) "⚡ EXPRESS" else "🎯 PON TU PRECIO"
            TacticalSwitchButton(
              label = modLabel,
              selected = selected,
              selectedBorder = niviColors.cyanAccent,
              selectedBg = niviColors.blueCardBg,
              selectedInk = niviColors.blueOnCard,
              height = chipHeight,
              onClick = { onSelectModality(mod) },
              modifier = Modifier
                .weight(1f)
                .testTag("modality_${mod.name.lowercase()}"),
            )
          }
        }

        // Control 4: Selector Rápido de Destino ([ NÚCLEO ] / [ PERIFERIA ] / [ CDMX ])
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("destination_target_row"),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          QuickDestinationTarget.entries.forEach { target ->
            val selected = draft.destinationTarget == target
            val (accent, bg, ink, iconEmoji) = when (target) {
              QuickDestinationTarget.NUCLEO -> Quadruple(niviColors.greenAccent, niviColors.greenCardBg, niviColors.greenOnCard, "🟢")
              QuickDestinationTarget.PERIFERIA -> Quadruple(niviColors.amberAccent, niviColors.amberCardBg, niviColors.amberOnCard, "🟠")
              QuickDestinationTarget.CDMX -> Quadruple(niviColors.redAccent, niviColors.redCardBg, niviColors.redOnCard, "🔴")
            }
            TacticalSwitchButton(
              label = "$iconEmoji ${target.label.uppercase()}",
              selected = selected,
              selectedBorder = accent,
              selectedBg = bg,
              selectedInk = ink,
              height = chipHeight,
              onClick = { onSelectDestinationTarget(target) },
              modifier = Modifier
                .weight(1f)
                .testTag("dest_${target.name.lowercase()}"),
            )
          }
        }

        if (evaluation != null) {
          // Tarjeta de Resultado Rápido + Control 5 morph a [ 🚀 INICIAR VIAJE ]
          Box(
            modifier = if (needsCompactScroll) Modifier.fillMaxWidth() else Modifier.weight(1f)
          ) {
            QuickResultSection(
              evaluation = evaluation,
              draft = draft,
              onReject = onRejectOffer,
              onEdit = onEditOffer,
              onAdjustAcceptedFare = onAdjustAcceptedFare,
              onSetAcceptedFare = onSetAcceptedFare,
              fillHeight = !needsCompactScroll,
            )
          }
        } else {
          // Control 1: Dos campos numéricos grandes ($ Tarifa y Minutos Totales) + teclado integrado
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            NumericInputTile(
              label = if (draft.modality.requiresFareInput) "💵 1. $ TARIFA" else "💵 1. $ (OPC.)",
              value = if (draft.offeredFareText.isEmpty()) "0" else "$${draft.offeredFareText}",
              isActive = draft.activeFieldIndex == 0,
              isEmpty = draft.offeredFareText.isEmpty(),
              onClick = { onSelectField(0) },
              modifier = Modifier
                .weight(1f)
                .testTag("field_offered_fare"),
            )
            NumericInputTile(
              label = "⏱️ 2. MIN TOTALES",
              value = if (draft.totalMinText.isEmpty()) "0" else "${draft.totalMinText} m",
              isActive = draft.activeFieldIndex == 1,
              isEmpty = draft.totalMinText.isEmpty(),
              onClick = { onSelectField(1) },
              modifier = Modifier
                .weight(1f)
                .testTag("field_total_min"),
            )
            OutlinedButton(
              onClick = onClearDraft,
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.5.dp, niviColors.cardBorder),
              contentPadding = PaddingValues(horizontal = 10.dp),
              modifier = Modifier
                .height(60.dp)
                .testTag("clear_offer_button"),
            ) {
              Text("CLR", style = MaterialTheme.typography.labelLarge)
            }
          }

          // Teclado numérico gigante de 3x4 integrado sin desplazamiento en pantallas estándar
          Column(
            modifier = if (needsCompactScroll) Modifier.fillMaxWidth() else Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(rowGap, Alignment.Bottom),
          ) {
            val rows = listOf(
              listOf("1", "2", "3"),
              listOf("4", "5", "6"),
              listOf("7", "8", "9"),
            )
            rows.forEach { rowDigits ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                rowDigits.forEach { digit ->
                  KeypadKey(
                    label = digit,
                    height = keyHeight,
                    onClick = { onDigit(digit) },
                    modifier = Modifier
                      .weight(1f)
                      .testTag("key_$digit"),
                  )
                }
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              KeypadKey(
                label = ".",
                height = keyHeight,
                onClick = { onDigit(".") },
                modifier = Modifier
                  .weight(1f)
                  .testTag("key_dot"),
              )
              KeypadKey(
                label = "0",
                height = keyHeight,
                onClick = { onDigit("0") },
                modifier = Modifier
                  .weight(1f)
                  .testTag("key_0"),
              )
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.5.dp, niviColors.cardBorder),
                modifier = Modifier
                  .weight(1f)
                  .height(keyHeight)
                  .clip(RoundedCornerShape(12.dp))
                  .clickable(onClick = onBackspace)
                  .testTag("key_backspace"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Borrar dígito")
                }
              }
            }
          }
        }

        // Control 5: Único botón principal dinámico ([ ⚡ EVALUAR ] -> [ 🚀 INICIAR VIAJE ])
        val isShowingResult = evaluation != null
        val primaryBg = when {
          !isShowingResult -> niviColors.cyanAccent
          evaluation.verdict == OfferVerdict.ROJO -> niviColors.amberAccent
          else -> niviColors.greenAccent
        }
        Button(
          onClick = {
            if (isShowingResult) {
              onStartTripFromEval()
            } else {
              onEvaluateAction()
            }
          },
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = primaryBg,
            contentColor = contrastOnBright,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .testTag("primary_eval_start_button"),
        ) {
          Icon(
            imageVector = if (isShowingResult) Icons.Default.DirectionsCar else Icons.Default.Bolt,
            contentDescription = null,
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = if (isShowingResult) "INICIAR VIAJE" else "EVALUAR",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }
  }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun CompactRadarChip(
  radar: DestinationRadarInsight,
  currentGpsZoneName: String,
  onSelectRadarZone: (String?) -> Unit,
  modifier: Modifier = Modifier,
) {
  val niviColors = LocalNiviColors.current
  var expanded by remember { mutableStateOf(false) }
  val (radarColor, radarBg, radarInk) = when (radar.classification) {
    DeadTimeClassification.REBOTE_RAPIDO -> Triple(niviColors.greenAccent, niviColors.greenCardBg, niviColors.greenOnCard)
    DeadTimeClassification.ESPERA_MODERADA -> Triple(niviColors.amberAccent, niviColors.amberCardBg, niviColors.amberOnCard)
    DeadTimeClassification.ZONA_FRIA_CRITICA -> Triple(niviColors.redAccent, niviColors.redCardBg, niviColors.redOnCard)
  }

  Box(modifier = modifier) {
    Surface(
      shape = RoundedCornerShape(10.dp),
      color = radarBg,
      border = BorderStroke(1.dp, radarColor),
      modifier = Modifier
        .fillMaxWidth()
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(10.dp))
        .clickable { expanded = true }
        .testTag("destination_radar_strip"),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          Icons.Default.MyLocation,
          contentDescription = "Zona Radar",
          tint = radarInk,
          modifier = Modifier.size(14.dp),
        )
        Text(
          text = "${radar.zoneName} · ${radar.classification.label}",
          style = MaterialTheme.typography.labelSmall,
          color = radarInk,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
      modifier = Modifier.testTag("radar_zone_dropdown"),
    ) {
      DropdownMenuItem(
        text = { Text("GPS Actual ($currentGpsZoneName)") },
        onClick = {
          expanded = false
          onSelectRadarZone(null)
        },
      )
      ChalcoGeography.predefinedCells.forEach { cell ->
        DropdownMenuItem(
          text = { Text("${cell.name} (${cell.zoneType.label})") },
          onClick = {
            expanded = false
            onSelectRadarZone(cell.id)
          },
        )
      }
    }
  }
}

@Composable
private fun QuickResultSection(
  evaluation: OfferEvaluation,
  draft: OfferDraft,
  onReject: () -> Unit,
  onEdit: () -> Unit,
  onAdjustAcceptedFare: (Double) -> Unit,
  onSetAcceptedFare: (String?) -> Unit,
  fillHeight: Boolean = true,
) {
  val niviColors = LocalNiviColors.current
  val cardBg = when (evaluation.verdict) {
    OfferVerdict.VERDE -> niviColors.greenCardBg
    OfferVerdict.AMBAR -> niviColors.amberCardBg
    OfferVerdict.ROJO -> niviColors.redCardBg
  }
  val cardBorder = when (evaluation.verdict) {
    OfferVerdict.VERDE -> niviColors.greenAccent
    OfferVerdict.AMBAR -> niviColors.amberAccent
    OfferVerdict.ROJO -> niviColors.redAccent
  }
  val onVerdictInk = when (evaluation.verdict) {
    OfferVerdict.VERDE -> niviColors.greenOnCard
    OfferVerdict.AMBAR -> niviColors.amberOnCard
    OfferVerdict.ROJO -> niviColors.redOnCard
  }
  val verdictEmoji = when (evaluation.verdict) {
    OfferVerdict.VERDE -> "🟢"
    OfferVerdict.AMBAR -> "🟠"
    OfferVerdict.ROJO -> "🔴"
  }
  val innerSurfaceColor = MaterialTheme.colorScheme.surface.copy(alpha = if (niviColors.isDark) 0.55f else 0.78f)

  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = cardBg),
    border = BorderStroke(2.dp, cardBorder),
    modifier = Modifier
      .then(if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
      .testTag("reflex_result_card"),
  ) {
    Column(
      modifier = Modifier
        .then(if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
        .padding(12.dp),
      verticalArrangement = if (fillHeight) Arrangement.SpaceBetween else Arrangement.spacedBy(8.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "$verdictEmoji ${evaluation.verdict.label}",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = onVerdictInk,
          )
          Surface(
            color = innerSurfaceColor,
            border = BorderStroke(1.dp, cardBorder.copy(alpha = 0.6f)),
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(
              text = "${evaluation.tag.badge} · ${draft.destinationTarget.label}",
              style = MaterialTheme.typography.labelSmall,
              color = onVerdictInk,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.Bottom,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = evaluation.headline,
              style = MaterialTheme.typography.titleMedium,
              color = onVerdictInk,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "${"%.0f".format(evaluation.minTotal)} min · Neto ${NiviFormatters.formatCurrency(evaluation.netLiquidFare)} · Sug. $${evaluation.suggestedCounterFare.roundToInt()}",
              style = MaterialTheme.typography.labelMedium,
              color = onVerdictInk.copy(alpha = 0.9f),
            )
          }
          Text(
            text = "$${evaluation.ratePerHour.roundToInt()}/h",
            style = MaterialTheme.typography.displaySmall.copy(fontSize = 28.sp),
            fontWeight = FontWeight.Bold,
            color = onVerdictInk,
          )
        }

        Text(
          text = evaluation.detail,
          style = MaterialTheme.typography.bodySmall,
          color = onVerdictInk.copy(alpha = 0.92f),
          maxLines = 3,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (draft.modality == Modality.PON_TU_PRECIO) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("pon_accepted_fare_bar"),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedButton(
            onClick = { onAdjustAcceptedFare(-5.0) },
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.5.dp, cardBorder),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = onVerdictInk),
            modifier = Modifier
              .height(48.dp)
              .testTag("accepted_fare_minus_5"),
          ) {
            Text("-5", style = MaterialTheme.typography.labelLarge)
          }
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = innerSurfaceColor,
            border = BorderStroke(1.dp, cardBorder),
            modifier = Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
              .height(48.dp)
              .clip(RoundedCornerShape(12.dp))
              .clickable {
                if (draft.offeredFareText.isNotBlank()) onSetAcceptedFare(null)
              },
          ) {
            Box(contentAlignment = Alignment.Center) {
              Text(
                text = "Oferta $${evaluation.grossShownFare.roundToInt()}",
                style = MaterialTheme.typography.labelLarge,
                color = onVerdictInk,
              )
            }
          }
          OutlinedButton(
            onClick = { onAdjustAcceptedFare(5.0) },
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.5.dp, cardBorder),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = onVerdictInk),
            modifier = Modifier
              .height(48.dp)
              .testTag("accepted_fare_plus_5"),
          ) {
            Text("+5", style = MaterialTheme.typography.labelLarge)
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onReject,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.5.dp, cardBorder),
          colors = ButtonDefaults.outlinedButtonColors(
            containerColor = innerSurfaceColor,
            contentColor = onVerdictInk,
          ),
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("reject_offer_button"),
        ) {
          Icon(Icons.Default.Close, contentDescription = null, tint = onVerdictInk, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text("RECHAZAR", style = MaterialTheme.typography.labelLarge, color = onVerdictInk)
        }
        OutlinedButton(
          onClick = onEdit,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.5.dp, cardBorder.copy(alpha = 0.7f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = onVerdictInk),
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("edit_offer_button"),
        ) {
          Icon(Icons.Default.Edit, contentDescription = null, tint = onVerdictInk, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text("EDITAR", style = MaterialTheme.typography.labelLarge, color = onVerdictInk)
        }
      }
    }
  }
}

@Composable
private fun TacticalSwitchButton(
  label: String,
  selected: Boolean,
  selectedBorder: Color,
  selectedBg: Color,
  selectedInk: Color,
  height: androidx.compose.ui.unit.Dp,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val niviColors = LocalNiviColors.current
  Surface(
    modifier = modifier
      .minimumInteractiveComponentSize()
      .height(height)
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(12.dp),
    color = if (selected) selectedBg else MaterialTheme.colorScheme.surface,
    border = BorderStroke(if (selected) 2.dp else 1.5.dp, if (selected) selectedBorder else niviColors.cardBorder),
  ) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        color = if (selected) selectedInk else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
private fun NumericInputTile(
  label: String,
  value: String,
  isActive: Boolean,
  isEmpty: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val niviColors = LocalNiviColors.current
  Surface(
    modifier = modifier
      .minimumInteractiveComponentSize()
      .height(60.dp)
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(12.dp),
    color = if (isActive) niviColors.blueCardBg else MaterialTheme.colorScheme.surface,
    border = BorderStroke(if (isActive) 2.dp else 1.5.dp, if (isActive) niviColors.cyanAccent else niviColors.cardBorder),
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = 8.dp, vertical = 5.dp),
      verticalArrangement = Arrangement.SpaceBetween,
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = if (isActive) niviColors.blueOnCard else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp),
        fontWeight = FontWeight.Bold,
        color = if (isEmpty) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun KeypadKey(
  label: String,
  height: androidx.compose.ui.unit.Dp,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val niviColors = LocalNiviColors.current
  Surface(
    modifier = modifier
      .height(height)
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.5.dp, niviColors.cardBorder),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Text(
        text = label,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}
