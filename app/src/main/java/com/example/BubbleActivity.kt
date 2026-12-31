package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.domain.CertaintyTag
import com.example.domain.TripStage
import com.example.ui.NiviMainUiState
import com.example.ui.NiviViewModel
import com.example.ui.components.NiviFormatters
import com.example.ui.screens.OfertasScreen
import com.example.ui.theme.LocalNiviColors
import com.example.ui.theme.MyApplicationTheme

/**
 * Actividad compacta embebida en la Burbuja del sistema Android (o lanzada desde
 * Notificación / Mosaico Rápido) para evaluar ofertas en 4 números sin abrir toda la app.
 */
class BubbleActivity : ComponentActivity() {

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val vm: NiviViewModel = viewModel()
      val state by vm.uiState.collectAsStateWithLifecycle()

      val view = LocalView.current
      if (!view.isInEditMode) {
        SideEffect {
          val window = window ?: return@SideEffect
          WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !state.isDarkMode
          WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !state.isDarkMode
        }
      }

      BackHandler(enabled = state.currentEvaluation != null) {
        vm.editOfferData()
      }

      MyApplicationTheme(darkTheme = state.isDarkMode) {
        BubbleQuickEvaluatorShell(
          state = state,
          onToggleTheme = vm::toggleDarkMode,
          onToggleVoice = vm::toggleVoiceEnabled,
          onOpenFullApp = {
            startActivity(
              Intent(this@BubbleActivity, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
              }
            )
            finish()
          },
          onCollapseBubble = { finish() },
          onMarkArrived = vm::markArrivedAtPickup,
          onStartTrip = vm::startPassengerTrip,
          onFinishTrip = { vm.finishActiveTrip() },
          evaluatorContent = { modifier ->
            OfertasScreen(
              state = state,
              onSelectModality = vm::setOfferModality,
              onSelectPayment = vm::setOfferPaymentMethod,
              onToggleNoResponsibility = vm::toggleNoResponsibility,
              onSelectField = vm::selectOfferField,
              onDigit = vm::onKeypadDigit,
              onBackspace = vm::onKeypadBackspace,
              onAdvance = vm::onKeypadAdvance,
              onClearDraft = vm::clearOfferDraft,
              onAcceptOffer = { vm.acceptEvaluatedOffer(navigateToTripsTab = false) },
              onRejectOffer = vm::rejectEvaluatedOffer,
              onEditOffer = vm::editOfferData,
              onReevaluateOffer = vm::reevaluateOffer,
              modifier = modifier,
              onPreset = vm::applyQuickPresetAndAdvance,
              onAdjustAcceptedFare = vm::adjustAcceptedFareDelta,
              onSetAcceptedFare = vm::setAcceptedFareOverride,
              onToggleLongPickup = vm::toggleLongPickupOver8Min,
              onSelectRadarZone = vm::selectRadarZone,
              onSelectProfitTier = vm::setProfitTier,
              onQuickRejectNoResponsibility = vm::rejectOfferNoResponsibilityImmediate,
            )
          },
        )
      }
    }
  }
}

