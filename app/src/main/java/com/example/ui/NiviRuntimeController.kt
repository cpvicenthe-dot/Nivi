package com.example.ui

import android.app.Application
import com.example.data.local.DailyArchiveEntity
import com.example.data.local.NiviDatabase
import com.example.data.local.NiviPrefsStore
import com.example.data.local.OfferRecordEntity
import com.example.data.local.ShiftLogEntity
import com.example.data.local.TerritorialCellEntity
import com.example.data.local.TripRecordEntity
import com.example.data.repository.NiviRepository
import com.example.domain.ActiveTripState
import com.example.domain.CalibratedDeadTimeCell
import com.example.domain.ChalcoGeography
import com.example.domain.CommitmentFrequency
import com.example.domain.DestinationRadarInsight
import com.example.domain.ExtraIncomeRecord
import com.example.domain.ExtraIncomeType
import com.example.domain.FinancialCommitment
import com.example.domain.IdleGuidanceDirective
import com.example.domain.IngestionSummary
import com.example.domain.Modality
import com.example.domain.NiviConstants
import com.example.domain.NiviTab
import com.example.domain.OfferDraft
import com.example.domain.OfferEvaluation
import com.example.domain.OfferVerdict
import com.example.domain.OperationalEngineState
import com.example.domain.PaymentMethod
import com.example.domain.PhasedBonusConfig
import com.example.domain.PredictiveStateDirective
import com.example.domain.ProfitTier
import com.example.domain.QuickDestinationTarget
import com.example.domain.QueuedTripDraft
import com.example.domain.ShiftRuntimeState
import com.example.domain.ShiftStatus
import com.example.domain.SurveillanceAlert
import com.example.domain.TariffContext
import com.example.domain.TimeBlock
import com.example.domain.TimeCalibrationSnapshot
import com.example.domain.TripCompletionStatus
import com.example.domain.TripLocationAccuracy
import com.example.domain.TripStage
import com.example.engine.HistorialIngestionAndDeadTimeEngine
import com.example.engine.HistoricalTimeCalibrationEngine
import com.example.engine.NiviLocationTracker
import com.example.engine.NiviVoiceSpeaker
import com.example.engine.NominatimReverseGeocoder
import com.example.engine.OfferEvaluator
import com.example.engine.TariffClockAndSurveillanceEngine
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class NiviMainUiState(
  val currentTab: NiviTab = NiviTab.INICIO,
  val isDarkMode: Boolean = false,
  val isVoiceEnabled: Boolean = true,
  val nowMs: Long = System.currentTimeMillis(),
  val shift: ShiftRuntimeState,
  val activeTrip: ActiveTripState? = null,
  val geoMatch: ChalcoGeography.GeoMatch,
  val currentBlock: TimeBlock,
  val minutesToNextBlock: Int = 0,
  val surveillanceAlert: SurveillanceAlert? = null,
  val idleDirective: IdleGuidanceDirective? = null,
  val alertFeed: List<SurveillanceAlert> = emptyList(),
  val offerDraft: OfferDraft = OfferDraft(),
  val currentEvaluation: OfferEvaluation? = null,
  val manualCellId: String? = null,
  val currentStreetLabel: String = ChalcoGeography.DEFAULT_CHALCO_CENTRO_STREET,
  val hasLocationPermission: Boolean = false,
  val isMiniHudMode: Boolean = false,
  val isMiniHudEvaluatorOpen: Boolean = false,
  val isBubblePinned: Boolean = false,
  val hasNotificationPermission: Boolean = false,
  val hasOverlayPermission: Boolean = false,
  val isOverlayBubbleVisible: Boolean = false,
  val isOverlayEvaluatorExpanded: Boolean = false,
  val isForegroundServiceRunning: Boolean = false,
  val isOverlayDockedTop: Boolean = true,
  val timeCalibration: TimeCalibrationSnapshot = TimeCalibrationSnapshot(),
  val hasCompletedFirstUseGuide: Boolean = false,
  val isFirstUseGuideOpen: Boolean = false,
  val firstUseGuideStep: Int = 0,
  val calibratedDeadTimeMemory: List<CalibratedDeadTimeCell> = emptyList(),
  val selectedRadarCellId: String? = null,
  val destinationRadar: DestinationRadarInsight? = null,
  val extraIncomes: List<ExtraIncomeRecord> = emptyList(),
  val commitments: List<FinancialCommitment> = emptyList(),
  val lastIngestionSummary: IngestionSummary? = null,
  val realTimeState: PredictiveStateDirective? = null,
)

private data class RuntimeSystemFlags(
  val isBubblePinned: Boolean,
  val hasNotificationPermission: Boolean,
  val hasOverlayPermission: Boolean,
  val isOverlayBubbleVisible: Boolean,
  val isOverlayEvaluatorExpanded: Boolean,
  val isForegroundServiceRunning: Boolean,
  val isOverlayDockedTop: Boolean,
  val idleDirective: IdleGuidanceDirective?,
  val recentTrips: List<TripRecordEntity> = emptyList(),
  val hasCompletedFirstUseGuide: Boolean = false,
  val isFirstUseGuideOpen: Boolean = false,
  val firstUseGuideStep: Int = 0,
)

