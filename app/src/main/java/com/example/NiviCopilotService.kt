package com.example

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.SwapVert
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.domain.ActiveTripState
import com.example.domain.CertaintyTag
import com.example.domain.Modality
import com.example.domain.OfferVerdict
import com.example.domain.PaymentMethod
import com.example.domain.TripStage
import com.example.ui.NiviMainUiState
import com.example.ui.NiviRuntimeController
import com.example.ui.components.NiviFormatters
import com.example.ui.theme.LocalNiviColors
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Servicio en primer plano 24/7 que mantiene activo el motor territorial y aloja
 * la burbuja flotante arrastrable no intrusiva sobre DiDi Conductor.
 */
class NiviCopilotService : Service() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private lateinit var controller: NiviRuntimeController

  private var windowManager: WindowManager? = null
  private var overlayView: ComposeView? = null
  private var overlayLifecycleOwner: OverlayLifecycleOwner? = null
  private var overlayLayoutParams: WindowManager.LayoutParams? = null
  private var notificationCollectorJob: Job? = null

  private var pillX = 24
  private var pillY = 220
  private var expandedCustomY: Int? = null

  override fun onCreate() {
    super.onCreate()
    controller = NiviRuntimeController.getInstance(application)
    controller.setForegroundServiceRunning(true)
    windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    val metrics = resources.displayMetrics
    // Modo 1: Anclado en margen medio izquierdo (arriba del velocímetro, nunca invade esquina derecha "X" ni flechas)
    pillX = (metrics.density * 10f).roundToInt().coerceAtLeast(10)
    pillY = (metrics.heightPixels * 0.56f).roundToInt().coerceAtLeast(180)
    ensureForegroundChannel()
    startNotificationUpdates()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val action = intent?.action ?: ACTION_START_FOREGROUND
    promoteToForeground(controller.uiState.value)

    when (action) {
      ACTION_START_FOREGROUND -> Unit
      ACTION_SHOW_FLOATING_BUBBLE -> {
        if (Settings.canDrawOverlays(this)) {
          controller.setOverlayBubbleState(visible = true, expanded = false)
          attachOverlayIfNeeded()
        }
      }
      ACTION_EXPAND_OVERLAY_EVALUATOR -> {
        if (Settings.canDrawOverlays(this)) {
          controller.setOverlayBubbleState(visible = true, expanded = true)
          attachOverlayIfNeeded()
        } else {
          startActivity(
            Intent(this, BubbleActivity::class.java).apply {
              addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
          )
        }
      }
      ACTION_COLLAPSE_OVERLAY_BUBBLE -> {
        controller.setOverlayEvaluatorExpanded(false)
      }
      ACTION_HIDE_FLOATING_BUBBLE -> {
        detachOverlay()
        controller.setOverlayBubbleState(visible = false, expanded = false)
      }
      ACTION_STOP_SERVICE -> {
        detachOverlay()
        controller.setOverlayBubbleState(visible = false, expanded = false)
        controller.setForegroundServiceRunning(false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
        return START_NOT_STICKY
      }
    }
    return START_STICKY
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onDestroy() {
    notificationCollectorJob?.cancel()
    detachOverlay()
    controller.setOverlayBubbleState(visible = false, expanded = false)
    controller.setForegroundServiceRunning(false)
    serviceScope.cancel()
    super.onDestroy()
  }

  private fun ensureForegroundChannel() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val nm = getSystemService(NotificationManager::class.java) ?: return
    if (nm.getNotificationChannel(FG_CHANNEL_ID) != null) return
    val channel = NotificationChannel(
      FG_CHANNEL_ID,
      getString(R.string.fg_channel_name),
      NotificationManager.IMPORTANCE_LOW,
    ).apply {
      description = getString(R.string.fg_channel_desc)
      setShowBadge(false)
      enableVibration(false)
      setSound(null, null)
    }
    nm.createNotificationChannel(channel)
  }

  private fun promoteToForeground(state: NiviMainUiState) {
    val notification = buildForegroundNotification(state)
    val hasLocPerm =
      ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      if (hasLocPerm) {
        ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
      } else {
        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
      }
    } else {
      0
    }

    runCatching {
      ServiceCompat.startForeground(this, FG_NOTIFICATION_ID, notification, fgType)
    }.onFailure {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        runCatching {
          ServiceCompat.startForeground(
            this,
            FG_NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
          )
        }
      }
    }
  }

  private fun startNotificationUpdates() {
    notificationCollectorJob?.cancel()
    var lastNotifSecond = 0L
    notificationCollectorJob = serviceScope.launch {
      controller.uiState.collect { state ->
        val nowSec = state.nowMs / 1000L
        val hasTrip = state.activeTrip != null
        val minIntervalSec = if (hasTrip) 2L else 10L
        if (nowSec - lastNotifSecond >= minIntervalSec) {
          lastNotifSecond = nowSec
          val nm = getSystemService(NotificationManager::class.java)
          runCatching {
            nm?.notify(FG_NOTIFICATION_ID, buildForegroundNotification(state))
          }
        }
      }
    }
  }

  private fun buildForegroundNotification(state: NiviMainUiState) = run {
    val openAppIntent = PendingIntent.getActivity(
      this,
      201,
      Intent(this, MainActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
      },
      pendingImmutableFlags(),
    )

    val evalActionIntent = if (Settings.canDrawOverlays(this)) {
      PendingIntent.getService(
        this,
        202,
        Intent(this, NiviCopilotService::class.java).apply {
          action = ACTION_EXPAND_OVERLAY_EVALUATOR
        },
        pendingImmutableFlags(),
      )
    } else {
      PendingIntent.getActivity(
        this,
        203,
        Intent(this, BubbleActivity::class.java).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        },
        pendingImmutableFlags(),
      )
    }

    val stopIntent = PendingIntent.getService(
      this,
      204,
      Intent(this, NiviCopilotService::class.java).apply {
        action = ACTION_STOP_SERVICE
      },
      pendingImmutableFlags(),
    )

    val trip = state.activeTrip
    val directive = state.idleDirective
    val title = if (trip != null) {
      val rem = computeTripStageCountdownMs(trip, state.nowMs)
      "NIVI · ${trip.stage.label} · ${NiviFormatters.formatCountdownSigned(rem)}"
    } else if (directive != null) {
      "NIVI · ${directive.shortPillLabel} · ${state.offerDraft.context.label}"
    } else {
      "NIVI Copiloto · ${state.shift.status.label} · Auto ${state.offerDraft.context.label}"
    }
    val contentText = if (trip == null && directive != null) {
      directive.actionWhatToDo
    } else {
      state.surveillanceAlert?.title ?: "${state.geoMatch.cell.name} · ${state.currentStreetLabel}"
    }

    val builder = NotificationCompat.Builder(this, FG_CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_nivi_bubble)
      .setContentTitle(title)
      .setContentText(contentText)
      .setContentIntent(openAppIntent)
      .setOngoing(true)
      .setSilent(true)
      .setOnlyAlertOnce(true)
      .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
      .addAction(
        R.drawable.ic_nivi_bubble,
        if (trip?.stage == TripStage.EN_VIAJE) "Encadenada" else "Evaluar",
        evalActionIntent,
      )
      .addAction(R.drawable.ic_nivi_bubble, "Detener", stopIntent)

    if (trip == null && directive != null) {
      builder.setStyle(
        NotificationCompat.BigTextStyle()
          .bigText("QUÉ HACER: ${directive.actionWhatToDo}\nIR A: ${directive.whereToGo}")
      )
    }
    builder.build()
  }

  private fun pendingImmutableFlags(): Int {
    return PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
  }

  private fun attachOverlayIfNeeded() {
    if (overlayView != null || !Settings.canDrawOverlays(this)) return
    val wm = windowManager ?: return

    val lifecycleOwner = OverlayLifecycleOwner().apply { onCreate() }
    val initState = controller.uiState.value
    val params = createOverlayParams(
      expanded = initState.isOverlayEvaluatorExpanded,
      dockedTop = initState.isOverlayDockedTop,
    )

    val composeView = ComposeView(this).apply {
      setViewTreeLifecycleOwner(lifecycleOwner)
      setViewTreeViewModelStoreOwner(lifecycleOwner)
      setViewTreeSavedStateRegistryOwner(lifecycleOwner)
      setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
      setContent {
        val state by controller.uiState.collectAsStateWithLifecycle()

        LaunchedEffect(state.isOverlayEvaluatorExpanded, state.isOverlayDockedTop) {
          val updated = createOverlayParams(
            expanded = state.isOverlayEvaluatorExpanded,
            dockedTop = state.isOverlayDockedTop,
          )
          overlayLayoutParams = updated
          runCatching {
            if (isAttachedToWindow) {
              wm.updateViewLayout(this@apply, updated)
            }
          }
        }

        MyApplicationTheme(darkTheme = state.isDarkMode) {
          if (state.isOverlayEvaluatorExpanded) {
            ExpandedDockedOverlayEvaluator(
              state = state,
              onToggleDockPosition = {
                expandedCustomY = null
                controller.toggleOverlayDockPosition()
              },
              onDragVertical = { dy ->
                val lp = overlayLayoutParams ?: return@ExpandedDockedOverlayEvaluator
                val metrics = resources.displayMetrics
                val maxY = (metrics.heightPixels - this@apply.height).coerceAtLeast(0)
                val nextY = (lp.y + dy.roundToInt()).coerceIn(0, maxY)
                lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                lp.y = nextY
                expandedCustomY = nextY
                runCatching { wm.updateViewLayout(this@apply, lp) }
              },
              onCollapseToBubble = { controller.setOverlayEvaluatorExpanded(false) },
              onCloseOverlay = {
                detachOverlay()
                controller.setOverlayBubbleState(visible = false, expanded = false)
              },
              onOpenFullApp = {
                controller.setOverlayEvaluatorExpanded(false)
                startActivity(
                  Intent(this@NiviCopilotService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                  }
                )
              },
              onToggleVoice = controller::toggleVoiceEnabled,
              onCycleModality = {
                val all = Modality.entries
                val next = all[(all.indexOf(state.offerDraft.modality) + 1) % all.size]
                controller.setOfferModality(next)
              },
              onTogglePayment = {
                val next = if (state.offerDraft.paymentMethod == PaymentMethod.EFECTIVO) {
                  PaymentMethod.TARJETA
                } else {
                  PaymentMethod.EFECTIVO
                }
                controller.setOfferPaymentMethod(next)
              },
              onToggleNoResponsibility = controller::toggleNoResponsibility,
              onSelectField = controller::selectOfferField,
              onPreset = controller::applyQuickPresetAndAdvance,
              onDigit = controller::onKeypadDigit,
              onBackspace = controller::onKeypadBackspace,
              onAdvance = controller::onKeypadAdvance,
              onClearDraft = controller::clearOfferDraft,
              onAcceptOffer = {
                controller.acceptEvaluatedOffer(navigateToTripsTab = false)
                controller.setOverlayEvaluatorExpanded(false)
              },
              onRejectOffer = {
                controller.rejectEvaluatedOffer()
                controller.setOverlayEvaluatorExpanded(false)
              },
              onEditOffer = controller::editOfferData,
              onAdjustAcceptedFare = controller::adjustAcceptedFareDelta,
              onSetAcceptedFare = controller::setAcceptedFareOverride,
              onToggleLongPickup = controller::toggleLongPickupOver8Min,
            )
          } else {
            CollapsedFloatingBubblePill(
              state = state,
              onExpandEvaluator = {
                controller.clearOfferDraft()
                controller.setOverlayEvaluatorExpanded(true)
              },
              onAdvanceStage = {
                when (state.activeTrip?.stage) {
                  TripStage.RUMBO_RECOGER -> controller.markArrivedAtPickup()
                  TripStage.ESPERA_PASAJERO -> controller.startPassengerTrip()
                  TripStage.EN_VIAJE -> controller.finishActiveTrip()
                  else -> controller.setOverlayEvaluatorExpanded(true)
                }
              },
              onDrag = { dx, dy ->
                val lp = overlayLayoutParams ?: return@CollapsedFloatingBubblePill
                val metrics = resources.displayMetrics
                val maxX = (metrics.widthPixels - this@apply.width).coerceAtLeast(0)
                val maxY = (metrics.heightPixels - this@apply.height).coerceAtLeast(0)
                pillX = (lp.x + dx.roundToInt()).coerceIn(0, maxX)
                pillY = (lp.y + dy.roundToInt()).coerceIn(0, maxY)
                lp.x = pillX
                lp.y = pillY
                runCatching { wm.updateViewLayout(this@apply, lp) }
              },
            )
          }
        }
      }
    }

    runCatching {
      wm.addView(composeView, params)
      overlayView = composeView
      overlayLifecycleOwner = lifecycleOwner
      overlayLayoutParams = params
    }.onFailure {
      lifecycleOwner.onDestroy()
      controller.setOverlayBubbleState(visible = false, expanded = false)
    }
  }

  private fun createOverlayParams(
    expanded: Boolean,
    dockedTop: Boolean,
  ): WindowManager.LayoutParams {
    val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
      @Suppress("DEPRECATION")
      WindowManager.LayoutParams.TYPE_PHONE
    }
    val metrics = resources.displayMetrics
    val width = if (expanded) {
      (metrics.widthPixels * 0.96f).roundToInt().coerceAtLeast(320)
    } else {
      WindowManager.LayoutParams.WRAP_CONTENT
    }
    return WindowManager.LayoutParams(
      width,
      WindowManager.LayoutParams.WRAP_CONTENT,
      windowType,
      WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
      PixelFormat.TRANSLUCENT,
    ).apply {
      if (expanded) {
        val customY = expandedCustomY
        if (customY != null) {
          gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
          x = 0
          y = customY
        } else {
          gravity = (if (dockedTop) Gravity.TOP else Gravity.BOTTOM) or Gravity.CENTER_HORIZONTAL
          x = 0
          y = (metrics.density * if (dockedTop) 2f else 18f).roundToInt()
        }
      } else {
        gravity = Gravity.TOP or Gravity.START
        x = pillX
        y = pillY
      }
    }
  }

  private fun detachOverlay() {
    val view = overlayView
    overlayView = null
    overlayLayoutParams = null
    if (view != null) {
      runCatching { windowManager?.removeViewImmediate(view) }
    }
    overlayLifecycleOwner?.onDestroy()
    overlayLifecycleOwner = null
  }

  companion object {
    const val FG_CHANNEL_ID = "nivi_copilot_foreground"
    const val FG_NOTIFICATION_ID = 2027

    const val ACTION_START_FOREGROUND = "com.example.action.START_FOREGROUND"
    const val ACTION_SHOW_FLOATING_BUBBLE = "com.example.action.SHOW_FLOATING_BUBBLE"
    const val ACTION_EXPAND_OVERLAY_EVALUATOR = "com.example.action.EXPAND_OVERLAY_EVALUATOR"
    const val ACTION_COLLAPSE_OVERLAY_BUBBLE = "com.example.action.COLLAPSE_OVERLAY_BUBBLE"
    const val ACTION_HIDE_FLOATING_BUBBLE = "com.example.action.HIDE_FLOATING_BUBBLE"
    const val ACTION_STOP_SERVICE = "com.example.action.STOP_SERVICE"

    fun startForegroundEngine(context: Context) {
      dispatchAction(context, ACTION_START_FOREGROUND)
    }

    fun showFloatingBubble(context: Context, expanded: Boolean = false) {
      dispatchAction(
        context,
        if (expanded) ACTION_EXPAND_OVERLAY_EVALUATOR else ACTION_SHOW_FLOATING_BUBBLE,
      )
    }

    fun hideFloatingBubble(context: Context) {
      val intent = Intent(context, NiviCopilotService::class.java).apply {
        action = ACTION_HIDE_FLOATING_BUBBLE
      }
      runCatching { context.startService(intent) }
    }

    fun stopCopilotService(context: Context) {
      val intent = Intent(context, NiviCopilotService::class.java).apply {
        action = ACTION_STOP_SERVICE
      }
      runCatching { context.startService(intent) }
    }

    private fun dispatchAction(context: Context, action: String) {
      val intent = Intent(context, NiviCopilotService::class.java).apply {
        this.action = action
      }
      runCatching {
        ContextCompat.startForegroundService(context, intent)
      }
    }
  }
}

