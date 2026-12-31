package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.NiviTab
import com.example.ui.NiviMainUiState
import com.example.ui.theme.LocalNiviColors

private data class GuideStepSpec(
  val number: Int,
  val shortTab: String,
  val badge: String,
  val title: String,
  val summary: String,
  val bullets: List<String>,
  val actionLabel: String,
  val targetTab: NiviTab?,
)

private val FIRST_USE_STEPS = listOf(
  GuideStepSpec(
    number = 1,
    shortTab = "Permisos",
    badge = "🛡️ PASO 1 · ARRANQUE",
    title = "Prepara el Copiloto antes de rodar",
    summary = "Activa ubicación, burbuja flotante sobre DiDi, motor 24/7 y batería sin restricciones.",
    bullets = listOf(
      "📍 GPS Territorial Vivo detecta tu calle y si estás en Núcleo, Borde o Foránea.",
      "🫧 La Burbuja Flotante te deja evaluar solicitudes encima de DiDi sin cambiar de app.",
      "🔋 Activa el Motor 2do Plano y pon la batería en 'Sin restricciones' para turnos largos.",
    ),
    actionLabel = "🛡️ Revisar permisos",
    targetTab = NiviTab.INICIO,
  ),
  GuideStepSpec(
    number = 2,
    shortTab = "2 Datos",
    badge = "⚡ PASO 2 · EVALUADOR",
    title = "Evalúa en 2 segundos con Min y Km totales",
    summary = "Suma recogida + viaje y captura solo 1. MIN TOTALES y 2. KM TOTALES.",
    bullets = listOf(
      "⏱️ Prioridad en minutos totales: NIVI protege primero tu tarifa real por minuto ($3.33, $5.00 o $5.83/min).",
      "💳 Si el pago es Tarjeta, NIVI aplica automático ÷ 0.899 (+11.24%) para igualar efectivo.",
      "🚦 Si la recogida pasa de 8 minutos, toca el botón rápido 'Rec >8m' para reforzar el piso.",
    ),
    actionLabel = "⚡ Probar en OFERTAS",
    targetTab = NiviTab.OFERTAS,
  ),
  GuideStepSpec(
    number = 3,
    shortTab = "Ofertas",
    badge = "🎯 PASO 3 · PON TU PRECIO",
    title = "Contraoferta o registra tarifas aceptadas",
    summary = "Usa Pon tu Precio sin capturar tarifa DiDi, o ajusta si aceptaste otro monto.",
    bullets = listOf(
      "💰 En Pon tu Precio ves al instante la Oferta Recomendada y Doble Contraoferta.",
      "✏️ Si aceptaste una tarifa distinta antes de iniciar, ajústala con -5 / +5 o el lápiz antes de ACEPTAR.",
      "🟢🟠🔴 En Express, Entrega o Más rápido agrega la tarifa mostrada para ver semáforo Verde, Ámbar o Rojo.",
    ),
    actionLabel = "🎯 Ir al evaluador",
    targetTab = NiviTab.OFERTAS,
  ),
  GuideStepSpec(
    number = 4,
    shortTab = "Viaje",
    badge = "⏱️ PASO 4 · EN RUTA",
    title = "Cronómetros de espera y encadenado (-7 min)",
    summary = "Cada etapa lleva cuenta regresiva y abre viaje encadenado cuando vas con usuario a bordo.",
    bullets = listOf(
      "📍 Rumbo a recoger -> LLEGUÉ: avisos automáticos de espera a los 3:00 min (cobro) y 5:00 min (cancelación limpia).",
      "🔵 Toca INICIAR ya con el pasajero a bordo; al restar 7 min o menos se activa la ventana de solicitud encadenada.",
      "🏁 Al tocar FINALIZAR puedes confirmar o corregir la tarifa real si hubo espera, propina o cambio de destino.",
    ),
    actionLabel = "🚗 Ver pestaña VIAJES",
    targetTab = NiviTab.VIAJES,
  ),
  GuideStepSpec(
    number = 5,
    shortTab = "Guía viva",
    badge = "🧠 PASO 5 · LIBRE Y MEMORIA",
    title = "Qué hacer sin viaje y calibración histórica",
    summary = "Cuando estás libre NIVI te dice qué hacer y hacia dónde ir; tras 3+ viajes calibra tu tráfico.",
    bullets = listOf(
      "📍 Mira la tarjeta 'QUÉ HACER / A DÓNDE IR' en Inicio, Viajes o la Burbuja para reposicionarte mejor.",
      "🧠 Cuando acumulas 3 o más viajes por zona y horario, NIVI ajusta automáticamente tiempos reales de tráfico.",
      "💾 Al terminar tu turno toca FIN TURNO para archivar tu día sin borrar tu memoria territorial.",
    ),
    actionLabel = "🚀 ¡Listo, empezar turno!",
    targetTab = null,
  ),
)

