package com.example

import android.Manifest
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MicNone
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.domain.CertaintyTag
import com.example.domain.ExtraIncomeType
import com.example.domain.NiviConstants
import com.example.domain.NiviTab
import com.example.domain.ShiftStatus
import com.example.domain.TripCompletionStatus
import com.example.domain.TripStage
import com.example.domain.ZoneType
import com.example.engine.NiviBubbleManager
import com.example.ui.NiviMainUiState
import com.example.ui.NiviViewModel
import com.example.ui.components.FirstUseInteractiveGuideDialog
import com.example.ui.components.NiviFormatters
import com.example.ui.screens.GestionScreen
import com.example.ui.screens.InicioScreen
import com.example.ui.screens.OfertasScreen
import com.example.ui.screens.PhasedBonusConfigDialog
import com.example.ui.screens.ViajesScreen
import com.example.ui.theme.LocalNiviColors
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

  private val systemPipModeFlow = MutableStateFlow(false)

  override fun onPictureInPictureModeChanged(
    isInPictureInPictureMode: Boolean,
    newConfig: Configuration,
  ) {
    super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
    systemPipModeFlow.value = isInPictureInPictureMode
  }

  private fun tryEnterFloatingPip() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      runCatching {
        val params = PictureInPictureParams.Builder()
          .setAspectRatio(Rational(10, 14))
          .build()
        enterPictureInPictureMode(params)
      }
    }
  }

  private fun openOverlayPermissionSettings() {
    val overlayIntent = Intent(
      Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
      Uri.parse("package:$packageName"),
    ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    runCatching { startActivity(overlayIntent) }.onFailure {
      openAppDetailsSettings()
    }
  }

  private fun openBatteryOptimizationSettings() {
    val batteryIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { startActivity(batteryIntent) }.onFailure {
      openAppDetailsSettings()
    }
  }

  private fun openAppDetailsSettings() {
    val detailsIntent = Intent(
      Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
      Uri.parse("package:$packageName"),
    ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    runCatching { startActivity(detailsIntent) }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val vm: NiviViewModel = viewModel(factory = NiviViewModel.factory(application))
      val state by vm.uiState.collectAsStateWithLifecycle()
      val todayTrips by vm.todayTrips.collectAsStateWithLifecycle()
      val todayOffers by vm.todayOffers.collectAsStateWithLifecycle()
      val recentTrips by vm.recentAllTrips.collectAsStateWithLifecycle()
      val recentOffers by vm.recentAllOffers.collectAsStateWithLifecycle()
      val shiftLogs by vm.todayShiftLogs.collectAsStateWithLifecycle()
      val territorialCells by vm.territorialCells.collectAsStateWithLifecycle()
      val dailyArchives by vm.dailyArchives.collectAsStateWithLifecycle()
      val completedTripsTodayCount = androidx.compose.runtime.remember(todayTrips) {
        todayTrips.count { it.tripStatus == TripCompletionStatus.COMPLETADO.name }
      }
      val isSystemPip by systemPipModeFlow.collectAsStateWithLifecycle()
      val lifecycleOwner = LocalLifecycleOwner.current

      DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
          if (event == Lifecycle.Event.ON_RESUME) {
            vm.refreshSystemPermissions()
          }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
      }

      LaunchedEffect(isSystemPip) {
        if (isSystemPip) {
          vm.setMiniHudActive(true)
        }
      }

      val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
      ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
          perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        vm.onLocationPermissionResult(granted)
      }

      val ioScope = rememberCoroutineScope()

      val importHistoryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
      ) { uri: Uri? ->
        if (uri != null) {
          ioScope.launch {
            val (fileName, textContent) = withContext(Dispatchers.IO) {
              val resolvedName = runCatching {
                contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                  if (c.moveToFirst()) c.getString(0) else null
                }
              }.getOrNull() ?: (uri.lastPathSegment ?: "historial.csv")
              val text = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
              resolvedName to text
            }
            if (textContent.isNotBlank()) {
              vm.importHistoryContent(fileName, textContent)
            }
          }
        }
      }

      val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
      ) { uri: Uri? ->
        if (uri != null) {
          ioScope.launch {
            val csvText = vm.buildCsvExport()
            withContext(Dispatchers.IO) {
              contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                it.write(csvText)
              }
            }
          }
        }
      }

      val exportJsonBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
      ) { uri: Uri? ->
        if (uri != null) {
          ioScope.launch {
            val jsonText = vm.buildJsonBackupExport()
            withContext(Dispatchers.IO) {
              contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                it.write(jsonText)
              }
            }
          }
        }
      }

      val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
      ) { granted ->
        vm.setNotificationPermissionGranted(granted)
        if (granted) {
          val summary = "${state.surveillanceAlert?.title ?: state.geoMatch.cell.name} · Auto ${state.offerDraft.context.label}"
          val posted = NiviBubbleManager.showOrUpdateBubble(this@MainActivity, summary, autoExpand = true)
          vm.setBubblePinned(posted)
          NiviCopilotService.startForegroundEngine(this@MainActivity)
        }
      }

      LaunchedEffect(Unit) {
        vm.refreshSystemPermissions()
        if (!state.hasLocationPermission) {
          locationPermissionLauncher.launch(
            arrayOf(
              Manifest.permission.ACCESS_FINE_LOCATION,
              Manifest.permission.ACCESS_COARSE_LOCATION,
            )
          )
        }
      }

      LaunchedEffect(state.shift.status) {
        if (state.shift.status == ShiftStatus.CONECTADO && !state.isForegroundServiceRunning) {
          NiviCopilotService.startForegroundEngine(this@MainActivity)
        }
      }

      val bubbleSummaryText = if (state.activeTrip == null && state.idleDirective != null) {
        "${state.idleDirective!!.shortPillLabel} · ${state.idleDirective!!.whereToGo}"
      } else {
        "${state.surveillanceAlert?.title ?: state.geoMatch.cell.name} · Auto: ${state.offerDraft.context.label} · ${state.currentStreetLabel}"
      }
      LaunchedEffect(
        state.isBubblePinned,
        state.shift.status,
        state.surveillanceAlert?.id,
        state.idleDirective?.fingerprint,
        state.currentStreetLabel,
      ) {
        if ((state.isBubblePinned || state.shift.status == ShiftStatus.CONECTADO) &&
          NiviBubbleManager.hasNotificationPermission(this@MainActivity)
        ) {
          NiviBubbleManager.showOrUpdateBubble(this@MainActivity, bubbleSummaryText, autoExpand = false)
        }
      }

      val handleForegroundEngineAction: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
          !NiviBubbleManager.hasNotificationPermission(this@MainActivity)
        ) {
          notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (state.isForegroundServiceRunning) {
          NiviCopilotService.stopCopilotService(this@MainActivity)
        } else {
          NiviCopilotService.startForegroundEngine(this@MainActivity)
        }
      }

      val handleOverlayAction: () -> Unit = {
        if (!Settings.canDrawOverlays(this@MainActivity)) {
          openOverlayPermissionSettings()
        } else if (state.isOverlayBubbleVisible) {
          NiviCopilotService.hideFloatingBubble(this@MainActivity)
        } else {
          NiviCopilotService.showFloatingBubble(this@MainActivity, expanded = false)
        }
      }

      val launchSystemBubble: (Boolean) -> Unit = { autoExpand ->
        if (Settings.canDrawOverlays(this@MainActivity)) {
          NiviCopilotService.showFloatingBubble(this@MainActivity, expanded = autoExpand)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
          !NiviBubbleManager.hasNotificationPermission(this@MainActivity)
        ) {
          notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
          val posted = NiviBubbleManager.showOrUpdateBubble(
            context = this@MainActivity,
            statusSummary = bubbleSummaryText,
            autoExpand = autoExpand,
          )
          vm.setBubblePinned(posted)
          if (autoExpand && !NiviBubbleManager.canSystemShowBubbles(this@MainActivity)) {
            startActivity(
              Intent(this@MainActivity, BubbleActivity::class.java).apply {
                setPackage(packageName)
              }
            )
          }
        }
      }

      val view = LocalView.current
      if (!view.isInEditMode) {
        SideEffect {
          val window = (view.context as? Activity)?.window ?: return@SideEffect
          WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !state.isDarkMode
          WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !state.isDarkMode
        }
      }

      BackHandler(enabled = state.isFirstUseGuideOpen || state.isMiniHudMode || state.currentTab != NiviTab.INICIO) {
        when {
          state.isFirstUseGuideOpen -> vm.dismissFirstUseGuide(markCompleted = false)
          state.isMiniHudEvaluatorOpen -> vm.toggleMiniHudEvaluator()
          state.isMiniHudMode -> vm.setMiniHudActive(false)
          else -> vm.selectTab(NiviTab.INICIO)
        }
      }

      MyApplicationTheme(darkTheme = state.isDarkMode) {
        var showQuickBonusDialog by remember { mutableStateOf(false) }
        var showQuickExpenseDialog by remember { mutableStateOf(false) }
        val snackbarHostState = remember { SnackbarHostState() }

        if (state.isMiniHudMode) {
          MiniHudShell(
            state = state,
            completedTripsToday = completedTripsTodayCount,
            isSystemPip = isSystemPip,
            canUseSystemPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O,
            canSystemShowBubbles = NiviBubbleManager.canSystemShowBubbles(this@MainActivity),
            onEnterSystemPip = { tryEnterFloatingPip() },
            onLaunchSystemBubble = { launchSystemBubble(!state.hasOverlayPermission) },
            onOpenBubbleSettings = {
              if (!state.hasOverlayPermission) {
                openOverlayPermissionSettings()
              } else {
                NiviBubbleManager.openBubbleSettings(this@MainActivity)
              }
            },
            onMinimizeToOtherApps = { moveTaskToBack(true) },
            onExitMiniHud = { vm.setMiniHudActive(false) },
            onToggleTheme = vm::toggleDarkMode,
            onToggleEvaluator = vm::toggleMiniHudEvaluator,
            onMarkArrived = vm::markArrivedAtPickup,
            onStartTrip = vm::startPassengerTrip,
            onFinishTrip = { vm.finishActiveTrip() },
            evaluatorContent = { modifier ->
              OfertasScreen(
                state = state,
                onSelectModality = vm::setOfferModality,
                onSelectPayment = vm::setOfferPaymentMethod,
                onSelectDestinationTarget = vm::setOfferDestinationTarget,
                onSelectField = vm::selectOfferField,
                onDigit = vm::onKeypadDigit,
                onBackspace = vm::onKeypadBackspace,
                onEvaluateAction = vm::onKeypadAdvance,
                onStartTripFromEval = vm::startTripFromQuickEvaluation,
                onClearDraft = vm::clearOfferDraft,
                onRejectOffer = vm::rejectEvaluatedOffer,
                onEditOffer = vm::editOfferData,
                modifier = modifier,
                onAdjustAcceptedFare = vm::adjustAcceptedFareDelta,
                onSetAcceptedFare = vm::setAcceptedFareOverride,
                onSelectRadarZone = vm::selectRadarZone,
              )
            },
          )
        } else {
          NiviAppShell(
            state = state,
            snackbarHostState = snackbarHostState,
            onToggleMasterOnline = {
              val wasConnected = state.shift.status == ShiftStatus.CONECTADO
              vm.toggleMasterOnlineSwitch()
              if (!wasConnected) {
                NiviCopilotService.startForegroundEngine(this@MainActivity)
              }
            },
            onSelectTab = vm::selectTab,
            onToggleTheme = vm::toggleDarkMode,
            onToggleVoice = vm::toggleVoiceEnabled,
            onOpenGuide = { vm.openFirstUseGuide(step = state.firstUseGuideStep) },
            onToggleMiniHud = {
              vm.toggleMiniHudMode()
              if (Settings.canDrawOverlays(this@MainActivity)) {
                NiviCopilotService.showFloatingBubble(this@MainActivity, expanded = false)
              } else if (NiviBubbleManager.hasNotificationPermission(this@MainActivity)) {
                val posted = NiviBubbleManager.showOrUpdateBubble(
                  context = this@MainActivity,
                  statusSummary = bubbleSummaryText,
                  autoExpand = false,
                )
                vm.setBubblePinned(posted)
              }
              tryEnterFloatingPip()
            },
            onCtxConfigBonus = { showQuickBonusDialog = true },
            onCtxExtraIncome = { showQuickExpenseDialog = true },
            onCtxEvalOffer = { vm.selectTab(NiviTab.OFERTAS) },
            onCtxColdCell = vm::triggerColdCellAction,
            onCtxRectaFinal = vm::triggerRectaFinalAction,
            onCtxTripCancelled = { vm.cancelActiveTripAndResetStreak(noResponsibility = false) },
            onCtxReturnNucleus = vm::togglePeripheryReturnLock,
            onReservedMicClick = {
              ioScope.launch {
                snackbarHostState.showSnackbar("Micrófono reservado para futura entrada por voz (100% táctil activo).")
              }
            },
            content = { modifier ->
              when (state.currentTab) {
                NiviTab.INICIO -> InicioScreen(
                  state = state,
                  todayTrips = todayTrips,
                  onStartConnect = {
                    vm.startShiftAndConnect()
                    NiviCopilotService.startForegroundEngine(this@MainActivity)
                  },
                  onPause = { vm.pauseShift(isAuto = false) },
                  onResume = {
                    vm.resumeShift()
                    NiviCopilotService.startForegroundEngine(this@MainActivity)
                  },
                  onFinish = vm::finishShift,
                  onRequestLocationPermission = {
                    locationPermissionLauncher.launch(
                      arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                      )
                    )
                  },
                  onSelectManualZone = vm::selectManualZone,
                  onUpdatePhasedBonusConfig = vm::updatePhasedBonusConfig,
                  modifier = modifier,
                  onOverlayAction = handleOverlayAction,
                  onForegroundEngineAction = handleForegroundEngineAction,
                  onOpenBatterySettings = { openBatteryOptimizationSettings() },
                  onSelectGuideStep = vm::setFirstUseGuideStep,
                  onOpenFirstUseGuide = { vm.openFirstUseGuide(step = state.firstUseGuideStep) },
                  onDismissFirstUseGuide = { vm.dismissFirstUseGuide(markCompleted = true) },
                )
                NiviTab.OFERTAS -> OfertasScreen(
                  state = state,
                  onSelectModality = vm::setOfferModality,
                  onSelectPayment = vm::setOfferPaymentMethod,
                  onSelectDestinationTarget = vm::setOfferDestinationTarget,
                  onSelectField = vm::selectOfferField,
                  onDigit = vm::onKeypadDigit,
                  onBackspace = vm::onKeypadBackspace,
                  onEvaluateAction = vm::onKeypadAdvance,
                  onStartTripFromEval = vm::startTripFromQuickEvaluation,
                  onClearDraft = vm::clearOfferDraft,
                  onRejectOffer = vm::rejectEvaluatedOffer,
                  onEditOffer = vm::editOfferData,
                  modifier = modifier,
                  onAdjustAcceptedFare = vm::adjustAcceptedFareDelta,
                  onSetAcceptedFare = vm::setAcceptedFareOverride,
                  onSelectRadarZone = vm::selectRadarZone,
                )
                NiviTab.VIAJES -> ViajesScreen(
                  state = state,
                  onMarkArrived = vm::markArrivedAtPickup,
                  onStartTrip = vm::startPassengerTrip,
                  onFinishTrip = vm::finishActiveTrip,
                  onCancelTrip = vm::cancelActiveTrip,
                  onGoToOfertasForChained = { vm.selectTab(NiviTab.OFERTAS) },
                  modifier = modifier,
                )
                NiviTab.GESTION -> GestionScreen(
                  currentBlock = state.currentBlock,
                  todayTrips = todayTrips,
                  todayOffers = todayOffers,
                  recentTrips = recentTrips,
                  recentOffers = recentOffers,
                  shiftLogs = shiftLogs,
                  territorialCells = territorialCells,
                  dailyArchives = dailyArchives,
                  onRateTripLocation = vm::rateTripLocationAccuracy,
                  onClearCurrentShift = vm::clearCurrentShiftOnly,
                  onClearAllHistory = vm::clearAllLocalDatabase,
                  modifier = modifier,
                  timeCalibration = state.timeCalibration,
                  calibratedDeadTimeMemory = state.calibratedDeadTimeMemory,
                  extraIncomes = state.extraIncomes,
                  commitments = state.commitments,
                  lastIngestionSummary = state.lastIngestionSummary,
                  onImportFileClick = {
                    importHistoryLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "application/json", "text/plain", "*/*"))
                  },
                  onProcessRawDidiText = vm::importRawDidiText,
                  onExportCsvClick = {
                    val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                    exportCsvLauncher.launch("NIVI_Historial_$stamp.csv")
                  },
                  onExportJsonBackupClick = {
                    val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                    exportJsonBackupLauncher.launch("NIVI_Respaldo_$stamp.json")
                  },
                  onAddExtraIncome = vm::addExtraIncome,
                  onDeleteExtraIncome = vm::deleteExtraIncome,
                  onAddCommitment = vm::addCommitment,
                  onToggleCommitmentPaid = vm::toggleCommitmentPaid,
                  onDeleteCommitment = vm::deleteCommitment,
                )
              }
            },
          )
        }

        if (showQuickBonusDialog) {
          PhasedBonusConfigDialog(
            current = state.shift.bonusConfig,
            onDismiss = { showQuickBonusDialog = false },
            onSave = { updated ->
              vm.updatePhasedBonusConfig(updated)
              showQuickBonusDialog = false
            },
          )
        }

        if (showQuickExpenseDialog) {
          QuickExpenseOrIncomeDialog(
            onDismiss = { showQuickExpenseDialog = false },
            onSave = { title, amount, type ->
              vm.addExtraIncome(title, amount, type)
              showQuickExpenseDialog = false
            },
          )
        }

        if (state.isFirstUseGuideOpen) {
          FirstUseInteractiveGuideDialog(
            state = state,
            onSelectStep = vm::setFirstUseGuideStep,
            onJumpToTab = { target ->
              vm.selectTab(target)
              vm.dismissFirstUseGuide(markCompleted = false)
            },
            onCompleteGuide = { vm.dismissFirstUseGuide(markCompleted = true) },
            onDismissKeepPending = { vm.dismissFirstUseGuide(markCompleted = false) },
          )
        }
      }
    }
  }
}