private fun computeTripStageCountdownMs(trip: ActiveTripState, nowMs: Long): Long {
  return when (trip.stage) {
    TripStage.RUMBO_RECOGER -> ((trip.estPickupMin * 60_000.0).toLong() - (nowMs - trip.pickupStageStartMs).coerceAtLeast(0L))
    TripStage.ESPERA_PASAJERO -> {
      val waitElapsed = (nowMs - trip.waitStageStartMs).coerceAtLeast(0L)
      val to3 = (3 * 60_000L) - waitElapsed
      if (to3 >= 0L) to3 else (5 * 60_000L) - waitElapsed
    }
    TripStage.EN_VIAJE -> ((trip.estTripMin * 60_000.0).toLong() - (nowMs - trip.tripStageStartMs).coerceAtLeast(0L))
    TripStage.IDLE -> 0L
  }
}

private class OverlayLifecycleOwner :
  LifecycleOwner,
  ViewModelStoreOwner,
  SavedStateRegistryOwner {

  private val lifecycleRegistry = LifecycleRegistry(this)
  private val store = ViewModelStore()
  private val savedStateController = SavedStateRegistryController.create(this)

  override val lifecycle: Lifecycle get() = lifecycleRegistry
  override val viewModelStore: ViewModelStore get() = store
  override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

  fun onCreate() {
    savedStateController.performRestore(null)
    lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
    lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
  }

  fun onDestroy() {
    lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
    lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
    lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
    store.clear()
  }
}