@Composable
fun FirstUseWelcomeBannerCard(
  currentStep: Int,
  onSelectStep: (Int) -> Unit,
  onOpenFullGuide: () -> Unit,
  onDismissBanner: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val niviColors = LocalNiviColors.current
  val safeStep = currentStep.coerceIn(0, FIRST_USE_STEPS.lastIndex)
  val spec = FIRST_USE_STEPS[safeStep]
  val contrastOnBright = if (niviColors.isDark) Color(0xFF0A1014) else Color.White

  Card(
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.5.dp, niviColors.greenAccent.copy(alpha = 0.72f)),
    modifier = modifier
      .fillMaxWidth()
      .testTag("first_use_welcome_card"),
  ) {
    Column(
      modifier = Modifier
        .background(
          Brush.verticalGradient(
            colors = listOf(
              niviColors.greenAccent.copy(alpha = if (niviColors.isDark) 0.12f else 0.08f),
              Color.Transparent,
            )
          )
        )
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f),
        ) {
          Image(
            painter = painterResource(id = R.drawable.nivi_nv_logo_1798620654414),
            contentDescription = "Emblema NV de NIVI Copiloto",
            contentScale = ContentScale.Crop,
            modifier = Modifier
              .size(38.dp)
              .clip(RoundedCornerShape(12.dp)),
          )
          Column {
            Text(
              text = "🚀 GUÍA DE PRIMER USO",
              style = MaterialTheme.typography.labelSmall,
              color = niviColors.greenAccent,
            )
            Text(
              text = "Aprende NIVI en 5 pasos rápidos",
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        IconButton(
          onClick = onDismissBanner,
          modifier = Modifier.testTag("dismiss_first_use_banner_button"),
        ) {
          Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "Ocultar guía de bienvenida",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
          )
        }
      }

      // Selector compacto de los 5 pasos
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        FIRST_USE_STEPS.forEachIndexed { index, stepSpec ->
          val selected = index == safeStep
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (selected) niviColors.greenAccent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(
              width = 1.dp,
              color = if (selected) niviColors.greenAccent else niviColors.cardBorder,
            ),
            modifier = Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(12.dp))
              .clickable { onSelectStep(index) }
              .testTag("welcome_step_chip_${index + 1}"),
          ) {
            Column(
              modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(
                text = "${stepSpec.number}",
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) niviColors.greenAccent else MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = stepSpec.shortTab,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) niviColors.greenAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }

      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, niviColors.cardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        AnimatedContent(
          targetState = spec,
          transitionSpec = { fadeIn() togetherWith fadeOut() },
          label = "welcome_step_preview",
        ) { current ->
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "${current.badge} · ${current.title}",
              style = MaterialTheme.typography.labelLarge,
              color = niviColors.cyanAccent,
            )
            Text(
              text = current.summary,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedButton(
          onClick = onDismissBanner,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.height(48.dp),
        ) {
          Text("Ya sé usarla", style = MaterialTheme.typography.labelSmall)
        }
        Button(
          onClick = onOpenFullGuide,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("open_full_guide_button"),
          colors = ButtonDefaults.buttonColors(
            containerColor = niviColors.greenAccent,
            contentColor = contrastOnBright,
          ),
        ) {
          Text("🚀 VER GUÍA PASO A PASO", style = MaterialTheme.typography.labelLarge)
        }
      }
    }
  }
}