@Composable
private fun BubbleQuickEvaluatorShell(
  state: NiviMainUiState,
  onToggleTheme: () -> Unit,
  onToggleVoice: () -> Unit,
  onOpenFullApp: () -> Unit,
  onCollapseBubble: () -> Unit,
  onMarkArrived: () -> Unit,
  onStartTrip: () -> Unit,
  onFinishTrip: () -> Unit,
  evaluatorContent: @Composable (Modifier) -> Unit,
) {
  val niviColors = LocalNiviColors.current
  val contrastOnBright = if (niviColors.isDark) Color(0xFF0A1014) else Color.White
  val alert = state.surveillanceAlert
  val engineColor = when (alert?.tag) {
    CertaintyTag.RESPALDADA -> niviColors.greenAccent
    CertaintyTag.PREDICTIVA -> niviColors.cyanAccent
    CertaintyTag.INFO_INSUFICIENTE -> niviColors.amberAccent
    null -> niviColors.cyanAccent
  }
  val trip = state.activeTrip
  val now = state.nowMs

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      Surface(color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 6.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.weight(1f),
            ) {
              IconButton(
                onClick = onToggleTheme,
                modifier = Modifier.testTag("bubble_toggle_theme_button"),
              ) {
                Icon(
                  imageVector = if (state.isDarkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                  contentDescription = stringResource(R.string.toggle_theme_cd),
                  tint = if (state.isDarkMode) niviColors.amberAccent else niviColors.cyanAccent,
                  modifier = Modifier.size(18.dp),
                )
              }
              Box(
                modifier = Modifier
                  .size(10.dp)
                  .clip(CircleShape)
                  .background(engineColor)
              )
              Column {
                Text(
                  text = "🫧 NIVI BURBUJA · ⚡ EVALUADOR",
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.testTag("bubble_activity_header"),
                )
                Text(
                  text = "${alert?.tag?.badge ?: "[ACTIVO]"} · ${state.currentStreetLabel}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(
                onClick = onToggleVoice,
                modifier = Modifier.testTag("bubble_toggle_voice_button"),
              ) {
                Icon(
                  imageVector = if (state.isVoiceEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                  contentDescription = stringResource(R.string.toggle_voice_cd),
                  tint = if (state.isVoiceEnabled) niviColors.greenAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(18.dp),
                )
              }
              IconButton(
                onClick = onOpenFullApp,
                modifier = Modifier.testTag("bubble_open_full_app_button"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                  contentDescription = "Abrir app completa",
                  tint = niviColors.cyanAccent,
                  modifier = Modifier.size(18.dp),
                )
              }
              IconButton(
                onClick = onCollapseBubble,
                modifier = Modifier.testTag("bubble_collapse_button"),
              ) {
                Icon(
                  imageVector = Icons.Default.Close,
                  contentDescription = "Minimizar burbuja",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
          }
          HorizontalDivider(color = niviColors.cardBorder, thickness = 1.5.dp)
        }
      }
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
      if (trip != null) {
        val stageCountdownMs = when (trip.stage) {
          TripStage.RUMBO_RECOGER -> ((trip.estPickupMin * 60_000.0).toLong() - (now - trip.pickupStageStartMs).coerceAtLeast(0L))
          TripStage.ESPERA_PASAJERO -> {
            val waitElapsed = (now - trip.waitStageStartMs).coerceAtLeast(0L)
            val to3 = (3 * 60_000L) - waitElapsed
            if (to3 >= 0L) to3 else (5 * 60_000L) - waitElapsed
          }
          TripStage.EN_VIAJE -> ((trip.estTripMin * 60_000.0).toLong() - (now - trip.tripStageStartMs).coerceAtLeast(0L))
          TripStage.IDLE -> 0L
        }
        val timerColor = when {
          stageCountdownMs < -60_000L -> niviColors.redAccent
          stageCountdownMs < 0L -> niviColors.amberAccent
          else -> niviColors.greenAccent
        }
        Surface(
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, timerColor.copy(alpha = 0.6f)),
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("bubble_active_trip_strip"),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "${trip.stage.label} · ${NiviFormatters.formatCountdownSigned(stageCountdownMs)}",
                style = MaterialTheme.typography.titleSmall,
                color = timerColor,
              )
              Text(
                text = when {
                  trip.queuedTrip != null -> "Con viaje encadenado en cola"
                  trip.stage == TripStage.EN_VIAJE && stageCountdownMs <= 7 * 60_000L -> "Usuario a bordo (≤7 min) · Encadenado disponible"
                  else -> "${trip.modality.label} · Neto ${NiviFormatters.formatCurrency(trip.netLiquidFare)}"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            val (actionLabel, onAction) = when (trip.stage) {
              TripStage.RUMBO_RECOGER -> "📍 LLEGUÉ" to onMarkArrived
              TripStage.ESPERA_PASAJERO -> "▶️ INICIAR" to onStartTrip
              TripStage.EN_VIAJE -> "🏁 FIN" to onFinishTrip
              TripStage.IDLE -> "" to {}
            }
            if (actionLabel.isNotEmpty()) {
              Button(
                onClick = onAction,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.height(48.dp),
                colors = ButtonDefaults.buttonColors(
                  containerColor = timerColor,
                  contentColor = if (timerColor == niviColors.amberAccent) Color.White else contrastOnBright,
                ),
              ) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge)
              }
            }
          }
        }
      } else {
        state.idleDirective?.let { directive ->
          Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, engineColor.copy(alpha = 0.6f)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 10.dp, vertical = 6.dp)
              .testTag("bubble_idle_directive_strip"),
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              Text(
                text = "⚡ QUÉ HACER: ${directive.actionWhatToDo}",
                style = MaterialTheme.typography.labelSmall,
                color = engineColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "📍 IR A: ${directive.whereToGo}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }

      Box(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
      ) {
        evaluatorContent(Modifier.fillMaxSize())
      }
    }
  }
}