@Composable
private fun CollapsedFloatingBubblePill(
  state: NiviMainUiState,
  onExpandEvaluator: () -> Unit,
  onAdvanceStage: () -> Unit,
  onDrag: (Float, Float) -> Unit,
) {
  val niviColors = LocalNiviColors.current
  val contrastOnBright = if (niviColors.isDark) Color(0xFF0A1014) else Color.White
  val engineColor = when (state.surveillanceAlert?.tag) {
    CertaintyTag.RESPALDADA -> niviColors.greenAccent
    CertaintyTag.PREDICTIVA -> niviColors.cyanAccent
    CertaintyTag.INFO_INSUFICIENTE -> niviColors.amberAccent
    null -> niviColors.cyanAccent
  }
  val trip = state.activeTrip

  val connectedHrs = (state.shift.effectiveConnectedMs(state.nowMs) / 3_600_000.0)
  val currentHourlyMxn = state.currentEvaluation?.ratePerHour
    ?: state.offerDraft.profitTierOverride?.hourlyMxn
    ?: if (connectedHrs >= 0.02) com.example.domain.NiviConstants.HOURLY_TARGET_MXN else com.example.domain.NiviConstants.HOURLY_TARGET_MXN

  if (trip == null) {
    // Modo 1: Píldora Mini de 1 línea ("[Semáforo] $[Ritmo]/h · ⏱️ [Cronómetro] · ⤢")
    val semEmoji = when (state.surveillanceAlert?.tag) {
      CertaintyTag.RESPALDADA -> "🟢"
      CertaintyTag.PREDICTIVA -> "🔵"
      CertaintyTag.INFO_INSUFICIENTE -> "🟠"
      null -> "🔵"
    }
    val clockStr = NiviFormatters.formatDurationHms(state.shift.effectiveConnectedMs(state.nowMs))
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
      border = BorderStroke(1.5.dp, engineColor),
      shadowElevation = 6.dp,
      modifier = Modifier
        .minimumInteractiveComponentSize()
        .height(34.dp)
        .clip(RoundedCornerShape(18.dp))
        .pointerInput(Unit) {
          detectDragGestures { change, dragAmount ->
            change.consume()
            onDrag(dragAmount.x, dragAmount.y)
          }
        }
        .clickable(onClick = onExpandEvaluator)
        .testTag("floating_overlay_pill"),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = "$semEmoji $${currentHourlyMxn.roundToInt()}/h · ⏱️ $clockStr · ⤢",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  } else {
    // Píldora compacta de 1 línea durante viaje activo
    val countdownMs = computeTripStageCountdownMs(trip, state.nowMs)
    val isUserAboard = trip.stage == TripStage.EN_VIAJE
    val isChainedWindowOpen = isUserAboard && trip.queuedTrip == null && countdownMs <= 7 * 60_000L
    val timerColor = when {
      countdownMs < -60_000L -> niviColors.redAccent
      countdownMs < 0L -> niviColors.amberAccent
      isChainedWindowOpen -> niviColors.cyanAccent
      else -> niviColors.greenAccent
    }
    val semEmoji = when {
      countdownMs < -60_000L -> "🔴"
      countdownMs < 0L -> "🟠"
      isChainedWindowOpen -> "🔵"
      else -> "🟢"
    }
    val stageActionLabel = when (trip.stage) {
      TripStage.RUMBO_RECOGER -> "LLEGUÉ"
      TripStage.ESPERA_PASAJERO -> "INICIAR"
      TripStage.EN_VIAJE -> "FIN"
      TripStage.IDLE -> "VER"
    }

    Surface(
      shape = RoundedCornerShape(18.dp),
      color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
      border = BorderStroke(1.5.dp, timerColor),
      shadowElevation = 8.dp,
      modifier = Modifier
        .pointerInput(Unit) {
          detectDragGestures { change, dragAmount ->
            change.consume()
            onDrag(dragAmount.x, dragAmount.y)
          }
        }
        .testTag("floating_overlay_pill_trip"),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onExpandEvaluator)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        ) {
          val estTripRate = (trip.netLiquidFare / (trip.estPickupMin + trip.estTripMin).coerceAtLeast(1.0)) * 60.0
          Text(
            text = "$semEmoji $${estTripRate.roundToInt()}/h · ⏱️",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = NiviFormatters.formatCountdownSigned(countdownMs),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = timerColor,
            modifier = Modifier.testTag("bubble_trip_countdown"),
          )
        }

        Surface(
          shape = RoundedCornerShape(14.dp),
          color = timerColor,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onAdvanceStage)
            .testTag("bubble_trip_stage_button"),
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
          ) {
            Text(
              text = stageActionLabel,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = if (timerColor == niviColors.amberAccent) Color.White else contrastOnBright,
            )
          }
        }

        if (isUserAboard && trip.queuedTrip == null) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (isChainedWindowOpen) niviColors.amberAccent else niviColors.cyanAccent,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(14.dp))
              .clickable(onClick = onExpandEvaluator)
              .testTag("bubble_chained_eval_button"),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
              Icon(
                imageVector = Icons.Default.Bolt,
                contentDescription = "Evaluar solicitud encadenada",
                tint = if (isChainedWindowOpen) Color.White else contrastOnBright,
                modifier = Modifier.size(14.dp),
              )
              Text(
                text = "ENCAD.",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (isChainedWindowOpen) Color.White else contrastOnBright,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ExpandedDockedOverlayEvaluator(
  state: NiviMainUiState,
  onToggleDockPosition: () -> Unit,
  onDragVertical: (Float) -> Unit,
  onCollapseToBubble: () -> Unit,
  onCloseOverlay: () -> Unit,
  onOpenFullApp: () -> Unit,
  onToggleVoice: () -> Unit,
  onCycleModality: () -> Unit,
  onTogglePayment: () -> Unit,
  onToggleNoResponsibility: () -> Unit,
  onSelectField: (Int) -> Unit,
  onPreset: (String) -> Unit,
  onDigit: (String) -> Unit,
  onBackspace: () -> Unit,
  onAdvance: () -> Unit,
  onClearDraft: () -> Unit,
  onAcceptOffer: () -> Unit,
  onRejectOffer: () -> Unit,
  onEditOffer: () -> Unit,
  onAdjustAcceptedFare: (Double) -> Unit,
  onSetAcceptedFare: (String?) -> Unit,
  onToggleLongPickup: () -> Unit = {},
) {
  val niviColors = LocalNiviColors.current
  val contrastOnBright = if (niviColors.isDark) Color(0xFF0A1014) else Color.White
  val draft = state.offerDraft
  val evaluation = state.currentEvaluation
  val trip = state.activeTrip
  val alert = state.surveillanceAlert
  val engineColor = when (alert?.tag) {
    CertaintyTag.RESPALDADA -> niviColors.greenAccent
    CertaintyTag.PREDICTIVA -> niviColors.cyanAccent
    CertaintyTag.INFO_INSUFICIENTE -> niviColors.amberAccent
    null -> niviColors.cyanAccent
  }
  var showPresetsInsteadOfPad by remember { mutableStateOf(false) }
  var isEditingAcceptedFare by remember(evaluation?.timestampMs) { mutableStateOf(false) }
  var acceptedFareInputText by remember(draft.offeredFareText, evaluation?.timestampMs) {
    mutableStateOf(draft.offeredFareText)
  }

  val peripheralFrameColor = when (evaluation?.verdict) {
    OfferVerdict.VERDE -> niviColors.greenAccent
    OfferVerdict.AMBAR -> niviColors.amberAccent
    OfferVerdict.ROJO -> niviColors.redAccent
    null -> engineColor
  }

  Surface(
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
    // Marco periférico de 6dp con el semáforo activo (lectura instantánea sin desviar la vista)
    border = BorderStroke(6.dp, peripheralFrameColor),
    shadowElevation = 12.dp,
    modifier = Modifier
      .fillMaxWidth()
      .widthIn(max = 520.dp)
      .testTag("floating_overlay_card"),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      // Barra única arrastrable ultra-compacta: permanece arriba sin cubrir la tarjeta de DiDi
      Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        modifier = Modifier.pointerInput(Unit) {
          detectDragGestures { change, dragAmount ->
            change.consume()
            onDragVertical(dragAmount.y)
          }
        },
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 2.dp, top = 1.dp, bottom = 1.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
          Box(
            modifier = Modifier
              .size(7.dp)
              .clip(CircleShape)
              .background(engineColor)
          )
          val headerTitle = if (trip != null) {
            val rem = computeTripStageCountdownMs(trip, state.nowMs)
            when (trip.stage) {
              TripStage.EN_VIAJE -> "ENC ${NiviFormatters.formatCountdownSigned(rem)}"
              TripStage.RUMBO_RECOGER -> "REC ${NiviFormatters.formatCountdownSigned(rem)}"
              TripStage.ESPERA_PASAJERO -> "ESP ${NiviFormatters.formatCountdownSigned(rem)}"
              TripStage.IDLE -> draft.context.label
            }
          } else {
            draft.context.label
          }
          Text(
            text = headerTitle,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (trip?.stage == TripStage.EN_VIAJE) niviColors.cyanAccent else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier.widthIn(max = 76.dp),
            overflow = TextOverflow.Ellipsis,
          )
          OverlayCompactChip(
            label = when (draft.modality) {
              Modality.PON_TU_PRECIO -> "🎯 Precio↻"
              Modality.EXPRESS -> "⚡ Express↻"
              Modality.ENTREGA -> "📦 Entrega↻"
              Modality.MAS_RAPIDO -> "🚀 Rápido↻"
            },
            selected = true,
            accent = niviColors.cyanAccent,
            onClick = onCycleModality,
            modifier = Modifier.weight(1f),
          )
          OverlayCompactChip(
            label = if (draft.paymentMethod == PaymentMethod.TARJETA) "💳 TARJ+11%" else "💰 EFECT.",
            selected = true,
            accent = if (draft.paymentMethod == PaymentMethod.TARJETA) niviColors.amberAccent else niviColors.greenAccent,
            onClick = onTogglePayment,
            modifier = Modifier.weight(0.9f),
          )

          IconButton(
            onClick = { showPresetsInsteadOfPad = !showPresetsInsteadOfPad },
            modifier = Modifier.testTag("overlay_toggle_presets_button"),
          ) {
            Icon(
              imageVector = Icons.Default.Bolt,
              contentDescription = if (showPresetsInsteadOfPad) "Ver teclado" else "Ver atajos rápidos",
              tint = if (showPresetsInsteadOfPad) niviColors.amberAccent else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(16.dp),
            )
          }
          IconButton(
            onClick = onToggleDockPosition,
            modifier = Modifier.testTag("overlay_toggle_dock_button"),
          ) {
            Icon(
              imageVector = Icons.Default.SwapVert,
              contentDescription = if (state.isOverlayDockedTop) "Mover abajo para ver DiDi" else "Mover arriba para ver DiDi",
              tint = niviColors.cyanAccent,
              modifier = Modifier.size(16.dp),
            )
          }
          IconButton(onClick = onToggleVoice) {
            Icon(
              imageVector = if (state.isVoiceEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
              contentDescription = "Voz NIVI",
              tint = if (state.isVoiceEnabled) niviColors.greenAccent else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(15.dp),
            )
          }
          IconButton(onClick = onOpenFullApp) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.OpenInNew,
              contentDescription = "Abrir app completa",
              tint = niviColors.cyanAccent,
              modifier = Modifier.size(15.dp),
            )
          }
          IconButton(onClick = onCollapseToBubble) {
            Icon(
              imageVector = Icons.Default.KeyboardArrowDown,
              contentDescription = "Minimizar a burbuja",
              tint = niviColors.greenAccent,
              modifier = Modifier.size(18.dp),
            )
          }
          IconButton(onClick = onCloseOverlay) {
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = "Ocultar burbuja flotante",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(15.dp),
            )
          }
        }
      }
      HorizontalDivider(color = niviColors.cardBorder, thickness = 1.dp)

      if (evaluation != null) {
        val cardBg = when (evaluation.verdict) {
          OfferVerdict.VERDE -> niviColors.greenCardBg
          OfferVerdict.AMBAR -> niviColors.amberCardBg
          OfferVerdict.ROJO -> niviColors.redCardBg
        }
        val onVerdictInk = when (evaluation.verdict) {
          OfferVerdict.VERDE -> niviColors.greenOnCard
          OfferVerdict.AMBAR -> niviColors.amberOnCard
          OfferVerdict.ROJO -> niviColors.redOnCard
        }
        val borderColor = when (evaluation.verdict) {
          OfferVerdict.VERDE -> niviColors.greenAccent
          OfferVerdict.AMBAR -> niviColors.amberAccent
          OfferVerdict.ROJO -> niviColors.redAccent
        }
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = cardBg.copy(alpha = 0.96f)),
          border = BorderStroke(1.5.dp, borderColor),
          modifier = Modifier
            .fillMaxWidth()
            .padding(6.dp)
            .testTag("overlay_reflex_card"),
        ) {
          Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = evaluation.headline,
                style = MaterialTheme.typography.titleSmall,
                color = onVerdictInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
              Text(
                text = "$${evaluation.ratePerHour.roundToInt()}/h",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = onVerdictInk,
              )
            }
            Text(
              text = evaluation.detail,
              style = MaterialTheme.typography.labelSmall,
              color = onVerdictInk.copy(alpha = 0.90f),
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            if (evaluation.isChainedEval && evaluation.pendingChainedMin != null) {
              Text(
                text = "T_pendiente: ${"%.1f".format(evaluation.pendingChainedMin)} min adicionales",
                style = MaterialTheme.typography.labelSmall,
                color = niviColors.blueOnCard,
              )
            }

            if (draft.modality == Modality.PON_TU_PRECIO) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                OverlayCompactChip(
                  label = "-5",
                  selected = false,
                  accent = borderColor,
                  onClick = { onAdjustAcceptedFare(-5.0) },
                  modifier = Modifier.widthIn(min = 48.dp),
                )
                OverlayCompactChip(
                  label = if (draft.offeredFareText.isBlank()) {
                    "Sug. $${evaluation.suggestedCounterFare.roundToInt()} ✎"
                  } else {
                    "Aceptada $${evaluation.grossShownFare.roundToInt()} ✎"
                  },
                  selected = true,
                  accent = onVerdictInk,
                  onClick = {
                    acceptedFareInputText = draft.offeredFareText
                    isEditingAcceptedFare = !isEditingAcceptedFare
                  },
                  modifier = Modifier.weight(1f),
                )
                OverlayCompactChip(
                  label = "+5",
                  selected = false,
                  accent = borderColor,
                  onClick = { onAdjustAcceptedFare(5.0) },
                  modifier = Modifier.widthIn(min = 48.dp),
                )
                if (draft.offeredFareText.isNotBlank()) {
                  OverlayCompactChip(
                    label = "Auto",
                    selected = false,
                    accent = borderColor,
                    onClick = {
                      isEditingAcceptedFare = false
                      onSetAcceptedFare(null)
                    },
                    modifier = Modifier.widthIn(min = 48.dp),
                  )
                }
              }
            }

            if (isEditingAcceptedFare) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                listOf("1", "2", "3", "4", "5").forEach { d ->
                  OverlayKey(
                    label = d,
                    onClick = {
                      if (acceptedFareInputText.length < 6) acceptedFareInputText += d
                    },
                    modifier = Modifier.weight(1f),
                  )
                }
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = MaterialTheme.colorScheme.surfaceVariant,
                  modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .height(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { acceptedFareInputText = acceptedFareInputText.dropLast(1) },
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      Icons.AutoMirrored.Filled.Backspace,
                      contentDescription = "Borrar tarifa",
                      tint = MaterialTheme.colorScheme.onSurface,
                      modifier = Modifier.size(16.dp),
                    )
                  }
                }
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                listOf("6", "7", "8", "9", "0", ".").forEach { d ->
                  OverlayKey(
                    label = d,
                    onClick = {
                      if (d == "." && acceptedFareInputText.contains(".")) return@OverlayKey
                      if (acceptedFareInputText.length < 6) acceptedFareInputText += d
                    },
                    modifier = Modifier.weight(1f),
                  )
                }
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = borderColor,
                  modifier = Modifier
                    .weight(1.2f)
                    .minimumInteractiveComponentSize()
                    .height(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                      onSetAcceptedFare(acceptedFareInputText)
                      isEditingAcceptedFare = false
                    },
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      Icons.Default.Check,
                      contentDescription = "Aplicar tarifa aceptada",
                      tint = Color.White,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
              }
            } else {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                Button(
                  onClick = onAcceptOffer,
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                  colors = ButtonDefaults.buttonColors(
                    containerColor = niviColors.greenAccent,
                    contentColor = Color.White,
                  ),
                ) {
                  Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("👍 ACEPTAR", style = MaterialTheme.typography.labelLarge)
                }
                Button(
                  onClick = onRejectOffer,
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                  colors = ButtonDefaults.buttonColors(
                    containerColor = niviColors.redAccent,
                    contentColor = Color.White,
                  ),
                ) {
                  Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("👎 RECHAZAR", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                  onClick = onToggleNoResponsibility,
                  shape = RoundedCornerShape(12.dp),
                  border = BorderStroke(
                    1.dp,
                    if (draft.isNoResponsibility) niviColors.redAccent else onVerdictInk.copy(alpha = 0.6f),
                  ),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = onVerdictInk),
                  contentPadding = PaddingValues(horizontal = 8.dp),
                  modifier = Modifier.height(48.dp),
                ) {
                  Text(
                    text = if (draft.isNoResponsibility) "🛡️ SR ✓" else "🛡️ SR",
                    style = MaterialTheme.typography.labelSmall,
                  )
                }
                OutlinedButton(
                  onClick = onEditOffer,
                  shape = RoundedCornerShape(12.dp),
                  border = BorderStroke(1.dp, onVerdictInk.copy(alpha = 0.6f)),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = onVerdictInk),
                  contentPadding = PaddingValues(horizontal = 10.dp),
                  modifier = Modifier.height(48.dp),
                ) {
                  Icon(Icons.Default.Edit, contentDescription = "Editar", modifier = Modifier.size(16.dp))
                }
              }
            }
          }
        }
      } else {
        Column(
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          // 1. Fila compacta de 2 números totales + Tarifa + >8m (sin cubrir tarjeta DiDi)
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            OverlayFieldChip(
              label = "1.MIN TOT",
              value = draft.totalMinText,
              active = draft.activeFieldIndex == 0,
              onClick = { onSelectField(0) },
              modifier = Modifier.weight(1.1f),
            )
            OverlayFieldChip(
              label = "2.KM TOT",
              value = draft.totalKmText,
              active = draft.activeFieldIndex == 1,
              onClick = { onSelectField(1) },
              modifier = Modifier.weight(1.1f),
            )
            OverlayFieldChip(
              label = if (draft.modality.requiresFareInput) "3.$" else "3.$ opc",
              value = draft.offeredFareText,
              active = draft.activeFieldIndex == 2,
              onClick = { onSelectField(2) },
              modifier = Modifier.weight(1f),
            )
            OverlayCompactChip(
              label = if (draft.isLongPickupOver8Min) ">8m ✓" else ">8m",
              selected = draft.isLongPickupOver8Min,
              accent = niviColors.amberAccent,
              onClick = onToggleLongPickup,
              modifier = Modifier
                .weight(0.75f)
                .height(44.dp),
            )
          }

          if (showPresetsInsteadOfPad) {
            val (suffix, presets) = when (draft.activeFieldIndex) {
              0 -> "m" to listOf("10", "15", "20", "25")
              1 -> "km" to listOf("2.5", "4", "6", "8")
              else -> "$" to listOf("45", "60", "85", "120")
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              presets.forEach { preset ->
                val chipText = if (suffix == "$") "$$preset" else "$preset$suffix"
                OverlayCompactChip(
                  label = chipText,
                  selected = false,
                  accent = niviColors.cyanAccent,
                  onClick = { onPreset(preset) },
                  modifier = Modifier.weight(1f),
                )
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              OverlayCompactChip(
                label = "🧹 LIMPIAR",
                selected = false,
                accent = MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = onClearDraft,
                modifier = Modifier.weight(1f),
              )
              OverlayCompactChip(
                label = "🔢 TECLADO",
                selected = false,
                accent = niviColors.cyanAccent,
                onClick = { showPresetsInsteadOfPad = false },
                modifier = Modifier.weight(1.2f),
              )
              OverlayCompactChip(
                label = "⚡ EVALUAR →",
                selected = true,
                accent = niviColors.greenAccent,
                onClick = onAdvance,
                modifier = Modifier.weight(1.2f),
              )
            }
          } else {
            // 2. Teclado numérico ultra-compacto (mantiene el evaluador <= 198dp arriba de la tarjeta DiDi)
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              listOf("1", "2", "3", "4", "5").forEach { d ->
                OverlayKey(label = d, onClick = { onDigit(d) }, modifier = Modifier.weight(1f))
              }
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, niviColors.cardBorder),
                modifier = Modifier
                  .weight(1f)
                  .minimumInteractiveComponentSize()
                  .height(38.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .clickable(onClick = onBackspace),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Borrar", modifier = Modifier.size(16.dp))
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              listOf("6", "7", "8", "9", "0", ".").forEach { d ->
                OverlayKey(label = d, onClick = { onDigit(d) }, modifier = Modifier.weight(1f))
              }
              val isEval = (draft.activeFieldIndex == 1 && !draft.modality.requiresFareInput && draft.offeredFareText.isBlank()) ||
                draft.activeFieldIndex == 2
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isEval) niviColors.greenAccent else niviColors.cyanAccent,
                modifier = Modifier
                  .weight(1.2f)
                  .minimumInteractiveComponentSize()
                  .height(38.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .clickable(onClick = onAdvance),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = if (isEval) "Evaluar" else "Siguiente",
                    tint = contrastOnBright,
                    modifier = Modifier.size(18.dp),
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
private fun OverlayCompactChip(
  label: String,
  selected: Boolean,
  accent: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val niviColors = LocalNiviColors.current
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, if (selected) accent else niviColors.cardBorder),
    modifier = modifier
      .minimumInteractiveComponentSize()
      .height(34.dp)
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick),
  ) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
private fun OverlayFieldChip(
  label: String,
  value: String,
  active: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val niviColors = LocalNiviColors.current
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = if (active) niviColors.cyanAccent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
    border = BorderStroke(if (active) 1.5.dp else 1.dp, if (active) niviColors.cyanAccent else niviColors.cardBorder),
    modifier = modifier
      .minimumInteractiveComponentSize()
      .height(44.dp)
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 3.dp, vertical = 3.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
        color = if (active) niviColors.cyanAccent else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
      )
      Text(
        text = if (value.isEmpty()) "0" else value,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = if (value.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun OverlayKey(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val niviColors = LocalNiviColors.current
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, niviColors.cardBorder),
    modifier = modifier
      .minimumInteractiveComponentSize()
      .height(40.dp)
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Text(
        text = label,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}