@Composable
fun FirstUseInteractiveGuideDialog(
  state: NiviMainUiState,
  onSelectStep: (Int) -> Unit,
  onJumpToTab: (NiviTab) -> Unit,
  onCompleteGuide: () -> Unit,
  onDismissKeepPending: () -> Unit,
) {
  val niviColors = LocalNiviColors.current
  val safeStep = state.firstUseGuideStep.coerceIn(0, FIRST_USE_STEPS.lastIndex)
  val spec = FIRST_USE_STEPS[safeStep]
  val contrastOnBright = if (niviColors.isDark) Color(0xFF0A1014) else Color.White

  Dialog(
    onDismissRequest = onDismissKeepPending,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Card(
      shape = RoundedCornerShape(28.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      border = BorderStroke(1.5.dp, niviColors.greenAccent.copy(alpha = 0.65f)),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 20.dp)
        .heightIn(max = 700.dp)
        .testTag("first_use_guide_dialog"),
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        // Cabecera
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 8.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
          ) {
            Image(
              painter = painterResource(id = R.drawable.nivi_nv_logo_1798620654414),
              contentDescription = "Logo NV de NIVI",
              contentScale = ContentScale.Crop,
              modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp)),
            )
            Column {
              Text(
                text = "🚀 GUÍA RÁPIDA DE USO",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Paso ${safeStep + 1} de ${FIRST_USE_STEPS.size} · NIVI Copiloto",
                style = MaterialTheme.typography.labelSmall,
                color = niviColors.greenAccent,
              )
            }
          }
          IconButton(
            onClick = onDismissKeepPending,
            modifier = Modifier.testTag("close_guide_dialog_button"),
          ) {
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = "Cerrar guía",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        // Indicador interactivo de pasos
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          FIRST_USE_STEPS.forEachIndexed { idx, stepItem ->
            val selected = idx == safeStep
            val completed = idx < safeStep
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = when {
                selected -> niviColors.greenAccent
                completed -> niviColors.greenAccent.copy(alpha = 0.22f)
                else -> MaterialTheme.colorScheme.surfaceVariant
              },
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .clickable { onSelectStep(idx) }
                .testTag("guide_step_pill_${idx + 1}"),
            ) {
              Row(
                modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                if (completed) {
                  Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = niviColors.greenAccent,
                    modifier = Modifier.size(14.dp),
                  )
                  Spacer(Modifier.width(2.dp))
                }
                Text(
                  text = "${stepItem.number}",
                  style = MaterialTheme.typography.labelMedium,
                  color = when {
                    selected -> contrastOnBright
                    completed -> niviColors.greenAccent
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                  },
                )
              }
            }
          }
        }

        HorizontalDivider(
          color = niviColors.cardBorder,
          thickness = 1.dp,
          modifier = Modifier.padding(top = 6.dp),
        )

        // Cuerpo scrolleable del paso activo
        Column(
          modifier = Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = niviColors.cyanAccent.copy(alpha = 0.14f),
          ) {
            Text(
              text = spec.badge,
              style = MaterialTheme.typography.labelSmall,
              color = niviColors.cyanAccent,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }

          Text(
            text = spec.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )

          Text(
            text = spec.summary,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          GuideStepVisualPreview(stepIndex = safeStep, state = state)

          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            spec.bullets.forEachIndexed { bIdx, line ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
              ) {
                Box(
                  modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(niviColors.greenAccent.copy(alpha = 0.18f)),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = "${bIdx + 1}",
                    style = MaterialTheme.typography.labelSmall,
                    color = niviColors.greenAccent,
                  )
                }
                Text(
                  text = line,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }

          if (spec.targetTab != null) {
            OutlinedButton(
              onClick = { onJumpToTab(spec.targetTab) },
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(1.dp, niviColors.cyanAccent),
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("guide_jump_tab_button"),
            ) {
              Text(
                text = spec.actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = niviColors.cyanAccent,
              )
            }
          }
        }

        HorizontalDivider(color = niviColors.cardBorder, thickness = 1.dp)

        // Navegación inferior
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (safeStep > 0) {
            TextButton(
              onClick = { onSelectStep(safeStep - 1) },
              modifier = Modifier
                .height(48.dp)
                .testTag("guide_prev_button"),
            ) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(4.dp))
              Text("Anterior")
            }
          } else {
            TextButton(
              onClick = onCompleteGuide,
              modifier = Modifier
                .height(48.dp)
                .testTag("guide_skip_button"),
            ) {
              Text("Omitir")
            }
          }

          val isLast = safeStep == FIRST_USE_STEPS.lastIndex
          Button(
            onClick = {
              if (isLast) onCompleteGuide() else onSelectStep(safeStep + 1)
            },
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 18.dp),
            modifier = Modifier
              .height(48.dp)
              .testTag("guide_next_or_done_button"),
            colors = ButtonDefaults.buttonColors(
              containerColor = niviColors.greenAccent,
              contentColor = contrastOnBright,
            ),
          ) {
            Text(
              text = if (isLast) "🚀 ¡Listo, empezar!" else "Siguiente",
              style = MaterialTheme.typography.labelLarge,
            )
            if (!isLast) {
              Spacer(Modifier.width(6.dp))
              Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
          }
        }
      }
    }
  }
}