private data class ExtendedMemoryAndAccountingState(
  val calibratedMemory: List<CalibratedDeadTimeCell> = emptyList(),
  val selectedRadarCellId: String? = null,
  val extraIncomes: List<ExtraIncomeRecord> = emptyList(),
  val commitments: List<FinancialCommitment> = emptyList(),
  val lastIngestionSummary: IngestionSummary? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class NiviRuntimeController private constructor(private val app: Application) {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private val prefs = NiviPrefsStore(app)
  private val db = NiviDatabase.getInstance(app)
  private val repo = NiviRepository(db.niviDao(), prefs)
  private val speaker = NiviVoiceSpeaker(app)
  private val reverseGeocoder = NominatimReverseGeocoder(prefs)

  private val _nowMs = MutableStateFlow(System.currentTimeMillis())
  private val _shift = MutableStateFlow(prefs.loadShiftState())
  private val _activeTrip = MutableStateFlow(prefs.loadActiveTrip())
  private val _currentTab = MutableStateFlow(NiviTab.INICIO)
  private val _isDarkMode = MutableStateFlow(prefs.loadDarkMode())
  private val _isVoiceEnabled = MutableStateFlow(prefs.loadVoiceEnabled().also { speaker.isEnabled = it })
  private val _manualCellId = MutableStateFlow(prefs.loadManualCellId())
  private val _currentStreetLabel = MutableStateFlow(ChalcoGeography.DEFAULT_CHALCO_CENTRO_STREET)
  private val _offerDraft = MutableStateFlow(OfferDraft())
  private val _evaluation = MutableStateFlow<OfferEvaluation?>(null)
  private val _surveillanceAlert = MutableStateFlow<SurveillanceAlert?>(null)
  private val _idleDirective = MutableStateFlow<IdleGuidanceDirective?>(null)
  private val _alertFeed = MutableStateFlow<List<SurveillanceAlert>>(emptyList())
  private val _hasLocationPermission = MutableStateFlow(false)
  private val _isMiniHudMode = MutableStateFlow(false)
  private val _isMiniHudEvaluatorOpen = MutableStateFlow(false)
  private val _isBubblePinned = MutableStateFlow(false)
  private val _hasNotificationPermission = MutableStateFlow(false)
  private val _hasOverlayPermission = MutableStateFlow(android.provider.Settings.canDrawOverlays(app))
  private val _isOverlayBubbleVisible = MutableStateFlow(false)
  private val _isOverlayEvaluatorExpanded = MutableStateFlow(false)
  private val _isForegroundServiceRunning = MutableStateFlow(false)
  private val _isOverlayDockedTop = MutableStateFlow(true)
  private val _hasCompletedFirstUseGuide = MutableStateFlow(prefs.loadFirstUseGuideCompleted())
  private val _isFirstUseGuideOpen = MutableStateFlow(false)
  private val _firstUseGuideStep = MutableStateFlow(0)
  private val _calibratedMemory = MutableStateFlow(prefs.loadCalibratedMemory())
  private val _selectedRadarCellId = MutableStateFlow<String?>(null)
  private val _extraIncomes = MutableStateFlow(prefs.loadExtraIncomes())
  private val _commitments = MutableStateFlow(prefs.loadCommitments())
  private val _lastIngestionSummary = MutableStateFlow<IngestionSummary?>(null)

  private val dateKeyFlow = MutableStateFlow(_shift.value.dateKey)
  private var lastSurveillanceEvalMs = 0L
  private var lastSpokenDirectiveFp = ""
  private var lastRealTimeStateFp = ""
  private var autoAdvanceJob: Job? = null

  val todayTrips: StateFlow<List<TripRecordEntity>> = dateKeyFlow
    .flatMapLatest { repo.observeTripsForDate(it) }
    .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

  val todayOffers: StateFlow<List<OfferRecordEntity>> = dateKeyFlow
    .flatMapLatest { repo.observeOffersForDate(it) }
    .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

  val todayShiftLogs: StateFlow<List<ShiftLogEntity>> = dateKeyFlow
    .flatMapLatest { repo.observeShiftLogsForDate(it) }
    .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

  val recentAllTrips: StateFlow<List<TripRecordEntity>> = repo.observeAllRecentTrips()
    .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

  val recentAllOffers: StateFlow<List<OfferRecordEntity>> = repo.observeAllRecentOffers()
    .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

  val territorialCells: StateFlow<List<TerritorialCellEntity>> = repo.observeTerritorialCells()
    .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

  val dailyArchives: StateFlow<List<DailyArchiveEntity>> = repo.observeDailyArchives()
    .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val guideFlagsFlow = combine(
    _hasCompletedFirstUseGuide,
    _isFirstUseGuideOpen,
    _firstUseGuideStep,
  ) { completed, isOpen, step ->
    Triple(completed, isOpen, step)
  }

  @Suppress("UNCHECKED_CAST")
  private val systemFlagsFlow = combine(
    combine(_isBubblePinned, _hasNotificationPermission, _hasOverlayPermission, _idleDirective) { bubble, notif, overlay, dir ->
      listOf<Any?>(bubble, notif, overlay, dir)
    },
    combine(_isOverlayBubbleVisible, _isOverlayEvaluatorExpanded, _isForegroundServiceRunning, _isOverlayDockedTop, recentAllTrips) { ovVis, ovExp, fgRun, dockTop, trips ->
      listOf<Any?>(ovVis, ovExp, fgRun, dockTop, trips)
    },
    guideFlagsFlow,
  ) { a, b, guide ->
    RuntimeSystemFlags(
      isBubblePinned = a[0] as Boolean,
      hasNotificationPermission = a[1] as Boolean,
      hasOverlayPermission = a[2] as Boolean,
      idleDirective = a[3] as IdleGuidanceDirective?,
      isOverlayBubbleVisible = b[0] as Boolean,
      isOverlayEvaluatorExpanded = b[1] as Boolean,
      isForegroundServiceRunning = b[2] as Boolean,
      isOverlayDockedTop = b[3] as Boolean,
      recentTrips = b[4] as List<TripRecordEntity>,
      hasCompletedFirstUseGuide = guide.first,
      isFirstUseGuideOpen = guide.second,
      firstUseGuideStep = guide.third,
    )
  }

  private val extendedMemoryFlow = combine(
    _calibratedMemory,
    _selectedRadarCellId,
    _extraIncomes,
    _commitments,
    _lastIngestionSummary,
  ) { calMem, radarCellId, extraIncomes, commitments, ingestionSummary ->
    ExtendedMemoryAndAccountingState(
      calibratedMemory = calMem,
      selectedRadarCellId = radarCellId,
      extraIncomes = extraIncomes,
      commitments = commitments,
      lastIngestionSummary = ingestionSummary,
    )
  }

  val uiState: StateFlow<NiviMainUiState> = combine(
    combine(_currentTab, _isDarkMode, _isVoiceEnabled, _nowMs, _shift) { tab, dark, voice, now, shift ->
      listOf(tab, dark, voice, now, shift)
    },
    combine(_activeTrip, _manualCellId, _offerDraft, _evaluation, _surveillanceAlert) { trip, manualId, draft, eval, alert ->
      listOf(trip, manualId, draft, eval, alert)
    },
    combine(_alertFeed, _hasLocationPermission, _isMiniHudMode, _isMiniHudEvaluatorOpen, _currentStreetLabel) { feed, hasPerm, miniHud, miniEval, street ->
      listOf(feed, hasPerm, miniHud, miniEval, street)
    },
    systemFlagsFlow,
    extendedMemoryFlow,
  ) { partA, partB, partC, flags, ext ->
    val tab = partA[0] as NiviTab
    val dark = partA[1] as Boolean
    val voice = partA[2] as Boolean
    val now = partA[3] as Long
    val shift = partA[4] as ShiftRuntimeState

    val trip = partB[0] as ActiveTripState?
    val manualId = partB[1] as String?
    val draft = partB[2] as OfferDraft
    val eval = partB[3] as OfferEvaluation?
    val alert = partB[4] as SurveillanceAlert?

    @Suppress("UNCHECKED_CAST")
    val feed = partC[0] as List<SurveillanceAlert>
    val hasPerm = partC[1] as Boolean
    val miniHud = partC[2] as Boolean
    val miniEval = partC[3] as Boolean
    val streetLabel = partC[4] as String

    val geo = ChalcoGeography.resolveLocation(shift.lastGpsLat, shift.lastGpsLon, manualId)
    val block = TariffClockAndSurveillanceEngine.currentBlock(now)
    val minsNext = TariffClockAndSurveillanceEngine.minutesUntilNextBlock(block, now)
    val calibration = HistoricalTimeCalibrationEngine.computeSnapshot(
      completedOrAllTrips = flags.recentTrips,
      currentBlockId = block.id,
      currentZoneId = geo.cell.id,
    )
    val targetRadarGeo = ext.selectedRadarCellId?.let { targetId ->
      ChalcoGeography.resolveLocation(shift.lastGpsLat, shift.lastGpsLon, targetId)
    } ?: geo
    val destinationRadar = HistorialIngestionAndDeadTimeEngine.lookupRadarInsight(
      calibratedMemory = ext.calibratedMemory,
      geoMatch = targetRadarGeo,
      blockId = block.id,
    )
    val completedTodayCount = flags.recentTrips.count {
      it.dateKey == shift.dateKey && it.tripStatus == TripCompletionStatus.COMPLETADO.name
    }
    val bonusStatusNow = shift.bonusConfig.evaluate(completedTodayCount, now)
    val resolvedIdleDirective = if (trip == null) {
      flags.idleDirective ?: TariffClockAndSurveillanceEngine.buildIdleDirective(
        nowMs = now,
        shift = shift,
        geoMatch = geo,
        completedTripsToday = completedTodayCount,
        bonusStatus = bonusStatusNow,
        calibratedMemory = ext.calibratedMemory,
      )
    } else {
      null
    }
    val realTimeState = TariffClockAndSurveillanceEngine.evaluateRealTimeState(
      nowMs = now,
      shift = shift,
      activeTrip = trip,
      currentEvaluation = eval,
      geoMatch = geo,
      completedTripsToday = completedTodayCount,
      bonusStatus = bonusStatusNow,
      calibratedMemory = ext.calibratedMemory,
      streetLabel = streetLabel,
    )

    NiviMainUiState(
      currentTab = tab,
      isDarkMode = dark,
      isVoiceEnabled = voice,
      nowMs = now,
      shift = shift,
      activeTrip = trip,
      geoMatch = geo,
      currentBlock = block,
      minutesToNextBlock = minsNext,
      surveillanceAlert = alert,
      idleDirective = resolvedIdleDirective,
      alertFeed = feed,
      offerDraft = draft,
      currentEvaluation = eval,
      manualCellId = manualId,
      currentStreetLabel = streetLabel,
      hasLocationPermission = hasPerm,
      isMiniHudMode = miniHud,
      isMiniHudEvaluatorOpen = miniEval,
      isBubblePinned = flags.isBubblePinned,
      hasNotificationPermission = flags.hasNotificationPermission,
      hasOverlayPermission = flags.hasOverlayPermission,
      isOverlayBubbleVisible = flags.isOverlayBubbleVisible,
      isOverlayEvaluatorExpanded = flags.isOverlayEvaluatorExpanded,
      isForegroundServiceRunning = flags.isForegroundServiceRunning,
      isOverlayDockedTop = flags.isOverlayDockedTop,
      timeCalibration = calibration,
      hasCompletedFirstUseGuide = flags.hasCompletedFirstUseGuide,
      isFirstUseGuideOpen = flags.isFirstUseGuideOpen,
      firstUseGuideStep = flags.firstUseGuideStep,
      calibratedDeadTimeMemory = ext.calibratedMemory,
      selectedRadarCellId = ext.selectedRadarCellId,
      destinationRadar = destinationRadar,
      extraIncomes = ext.extraIncomes,
      commitments = ext.commitments,
      lastIngestionSummary = ext.lastIngestionSummary,
      realTimeState = realTimeState,
    )
  }.stateIn(
    scope = scope,
    started = SharingStarted.Eagerly,
    initialValue = run {
      val initNow = System.currentTimeMillis()
      val initGeo = ChalcoGeography.resolveLocation(_shift.value.lastGpsLat, _shift.value.lastGpsLon, _manualCellId.value)
      val initBonus = _shift.value.bonusConfig.evaluate(0, initNow)
      NiviMainUiState(
        shift = _shift.value,
        activeTrip = _activeTrip.value,
        geoMatch = initGeo,
        currentBlock = TariffClockAndSurveillanceEngine.currentBlock(initNow),
        idleDirective = if (_activeTrip.value == null) {
          TariffClockAndSurveillanceEngine.buildIdleDirective(initNow, _shift.value, initGeo, 0, initBonus, _calibratedMemory.value)
        } else null,
        realTimeState = TariffClockAndSurveillanceEngine.evaluateRealTimeState(
          nowMs = initNow,
          shift = _shift.value,
          activeTrip = _activeTrip.value,
          currentEvaluation = _evaluation.value,
          geoMatch = initGeo,
          completedTripsToday = 0,
          bonusStatus = initBonus,
          calibratedMemory = _calibratedMemory.value,
          streetLabel = _currentStreetLabel.value,
        ),
        isDarkMode = _isDarkMode.value,
        isVoiceEnabled = _isVoiceEnabled.value,
        hasOverlayPermission = android.provider.Settings.canDrawOverlays(app),
        hasCompletedFirstUseGuide = _hasCompletedFirstUseGuide.value,
      )
    },
  )

  private val locationTracker = NiviLocationTracker(app) { lat, lon, acc ->
    onNewGpsCoordinate(lat, lon, acc)
  }

  init {
    val initNow = System.currentTimeMillis()
    val initGeo = ChalcoGeography.resolveLocation(_shift.value.lastGpsLat, _shift.value.lastGpsLon, _manualCellId.value)
    val initEval = TariffClockAndSurveillanceEngine.evaluateCycle(
      nowMs = initNow,
      shift = _shift.value,
      activeTrip = _activeTrip.value,
      geoMatch = initGeo,
      netEarningsToday = 0.0,
      streetLabel = _currentStreetLabel.value,
    )
    _idleDirective.value = initEval.idleDirective
    initEval.primaryAlert?.let { alert ->
      _surveillanceAlert.value = alert
      _alertFeed.value = listOf(alert)
    }

    scope.launch {
      repo.seedTerritorialCellsIfNeeded()
      val rolled = repo.archiveAndRolloverIfNewDay(_shift.value, System.currentTimeMillis())
      if (rolled.dateKey != _shift.value.dateKey) {
        _shift.value = rolled
        dateKeyFlow.value = rolled.dateKey
      }
      if (!prefs.isInitialMemorySeeded()) {
        seedInitialCalibratedMemoryFromAsset()
      } else {
        val allExisting = withContext(Dispatchers.IO) { repo.getAllTripsOnce() }
        val baseSeed = prefs.loadBaseSeedCalibratedMemory()
        if (allExisting.isNotEmpty() || baseSeed.isNotEmpty()) {
          val recomputed = HistorialIngestionAndDeadTimeEngine.recalibrateDeadTimeMemory(allExisting)
          val merged = HistorialIngestionAndDeadTimeEngine.mergeCalibratedMemory(recomputed, baseSeed)
          if (merged.isNotEmpty()) {
            _calibratedMemory.value = merged
            prefs.saveCalibratedMemory(merged)
          }
        }
      }
      refreshStreetForCurrentLocation()
      runSurveillanceCheck(force = true)
    }

    _hasLocationPermission.value = locationTracker.hasPermission()
    if (_hasLocationPermission.value) {
      locationTracker.start()
    }

    scope.launch {
      while (isActive) {
        val now = System.currentTimeMillis()
        _nowMs.value = now

        val todayKey = prefs.currentDateKey(now)
        if (_shift.value.dateKey != todayKey) {
          val reset = repo.archiveAndRolloverIfNewDay(_shift.value, now)
          _shift.value = reset
          dateKeyFlow.value = reset.dateKey
          _alertFeed.value = emptyList()
          runSurveillanceCheck(force = true)
        }

        checkActiveTripMilestones(now)

        val liveGeo = ChalcoGeography.resolveLocation(_shift.value.lastGpsLat, _shift.value.lastGpsLon, _manualCellId.value)
        val completedCount = completedTripsToday().size
        val liveBonus = _shift.value.bonusConfig.evaluate(completedCount, now)
        val liveRtState = TariffClockAndSurveillanceEngine.evaluateRealTimeState(
          nowMs = now,
          shift = _shift.value,
          activeTrip = _activeTrip.value,
          currentEvaluation = _evaluation.value,
          geoMatch = liveGeo,
          completedTripsToday = completedCount,
          bonusStatus = liveBonus,
          calibratedMemory = _calibratedMemory.value,
          streetLabel = _currentStreetLabel.value,
        )
        if (liveRtState.fingerprint != lastRealTimeStateFp || now - lastSurveillanceEvalMs >= 15_000L) {
          runSurveillanceCheck(force = false, nowMsOverride = now)
        }

        delay(1000L)
      }
    }
  }

  fun onLocationPermissionResult(granted: Boolean) {
    _hasLocationPermission.value = granted
    if (granted) {
      locationTracker.start()
    }
  }

  fun setNotificationPermissionGranted(granted: Boolean) {
    _hasNotificationPermission.value = granted
  }

  fun setBubblePinned(pinned: Boolean) {
    _isBubblePinned.value = pinned
  }

  fun refreshSystemPermissions() {
    val hasLoc = locationTracker.hasPermission()
    _hasLocationPermission.value = hasLoc
    if (hasLoc) {
      locationTracker.start()
    }
    _hasNotificationPermission.value = com.example.engine.NiviBubbleManager.hasNotificationPermission(app)
    _hasOverlayPermission.value = android.provider.Settings.canDrawOverlays(app)
  }

  fun setForegroundServiceRunning(running: Boolean) {
    _isForegroundServiceRunning.value = running
  }

  fun setOverlayBubbleState(visible: Boolean, expanded: Boolean = _isOverlayEvaluatorExpanded.value) {
    _isOverlayBubbleVisible.value = visible
    _isOverlayEvaluatorExpanded.value = if (visible) expanded else false
  }

  fun setOverlayEvaluatorExpanded(expanded: Boolean) {
    _isOverlayEvaluatorExpanded.value = expanded
    touchActivity()
  }

  fun toggleOverlayDockPosition() {
    _isOverlayDockedTop.value = !_isOverlayDockedTop.value
    touchActivity()
  }

  fun selectTab(tab: NiviTab) {
    _currentTab.value = tab
    touchActivity()
  }

  fun toggleDarkMode() {
    val next = !_isDarkMode.value
    _isDarkMode.value = next
    prefs.saveDarkMode(next)
  }

  fun toggleVoiceEnabled() {
    val next = !_isVoiceEnabled.value
    _isVoiceEnabled.value = next
    speaker.isEnabled = next
    prefs.saveVoiceEnabled(next)
    if (!next) speaker.stop() else speaker.speak("Voz activada.")
  }

  fun toggleMiniHudMode() {
    val next = !_isMiniHudMode.value
    _isMiniHudMode.value = next
    if (!next) _isMiniHudEvaluatorOpen.value = false
    touchActivity()
  }

  fun setMiniHudActive(active: Boolean) {
    _isMiniHudMode.value = active
    if (!active) _isMiniHudEvaluatorOpen.value = false
  }

  fun toggleMiniHudEvaluator() {
    _isMiniHudEvaluatorOpen.value = !_isMiniHudEvaluatorOpen.value
    touchActivity()
  }

  fun openFirstUseGuide(step: Int = 0) {
    _firstUseGuideStep.value = step.coerceIn(0, 4)
    _isFirstUseGuideOpen.value = true
    touchActivity()
  }

  fun setFirstUseGuideStep(step: Int) {
    _firstUseGuideStep.value = step.coerceIn(0, 4)
    touchActivity()
  }

  fun dismissFirstUseGuide(markCompleted: Boolean = true) {
    _isFirstUseGuideOpen.value = false
    if (markCompleted) {
      _hasCompletedFirstUseGuide.value = true
      prefs.saveFirstUseGuideCompleted(true)
    }
    touchActivity()
  }

  fun reopenFirstUseCardInInicio() {
    _hasCompletedFirstUseGuide.value = false
    prefs.saveFirstUseGuideCompleted(false)
    _firstUseGuideStep.value = 0
    _currentTab.value = NiviTab.INICIO
    touchActivity()
  }

  fun selectManualZone(cellId: String?) {
    _manualCellId.value = cellId
    prefs.saveManualCellId(cellId)
    touchActivity()
    refreshStreetForCurrentLocation()
    runSurveillanceCheck(force = true)
  }

  private fun touchActivity() {
    val now = System.currentTimeMillis()
    val s = _shift.value
    if (s.status == ShiftStatus.CONECTADO) {
      val updated = s.copy(lastActivityOrMoveMs = now)
      _shift.value = updated
      prefs.saveShiftState(updated)
    }
  }

  private fun onNewGpsCoordinate(lat: Double, lon: Double, acc: Float) {
    val outsideMexico = ChalcoGeography.isOutsideMexicoFallback(lat, lon)
    val (effLat, effLon) = ChalcoGeography.normalizeForMexicoFallback(lat, lon)
    val now = System.currentTimeMillis()
    val prev = _shift.value
    val movedEnough = if (prev.lastGpsLat != null && prev.lastGpsLon != null) {
      ChalcoGeography.haversineKm(prev.lastGpsLat, prev.lastGpsLon, effLat, effLon) * 1000.0 >= 35.0
    } else true

    val prevZone = ChalcoGeography.resolveLocation(prev.lastGpsLat, prev.lastGpsLon, _manualCellId.value).cell.id
    val newZone = ChalcoGeography.resolveLocation(effLat, effLon, _manualCellId.value).cell.id

    val updated = prev.copy(
      lastGpsLat = effLat,
      lastGpsLon = effLon,
      lastGpsAccuracyM = acc,
      lastGpsUpdatedMs = now,
      lastActivityOrMoveMs = if (movedEnough) now else prev.lastActivityOrMoveMs,
    )
    _shift.value = updated
    prefs.saveShiftState(updated)

    if (outsideMexico && _manualCellId.value == null) {
      _currentStreetLabel.value = ChalcoGeography.DEFAULT_CHALCO_CENTRO_STREET
    } else if (movedEnough) {
      refreshStreetForCurrentLocation(rawLat = lat, rawLon = lon)
    }

    if (prevZone != newZone) {
      runSurveillanceCheck(force = true)
    }
  }

  private fun refreshStreetForCurrentLocation(rawLat: Double? = null, rawLon: Double? = null) {
    val manualId = _manualCellId.value
    val geo = ChalcoGeography.resolveLocation(_shift.value.lastGpsLat, _shift.value.lastGpsLon, manualId)
    val targetLat: Double?
    val targetLon: Double?
    val isManual = manualId != null
    if (isManual) {
      targetLat = geo.cell.centerLat
      targetLon = geo.cell.centerLon
    } else {
      targetLat = rawLat ?: _shift.value.lastGpsLat
      targetLon = rawLon ?: _shift.value.lastGpsLon
    }

    scope.launch {
      val street = reverseGeocoder.resolveStreet(
        rawLat = targetLat,
        rawLon = targetLon,
        fallbackCellName = geo.cell.name,
        isManualOverride = isManual,
      )
      _currentStreetLabel.value = street
    }
  }

  fun startShiftAndConnect() {
    val now = System.currentTimeMillis()
    val s = _shift.value
    val updated = s.copy(
      status = ShiftStatus.CONECTADO,
      shiftStartMs = if (s.shiftStartMs == 0L) now else s.shiftStartMs,
      connectedSegmentStartMs = now,
      lastActivityOrMoveMs = now,
      idleStartMs = if (_activeTrip.value == null) now else 0L,
      idleNotifiedStep = 0,
    )
    _shift.value = updated
    prefs.saveShiftState(updated)
    scope.launch {
      repo.recordShiftLog(
        ShiftLogEntity(
          dateKey = updated.dateKey,
          eventType = "INICIO",
          timestampMs = now,
          connectedMsSnapshot = updated.effectiveConnectedMs(now),
          pausedMsSnapshot = updated.effectivePausedMs(now),
          netEarningsSnapshot = completedTripsToday().sumOf { it.netLiquid },
          detail = "Jornada conectada · Motor de vigilancia 30s activo.",
        )
      )
    }
    runSurveillanceCheck(force = true, speechPrefix = "NIVI conectado. ")
  }

  private fun completedTripsToday(): List<TripRecordEntity> =
    todayTrips.value.filter { it.tripStatus == TripCompletionStatus.COMPLETADO.name }

  fun pauseShift(isAuto: Boolean = false) {
    val now = System.currentTimeMillis()
    val s = _shift.value
    if (s.status != ShiftStatus.CONECTADO) return

    val updated = s.copy(
      status = ShiftStatus.PAUSADO,
      connectedAccumulatedMs = s.effectiveConnectedMs(now),
      connectedSegmentStartMs = 0L,
      pauseSegmentStartMs = now,
      idleNotifiedStep = if (isAuto) 3 else s.idleNotifiedStep,
      autoPauseCount = if (isAuto) s.autoPauseCount + 1 else s.autoPauseCount,
    )
    _shift.value = updated
    prefs.saveShiftState(updated)
    scope.launch {
      repo.recordShiftLog(
        ShiftLogEntity(
          dateKey = updated.dateKey,
          eventType = if (isAuto) "AUTO_PAUSA" else "PAUSA",
          timestampMs = now,
          connectedMsSnapshot = updated.connectedAccumulatedMs,
          pausedMsSnapshot = updated.effectivePausedMs(now),
          netEarningsSnapshot = completedTripsToday().sumOf { it.netLiquid },
          detail = if (isAuto) "Auto-pausa tras 10 min de inactividad sin viaje." else "Pausa manual de conductor.",
        )
      )
    }
    if (!isAuto) speaker.speak("Turno en pausa.")
    runSurveillanceCheck(force = true)
  }

  fun resumeShift() {
    val now = System.currentTimeMillis()
    val s = _shift.value
    if (s.status != ShiftStatus.PAUSADO && s.status != ShiftStatus.FINALIZADO) return
    val updated = s.copy(
      status = ShiftStatus.CONECTADO,
      pausedAccumulatedMs = s.effectivePausedMs(now),
      pauseSegmentStartMs = 0L,
      connectedSegmentStartMs = now,
      lastActivityOrMoveMs = now,
      idleStartMs = if (_activeTrip.value == null) now else 0L,
      idleNotifiedStep = 0,
    )
    _shift.value = updated
    prefs.saveShiftState(updated)
    scope.launch {
      repo.recordShiftLog(
        ShiftLogEntity(
          dateKey = updated.dateKey,
          eventType = "REANUDAR",
          timestampMs = now,
          connectedMsSnapshot = updated.effectiveConnectedMs(now),
          pausedMsSnapshot = updated.pausedAccumulatedMs,
          netEarningsSnapshot = completedTripsToday().sumOf { it.netLiquid },
          detail = "Jornada reanudada.",
        )
      )
    }
    runSurveillanceCheck(force = true, speechPrefix = "Jornada reanudada. ")
  }

  fun finishShift() {
    val now = System.currentTimeMillis()
    val s = _shift.value
    val updated = s.copy(
      status = ShiftStatus.FINALIZADO,
      connectedAccumulatedMs = s.effectiveConnectedMs(now),
      connectedSegmentStartMs = 0L,
      pausedAccumulatedMs = s.effectivePausedMs(now),
      pauseSegmentStartMs = 0L,
    )
    _shift.value = updated
    prefs.saveShiftState(updated)
    scope.launch {
      val completed = completedTripsToday()
      repo.recordShiftLog(
        ShiftLogEntity(
          dateKey = updated.dateKey,
          eventType = "FIN",
          timestampMs = now,
          connectedMsSnapshot = updated.connectedAccumulatedMs,
          pausedMsSnapshot = updated.pausedAccumulatedMs,
          netEarningsSnapshot = completed.sumOf { it.netLiquid },
          detail = "Jornada finalizada con ${completed.size} viajes completados.",
        )
      )
    }
    speaker.speak("Jornada finalizada.")
    runSurveillanceCheck(force = true)
  }

  fun updatePhasedBonusConfig(config: PhasedBonusConfig) {
    val updated = _shift.value.copy(bonusConfig = config)
    _shift.value = updated
    prefs.saveShiftState(updated)
    runSurveillanceCheck(force = true)
  }

  fun toggleMasterOnlineSwitch() {
    when (_shift.value.status) {
      ShiftStatus.CONECTADO -> pauseShift(isAuto = false)
      ShiftStatus.SIN_INICIAR -> startShiftAndConnect()
      ShiftStatus.PAUSADO,
      ShiftStatus.FINALIZADO -> resumeShift()
    }
  }

  fun togglePeripheryReturnLock() {
    val s = _shift.value
    val nextLock = !s.isPeripheryReturnLockActive
    val updated = s.copy(isPeripheryReturnLockActive = nextLock)
    _shift.value = updated
    prefs.saveShiftState(updated)
    if (_evaluation.value != null) {
      reevaluateOffer()
    }
    speaker.speak(
      if (nextLock) {
        "Retorno al núcleo activado. Solo viajes hacia Chalco, Valle o Ixtapaluca."
      } else {
        "Retorno al núcleo desactivado."
      }
    )
    runSurveillanceCheck(force = true)
  }

  fun triggerColdCellAction() {
    val now = System.currentTimeMillis()
    val s = _shift.value
    val geo = ChalcoGeography.resolveLocation(s.lastGpsLat, s.lastGpsLon, _manualCellId.value)
    val nav = ChalcoGeography.navigationHintToNucleo(s.lastGpsLat, s.lastGpsLon, geo.cell)
    val idleMin = if (s.idleStartMs > 0L) ((now - s.idleStartMs) / 60_000L).toInt() else 6
    val suggestCleanCut = idleMin >= 8 || geo.cell.zoneType != com.example.domain.ZoneType.NUCLEO
    val targetAxisName = if (geo.cell.zoneType == com.example.domain.ZoneType.NUCLEO) {
      if (geo.cell.id == "nucleo_centro_chalco") "Avenida Cuauhtémoc y La Bomba" else "Centro Chalco y Mercado Acapol"
    } else {
      nav.targetAnchor
    }
    val targetDistKm = if (geo.cell.zoneType == com.example.domain.ZoneType.NUCLEO) 0.8 else nav.distanceKm.coerceAtLeast(0.8)

    val title = if (suggestCleanCut) {
      "🧊 CELDA FRÍA (${idleMin}m) · CORTE LIMPIO"
    } else {
      "🧊 CELDA FRÍA (${idleMin}m) · ROTAR 800m"
    }
    val actionLine = if (suggestCleanCut) {
      "Aplica Corte Limpio: desconéctate 2 min y reconecta hacia $targetAxisName."
    } else {
      "Desplázate 800 m sin acelerar rumbo a $targetAxisName para activar demanda."
    }
    val voiceLine = if (suggestCleanCut) {
      "Celda fría. Haz corte limpio, desconecta dos minutos y reconecta rumbo a $targetAxisName."
    } else {
      "Celda fría. Desplázate ochocientos metros hacia $targetAxisName."
    }

    val alert = SurveillanceAlert(
      id = "cold_manual_$now",
      tag = com.example.domain.CertaintyTag.RESPALDADA,
      title = title,
      message = actionLine,
      voicePhrase = voiceLine,
      recommendedContext = TariffClockAndSurveillanceEngine.suggestedContextFor(now, geo),
      fingerprint = "COLD_MANUAL:${geo.cell.id}:$now",
      timestampMs = now,
      actionWhatToDo = actionLine,
      whereToGo = "$targetAxisName (${"%.1f".format(targetDistKm)} km)",
    )
    _surveillanceAlert.value = alert
    _alertFeed.value = (listOf(alert) + _alertFeed.value).take(6)
    _idleDirective.value = IdleGuidanceDirective(
      actionWhatToDo = actionLine,
      whereToGo = "$targetAxisName (${"%.1f".format(targetDistKm)} km)",
      shortPillLabel = if (suggestCleanCut) "🧊 CORTE 2m" else "🧊 MOVER 800m",
      voiceSummary = voiceLine,
      fingerprint = "COLD_MANUAL:${geo.cell.id}:$now",
      whatToExpect = "Rebote rápido esperado al entrar al nodo.",
      certaintyTag = com.example.domain.CertaintyTag.RESPALDADA,
    )
    speaker.speak(voiceLine)
  }

  fun triggerRectaFinalAction() {
    val now = System.currentTimeMillis()
    val s = _shift.value
    val nextStreak = (s.cleanStreakCount + 1).coerceAtMost(3)
    val updated = s.copy(cleanStreakCount = nextStreak, lastActivityOrMoveMs = now)
    _shift.value = updated
    prefs.saveShiftState(updated)

    val geo = ChalcoGeography.resolveLocation(s.lastGpsLat, s.lastGpsLon, _manualCellId.value)
    val block = TariffClockAndSurveillanceEngine.currentBlock(now)
    val radar = HistorialIngestionAndDeadTimeEngine.lookupRadarInsight(
      calibratedMemory = _calibratedMemory.value,
      geoMatch = geo,
      blockId = block.id,
    )
    val radarMsg = "${radar.zoneName}: ${radar.classification.label}"
    val voiceLine = "Recta final activada. Racha limpia $nextStreak de tres. Radar encadenado en ${radar.zoneName}: ${radar.classification.label}."

    val alert = SurveillanceAlert(
      id = "recta_final_$now",
      tag = radar.certaintyTag,
      title = "🏁 RECTA FINAL (-4 min) · Racha $nextStreak/3",
      message = "Cola Encadenada activa · Destino $radarMsg",
      voicePhrase = voiceLine,
      recommendedContext = block.suggestedContext,
      fingerprint = "RECTA_FINAL:$nextStreak:$now",
      timestampMs = now,
      actionWhatToDo = "Evalúa oferta encadenada antes de finalizar ($nextStreak/3 racha limpia).",
      whereToGo = radar.zoneName,
    )
    _surveillanceAlert.value = alert
    _alertFeed.value = (listOf(alert) + _alertFeed.value).take(6)
    speaker.speak(voiceLine)
  }

  fun cancelActiveTripAndResetStreak(noResponsibility: Boolean = false) {
    val s = _shift.value
    val resetShift = s.copy(
      cleanStreakCount = 0,
      streakResetCount = s.streakResetCount + 1,
    )
    _shift.value = resetShift
    prefs.saveShiftState(resetShift)
    cancelActiveTrip(noResponsibility = noResponsibility)
  }

  private fun runSurveillanceCheck(
    force: Boolean,
    nowMsOverride: Long = System.currentTimeMillis(),
    speechPrefix: String = "",
  ) {
    val now = nowMsOverride
    lastSurveillanceEvalMs = now
    val shift = _shift.value
    val trip = _activeTrip.value
    val geo = ChalcoGeography.resolveLocation(shift.lastGpsLat, shift.lastGpsLon, _manualCellId.value)
    val completed = completedTripsToday()
    val netToday = completed.sumOf { it.netLiquid }
    val bonusStatus = shift.bonusConfig.evaluate(completed.size, now)
    val memory = _calibratedMemory.value

    val result = TariffClockAndSurveillanceEngine.evaluateCycle(
      nowMs = now,
      shift = shift,
      activeTrip = trip,
      geoMatch = geo,
      netEarningsToday = netToday,
      streetLabel = _currentStreetLabel.value,
      completedTripsToday = completed.size,
      bonusStatus = bonusStatus,
      calibratedMemory = memory,
    )

    if (result.shouldAutoPause) {
      pauseShift(isAuto = true)
    } else if (result.newIdleStep != shift.idleNotifiedStep) {
      val s2 = shift.copy(idleNotifiedStep = result.newIdleStep)
      _shift.value = s2
      prefs.saveShiftState(s2)
    }

    val currentShift = _shift.value
    val directive = if (trip == null) {
      result.idleDirective ?: TariffClockAndSurveillanceEngine.buildIdleDirective(
        nowMs = now,
        shift = currentShift,
        geoMatch = geo,
        completedTripsToday = completed.size,
        bonusStatus = bonusStatus,
        calibratedMemory = memory,
      )
    } else {
      null
    }
    _idleDirective.value = directive

    val rtState = TariffClockAndSurveillanceEngine.evaluateRealTimeState(
      nowMs = now,
      shift = currentShift,
      activeTrip = trip,
      currentEvaluation = _evaluation.value,
      geoMatch = geo,
      completedTripsToday = completed.size,
      bonusStatus = bonusStatus,
      calibratedMemory = memory,
      streetLabel = _currentStreetLabel.value,
    )
    val rtStateChanged = rtState.fingerprint != lastRealTimeStateFp
    lastRealTimeStateFp = rtState.fingerprint

    val draft = _offerDraft.value
    if (draft.context != result.updatedSuggestedContext || draft.isManualContextOverride) {
      _offerDraft.value = draft.copy(
        context = result.updatedSuggestedContext,
        isManualContextOverride = false,
      )
    }

    val alert = result.primaryAlert ?: return
    val lastFp = prefs.loadLastAlertFingerprint()
    val alertChanged = alert.fingerprint != lastFp
    val directiveChanged = directive != null && directive.fingerprint != lastSpokenDirectiveFp
    if (force || alertChanged) {
      prefs.saveLastAlertFingerprint(alert.fingerprint)
      _surveillanceAlert.value = alert
      val isPassiveStatus = alert.fingerprint.startsWith("NOMINAL:") ||
        alert.fingerprint.startsWith("ALWAYS_") ||
        alert.fingerprint.startsWith("COLD_WAIT:")
      val filteredHistory = _alertFeed.value.filterNot { existing ->
        existing.fingerprint == alert.fingerprint ||
          (isPassiveStatus && (
            existing.fingerprint.startsWith("NOMINAL:") ||
              existing.fingerprint.startsWith("ALWAYS_") ||
              existing.fingerprint.startsWith("COLD_WAIT:")
            ))
      }
      _alertFeed.value = (listOf(alert) + filteredHistory).take(6)
    }

    val spokenBody = when {
      rtState.state == OperationalEngineState.RECTA_FINAL ||
        rtState.state == OperationalEngineState.FUERA_DE_ZONA_RETORNO ||
        rtState.state == OperationalEngineState.DESCONECTADO -> rtState.spokenGuidance
      alert.voicePhrase.isNotBlank() && (currentShift.status == ShiftStatus.CONECTADO || alert.fingerprint.startsWith("CLOCK_10M")) -> alert.voicePhrase
      trip == null && directive != null -> directive.voiceSummary
      rtStateChanged -> rtState.spokenGuidance
      else -> ""
    }
    if (spokenBody.isNotBlank() && (speechPrefix.isNotBlank() || alertChanged || directiveChanged || rtStateChanged)) {
      if (directive != null) lastSpokenDirectiveFp = directive.fingerprint
      speaker.speak(speechPrefix + spokenBody)
    } else if (speechPrefix.isNotBlank()) {
      speaker.speak(speechPrefix.trim())
    }
  }

  fun syncTripMilestones(nowMs: Long = System.currentTimeMillis()) {
    checkActiveTripMilestones(nowMs)
  }

  private fun checkActiveTripMilestones(nowMs: Long) {
    val trip = _activeTrip.value ?: return
    when (trip.stage) {
      TripStage.ESPERA_PASAJERO -> {
        if (trip.waitStageStartMs <= 0L) return
        val waitMs = (nowMs - trip.waitStageStartMs).coerceAtLeast(0L)
        var updated = trip
        var changed = false

        if (waitMs >= 3 * 60_000L && !trip.wait3MinSpoken) {
          updated = updated.copy(wait3MinSpoken = true)
          changed = true
          speaker.speak("Tres minutos de espera.")
        }
        if (waitMs >= 5 * 60_000L && !trip.wait5MinSpoken) {
          updated = updated.copy(wait5MinSpoken = true)
          changed = true
          speaker.speak("Cinco minutos de espera. Evalúa cancelar.")
        }

        if (changed) {
          _activeTrip.value = updated
          prefs.saveActiveTrip(updated)
        }
      }
      TripStage.EN_VIAJE -> {
        if (trip.tripStageStartMs <= 0L || trip.queuedTrip != null || trip.chainedAlertSpoken) return
        val estTripMs = (trip.estTripMin * 60_000.0).toLong().coerceAtLeast(60_000L)
        val elapsedInTripMs = (nowMs - trip.tripStageStartMs).coerceAtLeast(0L)
        val remainingTripMs = (estTripMs - elapsedInTripMs).coerceAtLeast(0L)
        if (remainingTripMs <= 7 * 60_000L) {
          val updated = trip.copy(chainedAlertSpoken = true)
          _activeTrip.value = updated
          prefs.saveActiveTrip(updated)
          runSurveillanceCheck(force = false, nowMsOverride = nowMs)
        }
      }
      else -> Unit
    }
  }

  fun setOfferModality(modality: Modality) {
    touchActivity()
    val current = _offerDraft.value
    _offerDraft.value = current.copy(modality = modality)
    if (_evaluation.value != null) reevaluateOffer()
  }

  fun setOfferPaymentMethod(paymentMethod: PaymentMethod) {
    touchActivity()
    _offerDraft.value = _offerDraft.value.copy(paymentMethod = paymentMethod)
    if (_evaluation.value != null) reevaluateOffer()
  }

  fun setOfferDestinationTarget(target: QuickDestinationTarget) {
    touchActivity()
    _offerDraft.value = _offerDraft.value.copy(destinationTarget = target)
    if (_evaluation.value != null) reevaluateOffer()
  }

  fun setOfferContext(context: TariffContext) {
    touchActivity()
    _offerDraft.value = _offerDraft.value.copy(context = context, isManualContextOverride = true)
    if (_evaluation.value != null) reevaluateOffer()
  }

  fun setProfitTier(tier: ProfitTier?) {
    touchActivity()
    val current = _offerDraft.value
    val next = if (current.profitTierOverride == tier) null else tier
    _offerDraft.value = current.copy(profitTierOverride = next)
    if (_evaluation.value != null) reevaluateOffer()
  }

  fun toggleNoResponsibility() {
    touchActivity()
    _offerDraft.value = _offerDraft.value.copy(isNoResponsibility = !_offerDraft.value.isNoResponsibility)
  }

  fun toggleLongPickupOver8Min() {
    touchActivity()
    _offerDraft.value = _offerDraft.value.copy(
      isLongPickupOver8Min = !_offerDraft.value.isLongPickupOver8Min,
    )
    if (_evaluation.value != null) reevaluateOffer()
  }

  fun selectOfferField(index: Int) {
    cancelAutoAdvance()
    touchActivity()
    _offerDraft.value = _offerDraft.value.copy(activeFieldIndex = index.coerceIn(0, 2))
  }

  fun onKeypadDigit(char: String) {
    touchActivity()
    val d = _offerDraft.value
    val fieldIdx = d.activeFieldIndex
    val currentText = fieldText(d, fieldIdx)
    if (char == "." && currentText.contains(".")) return
    if (currentText.length >= 6) return
    val nextText = if (currentText == "0" && char != ".") char else currentText + char
    _offerDraft.value = updateFieldText(d, fieldIdx, nextText)
    scheduleAutoAdvanceIfReady(fieldIdx, nextText)
  }

  fun onKeypadBackspace() {
    cancelAutoAdvance()
    touchActivity()
    val d = _offerDraft.value
    val currentText = fieldText(d, d.activeFieldIndex)
    if (currentText.isNotEmpty()) {
      _offerDraft.value = updateFieldText(d, d.activeFieldIndex, currentText.dropLast(1))
    } else if (d.activeFieldIndex > 0) {
      _offerDraft.value = d.copy(activeFieldIndex = d.activeFieldIndex - 1)
    }
  }

  fun onKeypadAdvance() {
    cancelAutoAdvance()
    touchActivity()
    val d = _offerDraft.value
    when (d.activeFieldIndex) {
      0 -> {
        if (d.minTotal > 0.0) {
          triggerEvaluation()
        } else {
          _offerDraft.value = d.copy(activeFieldIndex = 1)
        }
      }
      1 -> triggerEvaluation()
      else -> triggerEvaluation()
    }
  }

  fun applyQuickPresetAndAdvance(presetValue: String) {
    cancelAutoAdvance()
    touchActivity()
    val d = _offerDraft.value
    _offerDraft.value = updateFieldText(d, d.activeFieldIndex, presetValue)
    onKeypadAdvance()
  }

  fun setAcceptedFareOverride(fareText: String?) {
    cancelAutoAdvance()
    touchActivity()
    val cleaned = fareText.orEmpty().trim()
    _offerDraft.value = _offerDraft.value.copy(offeredFareText = cleaned)
    if (_evaluation.value != null) {
      triggerEvaluation(speakResult = false)
    }
  }

  fun adjustAcceptedFareDelta(deltaMxn: Double) {
    cancelAutoAdvance()
    touchActivity()
    val currentBase = _offerDraft.value.offeredFare.takeIf { it > 0.0 }
      ?: _evaluation.value?.grossShownFare
      ?: 0.0
    val nextFare = (currentBase + deltaMxn).coerceAtLeast(15.0)
    val nextText = if (nextFare % 1.0 == 0.0) nextFare.toInt().toString() else "%.2f".format(nextFare)
    _offerDraft.value = _offerDraft.value.copy(offeredFareText = nextText)
    if (_evaluation.value != null) {
      triggerEvaluation(speakResult = false)
    }
  }

  private fun cancelAutoAdvance() {
    autoAdvanceJob?.cancel()
    autoAdvanceJob = null
  }

  private fun scheduleAutoAdvanceIfReady(fieldIdx: Int, text: String) {
    cancelAutoAdvance()
    val delayMs = computeAutoAdvanceDelayMs(fieldIdx, text) ?: return
    autoAdvanceJob = scope.launch {
      delay(delayMs)
      val current = _offerDraft.value
      if (_evaluation.value == null &&
        current.activeFieldIndex == fieldIdx &&
        fieldText(current, fieldIdx) == text &&
        fieldIdx == 0 &&
        current.minTotal <= 0.0
      ) {
        _offerDraft.value = current.copy(activeFieldIndex = 1)
      }
    }
  }

  private fun computeAutoAdvanceDelayMs(fieldIdx: Int, text: String): Long? {
    if (fieldIdx != 0) return null
    if (text.isEmpty() || text.endsWith(".")) return null
    val numeric = text.toDoubleOrNull() ?: return null
    if (numeric <= 0.0) return null

    return when {
      Regex("""^\d+\.\d{2}$""").matches(text) -> 450L
      numeric >= 100.0 && !text.contains(".") -> 650L
      numeric >= 22.0 -> 1100L
      else -> null
    }
  }

  fun reevaluateOffer() {
    cancelAutoAdvance()
    triggerEvaluation()
  }

  fun editOfferData() {
    cancelAutoAdvance()
    _evaluation.value = null
  }

  fun clearOfferDraft() {
    cancelAutoAdvance()
    val prev = _offerDraft.value
    val autoContext = TariffClockAndSurveillanceEngine.suggestedContextFor(
      System.currentTimeMillis(),
      ChalcoGeography.resolveLocation(_shift.value.lastGpsLat, _shift.value.lastGpsLon, _manualCellId.value),
    )
    _offerDraft.value = OfferDraft(
      modality = prev.modality,
      paymentMethod = prev.paymentMethod,
      context = autoContext,
    )
    _evaluation.value = null
  }

  private fun triggerEvaluation(speakResult: Boolean = true) {
    val now = System.currentTimeMillis()
    val rawDraft = _offerDraft.value
    if (rawDraft.minTotal <= 0.0) return
    if (rawDraft.modality.requiresFareInput && rawDraft.offeredFare <= 0.0) return

    val geo = ChalcoGeography.resolveLocation(_shift.value.lastGpsLat, _shift.value.lastGpsLon, _manualCellId.value)
    val autoContext = TariffClockAndSurveillanceEngine.suggestedContextFor(now, geo)
    val d = rawDraft.copy(context = autoContext, isManualContextOverride = false)
    _offerDraft.value = d

    val completed = completedTripsToday()
    val connectedHrs = (_shift.value.effectiveConnectedMs(now) / 3_600_000.0)
    val currentHourly = if (connectedHrs >= 0.08) completed.sumOf { it.netLiquid } / connectedHrs else 0.0
    val bonusStatus = _shift.value.bonusConfig.evaluate(completed.size, now)
    val block = TariffClockAndSurveillanceEngine.currentBlock(now)
    val calibration = HistoricalTimeCalibrationEngine.computeSnapshot(
      completedOrAllTrips = recentAllTrips.value,
      currentBlockId = block.id,
      currentZoneId = geo.cell.id,
    )

    val result = OfferEvaluator.evaluate(
      draft = d,
      currentZoneType = geo.cell.zoneType,
      currentHourlyRate = currentHourly,
      activeTrip = _activeTrip.value,
      nowMs = now,
      historicalTimeFactor = calibration.appliedFactor,
      historicalSampleCount = calibration.sampleCount,
      bonusStatus = bonusStatus,
      isPeripheryReturnLockActive = _shift.value.isPeripheryReturnLockActive,
    )
    _evaluation.value = result
    if (speakResult) {
      speaker.speak(result.voicePhrase)
    }
  }

  fun startTripFromQuickEvaluation() {
    acceptEvaluatedOffer(navigateToTripsTab = false, startDirectlyInViaje = true)
    _isMiniHudEvaluatorOpen.value = false
    _isOverlayEvaluatorExpanded.value = false
  }

  fun acceptEvaluatedOffer(
    navigateToTripsTab: Boolean = true,
    startDirectlyInViaje: Boolean = false,
  ) {
    val eval = _evaluation.value ?: return
    val d = _offerDraft.value
    val now = System.currentTimeMillis()
    val geo = ChalcoGeography.resolveLocation(_shift.value.lastGpsLat, _shift.value.lastGpsLon, _manualCellId.value)

    if (_shift.value.status == ShiftStatus.SIN_INICIAR) {
      startShiftAndConnect()
    } else if (_shift.value.status == ShiftStatus.PAUSADO || _shift.value.status == ShiftStatus.FINALIZADO) {
      resumeShift()
    }

    val existingActive = _activeTrip.value
    val isQueued = existingActive != null
    val isChainedAboard = existingActive != null && existingActive.stage == TripStage.EN_VIAJE
    val pickupMinEst = d.effectivePickupMinForTrip
    val tripMinEst = d.effectiveTripMinForTrip
    val pickupKmEst = d.effectivePickupKmForTrip
    val tripKmEst = d.effectiveTripKmForTrip

    scope.launch {
      repo.recordOffer(
        OfferRecordEntity(
          dateKey = _shift.value.dateKey,
          timestampMs = now,
          modality = d.modality.label,
          paymentMethod = d.paymentMethod.label,
          context = d.context.label,
          pickupMin = pickupMinEst,
          tripMin = tripMinEst,
          pickupKm = pickupKmEst,
          tripKm = tripKmEst,
          offeredFare = eval.grossShownFare,
          suggestedFare = eval.suggestedCounterFare,
          netEstimatedFare = eval.netLiquidFare,
          verdict = eval.verdict.label,
          actionTaken = if (isQueued) "EN_COLA" else "ACEPTADA",
          noResponsibility = d.isNoResponsibility,
          isChained = isChainedAboard,
          zoneName = geo.cell.name,
          certaintyTag = eval.tag.badge,
          note = eval.headline,
        )
      )
    }

    if (existingActive == null) {
      val initialStage = if (startDirectlyInViaje) TripStage.EN_VIAJE else TripStage.RUMBO_RECOGER
      val newTrip = ActiveTripState(
        tripId = "trip_$now",
        modality = d.modality,
        paymentMethod = d.paymentMethod,
        context = d.context,
        estPickupMin = pickupMinEst,
        estTripMin = tripMinEst,
        estPickupKm = pickupKmEst,
        estTripKm = tripKmEst,
        agreedGrossFare = eval.grossShownFare,
        retentionOwn = eval.retentionOwn,
        crossTaxAdjustment = eval.crossTaxAdjustment,
        netLiquidFare = eval.netLiquidFare,
        stage = initialStage,
        serviceStartMs = now,
        pickupStageStartMs = now,
        waitStageStartMs = if (startDirectlyInViaje) now else 0L,
        tripStageStartMs = if (startDirectlyInViaje) now else 0L,
      )
      _activeTrip.value = newTrip
      prefs.saveActiveTrip(newTrip)
      _idleDirective.value = null

      val s = _shift.value.copy(idleStartMs = 0L, idleNotifiedStep = 0, lastActivityOrMoveMs = now)
      _shift.value = s
      prefs.saveShiftState(s)

      if (navigateToTripsTab) _currentTab.value = NiviTab.VIAJES
      speaker.speak(if (startDirectlyInViaje) "En viaje." else "Viaje iniciado. Rumbo a recoger.")
    } else {
      val queued = QueuedTripDraft(
        id = "queue_$now",
        modality = d.modality,
        paymentMethod = d.paymentMethod,
        context = d.context,
        estPickupMin = pickupMinEst,
        estTripMin = tripMinEst,
        estPickupKm = pickupKmEst,
        estTripKm = tripKmEst,
        agreedGrossFare = eval.grossShownFare,
        retentionOwn = eval.retentionOwn,
        crossTaxAdjustment = eval.crossTaxAdjustment,
        netLiquidFare = eval.netLiquidFare,
        tPendienteMin = eval.pendingChainedMin ?: tripMinEst,
        queuedAtMs = now,
      )
      val updated = existingActive.copy(queuedTrip = queued)
      _activeTrip.value = updated
      prefs.saveActiveTrip(updated)
      if (navigateToTripsTab) _currentTab.value = NiviTab.VIAJES
      speaker.speak("Solicitud encadenada en cola.")
    }

    clearOfferDraft()
  }

  fun rejectEvaluatedOffer() {
    val eval = _evaluation.value ?: return
    val d = _offerDraft.value
    val now = System.currentTimeMillis()
    val geo = ChalcoGeography.resolveLocation(_shift.value.lastGpsLat, _shift.value.lastGpsLon, _manualCellId.value)
    val pickupMinEst = d.effectivePickupMinForTrip
    val tripMinEst = d.effectiveTripMinForTrip
    val pickupKmEst = d.effectivePickupKmForTrip
    val tripKmEst = d.effectiveTripKmForTrip

    scope.launch {
      repo.recordOffer(
        OfferRecordEntity(
          dateKey = _shift.value.dateKey,
          timestampMs = now,
          modality = d.modality.label,
          paymentMethod = d.paymentMethod.label,
          context = d.context.label,
          pickupMin = pickupMinEst,
          tripMin = tripMinEst,
          pickupKm = pickupKmEst,
          tripKm = tripKmEst,
          offeredFare = eval.grossShownFare,
          suggestedFare = eval.suggestedCounterFare,
          netEstimatedFare = eval.netLiquidFare,
          verdict = eval.verdict.label,
          actionTaken = "RECHAZADA",
          noResponsibility = d.isNoResponsibility,
          isChained = _activeTrip.value?.stage == TripStage.EN_VIAJE,
          zoneName = geo.cell.name,
          certaintyTag = eval.tag.badge,
          note = if (d.isNoResponsibility) "Rechazo SIN RESPONSABILIDAD" else eval.headline,
        )
      )
    }
    clearOfferDraft()
  }

  fun rejectOfferNoResponsibilityImmediate() {
    val eval = _evaluation.value
    val d = _offerDraft.value
    val now = System.currentTimeMillis()
    val geo = ChalcoGeography.resolveLocation(_shift.value.lastGpsLat, _shift.value.lastGpsLon, _manualCellId.value)
    scope.launch {
      repo.recordOffer(
        OfferRecordEntity(
          dateKey = _shift.value.dateKey,
          timestampMs = now,
          modality = d.modality.label,
          paymentMethod = d.paymentMethod.label,
          context = d.context.label,
          pickupMin = d.effectivePickupMinForTrip,
          tripMin = d.effectiveTripMinForTrip,
          pickupKm = d.effectivePickupKmForTrip,
          tripKm = d.effectiveTripKmForTrip,
          offeredFare = eval?.grossShownFare ?: d.offeredFare,
          suggestedFare = eval?.suggestedCounterFare ?: 0.0,
          netEstimatedFare = eval?.netLiquidFare ?: 0.0,
          verdict = eval?.verdict?.label ?: OfferVerdict.ROJO.label,
          actionTaken = "RECHAZADA",
          noResponsibility = true,
          isChained = _activeTrip.value?.stage == TripStage.EN_VIAJE,
          zoneName = geo.cell.name,
          certaintyTag = eval?.tag?.badge ?: com.example.domain.CertaintyTag.RESPALDADA.badge,
          note = "Rechazo rápido SIN RESPONSABILIDAD",
        )
      )
    }
    speaker.speak("Rechazada sin responsabilidad.")
    clearOfferDraft()
  }

  fun markArrivedAtPickup() {
    val trip = _activeTrip.value ?: return
    if (trip.stage != TripStage.RUMBO_RECOGER) return
    val now = System.currentTimeMillis()
    val geo = ChalcoGeography.resolveLocation(_shift.value.lastGpsLat, _shift.value.lastGpsLon, _manualCellId.value)
    val updated = trip.copy(
      stage = TripStage.ESPERA_PASAJERO,
      waitStageStartMs = now,
      arrivalLat = _shift.value.lastGpsLat,
      arrivalLon = _shift.value.lastGpsLon,
      arrivalZoneName = geo.cell.name,
    )
    _activeTrip.value = updated
    prefs.saveActiveTrip(updated)
    touchActivity()
    speaker.speak("Llegada registrada. Espera iniciada.")
  }

  fun startPassengerTrip() {
    val trip = _activeTrip.value ?: return
    if (trip.stage != TripStage.ESPERA_PASAJERO) return
    val now = System.currentTimeMillis()
    val updated = trip.copy(
      stage = TripStage.EN_VIAJE,
      tripStageStartMs = now,
    )
    _activeTrip.value = updated
    prefs.saveActiveTrip(updated)
    touchActivity()
    speaker.speak("Viaje en curso.")
    checkActiveTripMilestones(now)
  }

  fun finishActiveTrip(
    actualFareOverride: Double? = null,
    adjustmentReason: String? = null,
    locationAccuracy: TripLocationAccuracy? = null,
  ) {
    val trip = _activeTrip.value ?: return
    val now = System.currentTimeMillis()
    val geo = ChalcoGeography.resolveLocation(_shift.value.lastGpsLat, _shift.value.lastGpsLon, _manualCellId.value)

    val actualPickupMs = if (trip.waitStageStartMs > 0L) {
      (trip.waitStageStartMs - trip.pickupStageStartMs).coerceAtLeast(0L)
    } else {
      (now - trip.pickupStageStartMs).coerceAtLeast(0L)
    }
    val actualWaitMs = if (trip.waitStageStartMs > 0L && trip.tripStageStartMs > 0L) {
      (trip.tripStageStartMs - trip.waitStageStartMs).coerceAtLeast(0L)
    } else if (trip.waitStageStartMs > 0L) {
      (now - trip.waitStageStartMs).coerceAtLeast(0L)
    } else 0L
    val actualTripMs = if (trip.tripStageStartMs > 0L) {
      (now - trip.tripStageStartMs).coerceAtLeast(0L)
    } else 0L
    val totalServiceMs = (now - trip.serviceStartMs).coerceAtLeast(1000L)

    val finalGross = actualFareOverride?.coerceAtLeast(1.0) ?: trip.agreedGrossFare
    val finalRetention = if (trip.paymentMethod == PaymentMethod.TARJETA) {
      finalGross * NiviConstants.CARD_OWN_RETENTION_RATE
    } else 0.0
    val finalCrossTax = if (trip.paymentMethod == PaymentMethod.EFECTIVO) {
      finalGross * 0.035
    } else 0.0
    val finalNet = if (trip.paymentMethod == PaymentMethod.TARJETA) {
      finalGross * NiviConstants.CARD_NET_FACTOR
    } else {
      finalGross
    }
    val noteReasonSuffix = adjustmentReason?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
    val finalAccuracy = locationAccuracy ?: TripLocationAccuracy.PENDIENTE

    val record = TripRecordEntity(
      dateKey = _shift.value.dateKey,
      startedAtMs = trip.serviceStartMs,
      finishedAtMs = now,
      modality = trip.modality.label,
      paymentMethod = trip.paymentMethod.label,
      context = trip.context.label,
      estPickupMin = trip.estPickupMin,
      estTripMin = trip.estTripMin,
      actualPickupMs = actualPickupMs,
      actualWaitMs = actualWaitMs,
      actualTripMs = actualTripMs,
      totalServiceMs = totalServiceMs,
      totalKm = trip.estPickupKm + trip.estTripKm,
      grossShown = finalGross,
      ownRetention = finalRetention,
      crossTaxAdjustment = finalCrossTax,
      netLiquid = finalNet,
      destinationZoneId = geo.cell.id,
      destinationZoneName = geo.cell.name + noteReasonSuffix,
      destinationLat = _shift.value.lastGpsLat,
      destinationLon = _shift.value.lastGpsLon,
      locationAccuracy = finalAccuracy.name,
      tripStatus = TripCompletionStatus.COMPLETADO.name,
    )

    scope.launch {
      repo.recordCompletedTrip(
        trip = record,
        cellName = geo.cell.name,
        zoneType = geo.cell.zoneType,
        lat = _shift.value.lastGpsLat,
        lon = _shift.value.lastGpsLon,
      )
      recomputeCalibratedMemoryNow()
    }

    val queued = trip.queuedTrip
    if (queued != null) {
      val nextActive = ActiveTripState(
        tripId = queued.id,
        modality = queued.modality,
        paymentMethod = queued.paymentMethod,
        context = queued.context,
        estPickupMin = queued.estPickupMin,
        estTripMin = queued.estTripMin,
        estPickupKm = queued.estPickupKm,
        estTripKm = queued.estTripKm,
        agreedGrossFare = queued.agreedGrossFare,
        retentionOwn = queued.retentionOwn,
        crossTaxAdjustment = queued.crossTaxAdjustment,
        netLiquidFare = queued.netLiquidFare,
        stage = TripStage.RUMBO_RECOGER,
        serviceStartMs = now,
        pickupStageStartMs = now,
      )
      _activeTrip.value = nextActive
      prefs.saveActiveTrip(nextActive)
      speaker.speak("Viaje terminado. Neto real ${finalNet.roundToInt()} pesos. Pasando al encadenado.")
    } else {
      _activeTrip.value = null
      prefs.saveActiveTrip(null)
      val nextCleanStreak = (_shift.value.cleanStreakCount + 1).coerceAtMost(3)
      val s = _shift.value.copy(
        idleStartMs = now,
        idleNotifiedStep = 0,
        lastActivityOrMoveMs = now,
        cleanStreakCount = nextCleanStreak,
      )
      _shift.value = s
      prefs.saveShiftState(s)

      val totalNetAfter = completedTripsToday().sumOf { it.netLiquid } + finalNet
      val postAlert = TariffClockAndSurveillanceEngine.evaluatePostTripCompletion(
        nowMs = now,
        geoMatch = geo,
        netEarningsToday = totalNetAfter,
        connectedMsToday = _shift.value.effectiveConnectedMs(now),
      )
      val completedAfter = completedTripsToday().size + 1
      val postDirective = TariffClockAndSurveillanceEngine.buildIdleDirective(
        nowMs = now,
        shift = s,
        geoMatch = geo,
        completedTripsToday = completedAfter,
        bonusStatus = s.bonusConfig.evaluate(completedAfter, now),
        calibratedMemory = _calibratedMemory.value,
      )
      _idleDirective.value = postDirective
      lastSpokenDirectiveFp = postDirective.fingerprint
      _surveillanceAlert.value = postAlert
      _alertFeed.value = (listOf(postAlert) + _alertFeed.value.filterNot { it.fingerprint == postAlert.fingerprint }).take(6)
      prefs.saveLastAlertFingerprint(postAlert.fingerprint)
      speaker.speak("Viaje terminado. Neto real ${finalNet.roundToInt()} pesos. ${postAlert.voicePhrase}")
    }
  }

  fun cancelActiveTrip(noResponsibility: Boolean = false) {
    val trip = _activeTrip.value ?: return
    val now = System.currentTimeMillis()
    val geo = ChalcoGeography.resolveLocation(_shift.value.lastGpsLat, _shift.value.lastGpsLon, _manualCellId.value)
    val actualPickupMs = if (trip.waitStageStartMs > 0L) {
      (trip.waitStageStartMs - trip.pickupStageStartMs).coerceAtLeast(0L)
    } else {
      (now - trip.pickupStageStartMs).coerceAtLeast(0L)
    }
    val actualWaitMs = if (trip.waitStageStartMs > 0L && trip.tripStageStartMs > 0L) {
      (trip.tripStageStartMs - trip.waitStageStartMs).coerceAtLeast(0L)
    } else if (trip.waitStageStartMs > 0L) {
      (now - trip.waitStageStartMs).coerceAtLeast(0L)
    } else 0L
    val actualTripMs = if (trip.tripStageStartMs > 0L) (now - trip.tripStageStartMs).coerceAtLeast(0L) else 0L
    val cancelledStatus = if (noResponsibility) {
      TripCompletionStatus.CANCELADO_SIN_RESP.name
    } else {
      TripCompletionStatus.CANCELADO.name
    }
    scope.launch {
      repo.recordCancelledTrip(
        TripRecordEntity(
          dateKey = _shift.value.dateKey,
          startedAtMs = trip.serviceStartMs,
          finishedAtMs = now,
          modality = trip.modality.label,
          paymentMethod = trip.paymentMethod.label,
          context = trip.context.label,
          estPickupMin = trip.estPickupMin,
          estTripMin = trip.estTripMin,
          actualPickupMs = actualPickupMs,
          actualWaitMs = actualWaitMs,
          actualTripMs = actualTripMs,
          totalServiceMs = (now - trip.serviceStartMs).coerceAtLeast(1000L),
          totalKm = trip.estPickupKm + trip.estTripKm,
          grossShown = 0.0,
          ownRetention = 0.0,
          crossTaxAdjustment = 0.0,
          netLiquid = 0.0,
          destinationZoneId = geo.cell.id,
          destinationZoneName = geo.cell.name,
          destinationLat = _shift.value.lastGpsLat,
          destinationLon = _shift.value.lastGpsLon,
          locationAccuracy = TripLocationAccuracy.PENDIENTE.name,
          tripStatus = cancelledStatus,
        )
      )
    }

    val queued = trip.queuedTrip
    if (queued != null) {
      val nextActive = ActiveTripState(
        tripId = queued.id,
        modality = queued.modality,
        paymentMethod = queued.paymentMethod,
        context = queued.context,
        estPickupMin = queued.estPickupMin,
        estTripMin = queued.estTripMin,
        estPickupKm = queued.estPickupKm,
        estTripKm = queued.estTripKm,
        agreedGrossFare = queued.agreedGrossFare,
        retentionOwn = queued.retentionOwn,
        crossTaxAdjustment = queued.crossTaxAdjustment,
        netLiquidFare = queued.netLiquidFare,
        stage = TripStage.RUMBO_RECOGER,
        serviceStartMs = now,
        pickupStageStartMs = now,
      )
      _activeTrip.value = nextActive
      prefs.saveActiveTrip(nextActive)
      speaker.speak("Servicio cancelado. Pasando al encadenado.")
    } else {
      _activeTrip.value = null
      prefs.saveActiveTrip(null)
      val s = _shift.value.copy(idleStartMs = now, idleNotifiedStep = 0, lastActivityOrMoveMs = now)
      _shift.value = s
      prefs.saveShiftState(s)
      runSurveillanceCheck(force = true, nowMsOverride = now, speechPrefix = "Servicio cancelado. ")
    }
  }

  fun rateTripLocationAccuracy(tripId: Long, zoneId: String, accuracy: TripLocationAccuracy) {
    scope.launch {
      repo.setTripLocationAccuracy(tripId, zoneId, accuracy)
      recomputeCalibratedMemoryNow()
    }
  }

  fun selectRadarZone(cellId: String?) {
    _selectedRadarCellId.value = cellId
    touchActivity()
  }

  fun importHistoryContent(fileName: String, content: String) {
    val trimmed = content.trim()
    if (trimmed.isEmpty()) return
    scope.launch {
      val now = System.currentTimeMillis()
      val fallbackDate = prefs.currentDateKey(now)
      val isJson = fileName.endsWith(".json", ignoreCase = true) || trimmed.startsWith("{") || trimmed.startsWith("[")
      val (imported, skipped, totalCalibrated) = withContext(Dispatchers.IO) {
        val (trips, importedMemory) = if (isJson) {
          HistorialIngestionAndDeadTimeEngine.parseBackupJson(trimmed)
        } else {
          HistorialIngestionAndDeadTimeEngine.parseCsv(trimmed) to emptyList()
        }
        if (isJson && trimmed.startsWith("{")) {
          runCatching {
            val root = JSONObject(trimmed)
            root.optJSONArray("extraIncomes")?.let { arr ->
              val parsedInc = HistorialIngestionAndDeadTimeEngine.parseExtraIncomes(arr.toString())
              if (parsedInc.isNotEmpty()) {
                val mergedInc = (parsedInc + _extraIncomes.value).distinctBy { it.id }
                _extraIncomes.value = mergedInc
                prefs.saveExtraIncomes(mergedInc)
              }
            }
            root.optJSONArray("commitments")?.let { arr ->
              val parsedCom = HistorialIngestionAndDeadTimeEngine.parseCommitments(arr.toString())
              if (parsedCom.isNotEmpty()) {
                val mergedCom = (parsedCom + _commitments.value).distinctBy { it.id }
                  .sortedWith(compareBy<FinancialCommitment> { it.isPaid }.thenBy { it.dueDateKey })
                _commitments.value = mergedCom
                prefs.saveCommitments(mergedCom)
              }
            }
          }
        }
        val (impCount, skipCount) = repo.insertImportedTripsDeduplicated(trips)
        if (importedMemory.isNotEmpty()) {
          val nextBase = HistorialIngestionAndDeadTimeEngine.mergeCalibratedMemory(
            recomputed = importedMemory,
            baseSeed = prefs.loadBaseSeedCalibratedMemory(),
          )
          prefs.saveBaseSeedCalibratedMemory(nextBase)
        }
        val allTrips = repo.getAllTripsOnce()
        val recomputed = HistorialIngestionAndDeadTimeEngine.recalibrateDeadTimeMemory(allTrips, now)
        val mergedMem = HistorialIngestionAndDeadTimeEngine.mergeCalibratedMemory(
          recomputed = recomputed,
          baseSeed = prefs.loadBaseSeedCalibratedMemory(),
        )
        _calibratedMemory.value = mergedMem
        prefs.saveCalibratedMemory(mergedMem)
        Triple(impCount, skipCount, mergedMem.size)
      }
      val label = if (isJson) "Backup .JSON" else "Archivo .CSV"
      _lastIngestionSummary.value = IngestionSummary(
        importedCount = imported,
        skippedDuplicates = skipped,
        calibratedCellsCount = totalCalibrated,
        sourceLabel = label,
      )
      speaker.speak("Historial procesado. $imported viajes importados.")
    }
  }

  fun importRawDidiText(rawText: String) {
    if (rawText.isBlank()) return
    scope.launch {
      val now = System.currentTimeMillis()
      val fallbackDate = prefs.currentDateKey(now)
      val (imported, skipped, totalCalibrated) = withContext(Dispatchers.IO) {
        val parsed = HistorialIngestionAndDeadTimeEngine.parseRawDidiText(rawText, fallbackDate)
        val (impCount, skipCount) = repo.insertImportedTripsDeduplicated(parsed)
        val allTrips = repo.getAllTripsOnce()
        val recomputed = HistorialIngestionAndDeadTimeEngine.recalibrateDeadTimeMemory(allTrips, now)
        val mergedMem = HistorialIngestionAndDeadTimeEngine.mergeCalibratedMemory(
          recomputed = recomputed,
          baseSeed = prefs.loadBaseSeedCalibratedMemory(),
        )
        _calibratedMemory.value = mergedMem
        prefs.saveCalibratedMemory(mergedMem)
        Triple(impCount, skipCount, mergedMem.size)
      }
      _lastIngestionSummary.value = IngestionSummary(
        importedCount = imported,
        skippedDuplicates = skipped,
        calibratedCellsCount = totalCalibrated,
        sourceLabel = "Texto crudo DiDi",
      )
      speaker.speak("Texto procesado. $imported viajes agregados.")
    }
  }

  suspend fun buildCsvExport(): String = withContext(Dispatchers.IO) {
    HistorialIngestionAndDeadTimeEngine.exportTripsToCsv(repo.getAllTripsOnce())
  }

  suspend fun buildJsonBackupExport(): String = withContext(Dispatchers.IO) {
    HistorialIngestionAndDeadTimeEngine.exportBackupJson(
      trips = repo.getAllTripsOnce(),
      calibratedMemory = _calibratedMemory.value,
      extraIncomes = _extraIncomes.value,
      commitments = _commitments.value,
    )
  }

  fun addExtraIncome(title: String, amountMxn: Double, type: ExtraIncomeType) {
    val cleanTitle = title.trim().ifBlank { type.label }
    if (amountMxn <= 0.0) return
    val now = System.currentTimeMillis()
    val item = ExtraIncomeRecord(
      id = "inc_$now",
      title = cleanTitle,
      amountMxn = amountMxn,
      type = type,
      dateKey = prefs.currentDateKey(now),
      timestampMs = now,
    )
    val updated = listOf(item) + _extraIncomes.value
    _extraIncomes.value = updated
    prefs.saveExtraIncomes(updated)
    touchActivity()
  }

  fun deleteExtraIncome(id: String) {
    val updated = _extraIncomes.value.filterNot { it.id == id }
    _extraIncomes.value = updated
    prefs.saveExtraIncomes(updated)
  }

  fun addCommitment(
    title: String,
    amountMxn: Double,
    frequency: CommitmentFrequency,
    dueDateKey: String,
  ) {
    val cleanTitle = title.trim().ifBlank { "Compromiso" }
    if (amountMxn <= 0.0) return
    val now = System.currentTimeMillis()
    val cleanDate = dueDateKey.trim().ifBlank { prefs.currentDateKey(now) }
    val item = FinancialCommitment(
      id = "com_$now",
      title = cleanTitle,
      amountMxn = amountMxn,
      frequency = frequency,
      dueDateKey = cleanDate,
      isPaid = false,
    )
    val updated = (_commitments.value + item)
      .sortedWith(compareBy<FinancialCommitment> { it.isPaid }.thenBy { it.dueDateKey })
    _commitments.value = updated
    prefs.saveCommitments(updated)
    touchActivity()
  }

  fun toggleCommitmentPaid(id: String) {
    val updated = _commitments.value.map {
      if (it.id == id) it.copy(isPaid = !it.isPaid) else it
    }.sortedWith(compareBy<FinancialCommitment> { it.isPaid }.thenBy { it.dueDateKey })
    _commitments.value = updated
    prefs.saveCommitments(updated)
  }

  fun deleteCommitment(id: String) {
    val updated = _commitments.value.filterNot { it.id == id }
    _commitments.value = updated
    prefs.saveCommitments(updated)
  }

  private suspend fun seedInitialCalibratedMemoryFromAsset() {
    val now = System.currentTimeMillis()
    val merged = withContext(Dispatchers.IO) {
      val jsonText = runCatching {
        app.assets.open("memoria_calibrada_inicial_nivi.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
      }.getOrNull() ?: return@withContext null

      val (seedTrips, seedMemory) = HistorialIngestionAndDeadTimeEngine.parseBackupJson(jsonText)
      repo.insertImportedTripsDeduplicated(seedTrips)
      if (seedMemory.isNotEmpty()) {
        prefs.saveBaseSeedCalibratedMemory(seedMemory)
      }
      val allTrips = repo.getAllTripsOnce()
      val recomputed = HistorialIngestionAndDeadTimeEngine.recalibrateDeadTimeMemory(allTrips, now)
      val combined = HistorialIngestionAndDeadTimeEngine.mergeCalibratedMemory(recomputed, seedMemory)
      prefs.saveCalibratedMemory(combined)
      prefs.setInitialMemorySeeded(true)
      combined
    }
    if (!merged.isNullOrEmpty()) {
      _calibratedMemory.value = merged
    }
  }

  private suspend fun recomputeCalibratedMemoryNow() {
    val now = System.currentTimeMillis()
    val recomputed = withContext(Dispatchers.IO) {
      val allTrips = repo.getAllTripsOnce()
      val computed = HistorialIngestionAndDeadTimeEngine.recalibrateDeadTimeMemory(allTrips, now)
      HistorialIngestionAndDeadTimeEngine.mergeCalibratedMemory(
        recomputed = computed,
        baseSeed = prefs.loadBaseSeedCalibratedMemory(),
      )
    }
    _calibratedMemory.value = recomputed
    prefs.saveCalibratedMemory(recomputed)
  }

  fun clearCurrentShiftOnly() {
    val now = System.currentTimeMillis()
    val today = prefs.currentDateKey(now)
    scope.launch {
      repo.clearCurrentShiftData(today)
      recomputeCalibratedMemoryNow()
    }
    val reset = ShiftRuntimeState(
      dateKey = today,
      status = ShiftStatus.SIN_INICIAR,
      bonusConfig = _shift.value.bonusConfig,
    )
    _shift.value = reset
    prefs.saveShiftState(reset)
    _activeTrip.value = null
    prefs.saveActiveTrip(null)
    _alertFeed.value = emptyList()
    prefs.saveLastAlertFingerprint("")
    speaker.speak("Jornada borrada.")
    runSurveillanceCheck(force = true)
  }

  fun clearAllLocalDatabase() {
    val now = System.currentTimeMillis()
    val today = prefs.currentDateKey(now)
    scope.launch {
      repo.clearAllLocalData()
    }
    prefs.clearExtendedMemoryAndAccounting()
    _calibratedMemory.value = emptyList()
    _extraIncomes.value = emptyList()
    _commitments.value = emptyList()
    _lastIngestionSummary.value = null
    val reset = ShiftRuntimeState(dateKey = today, status = ShiftStatus.SIN_INICIAR)
    _shift.value = reset
    prefs.saveShiftState(reset)
    _activeTrip.value = null
    prefs.saveActiveTrip(null)
    _alertFeed.value = emptyList()
    prefs.saveLastAlertFingerprint("")
    speaker.speak("Datos locales limpiados.")
    runSurveillanceCheck(force = true)
  }

  private fun fieldText(d: OfferDraft, idx: Int): String = when (idx) {
    0 -> d.offeredFareText
    1 -> d.totalMinText
    else -> d.totalKmText
  }

  private fun updateFieldText(d: OfferDraft, idx: Int, value: String): OfferDraft = when (idx) {
    0 -> d.copy(offeredFareText = value)
    1 -> d.copy(totalMinText = value)
    else -> d.copy(totalKmText = value)
  }

  private fun destroy() {
    locationTracker.stop()
    speaker.release()
    scope.cancel()
  }

  companion object {
    @Volatile
    private var instance: NiviRuntimeController? = null

    @Volatile
    private var instanceApp: Application? = null

    fun getInstance(application: Application): NiviRuntimeController {
      val current = instance
      if (current != null && instanceApp === application) {
        return current
      }
      return synchronized(this) {
        val checked = instance
        if (checked != null && instanceApp === application) {
          checked
        } else {
          checked?.destroy()
          NiviRuntimeController(application).also {
            instance = it
            instanceApp = application
          }
        }
      }
    }
  }
}
