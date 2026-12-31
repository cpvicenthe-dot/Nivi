package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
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
import com.example.domain.ProfitTier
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
  onToggleNoResponsibility: () -> Unit,
  onSelectField: (Int) -> Unit,
  onDigit: (String) -> Unit,
  onBackspace: () -> Unit,
  onAdvance: () -> Unit,
  onClearDraft: () -> Unit,
  onAcceptOffer: () -> Unit,
  onRejectOffer: () -> Unit,
  onEditOffer: () -> Unit,
  onReevaluateOffer: () -> Unit,
  modifier: Modifier = Modifier,
  onPreset: (String) -> Unit = {},
  onAdjustAcceptedFare: (Double) -> Unit = {},
  onSetAcceptedFare: (String?) -> Unit = {},
  onToggleLongPickup: () -> Unit = {},
  onSelectRadarZone: (String?) -> Unit = {},
  onSelectProfitTier: (ProfitTier?) -> Unit = {},
  onQuickRejectNoResponsibility: () -> Unit = {},
) {
  val niviColors = LocalNiviColors.current
  val draft = state.offerDraft
  val evaluation = state.currentEvaluation
  val contrastOnBright = if (niviColors.isDark) Color(0xFF0A1014) else Color.White

  val peripheralBorderColor = when (evaluation?.verdict) {
    OfferVerdict.VERDE -> niviColors.greenAccent
    OfferVerdict.AMBAR -> niviColors.amberAccent
    OfferVerdict.ROJO -> niviColors.redAccent
    null -> if (draft.isNoResponsibility) niviColors.redAccent else niviColors.cardBorder
  }
  val peripheralBorderWidth = if (evaluation != null || draft.isNoResponsibility) 6.dp else 1.5.dp

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val isCompactHeight = maxHeight < 520.dp
    val keyHeight = if (isCompactHeight) 48.dp else 56.dp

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
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        // Aviso si hay viaje activo -> modo encadenado solo al ir usuario a bordo (EN_VIAJE)
        state.activeTrip?.let { active ->
          val isAboard = active.stage == TripStage.EN_VIAJE
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (isAboard) niviColors.blueCardBg else MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.5.dp, if (isAboard) niviColors.cyanAccent else niviColors.cardBorder),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = if (isAboard) {
                "🔵 USUARIO A BORDO · Evaluando solicitud ENCADENADA (-7 min)"
              } else {
                "⏱️ SERVICIO EN ${active.stage.label} · Encadenado (-7 min) aplica con usuario a bordo"
              },
              style = MaterialTheme.typography.labelSmall,
              color = if (isAboard) niviColors.blueOnCard else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
          }
        }

        // 1. Modalidad
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Modality.entries.forEach { mod ->
            val selected = draft.modality == mod
            val modLabel = when (mod) {
              Modality.PON_TU_PRECIO -> "🎯 Precio"
              Modality.EXPRESS -> "⚡ Express"
              Modality.ENTREGA -> "📦 Entrega"
              Modality.MAS_RAPIDO -> "🚀 Rápido"
            }
            TacticalChip(
              label = modLabel,
              selected = selected,
              selectedColor = niviColors.cyanAccent,
              selectedBg = niviColors.blueCardBg,
              selectedTextColor = niviColors.blueOnCard,
              onClick = { onSelectModality(mod) },
              modifier = Modifier
                .weight(1f)
                .testTag("modality_${mod.name.lowercase()}"),
            )
          }
        }

        // Pago + Botón Permanente SIN RESPONSABILIDAD
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          PaymentMethod.entries.forEach { pm ->
            val selected = draft.paymentMethod == pm
            val isCard = pm == PaymentMethod.TARJETA
            TacticalChip(
              label = if (isCard) "💳 TARJETA +25%" else "💰 EFECTIVO",
              selected = selected,
              selectedColor = if (isCard) niviColors.amberAccent else niviColors.greenAccent,
              selectedBg = if (isCard) niviColors.amberCardBg else niviColors.greenCardBg,
              selectedTextColor = if (isCard) niviColors.amberOnCard else niviColors.greenOnCard,
              onClick = { onSelectPayment(pm) },
              modifier = Modifier
                .weight(1f)
                .testTag("payment_${pm.name.lowercase()}"),
            )
          }
          TacticalChip(
            label = if (draft.isNoResponsibility) "🛡️ SIN RESP. ✓" else "🛡️ SIN RESP.",
            selected = draft.isNoResponsibility,
            selectedColor = niviColors.redAccent,
            selectedBg = niviColors.redCardBg,
            selectedTextColor = niviColors.redOnCard,
            onClick = onToggleNoResponsibility,
            modifier = Modifier
              .weight(1f)
              .testTag("no_responsibility_toggle"),
          )
        }

        // Escalón de Rentabilidad (Mínima $100/h | Estándar $200/h | Pico $300/h)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("profit_tier_row"),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          ProfitTier.entries.forEach { tier ->
            val selected = draft.profitTierOverride == tier
            val (accent, bg, onText) = when (tier) {
              ProfitTier.MINIMA -> Triple(niviColors.amberAccent, niviColors.amberCardBg, niviColors.amberOnCard)
              ProfitTier.ESTANDAR -> Triple(niviColors.cyanAccent, niviColors.blueCardBg, niviColors.blueOnCard)
              ProfitTier.PICO -> Triple(niviColors.greenAccent, niviColors.greenCardBg, niviColors.greenOnCard)
            }
            val shortLabel = when (tier) {
              ProfitTier.MINIMA -> "🛡️ Mín $100/h"
              ProfitTier.ESTANDAR -> "⚖️ Est $200/h"
              ProfitTier.PICO -> "🚀 Pico $300/h"
            }
            TacticalChip(
              label = shortLabel,
              selected = selected,
              selectedColor = accent,
              selectedBg = bg,
              selectedTextColor = onText,
              onClick = { onSelectProfitTier(if (selected) null else tier) },
              modifier = Modifier
                .weight(1f)
                .testTag("escalon_${tier.name.lowercase()}"),
            )
          }
        }

        // Contexto automático / Escalón activo + Tráfico histórico
        val rateSummary = draft.profitTierOverride?.let { tier ->
          "${tier.label}: $${"%.2f".format(tier.perMinMxn)}/m"
        } ?: when (draft.context) {
          TariffContext.BASE -> "$3.33/m · Min Totales"
          TariffContext.DINAMICA -> "$5.00/m · Min Totales"
          TariffContext.SUPER -> "$5.83/m · Min Totales"
          TariffContext.FORANEA -> "$5.00/m · +50% km ret."
        }
        val cal = state.timeCalibration
        val calSuffix = if (cal.appliedFactor >= 1.04) {
          " · Tráf +${((cal.appliedFactor - 1.0) * 100.0).roundToInt()}%"
        } else {
          ""
        }
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = niviColors.blueCardBg,
          border = BorderStroke(1.5.dp, niviColors.cyanAccent.copy(alpha = 0.65f)),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("auto_context_indicator"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = if (draft.profitTierOverride != null) {
                "⚡ Escalón: ${draft.profitTierOverride.label}$calSuffix"
              } else {
                "⚡ Auto: ${draft.context.label}$calSuffix"
              },
              style = MaterialTheme.typography.labelSmall,
              color = niviColors.blueOnCard,
            )
            Spacer(Modifier.width(8.dp))
            Text(
              text = rateSummary,
              style = MaterialTheme.typography.labelSmall,
              color = niviColors.blueOnCard,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        // Selector compacto de Radar de Destino (NIVI_MEMORIA_CALIBRADA)
        state.destinationRadar?.let { radar ->
          DestinationRadarStrip(
            radar = radar,
            currentGpsZoneName = state.geoMatch.cell.name,
            isManualSelection = state.selectedRadarCellId != null,
            onSelectRadarZone = onSelectRadarZone,
          )
        }

        // Si ya hay evaluación -> Tarjeta Modo Reflejo Pastel / OLED Alto Contraste
        if (evaluation != null) {
          ReflexEvaluationCard(
            evaluation = evaluation,
            draft = draft,
            destinationRadar = state.destinationRadar,
            onAccept = onAcceptOffer,
            onReject = onRejectOffer,
            onEdit = onEditOffer,
            onReevaluate = onReevaluateOffer,
            onAdjustAcceptedFare = onAdjustAcceptedFare,
            onSetAcceptedFare = onSetAcceptedFare,
          )
        } else {
          // 2. Captura ultra-rápida en 2 números: MIN TOTALES + KM TOTALES (+ Tarifa si aplica)
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            NumericInputTile(
              label = "⏱️ 1. MIN TOTALES",
              value = draft.totalMinText,
              isActive = draft.activeFieldIndex == 0,
              onClick = { onSelectField(0) },
              modifier = Modifier
                .weight(1f)
                .testTag("field_total_min"),
            )
            NumericInputTile(
              label = "📍 2. KM TOTALES",
              value = draft.totalKmText,
              isActive = draft.activeFieldIndex == 1,
              onClick = { onSelectField(1) },
              modifier = Modifier
                .weight(1f)
                .testTag("field_total_km"),
            )
          }

          // Tarifa $ + Switch rápido Recogida > 8m + CLR
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            NumericInputTile(
              label = if (draft.modality.requiresFareInput) "💰 3. TARIFA $" else "💰 3. TARIFA (OPC)",
              value = draft.offeredFareText,
              isActive = draft.activeFieldIndex == 2,
              onClick = { onSelectField(2) },
              modifier = Modifier
                .weight(1.35f)
                .testTag("field_offered_fare"),
            )

            TacticalChip(
              label = if (draft.isLongPickupOver8Min) "⏱️ Rec >8m ✓" else "⏱️ Rec >8m",
              selected = draft.isLongPickupOver8Min,
              selectedColor = niviColors.amberAccent,
              selectedBg = niviColors.amberCardBg,
              selectedTextColor = niviColors.amberOnCard,
              onClick = onToggleLongPickup,
              modifier = Modifier
                .weight(1f)
                .height(60.dp)
                .testTag("long_pickup_toggle"),
            )

            OutlinedButton(
              onClick = onClearDraft,
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.5.dp, niviColors.cardBorder),
              modifier = Modifier
                .height(60.dp)
                .testTag("clear_offer_button"),
            ) {
              Text("🧹 CLR", style = MaterialTheme.typography.labelMedium)
            }
          }

          // Atajos en 1 toque según el campo activo
          val (presetUnitSuffix, activePresets) = when (draft.activeFieldIndex) {
            0 -> "m" to listOf("10", "15", "20", "25")
            1 -> "km" to listOf("2.5", "4", "6", "8")
            else -> "$" to listOf("45", "60", "85", "120")
          }
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("quick_presets_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            activePresets.forEach { presetVal ->
              val label = if (presetUnitSuffix == "$") "$$presetVal" else "$presetVal$presetUnitSuffix"
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = niviColors.blueCardBg,
                border = BorderStroke(1.5.dp, niviColors.cyanAccent.copy(alpha = 0.65f)),
                modifier = Modifier
                  .weight(1f)
                  .minimumInteractiveComponentSize()
                  .height(48.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .clickable { onPreset(presetVal) }
                  .testTag("preset_chip_$presetVal"),
              ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                  Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = niviColors.blueOnCard,
                    maxLines = 1,
                  )
                }
              }
            }
          }

          // 3. Teclado Numérico Gigante de "Pulgar Ciego" (56.dp, radio 12.dp, separación 10.dp)
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val rows = listOf(
              listOf("1", "2", "3"),
              listOf("4", "5", "6"),
              listOf("7", "8", "9"),
            )
            rows.forEach { rowDigits ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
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
              horizontalArrangement = Arrangement.spacedBy(10.dp),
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

            val isEvaluateStep = (draft.activeFieldIndex == 1 && !draft.modality.requiresFareInput && draft.offeredFareText.isBlank()) ||
              draft.activeFieldIndex == 2

            Button(
              onClick = onAdvance,
              modifier = Modifier
                .fillMaxWidth()
                .height(if (isCompactHeight) 50.dp else 56.dp)
                .testTag("key_advance_button"),
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.buttonColors(
                containerColor = if (isEvaluateStep) niviColors.greenAccent else niviColors.cyanAccent,
                contentColor = contrastOnBright,
              ),
            ) {
              Text(
                text = if (isEvaluateStep) "⚡ EVALUAR AHORA" else "SIGUIENTE CAMPO",
                style = MaterialTheme.typography.titleMedium,
              )
              Spacer(Modifier.width(8.dp))
              Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Avanzar")
            }

            // Botón ancho directo de rechazo sin responsabilidad
            OutlinedButton(
              onClick = onQuickRejectNoResponsibility,
              modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("quick_reject_no_resp_button"),
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.5.dp, niviColors.redAccent),
              colors = ButtonDefaults.outlinedButtonColors(
                containerColor = niviColors.redCardBg,
                contentColor = niviColors.redOnCard,
              ),
            ) {
              Text(
                text = "🚫 RECHAZAR SIN RESPONSABILIDAD",
                style = MaterialTheme.typography.labelLarge,
                color = niviColors.redOnCard,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DestinationRadarStrip(
  radar: DestinationRadarInsight,
  currentGpsZoneName: String,
  isManualSelection: Boolean,
  onSelectRadarZone: (String?) -> Unit,
) {
  val niviColors = LocalNiviColors.current
  var expanded by remember { mutableStateOf(false) }
  val (radarColor, radarBg, radarInk) = when (radar.classification) {
    DeadTimeClassification.REBOTE_RAPIDO -> Triple(niviColors.greenAccent, niviColors.greenCardBg, niviColors.greenOnCard)
    DeadTimeClassification.ESPERA_MODERADA -> Triple(niviColors.amberAccent, niviColors.amberCardBg, niviColors.amberOnCard)
    DeadTimeClassification.ZONA_FRIA_CRITICA -> Triple(niviColors.redAccent, niviColors.redCardBg, niviColors.redOnCard)
  }

  Box(modifier = Modifier.fillMaxWidth()) {
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = radarBg,
      border = BorderStroke(1.5.dp, radarColor),
      modifier = Modifier
        .fillMaxWidth()
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(12.dp))
        .clickable { expanded = true }
        .testTag("destination_radar_strip"),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(Icons.Default.MyLocation, contentDescription = "Seleccionar zona de Radar", tint = radarInk, modifier = Modifier.height(16.dp))
          Text(
            text = "📍 Radar: ${radar.zoneName}${if (!isManualSelection) " (GPS)" else ""}",
            style = MaterialTheme.typography.labelSmall,
            color = radarInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Spacer(Modifier.width(6.dp))
        Text(
          text = "${radar.classification.label} ${radar.certaintyTag.badge}",
          style = MaterialTheme.typography.labelSmall,
          color = radarInk,
          maxLines = 1,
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
private fun ReflexEvaluationCard(
  evaluation: OfferEvaluation,
  draft: OfferDraft,
  destinationRadar: DestinationRadarInsight?,
  onAccept: () -> Unit,
  onReject: () -> Unit,
  onEdit: () -> Unit,
  onReevaluate: () -> Unit,
  onAdjustAcceptedFare: (Double) -> Unit,
  onSetAcceptedFare: (String?) -> Unit,
) {
  val niviColors = LocalNiviColors.current
  val contrastOnBright = if (niviColors.isDark) Color(0xFF0A1014) else Color.White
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
  val innerSurfaceColor = MaterialTheme.colorScheme.surface.copy(alpha = if (niviColors.isDark) 0.55f else 0.72f)
  var isEditingAcceptedFare by remember(evaluation.timestampMs) { mutableStateOf(false) }
  var acceptedFareText by remember(draft.offeredFareText, evaluation.timestampMs) {
    mutableStateOf(draft.offeredFareText)
  }

  Card(
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = cardBg),
    border = BorderStroke(2.dp, cardBorder),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("reflex_result_card"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "$verdictEmoji ${evaluation.verdict.label}",
          style = MaterialTheme.typography.headlineSmall,
          color = onVerdictInk,
          modifier = Modifier.weight(1f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Surface(
          color = innerSurfaceColor,
          border = BorderStroke(1.dp, cardBorder.copy(alpha = 0.6f)),
          shape = RoundedCornerShape(10.dp),
        ) {
          Text(
            text = "${evaluation.tag.badge} · ${draft.modality.label}",
            style = MaterialTheme.typography.labelSmall,
            color = onVerdictInk,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }

      // Cifra crítica tabular grande ($XXX/h + Neto Líquido)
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
          )
          Text(
            text = "Σ ${"%.0f".format(evaluation.minTotal)} min · ${"%.1f".format(evaluation.kmTotal)} km · Neto ${NiviFormatters.formatCurrency(evaluation.netLiquidFare)}",
            style = MaterialTheme.typography.labelMedium,
            color = onVerdictInk.copy(alpha = 0.9f),
          )
        }
        Text(
          text = "$${evaluation.ratePerHour.roundToInt()}/h",
          style = MaterialTheme.typography.displaySmall.copy(fontSize = 32.sp),
          color = onVerdictInk,
        )
      }

      Text(
        text = evaluation.detail,
        style = MaterialTheme.typography.bodyMedium,
        color = onVerdictInk.copy(alpha = 0.92f),
      )

      if (evaluation.isChainedEval && evaluation.pendingChainedMin != null) {
        Surface(
          color = innerSurfaceColor,
          border = BorderStroke(1.dp, niviColors.cyanAccent.copy(alpha = 0.6f)),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = "🔵 T_pendiente encadenado: ${"%.1f".format(evaluation.pendingChainedMin)} min netos adicionales",
            style = MaterialTheme.typography.labelMedium,
            color = onVerdictInk,
            modifier = Modifier.padding(10.dp),
          )
        }
      }

      destinationRadar?.let { radar ->
        val deadMin = radar.estimatedDeadTimeMin ?: 0.0
        val cycleMin = (evaluation.minTotal + deadMin).coerceAtLeast(1.0)
        val projectedHourly = (evaluation.netLiquidFare / cycleMin) * 60.0
        Surface(
          color = innerSurfaceColor,
          border = BorderStroke(1.dp, cardBorder.copy(alpha = 0.55f)),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("reflex_destination_radar"),
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = "🧠 Espera ${radar.zoneName}: ${radar.classification.label} ${radar.certaintyTag.badge}",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = onVerdictInk,
            )
            Text(
              text = radar.summaryText,
              style = MaterialTheme.typography.labelSmall,
              color = onVerdictInk.copy(alpha = 0.88f),
            )
            if (radar.estimatedDeadTimeMin != null) {
              Text(
                text = "Ritmo c/ espera: $${projectedHourly.roundToInt()}/h (${"%.0f".format(cycleMin)}m ciclo)",
                style = MaterialTheme.typography.labelSmall,
                color = onVerdictInk,
              )
            }
          }
        }
      }

      if (draft.modality == Modality.PON_TU_PRECIO) {
        Surface(
          color = innerSurfaceColor,
          border = BorderStroke(1.dp, cardBorder.copy(alpha = 0.6f)),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("pon_accepted_fare_bar"),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "💰 Tarifa aceptada (si se acepta sola)",
                style = MaterialTheme.typography.labelSmall,
                color = onVerdictInk.copy(alpha = 0.9f),
              )
              if (draft.offeredFareText.isNotBlank()) {
                Text(
                  text = "Usar sug.",
                  style = MaterialTheme.typography.labelSmall,
                  color = onVerdictInk,
                  modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                      isEditingAcceptedFare = false
                      onSetAcceptedFare(null)
                    }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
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
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, cardBorder),
                modifier = Modifier
                  .weight(1f)
                  .minimumInteractiveComponentSize()
                  .height(48.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .clickable {
                    acceptedFareText = draft.offeredFareText
                    isEditingAcceptedFare = !isEditingAcceptedFare
                  }
                  .testTag("accepted_fare_edit_toggle"),
              ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                  Text(
                    text = if (isEditingAcceptedFare) {
                      "$${if (acceptedFareText.isBlank()) "0" else acceptedFareText}"
                    } else if (draft.offeredFareText.isBlank()) {
                      "Sug. $${evaluation.suggestedCounterFare.roundToInt()} ✎"
                    } else {
                      "Aceptada $${evaluation.grossShownFare.roundToInt()} ✎"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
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

            if (isEditingAcceptedFare) {
              Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.testTag("accepted_fare_inline_keypad"),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  listOf("1", "2", "3", "4", "5").forEach { d ->
                    InlineFareKey(
                      label = d,
                      inkColor = MaterialTheme.colorScheme.onSurface,
                      borderColor = cardBorder,
                      onClick = {
                        if (acceptedFareText.length < 6) acceptedFareText += d
                      },
                      modifier = Modifier
                        .weight(1f)
                        .testTag("accepted_fare_key_$d"),
                    )
                  }
                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, cardBorder),
                    modifier = Modifier
                      .weight(1f)
                      .minimumInteractiveComponentSize()
                      .height(44.dp)
                      .clip(RoundedCornerShape(10.dp))
                      .clickable { acceptedFareText = acceptedFareText.dropLast(1) },
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Icon(
                        Icons.AutoMirrored.Filled.Backspace,
                        contentDescription = "Borrar dígito de tarifa",
                        tint = MaterialTheme.colorScheme.onSurface,
                      )
                    }
                  }
                }
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  listOf("6", "7", "8", "9", "0", ".").forEach { d ->
                    InlineFareKey(
                      label = d,
                      inkColor = MaterialTheme.colorScheme.onSurface,
                      borderColor = cardBorder,
                      onClick = {
                        if (d == "." && acceptedFareText.contains(".")) return@InlineFareKey
                        if (acceptedFareText.length < 6) acceptedFareText += d
                      },
                      modifier = Modifier
                        .weight(1f)
                        .testTag(if (d == ".") "accepted_fare_key_dot" else "accepted_fare_key_$d"),
                    )
                  }
                  Button(
                    onClick = {
                      onSetAcceptedFare(acceptedFareText)
                      isEditingAcceptedFare = false
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                      containerColor = cardBorder,
                      contentColor = contrastOnBright,
                    ),
                    modifier = Modifier
                      .weight(1.3f)
                      .height(48.dp)
                      .testTag("accepted_fare_apply_button"),
                  ) {
                    Text("OK", style = MaterialTheme.typography.labelLarge)
                  }
                }
              }
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = onAccept,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .weight(1f)
            .height(54.dp)
            .testTag("accept_offer_button"),
          colors = ButtonDefaults.buttonColors(
            containerColor = cardBorder,
            contentColor = contrastOnBright,
          ),
        ) {
          Icon(Icons.Default.Check, contentDescription = null)
          Spacer(Modifier.width(4.dp))
          Text("👍 ACEPTAR", style = MaterialTheme.typography.labelLarge)
        }
        OutlinedButton(
          onClick = onReject,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .weight(1f)
            .height(54.dp)
            .testTag("reject_offer_button"),
          border = BorderStroke(1.5.dp, cardBorder),
          colors = ButtonDefaults.outlinedButtonColors(
            containerColor = innerSurfaceColor,
            contentColor = onVerdictInk,
          ),
        ) {
          Icon(Icons.Default.Close, contentDescription = null, tint = onVerdictInk)
          Spacer(Modifier.width(4.dp))
          Text("👎 RECHAZAR", style = MaterialTheme.typography.labelLarge, color = onVerdictInk)
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onEdit,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("edit_offer_button"),
          border = BorderStroke(1.dp, cardBorder.copy(alpha = 0.7f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = onVerdictInk),
        ) {
          Icon(Icons.Default.Edit, contentDescription = null, tint = onVerdictInk)
          Spacer(Modifier.width(4.dp))
          Text("✏️ EDITAR DATOS", style = MaterialTheme.typography.labelMedium, color = onVerdictInk)
        }
        OutlinedButton(
          onClick = onReevaluate,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("reevaluate_offer_button"),
          border = BorderStroke(1.dp, cardBorder.copy(alpha = 0.7f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = onVerdictInk),
        ) {
          Icon(Icons.Default.Refresh, contentDescription = null, tint = onVerdictInk)
          Spacer(Modifier.width(4.dp))
          Text("🔄 REEVALUAR", style = MaterialTheme.typography.labelMedium, color = onVerdictInk)
        }
      }
    }
  }
}

@Composable
private fun InlineFareKey(
  label: String,
  inkColor: Color,
  borderColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, borderColor.copy(alpha = 0.65f)),
    modifier = modifier
      .minimumInteractiveComponentSize()
      .height(44.dp)
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = inkColor,
      )
    }
  }
}

@Composable
private fun TacticalChip(
  label: String,
  selected: Boolean,
  selectedColor: Color,
  selectedBg: Color,
  selectedTextColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val niviColors = LocalNiviColors.current
  Surface(
    modifier = modifier
      .minimumInteractiveComponentSize()
      .height(42.dp)
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(12.dp),
    color = if (selected) selectedBg else MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.5.dp, if (selected) selectedColor else niviColors.cardBorder),
  ) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = if (selected) selectedTextColor else MaterialTheme.colorScheme.onSurface,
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
    border = BorderStroke(1.5.dp, if (isActive) niviColors.cyanAccent else niviColors.cardBorder),
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = 8.dp, vertical = 6.dp),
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
        text = if (value.isEmpty()) "0" else value,
        style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
        color = if (value.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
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