@Composable
private fun GuideStepVisualPreview(
  stepIndex: Int,
  state: NiviMainUiState,
) {
  val niviColors = LocalNiviColors.current
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(1.dp, niviColors.cardBorder),
    modifier = Modifier.fillMaxWidth(),
  ) {
    when (stepIndex) {
      0 -> {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = "ESTADO ACTUAL EN TU TELÉFONO",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            PermissionStatusMiniChip(
              icon = Icons.Default.GpsFixed,
              label = "GPS",
              ready = state.hasLocationPermission,
              modifier = Modifier.weight(1f),
            )
            PermissionStatusMiniChip(
              icon = Icons.Default.Layers,
              label = "Burbuja",
              ready = state.hasOverlayPermission,
              modifier = Modifier.weight(1f),
            )
            PermissionStatusMiniChip(
              icon = Icons.Default.NotificationsActive,
              label = "2do Plano",
              ready = state.isForegroundServiceRunning,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      1 -> {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            GuideMiniFieldBox(
              title = "1. MIN TOTALES",
              value = "17",
              accent = niviColors.greenAccent,
              modifier = Modifier.weight(1f),
            )
            GuideMiniFieldBox(
              title = "2. KM TOTALES",
              value = "4.3",
              accent = niviColors.cyanAccent,
              modifier = Modifier.weight(1f),
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            GuideMiniTag(label = "TARJETA ÷0.899", accent = niviColors.amberAccent, modifier = Modifier.weight(1f))
            GuideMiniTag(label = "Rec >8m (opcional)", accent = niviColors.cyanAccent, modifier = Modifier.weight(1f))
          }
        }
      }

      2 -> {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column {
              Text("OFERTA SUGERIDA", style = MaterialTheme.typography.labelSmall, color = niviColors.greenAccent)
              Text("$57 MXN", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            Column(horizontalAlignment = Alignment.End) {
              Text("CONTRAOFERTA", style = MaterialTheme.typography.labelSmall, color = niviColors.cyanAccent)
              Text("$68 MXN", style = MaterialTheme.typography.titleMedium, color = niviColors.cyanAccent)
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            GuideMiniTag(label = "-5", accent = niviColors.amberAccent, modifier = Modifier.weight(1f))
            GuideMiniTag(label = "Tarifa aceptada", accent = niviColors.greenAccent, modifier = Modifier.weight(1.6f))
            GuideMiniTag(label = "+5", accent = niviColors.amberAccent, modifier = Modifier.weight(1f))
          }
        }
      }

      3 -> {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            GuideMiniFieldBox(title = "ESPERA", value = "3m / 5m", accent = niviColors.amberAccent, modifier = Modifier.weight(1f))
            GuideMiniFieldBox(title = "ENCADENADO", value = "-7 min", accent = niviColors.cyanAccent, modifier = Modifier.weight(1f))
            GuideMiniFieldBox(title = "CIERRE", value = "$ real", accent = niviColors.greenAccent, modifier = Modifier.weight(1f))
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = niviColors.greenAccent, modifier = Modifier.size(16.dp))
            Text(
              text = "El encadenado se habilita ya con el pasajero a bordo.",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      else -> {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.AutoMirrored.Filled.DirectionsRun, contentDescription = null, tint = niviColors.greenAccent, modifier = Modifier.size(16.dp))
            Text(
              text = "QUÉ HACER: Mantente en corredor activo",
              style = MaterialTheme.typography.labelSmall,
              color = niviColors.greenAccent,
            )
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.Tune, contentDescription = null, tint = niviColors.cyanAccent, modifier = Modifier.size(16.dp))
            Text(
              text = "HACIA DÓNDE IR: Base o zona de mayor demanda",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.Psychology, contentDescription = null, tint = niviColors.amberAccent, modifier = Modifier.size(16.dp))
            Text(
              text = "Calibración histórica activa desde 3+ viajes reales",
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
private fun PermissionStatusMiniChip(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  ready: Boolean,
  modifier: Modifier = Modifier,
) {
  val niviColors = LocalNiviColors.current
  val accent = if (ready) niviColors.greenAccent else niviColors.amberAccent
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
      Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
      Text(
        text = if (ready) "Listo" else "Pendiente",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = accent,
      )
    }
  }
}

@Composable
private fun GuideMiniFieldBox(
  title: String,
  value: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
      Text(value, style = MaterialTheme.typography.titleSmall, color = accent, maxLines = 1)
    }
  }
}

@Composable
private fun GuideMiniTag(
  label: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = accent.copy(alpha = 0.14f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
    modifier = modifier,
  ) {
    Box(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(label, style = MaterialTheme.typography.labelSmall, color = accent, maxLines = 1)
    }
  }
}