@Composable
private fun MiniHudShell(
  state: NiviMainUiState,
  completedTripsToday: Int,
  isSystemPip: Boolean,
  canUseSystemPip: Boolean,
  canSystemShowBubbles: Boolean,
  onEnterSystemPip: () -> Unit,
  onLaunchSystemBubble: () -> Unit,
  onOpenBubbleSettings: () -> Unit,
  onMinimizeToOtherApps: () -> Unit,
  onExitMiniHud: () -> Unit,
  onToggleTheme: () -> Unit,
  onToggleEvaluator: () -> Unit,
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
  val bonusStatus = state.shift.bonusConfig.evaluate(completedTripsToday, now)

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .windowInsetsPadding(WindowInsets.statusBars)
        .windowInsetsPadding(WindowInsets.navigationBars)
        .padding(horizontal = 10.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (!isSystemPip) {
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
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
              border = BorderStroke(1.dp, niviColors.cardBorder),
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onToggleTheme)
                .testTag("toggle_theme_button"),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
              ) {
                Text(
                  text = if (state.isDarkMode) "🌙 OLED" else "☀️ Crema",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
            }
            Box(
              modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(engineColor)
            )
            Text(
              text = "MINI · ${state.currentStreetLabel}",
              style = MaterialTheme.typography.labelMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (canUseSystemPip) {
              IconButton(
                onClick = onEnterSystemPip,
                modifier = Modifier.testTag("mini_hud_pip_button"),
              ) {
                Icon(
                  Icons.Default.PictureInPictureAlt,
                  contentDescription = "Ventana flotante PiP",
                  tint = niviColors.cyanAccent,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
            OutlinedButton(
              onClick = onExitMiniHud,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier
                .height(48.dp)
                .testTag("exit_mini_hud_button"),
              contentPadding = PaddingValues(horizontal = 10.dp),
            ) {
              Icon(Icons.Default.OpenInFull, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("COMPLETO", style = MaterialTheme.typography.labelSmall)
            }
          }
        }
      }

      // Modo 1 — Píldora Mini de 1 línea ("[Semáforo] $[Ritmo]/h · ⏱️ [Cronómetro] · ⤢")
      val connectedHrsMini = (state.shift.effectiveConnectedMs(now) / 3_600_000.0).coerceAtLeast(0.0)
      val miniHourlyMxn = state.currentEvaluation?.ratePerHour
        ?: if (connectedHrsMini >= 0.02) {
          state.activeTrip?.let { (it.netLiquidFare / (it.estPickupMin + it.estTripMin).coerceAtLeast(1.0)) * 60.0 }
            ?: state.offerDraft.profitTierOverride?.hourlyMxn
            ?: com.example.domain.NiviConstants.HOURLY_TARGET_MXN
        } else {
          state.offerDraft.profitTierOverride?.hourlyMxn ?: com.example.domain.NiviConstants.HOURLY_TARGET_MXN
        }
      val miniClockText = if (trip != null) {
        val rem = when (trip.stage) {
          TripStage.RUMBO_RECOGER -> ((trip.estPickupMin * 60_000.0).toLong() - (now - trip.pickupStageStartMs).coerceAtLeast(0L))
          TripStage.ESPERA_PASAJERO -> (3 * 60_000L) - (now - trip.waitStageStartMs).coerceAtLeast(0L)
          TripStage.EN_VIAJE -> ((trip.estTripMin * 60_000.0).toLong() - (now - trip.tripStageStartMs).coerceAtLeast(0L))
          TripStage.IDLE -> 0L
        }
        NiviFormatters.formatCountdownSigned(rem)
      } else {
        NiviFormatters.formatDurationHms(state.shift.effectiveConnectedMs(now))
      }
      val miniDotEmoji = when (alert?.tag) {
        CertaintyTag.RESPALDADA -> "🟢"
        CertaintyTag.PREDICTIVA -> "🔵"
        CertaintyTag.INFO_INSUFICIENTE -> "🟠"
        null -> "🔵"
      }
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = niviColors.blueCardBg,
        border = BorderStroke(1.5.dp, engineColor),
        modifier = Modifier
          .fillMaxWidth()
          .minimumInteractiveComponentSize()
          .clip(RoundedCornerShape(16.dp))
          .clickable(onClick = onToggleEvaluator)
          .testTag("mini_hud_single_line_pill"),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "$miniDotEmoji $${miniHourlyMxn.toInt()}/h · ⏱️ $miniClockText",
            style = MaterialTheme.typography.titleSmall,
            color = niviColors.blueOnCard,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = if (state.isMiniHudEvaluatorOpen) "▼ Ocultar" else "⤢ Expandir",
            style = MaterialTheme.typography.labelSmall,
            color = niviColors.blueOnCard,
          )
        }
      }

      if (!isSystemPip) {
        Button(
          onClick = onToggleEvaluator,
          modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .testTag("mini_hud_toggle_evaluator_button"),
          shape = RoundedCornerShape(18.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = if (state.isMiniHudEvaluatorOpen) niviColors.amberAccent else niviColors.greenAccent,
            contentColor = if (state.isMiniHudEvaluatorOpen) Color.White else contrastOnBright,
          ),
        ) {
          Icon(
            imageVector = if (state.isMiniHudEvaluatorOpen) Icons.Default.CloseFullscreen else Icons.Default.Bolt,
            contentDescription = null,
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = if (state.isMiniHudEvaluatorOpen) "✕ CERRAR EVALUADOR" else "⚡ EVALUADOR TÁCTIL (MIN Y KM)",
            style = MaterialTheme.typography.titleMedium,
          )
        }
      }

      if (!isSystemPip && state.isMiniHudEvaluatorOpen) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          evaluatorContent(Modifier.fillMaxSize())
        }
      } else {
        Column(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          // 1. Estado del Motor Permanente (tarjeta 24dp limpia)
          Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, engineColor.copy(alpha = 0.7f)),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("mini_hud_engine_card"),
          ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
              val rtState = state.realTimeState
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = rtState?.shortBadge ?: alert?.tag?.badge ?: "[MOTOR ACTIVO]",
                  style = MaterialTheme.typography.labelSmall,
                  color = engineColor,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                Text(
                  text = "${(rtState?.certaintyTag ?: alert?.tag)?.badge ?: ""} · ${state.currentBlock.suggestedContext.label}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Text(
                text = alert?.title ?: "${state.geoMatch.cell.name} · ${state.currentBlock.name}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              if (trip == null) {
                state.idleDirective?.let { directive ->
                  Text(
                    text = "⚡ QUÉ HACER: ${rtState?.whatToDo ?: directive.actionWhatToDo}",
                    style = MaterialTheme.typography.labelSmall,
                    color = engineColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "📍 A DÓNDE IR: ${rtState?.whereToGo ?: directive.whereToGo}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                  val expectLine = rtState?.whatToExpect?.takeIf { it.isNotBlank() } ?: directive.whatToExpect
                  if (expectLine.isNotBlank()) {
                    Text(
                      text = "🧠 QUÉ ESPERAR: $expectLine",
                      style = MaterialTheme.typography.labelSmall,
                      color = niviColors.blueOnCard,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              } else if (rtState != null) {
                Text(
                  text = rtState.whatToDo,
                  style = MaterialTheme.typography.labelSmall,
                  color = engineColor,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = rtState.whereToGo,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }

          // 2. Cronómetro Regresivo Activo (Viaje activo o Bono)
          Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, niviColors.cardBorder),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("mini_hud_countdown_card"),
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
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = trip.stage.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = timerColor,
                  )
                  Text(
                    text = NiviFormatters.formatCountdownSigned(stageCountdownMs),
                    style = MaterialTheme.typography.headlineSmall,
                    color = timerColor,
                  )
                }
                if (!isSystemPip) {
                  val (actionLabel, onAction) = when (trip.stage) {
                    TripStage.RUMBO_RECOGER -> "📍 LLEGUÉ" to onMarkArrived
                    TripStage.ESPERA_PASAJERO -> "▶️ INICIAR" to onStartTrip
                    TripStage.EN_VIAJE -> "🏁 FINALIZAR" to onFinishTrip
                    TripStage.IDLE -> "" to {}
                  }
                  if (actionLabel.isNotEmpty()) {
                    Button(
                      onClick = onAction,
                      shape = RoundedCornerShape(14.dp),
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
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = if (bonusStatus.active) {
                      "🏆 BONO F${bonusStatus.currentPhase.phaseNumber} · ${bonusStatus.completedTrips}/${bonusStatus.currentPhase.targetTrips}v"
                    } else {
                      "🔵 BLOQUE ${state.currentBlock.name.uppercase()}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Text(
                    text = if (bonusStatus.active) {
                      "Meta ${NiviFormatters.formatCurrency(bonusStatus.currentPhase.rewardMxn)} · ${"%.1f".format(bonusStatus.requiredTripsPerHour)} v/h"
                    } else {
                      state.currentBlock.demandLevel
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Text(
                  text = if (bonusStatus.active) {
                    NiviFormatters.formatDurationAlwaysHms(bonusStatus.remainingMs)
                  } else {
                    "${state.minutesToNextBlock}m"
                  },
                  style = MaterialTheme.typography.headlineSmall,
                  color = niviColors.amberAccent,
                )
              }
            }
          }

          if (!isSystemPip) {
            // Control de Burbuja Flotante Android (abre evaluador sin abrir toda la app)
            Card(
              shape = RoundedCornerShape(20.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(1.dp, niviColors.cardBorder),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("mini_hud_bubble_launcher_card"),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = when {
                      state.isOverlayBubbleVisible -> "🫧 BURBUJA FLOTANTE ACTIVA SOBRE APPS"
                      state.hasOverlayPermission -> "🫧 BURBUJA FLOTANTE ARRASTRABLE"
                      state.isBubblePinned && canSystemShowBubbles -> "🫧 BURBUJA DEL SISTEMA ACTIVA"
                      else -> "🫧 ACCESO RÁPIDO EN BURBUJA"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.isOverlayBubbleVisible) niviColors.greenAccent else niviColors.cyanAccent,
                  )
                  Text(
                    text = when {
                      state.isOverlayBubbleVisible -> "Ya flota encima de DiDi. Minimiza NIVI para operar directo."
                      state.hasOverlayPermission -> "Abre la burbuja real encima de DiDi Conductor."
                      canSystemShowBubbles -> "Concede 'Sobre otras apps' o usa Burbuja del sistema."
                      else -> "Concede permiso 'Sobre otras apps' para flotar sobre DiDi."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                if (!state.hasOverlayPermission || !canSystemShowBubbles) {
                  OutlinedButton(
                    onClick = onOpenBubbleSettings,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                      .height(48.dp)
                      .testTag("open_bubble_settings_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                  ) {
                    Text(
                      text = if (!state.hasOverlayPermission) "PERMITIR" else "AJUSTES",
                      style = MaterialTheme.typography.labelSmall,
                    )
                  }
                }
                if (state.isOverlayBubbleVisible) {
                  Button(
                    onClick = onMinimizeToOtherApps,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                      .height(48.dp)
                      .testTag("go_to_didi_minimize_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    colors = ButtonDefaults.buttonColors(
                      containerColor = niviColors.greenAccent,
                      contentColor = contrastOnBright,
                    ),
                  ) {
                    Text("🚀 IR A DIDI", style = MaterialTheme.typography.labelSmall)
                  }
                } else {
                  Button(
                    onClick = onLaunchSystemBubble,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                      .height(48.dp)
                      .testTag("launch_system_bubble_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    colors = ButtonDefaults.buttonColors(
                      containerColor = niviColors.cyanAccent,
                      contentColor = contrastOnBright,
                    ),
                  ) {
                    Text("🫧 ABRIR BURBUJA", style = MaterialTheme.typography.labelSmall)
                  }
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
private fun NiviAppShell(
  state: NiviMainUiState,
  snackbarHostState: SnackbarHostState,
  onToggleMasterOnline: () -> Unit,
  onSelectTab: (NiviTab) -> Unit,
  onToggleTheme: () -> Unit,
  onToggleVoice: () -> Unit,
  onOpenGuide: () -> Unit,
  onToggleMiniHud: () -> Unit,
  onCtxConfigBonus: () -> Unit,
  onCtxExtraIncome: () -> Unit,
  onCtxEvalOffer: () -> Unit,
  onCtxColdCell: () -> Unit,
  onCtxRectaFinal: () -> Unit,
  onCtxTripCancelled: () -> Unit,
  onCtxReturnNucleus: () -> Unit,
  onReservedMicClick: () -> Unit,
  content: @Composable (Modifier) -> Unit,
) {
  val niviColors = LocalNiviColors.current
  val isOnline = state.shift.status == ShiftStatus.CONECTADO
  val isPeripheryZone = !state.geoMatch.isKnownStudiedZone ||
    state.geoMatch.cell.zoneType != ZoneType.NUCLEO ||
    state.shift.isPeripheryReturnLockActive

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    floatingActionButton = {
      FloatingActionButton(
        onClick = onReservedMicClick,
        containerColor = niviColors.blueCardBg,
        contentColor = niviColors.blueOnCard,
        shape = CircleShape,
        modifier = Modifier
          .size(52.dp)
          .testTag("reserved_mic_fab"),
      ) {
        Icon(
          imageVector = Icons.Default.MicNone,
          contentDescription = "Micrófono reservado para futura entrada por voz",
        )
      }
    },
    topBar = {
      Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
          // Controles fijos: [ Tema ] · [ Switch Estado: DESCONECTADO / EN LÍNEA ] · [ Píldora ] · [ Guía ] · [ Voz ]
          androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val showThemeWord = maxWidth >= 380.dp
            val showMiniWord = maxWidth >= 340.dp
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.weight(1f),
              ) {
                // Botón de Tema Dual siempre en la esquina superior izquierda (nunca estorba la "X" de DiDi)
                Surface(
                  onClick = onToggleTheme,
                  shape = RoundedCornerShape(12.dp),
                  color = MaterialTheme.colorScheme.surfaceVariant,
                  border = BorderStroke(1.5.dp, niviColors.cardBorder),
                  modifier = Modifier
                    .height(48.dp)
                    .testTag("toggle_theme_button"),
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.padding(horizontal = if (showThemeWord) 8.dp else 12.dp),
                  ) {
                    Icon(
                      imageVector = if (state.isDarkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                      contentDescription = stringResource(R.string.toggle_theme_cd),
                      tint = if (state.isDarkMode) niviColors.amberAccent else niviColors.cyanAccent,
                      modifier = Modifier.size(16.dp),
                    )
                    if (showThemeWord) {
                      Text(
                        text = if (state.isDarkMode) "OLED" else "Crema",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                      )
                    }
                  }
                }

                // Switch Maestro de Estado: DESCONECTADO / EN LÍNEA
                Surface(
                  onClick = onToggleMasterOnline,
                  shape = RoundedCornerShape(12.dp),
                  color = if (isOnline) niviColors.greenCardBg else niviColors.amberCardBg,
                  border = BorderStroke(1.5.dp, if (isOnline) niviColors.greenAccent else niviColors.amberAccent),
                  modifier = Modifier
                    .height(48.dp)
                    .testTag("master_online_switch"),
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 8.dp),
                  ) {
                    Box(
                      modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (isOnline) niviColors.greenAccent else niviColors.amberAccent)
                    )
                    Text(
                      text = if (isOnline) "EN LÍNEA" else "DESCONECTADO",
                      style = MaterialTheme.typography.labelSmall,
                      fontWeight = FontWeight.Bold,
                      color = if (isOnline) niviColors.greenOnCard else niviColors.amberOnCard,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }

              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                Surface(
                  onClick = onToggleMiniHud,
                  shape = RoundedCornerShape(14.dp),
                  color = niviColors.blueCardBg,
                  border = BorderStroke(1.dp, niviColors.cyanAccent),
                  modifier = Modifier
                    .height(48.dp)
                    .testTag("toggle_mini_hud_button"),
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.padding(horizontal = if (showMiniWord) 8.dp else 12.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Default.PictureInPictureAlt,
                      contentDescription = stringResource(R.string.toggle_mini_hud_cd),
                      tint = niviColors.blueOnCard,
                      modifier = Modifier.size(16.dp),
                    )
                    if (showMiniWord) {
                      Text(
                        text = "Píldora",
                        style = MaterialTheme.typography.labelSmall,
                        color = niviColors.blueOnCard,
                      )
                    }
                  }
                }

                IconButton(
                  onClick = onOpenGuide,
                  modifier = Modifier.testTag("open_guide_button"),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                    contentDescription = stringResource(R.string.open_guide_cd),
                    tint = niviColors.cyanAccent,
                    modifier = Modifier.size(19.dp),
                  )
                }
                IconButton(
                  onClick = onToggleVoice,
                  modifier = Modifier.testTag("toggle_voice_button"),
                ) {
                  Icon(
                    imageVector = if (state.isVoiceEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    contentDescription = stringResource(R.string.toggle_voice_cd),
                    tint = if (state.isVoiceEnabled) niviColors.greenAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp),
                  )
                }
              }
            }
          }

          // Botonera Contextual Dinámica (Oculta botones que no corresponden al estado actual)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 8.dp, end = 8.dp, bottom = 5.dp)
              .testTag("contextual_hud_bar"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            when {
              state.activeTrip != null -> {
                // EN VIAJE: Ocultar ofertas y gastos; mostrar Recta Final (-4 min) y Viaje Cancelado
                ContextualHudActionButton(
                  label = "🏁 Recta Final (-4 min)",
                  borderColor = niviColors.greenAccent,
                  bgColor = niviColors.greenCardBg,
                  inkColor = niviColors.greenOnCard,
                  onClick = onCtxRectaFinal,
                  modifier = Modifier
                    .weight(1f)
                    .testTag("ctx_recta_final_button"),
                )
                ContextualHudActionButton(
                  label = "❌ Viaje Cancelado",
                  borderColor = niviColors.redAccent,
                  bgColor = niviColors.redCardBg,
                  inkColor = niviColors.redOnCard,
                  onClick = onCtxTripCancelled,
                  modifier = Modifier
                    .weight(1f)
                    .testTag("ctx_trip_cancelled_button"),
                )
              }
              !isOnline -> {
                // DESCONECTADO: + Configurar Bono y + Gasto / Ingreso Extra
                ContextualHudActionButton(
                  label = "🏆 + Configurar Bono",
                  borderColor = niviColors.cyanAccent,
                  bgColor = niviColors.blueCardBg,
                  inkColor = niviColors.blueOnCard,
                  onClick = onCtxConfigBonus,
                  modifier = Modifier
                    .weight(1f)
                    .testTag("ctx_config_bonus_button"),
                )
                ContextualHudActionButton(
                  label = "💵 + Gasto / Extra",
                  borderColor = niviColors.amberAccent,
                  bgColor = niviColors.amberCardBg,
                  inkColor = niviColors.amberOnCard,
                  onClick = onCtxExtraIncome,
                  modifier = Modifier
                    .weight(1f)
                    .testTag("ctx_extra_income_button"),
                )
              }
              isPeripheryZone -> {
                // PERIFERIA / FUERA DE ZONA: Activar Retorno al Núcleo
                val lockActive = state.shift.isPeripheryReturnLockActive
                ContextualHudActionButton(
                  label = if (lockActive) "🧭 Retorno al Núcleo ACTIVO ✓" else "🧭 Activar Retorno al Núcleo",
                  borderColor = if (lockActive) niviColors.greenAccent else niviColors.redAccent,
                  bgColor = if (lockActive) niviColors.greenCardBg else niviColors.redCardBg,
                  inkColor = if (lockActive) niviColors.greenOnCard else niviColors.redOnCard,
                  onClick = onCtxReturnNucleus,
                  modifier = Modifier
                    .weight(1f)
                    .testTag("ctx_return_nucleus_button"),
                )
              }
              else -> {
                // EN LÍNEA (Esperando Oferta): Evaluar Oferta y Celda Fría (>6 min)
                ContextualHudActionButton(
                  label = "⚡ Evaluar Oferta",
                  borderColor = niviColors.greenAccent,
                  bgColor = niviColors.greenCardBg,
                  inkColor = niviColors.greenOnCard,
                  onClick = onCtxEvalOffer,
                  modifier = Modifier
                    .weight(1f)
                    .testTag("ctx_eval_offer_button"),
                )
                ContextualHudActionButton(
                  label = "🧊 Celda Fría (>6 min)",
                  borderColor = niviColors.cyanAccent,
                  bgColor = niviColors.blueCardBg,
                  inkColor = niviColors.blueOnCard,
                  onClick = onCtxColdCell,
                  modifier = Modifier
                    .weight(1f)
                    .testTag("ctx_cold_cell_button"),
                )
              }
            }
          }

          HorizontalDivider(color = niviColors.cardBorder, thickness = 1.5.dp)
        }
      }
    },
    bottomBar = {
      Column {
        HorizontalDivider(color = niviColors.cardBorder, thickness = 1.5.dp)
        NavigationBar(
          containerColor = MaterialTheme.colorScheme.surface,
          tonalElevation = 0.dp,
          windowInsets = WindowInsets.navigationBars,
        ) {
          NiviTab.entries.forEach { tab ->
            val selected = state.currentTab == tab
            val (emoji, icon) = when (tab) {
              NiviTab.INICIO -> "🚀" to Icons.Default.Home
              NiviTab.OFERTAS -> "⚡" to Icons.Default.Bolt
              NiviTab.VIAJES -> "⏱️" to Icons.Default.DirectionsCar
              NiviTab.GESTION -> "🧠" to Icons.Default.Analytics
            }
            val prettyTitle = when (tab) {
              NiviTab.INICIO -> "Inicio"
              NiviTab.OFERTAS -> "Ofertas"
              NiviTab.VIAJES -> "Viajes"
              NiviTab.GESTION -> "Gestión"
            }
            NavigationBarItem(
              selected = selected,
              onClick = { onSelectTab(tab) },
              modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
              icon = {
                if (tab == NiviTab.VIAJES && state.activeTrip != null) {
                  BadgedBox(
                    badge = {
                      Badge(containerColor = niviColors.greenAccent)
                    }
                  ) {
                    Icon(icon, contentDescription = prettyTitle, modifier = Modifier.size(22.dp))
                  }
                } else {
                  Icon(icon, contentDescription = prettyTitle, modifier = Modifier.size(22.dp))
                }
              },
              label = {
                Text(
                  text = "$emoji $prettyTitle",
                  style = MaterialTheme.typography.labelSmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              },
              colors = NavigationBarItemDefaults.colors(
                selectedIconColor = niviColors.greenOnCard,
                selectedTextColor = niviColors.greenOnCard,
                indicatorColor = niviColors.greenCardBg,
                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
              ),
            )
          }
        }
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      content(
        Modifier
          .fillMaxSize()
          .widthIn(max = 640.dp)
      )
    }
  }
}

@Composable
private fun ContextualHudActionButton(
  label: String,
  borderColor: Color,
  bgColor: Color,
  inkColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = bgColor,
    border = BorderStroke(1.5.dp, borderColor),
    modifier = modifier
      .minimumInteractiveComponentSize()
      .height(48.dp)
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick),
  ) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = inkColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun QuickExpenseOrIncomeDialog(
  onDismiss: () -> Unit,
  onSave: (String, Double, ExtraIncomeType) -> Unit,
) {
  val niviColors = LocalNiviColors.current
  var selectedType by remember { mutableStateOf(ExtraIncomeType.GASTO_GASOLINA) }
  var titleText by remember { mutableStateOf("") }
  var amountText by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("💵 Gasto / Ingreso Extra") },
    text = {
      Column(
        modifier = Modifier.testTag("quick_expense_dialog"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "Se guarda en Gestión sin alterar estadísticas de viajes.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf(
            ExtraIncomeType.GASTO_GASOLINA to "⛽ Gasolina",
            ExtraIncomeType.EXTERNO to "💵 Extra",
            ExtraIncomeType.RECOMPENSA to "🏆 Bono",
          ).forEach { (type, chipLabel) ->
            val selected = selectedType == type
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = if (selected) niviColors.blueCardBg else MaterialTheme.colorScheme.surfaceVariant,
              border = BorderStroke(1.5.dp, if (selected) niviColors.cyanAccent else niviColors.cardBorder),
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .clickable { selectedType = type },
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
                Text(
                  text = chipLabel,
                  style = MaterialTheme.typography.labelSmall,
                  color = if (selected) niviColors.blueOnCard else MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                )
              }
            }
          }
        }
        OutlinedTextField(
          value = amountText,
          onValueChange = { raw -> amountText = raw.filter { it.isDigit() || it == '.' } },
          label = { Text("Monto ($ MXN)") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("quick_expense_amount_input"),
        )
        OutlinedTextField(
          value = titleText,
          onValueChange = { titleText = it },
          label = { Text("Concepto (opcional)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val amount = amountText.toDoubleOrNull() ?: 0.0
          if (amount > 0.0) {
            onSave(titleText, amount, selectedType)
          }
        },
        modifier = Modifier.testTag("quick_expense_save_button"),
      ) {
        Text("Guardar")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancelar") }
    },
  )
}
