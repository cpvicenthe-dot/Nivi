package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.domain.ActiveTripState
import com.example.domain.CalibratedDeadTimeCell
import com.example.domain.ExtraIncomeRecord
import com.example.domain.FinancialCommitment
import com.example.domain.Modality
import com.example.domain.PaymentMethod
import com.example.domain.PhasedBonusConfig
import com.example.domain.QueuedTripDraft
import com.example.domain.ShiftRuntimeState
import com.example.domain.ShiftStatus
import com.example.domain.TariffContext
import com.example.domain.TripStage
import com.example.engine.HistorialIngestionAndDeadTimeEngine
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NiviPrefsStore(context: Context) {
  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences("nivi_copiloto_v16_prefs", Context.MODE_PRIVATE)

  fun currentDateKey(nowMs: Long = System.currentTimeMillis()): String {
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))
  }

  fun loadDarkMode(): Boolean {
    val tema = prefs.getString(KEY_NIVI_TEMA, null)
    return when (tema) {
      TEMA_NOCTURNO_OLED -> true
      TEMA_CREMA_PASTEL -> false
      else -> prefs.getBoolean(KEY_DARK_MODE, false)
    }
  }

  fun saveDarkMode(isDark: Boolean) {
    prefs.edit()
      .putBoolean(KEY_DARK_MODE, isDark)
      .putString(KEY_NIVI_TEMA, if (isDark) TEMA_NOCTURNO_OLED else TEMA_CREMA_PASTEL)
      .apply()
  }

  fun loadVoiceEnabled(): Boolean = prefs.getBoolean(KEY_VOICE_ENABLED, true)

  fun saveVoiceEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_VOICE_ENABLED, enabled).apply()
  }

  fun loadFirstUseGuideCompleted(): Boolean = prefs.getBoolean(KEY_FIRST_USE_GUIDE_DONE, false)

  fun saveFirstUseGuideCompleted(completed: Boolean) {
    prefs.edit().putBoolean(KEY_FIRST_USE_GUIDE_DONE, completed).apply()
  }

  fun loadManualCellId(): String? = prefs.getString(KEY_MANUAL_CELL_ID, null)

  fun saveManualCellId(cellId: String?) {
    prefs.edit().putString(KEY_MANUAL_CELL_ID, cellId).apply()
  }

  fun loadLastAlertFingerprint(): String = prefs.getString(KEY_LAST_ALERT_FP, "") ?: ""

  fun saveLastAlertFingerprint(fp: String) {
    prefs.edit().putString(KEY_LAST_ALERT_FP, fp).apply()
  }

  fun loadCachedStreet(coordKey4Dec: String): String? {
    return prefs.getString("$KEY_GEO_CACHE_PREFIX$coordKey4Dec", null)
  }

  fun saveCachedStreet(coordKey4Dec: String, addressLabel: String) {
    prefs.edit().putString("$KEY_GEO_CACHE_PREFIX$coordKey4Dec", addressLabel).apply()
  }

  fun loadCalibratedMemory(): List<CalibratedDeadTimeCell> {
    val raw = prefs.getString(KEY_CALIBRATED_MEMORY, null) ?: return emptyList()
    return runCatching {
      HistorialIngestionAndDeadTimeEngine.parseCalibratedMemoryArray(JSONArray(raw))
    }.getOrDefault(emptyList())
  }

  fun saveCalibratedMemory(cells: List<CalibratedDeadTimeCell>) {
    val json = HistorialIngestionAndDeadTimeEngine.serializeCalibratedMemoryArray(cells).toString()
    prefs.edit().putString(KEY_CALIBRATED_MEMORY, json).apply()
  }

  fun loadExtraIncomes(): List<ExtraIncomeRecord> =
    HistorialIngestionAndDeadTimeEngine.parseExtraIncomes(prefs.getString(KEY_EXTRA_INCOMES, null))

  fun saveExtraIncomes(items: List<ExtraIncomeRecord>) {
    val json = HistorialIngestionAndDeadTimeEngine.serializeExtraIncomes(items).toString()
    prefs.edit().putString(KEY_EXTRA_INCOMES, json).apply()
  }

  fun loadCommitments(): List<FinancialCommitment> =
    HistorialIngestionAndDeadTimeEngine.parseCommitments(prefs.getString(KEY_COMMITMENTS, null))

  fun saveCommitments(items: List<FinancialCommitment>) {
    val json = HistorialIngestionAndDeadTimeEngine.serializeCommitments(items).toString()
    prefs.edit().putString(KEY_COMMITMENTS, json).apply()
  }

  fun loadBaseSeedCalibratedMemory(): List<CalibratedDeadTimeCell> {
    val raw = prefs.getString(KEY_BASE_SEED_CALIBRATED_MEMORY, null) ?: return emptyList()
    return runCatching {
      HistorialIngestionAndDeadTimeEngine.parseCalibratedMemoryArray(JSONArray(raw))
    }.getOrDefault(emptyList())
  }

  fun saveBaseSeedCalibratedMemory(cells: List<CalibratedDeadTimeCell>) {
    val json = HistorialIngestionAndDeadTimeEngine.serializeCalibratedMemoryArray(cells).toString()
    prefs.edit().putString(KEY_BASE_SEED_CALIBRATED_MEMORY, json).apply()
  }

  fun isInitialMemorySeeded(): Boolean = prefs.getBoolean(KEY_INITIAL_MEMORY_SEEDED, false)

  fun setInitialMemorySeeded(seeded: Boolean) {
    prefs.edit().putBoolean(KEY_INITIAL_MEMORY_SEEDED, seeded).apply()
  }

  fun clearExtendedMemoryAndAccounting() {
    prefs.edit()
      .remove(KEY_CALIBRATED_MEMORY)
      .remove(KEY_BASE_SEED_CALIBRATED_MEMORY)
      .remove(KEY_EXTRA_INCOMES)
      .remove(KEY_COMMITMENTS)
      .apply()
  }

  fun loadShiftState(): ShiftRuntimeState {
    val today = currentDateKey()
    val storedDate = prefs.getString(KEY_SHIFT_DATE, today) ?: today
    val statusName = prefs.getString(KEY_SHIFT_STATUS, ShiftStatus.SIN_INICIAR.name)
    val status = runCatching { ShiftStatus.valueOf(statusName ?: ShiftStatus.SIN_INICIAR.name) }
      .getOrDefault(ShiftStatus.SIN_INICIAR)

    return ShiftRuntimeState(
      dateKey = storedDate,
      status = status,
      shiftStartMs = prefs.getLong(KEY_SHIFT_START_MS, 0L),
      connectedAccumulatedMs = prefs.getLong(KEY_CONNECTED_ACC_MS, 0L),
      connectedSegmentStartMs = prefs.getLong(KEY_CONNECTED_SEG_MS, 0L),
      pausedAccumulatedMs = prefs.getLong(KEY_PAUSED_ACC_MS, 0L),
      pauseSegmentStartMs = prefs.getLong(KEY_PAUSED_SEG_MS, 0L),
      lastActivityOrMoveMs = prefs.getLong(KEY_LAST_ACTIVITY_MS, 0L),
      lastGpsLat = if (prefs.contains(KEY_LAST_GPS_LAT)) prefs.getFloat(KEY_LAST_GPS_LAT, 0f).toDouble() else null,
      lastGpsLon = if (prefs.contains(KEY_LAST_GPS_LON)) prefs.getFloat(KEY_LAST_GPS_LON, 0f).toDouble() else null,
      lastGpsAccuracyM = if (prefs.contains(KEY_LAST_GPS_ACC)) prefs.getFloat(KEY_LAST_GPS_ACC, 0f) else null,
      lastGpsUpdatedMs = prefs.getLong(KEY_LAST_GPS_MS, 0L),
      idleStartMs = prefs.getLong(KEY_IDLE_START_MS, 0L),
      idleNotifiedStep = prefs.getInt(KEY_IDLE_STEP, 0),
      autoPauseCount = prefs.getInt(KEY_AUTO_PAUSE_COUNT, 0),
      isPeripheryReturnLockActive = prefs.getBoolean(KEY_PERIPHERY_RETURN_LOCK, false),
      cleanStreakCount = prefs.getInt(KEY_CLEAN_STREAK_COUNT, 0),
      bonusConfig = PhasedBonusConfig(
        active = prefs.getBoolean(KEY_BONUS_ACTIVE, true),
        startMinuteOfDay = prefs.getInt(KEY_BONUS_START_MIN, 17 * 60 + 30),
        endMinuteOfDay = prefs.getInt(KEY_BONUS_END_MIN, 22 * 60 + 30),
        phase1Trips = prefs.getInt(KEY_BONUS_P1_TRIPS, 6),
        phase1RewardMxn = prefs.getFloat(KEY_BONUS_P1_REWARD, 120f).toDouble(),
        phase2Trips = prefs.getInt(KEY_BONUS_P2_TRIPS, 12),
        phase2RewardMxn = prefs.getFloat(KEY_BONUS_P2_REWARD, 240f).toDouble(),
        phase3Trips = prefs.getInt(KEY_BONUS_P3_TRIPS, 18),
        phase3RewardMxn = prefs.getFloat(KEY_BONUS_P3_REWARD, 380f).toDouble(),
        isIncrementalStages = prefs.getBoolean(KEY_BONUS_INCREMENTAL_STAGES, false),
      ),
    )
  }

  fun saveShiftState(state: ShiftRuntimeState) {
    prefs.edit().apply {
      putString(KEY_SHIFT_DATE, state.dateKey)
      putString(KEY_SHIFT_STATUS, state.status.name)
      putLong(KEY_SHIFT_START_MS, state.shiftStartMs)
      putLong(KEY_CONNECTED_ACC_MS, state.connectedAccumulatedMs)
      putLong(KEY_CONNECTED_SEG_MS, state.connectedSegmentStartMs)
      putLong(KEY_PAUSED_ACC_MS, state.pausedAccumulatedMs)
      putLong(KEY_PAUSED_SEG_MS, state.pauseSegmentStartMs)
      putLong(KEY_LAST_ACTIVITY_MS, state.lastActivityOrMoveMs)
      if (state.lastGpsLat != null && state.lastGpsLon != null) {
        putFloat(KEY_LAST_GPS_LAT, state.lastGpsLat.toFloat())
        putFloat(KEY_LAST_GPS_LON, state.lastGpsLon.toFloat())
      } else {
        remove(KEY_LAST_GPS_LAT)
        remove(KEY_LAST_GPS_LON)
      }
      if (state.lastGpsAccuracyM != null) {
        putFloat(KEY_LAST_GPS_ACC, state.lastGpsAccuracyM)
      } else {
        remove(KEY_LAST_GPS_ACC)
      }
      putLong(KEY_LAST_GPS_MS, state.lastGpsUpdatedMs)
      putLong(KEY_IDLE_START_MS, state.idleStartMs)
      putInt(KEY_IDLE_STEP, state.idleNotifiedStep)
      putInt(KEY_AUTO_PAUSE_COUNT, state.autoPauseCount)
      putBoolean(KEY_PERIPHERY_RETURN_LOCK, state.isPeripheryReturnLockActive)
      putInt(KEY_CLEAN_STREAK_COUNT, state.cleanStreakCount)
      putBoolean(KEY_BONUS_ACTIVE, state.bonusConfig.active)
      putInt(KEY_BONUS_START_MIN, state.bonusConfig.startMinuteOfDay)
      putInt(KEY_BONUS_END_MIN, state.bonusConfig.endMinuteOfDay)
      putInt(KEY_BONUS_P1_TRIPS, state.bonusConfig.phase1Trips)
      putFloat(KEY_BONUS_P1_REWARD, state.bonusConfig.phase1RewardMxn.toFloat())
      putInt(KEY_BONUS_P2_TRIPS, state.bonusConfig.phase2Trips)
      putFloat(KEY_BONUS_P2_REWARD, state.bonusConfig.phase2RewardMxn.toFloat())
      putInt(KEY_BONUS_P3_TRIPS, state.bonusConfig.phase3Trips)
      putFloat(KEY_BONUS_P3_REWARD, state.bonusConfig.phase3RewardMxn.toFloat())
      putBoolean(KEY_BONUS_INCREMENTAL_STAGES, state.bonusConfig.isIncrementalStages)
    }.apply()
  }

  fun loadActiveTrip(): ActiveTripState? {
    val tripId = prefs.getString(KEY_ACTIVE_TRIP_ID, null) ?: return null
    val stageName = prefs.getString(KEY_ACTIVE_TRIP_STAGE, TripStage.IDLE.name) ?: TripStage.IDLE.name
    val stage = runCatching { TripStage.valueOf(stageName) }.getOrDefault(TripStage.IDLE)
    if (stage == TripStage.IDLE) return null

    val queued = loadQueuedTrip()
    return ActiveTripState(
      tripId = tripId,
      modality = enumValueOrDefault(prefs.getString(KEY_ACTIVE_MODALITY, null), Modality.PON_TU_PRECIO),
      paymentMethod = enumValueOrDefault(prefs.getString(KEY_ACTIVE_PAYMENT, null), PaymentMethod.EFECTIVO),
      context = enumValueOrDefault(prefs.getString(KEY_ACTIVE_CONTEXT, null), TariffContext.BASE),
      estPickupMin = prefs.getFloat(KEY_ACTIVE_EST_PICKUP_MIN, 0f).toDouble(),
      estTripMin = prefs.getFloat(KEY_ACTIVE_EST_TRIP_MIN, 0f).toDouble(),
      estPickupKm = prefs.getFloat(KEY_ACTIVE_EST_PICKUP_KM, 0f).toDouble(),
      estTripKm = prefs.getFloat(KEY_ACTIVE_EST_TRIP_KM, 0f).toDouble(),
      agreedGrossFare = prefs.getFloat(KEY_ACTIVE_GROSS, 0f).toDouble(),
      retentionOwn = prefs.getFloat(KEY_ACTIVE_RETENTION, 0f).toDouble(),
      crossTaxAdjustment = prefs.getFloat(KEY_ACTIVE_CROSSTAX, 0f).toDouble(),
      netLiquidFare = prefs.getFloat(KEY_ACTIVE_NET, 0f).toDouble(),
      stage = stage,
      serviceStartMs = prefs.getLong(KEY_ACTIVE_SERVICE_START, 0L),
      pickupStageStartMs = prefs.getLong(KEY_ACTIVE_PICKUP_START, 0L),
      waitStageStartMs = prefs.getLong(KEY_ACTIVE_WAIT_START, 0L),
      tripStageStartMs = prefs.getLong(KEY_ACTIVE_TRIP_START, 0L),
      arrivalLat = if (prefs.contains(KEY_ACTIVE_ARR_LAT)) prefs.getFloat(KEY_ACTIVE_ARR_LAT, 0f).toDouble() else null,
      arrivalLon = if (prefs.contains(KEY_ACTIVE_ARR_LON)) prefs.getFloat(KEY_ACTIVE_ARR_LON, 0f).toDouble() else null,
      arrivalZoneName = prefs.getString(KEY_ACTIVE_ARR_ZONE, null),
      wait3MinSpoken = prefs.getBoolean(KEY_ACTIVE_WAIT3_SPOKEN, false),
      wait5MinSpoken = prefs.getBoolean(KEY_ACTIVE_WAIT5_SPOKEN, false),
      chainedAlertSpoken = prefs.getBoolean(KEY_ACTIVE_CHAIN_SPOKEN, false),
      queuedTrip = queued,
    )
  }

  fun saveActiveTrip(trip: ActiveTripState?) {
    val editor = prefs.edit()
    if (trip == null) {
      editor.remove(KEY_ACTIVE_TRIP_ID)
      editor.remove(KEY_ACTIVE_TRIP_STAGE)
      saveQueuedTrip(null)
    } else {
      editor.putString(KEY_ACTIVE_TRIP_ID, trip.tripId)
      editor.putString(KEY_ACTIVE_MODALITY, trip.modality.name)
      editor.putString(KEY_ACTIVE_PAYMENT, trip.paymentMethod.name)
      editor.putString(KEY_ACTIVE_CONTEXT, trip.context.name)
      editor.putFloat(KEY_ACTIVE_EST_PICKUP_MIN, trip.estPickupMin.toFloat())
      editor.putFloat(KEY_ACTIVE_EST_TRIP_MIN, trip.estTripMin.toFloat())
      editor.putFloat(KEY_ACTIVE_EST_PICKUP_KM, trip.estPickupKm.toFloat())
      editor.putFloat(KEY_ACTIVE_EST_TRIP_KM, trip.estTripKm.toFloat())
      editor.putFloat(KEY_ACTIVE_GROSS, trip.agreedGrossFare.toFloat())
      editor.putFloat(KEY_ACTIVE_RETENTION, trip.retentionOwn.toFloat())
      editor.putFloat(KEY_ACTIVE_CROSSTAX, trip.crossTaxAdjustment.toFloat())
      editor.putFloat(KEY_ACTIVE_NET, trip.netLiquidFare.toFloat())
      editor.putString(KEY_ACTIVE_TRIP_STAGE, trip.stage.name)
      editor.putLong(KEY_ACTIVE_SERVICE_START, trip.serviceStartMs)
      editor.putLong(KEY_ACTIVE_PICKUP_START, trip.pickupStageStartMs)
      editor.putLong(KEY_ACTIVE_WAIT_START, trip.waitStageStartMs)
      editor.putLong(KEY_ACTIVE_TRIP_START, trip.tripStageStartMs)
      if (trip.arrivalLat != null && trip.arrivalLon != null) {
        editor.putFloat(KEY_ACTIVE_ARR_LAT, trip.arrivalLat.toFloat())
        editor.putFloat(KEY_ACTIVE_ARR_LON, trip.arrivalLon.toFloat())
      } else {
        editor.remove(KEY_ACTIVE_ARR_LAT)
        editor.remove(KEY_ACTIVE_ARR_LON)
      }
      editor.putString(KEY_ACTIVE_ARR_ZONE, trip.arrivalZoneName)
      editor.putBoolean(KEY_ACTIVE_WAIT3_SPOKEN, trip.wait3MinSpoken)
      editor.putBoolean(KEY_ACTIVE_WAIT5_SPOKEN, trip.wait5MinSpoken)
      editor.putBoolean(KEY_ACTIVE_CHAIN_SPOKEN, trip.chainedAlertSpoken)
      saveQueuedTrip(trip.queuedTrip)
    }
    editor.apply()
  }

  private fun loadQueuedTrip(): QueuedTripDraft? {
    val id = prefs.getString(KEY_QUEUED_ID, null) ?: return null
    return QueuedTripDraft(
      id = id,
      modality = enumValueOrDefault(prefs.getString(KEY_QUEUED_MODALITY, null), Modality.PON_TU_PRECIO),
      paymentMethod = enumValueOrDefault(prefs.getString(KEY_QUEUED_PAYMENT, null), PaymentMethod.EFECTIVO),
      context = enumValueOrDefault(prefs.getString(KEY_QUEUED_CONTEXT, null), TariffContext.BASE),
      estPickupMin = prefs.getFloat(KEY_QUEUED_EST_PICKUP_MIN, 0f).toDouble(),
      estTripMin = prefs.getFloat(KEY_QUEUED_EST_TRIP_MIN, 0f).toDouble(),
      estPickupKm = prefs.getFloat(KEY_QUEUED_EST_PICKUP_KM, 0f).toDouble(),
      estTripKm = prefs.getFloat(KEY_QUEUED_EST_TRIP_KM, 0f).toDouble(),
      agreedGrossFare = prefs.getFloat(KEY_QUEUED_GROSS, 0f).toDouble(),
      retentionOwn = prefs.getFloat(KEY_QUEUED_RETENTION, 0f).toDouble(),
      crossTaxAdjustment = prefs.getFloat(KEY_QUEUED_CROSSTAX, 0f).toDouble(),
      netLiquidFare = prefs.getFloat(KEY_QUEUED_NET, 0f).toDouble(),
      tPendienteMin = prefs.getFloat(KEY_QUEUED_T_PEND, 0f).toDouble(),
      queuedAtMs = prefs.getLong(KEY_QUEUED_AT, 0L),
    )
  }

  private fun saveQueuedTrip(queued: QueuedTripDraft?) {
    val editor = prefs.edit()
    if (queued == null) {
      editor.remove(KEY_QUEUED_ID)
    } else {
      editor.putString(KEY_QUEUED_ID, queued.id)
      editor.putString(KEY_QUEUED_MODALITY, queued.modality.name)
      editor.putString(KEY_QUEUED_PAYMENT, queued.paymentMethod.name)
      editor.putString(KEY_QUEUED_CONTEXT, queued.context.name)
      editor.putFloat(KEY_QUEUED_EST_PICKUP_MIN, queued.estPickupMin.toFloat())
      editor.putFloat(KEY_QUEUED_EST_TRIP_MIN, queued.estTripMin.toFloat())
      editor.putFloat(KEY_QUEUED_EST_PICKUP_KM, queued.estPickupKm.toFloat())
      editor.putFloat(KEY_QUEUED_EST_TRIP_KM, queued.estTripKm.toFloat())
      editor.putFloat(KEY_QUEUED_GROSS, queued.agreedGrossFare.toFloat())
      editor.putFloat(KEY_QUEUED_RETENTION, queued.retentionOwn.toFloat())
      editor.putFloat(KEY_QUEUED_CROSSTAX, queued.crossTaxAdjustment.toFloat())
      editor.putFloat(KEY_QUEUED_NET, queued.netLiquidFare.toFloat())
      editor.putFloat(KEY_QUEUED_T_PEND, queued.tPendienteMin.toFloat())
      editor.putLong(KEY_QUEUED_AT, queued.queuedAtMs)
    }
    editor.apply()
  }

  private inline fun <reified T : Enum<T>> enumValueOrDefault(raw: String?, default: T): T {
    if (raw == null) return default
    return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
  }

  companion object {
    private const val KEY_DARK_MODE = "dark_mode"
    const val KEY_NIVI_TEMA = "NIVI_TEMA"
    const val TEMA_CREMA_PASTEL = "CREMA_PASTEL"
    const val TEMA_NOCTURNO_OLED = "NOCTURNO_OLED"
    private const val KEY_VOICE_ENABLED = "voice_enabled"
    private const val KEY_FIRST_USE_GUIDE_DONE = "first_use_guide_done"
    private const val KEY_MANUAL_CELL_ID = "manual_cell_id"
    private const val KEY_LAST_ALERT_FP = "last_alert_fp"
    private const val KEY_GEO_CACHE_PREFIX = "geo_street_"
    private const val KEY_CALIBRATED_MEMORY = "NIVI_MEMORIA_CALIBRADA"
    private const val KEY_BASE_SEED_CALIBRATED_MEMORY = "nivi_base_seed_calibrated_memory"
    private const val KEY_INITIAL_MEMORY_SEEDED = "nivi_initial_memory_seeded"
    private const val KEY_EXTRA_INCOMES = "nivi_extra_incomes"
    private const val KEY_COMMITMENTS = "nivi_financial_commitments"

    private const val KEY_SHIFT_DATE = "shift_date"
    private const val KEY_SHIFT_STATUS = "shift_status"
    private const val KEY_SHIFT_START_MS = "shift_start_ms"
    private const val KEY_CONNECTED_ACC_MS = "connected_acc_ms"
    private const val KEY_CONNECTED_SEG_MS = "connected_seg_ms"
    private const val KEY_PAUSED_ACC_MS = "paused_acc_ms"
    private const val KEY_PAUSED_SEG_MS = "paused_seg_ms"
    private const val KEY_LAST_ACTIVITY_MS = "last_activity_ms"
    private const val KEY_LAST_GPS_LAT = "last_gps_lat"
    private const val KEY_LAST_GPS_LON = "last_gps_lon"
    private const val KEY_LAST_GPS_ACC = "last_gps_acc"
    private const val KEY_LAST_GPS_MS = "last_gps_ms"
    private const val KEY_IDLE_START_MS = "idle_start_ms"
    private const val KEY_IDLE_STEP = "idle_step"
    private const val KEY_AUTO_PAUSE_COUNT = "auto_pause_count"
    private const val KEY_BONUS_ACTIVE = "bonus_active"
    private const val KEY_BONUS_START_MIN = "bonus_start_min"
    private const val KEY_BONUS_END_MIN = "bonus_end_min"
    private const val KEY_BONUS_P1_TRIPS = "bonus_p1_trips"
    private const val KEY_BONUS_P1_REWARD = "bonus_p1_reward"
    private const val KEY_BONUS_P2_TRIPS = "bonus_p2_trips"
    private const val KEY_BONUS_P2_REWARD = "bonus_p2_reward"
    private const val KEY_BONUS_P3_TRIPS = "bonus_p3_trips"
    private const val KEY_BONUS_P3_REWARD = "bonus_p3_reward"
    private const val KEY_BONUS_INCREMENTAL_STAGES = "bonus_incremental_stages"
    private const val KEY_PERIPHERY_RETURN_LOCK = "periphery_return_lock"
    private const val KEY_CLEAN_STREAK_COUNT = "clean_streak_count"

    private const val KEY_ACTIVE_TRIP_ID = "active_trip_id"
    private const val KEY_ACTIVE_MODALITY = "active_modality"
    private const val KEY_ACTIVE_PAYMENT = "active_payment"
    private const val KEY_ACTIVE_CONTEXT = "active_context"
    private const val KEY_ACTIVE_EST_PICKUP_MIN = "active_est_pickup_min"
    private const val KEY_ACTIVE_EST_TRIP_MIN = "active_est_trip_min"
    private const val KEY_ACTIVE_EST_PICKUP_KM = "active_est_pickup_km"
    private const val KEY_ACTIVE_EST_TRIP_KM = "active_est_trip_km"
    private const val KEY_ACTIVE_GROSS = "active_gross"
    private const val KEY_ACTIVE_RETENTION = "active_retention"
    private const val KEY_ACTIVE_CROSSTAX = "active_crosstax"
    private const val KEY_ACTIVE_NET = "active_net"
    private const val KEY_ACTIVE_TRIP_STAGE = "active_trip_stage"
    private const val KEY_ACTIVE_SERVICE_START = "active_service_start"
    private const val KEY_ACTIVE_PICKUP_START = "active_pickup_start"
    private const val KEY_ACTIVE_WAIT_START = "active_wait_start"
    private const val KEY_ACTIVE_TRIP_START = "active_trip_start"
    private const val KEY_ACTIVE_ARR_LAT = "active_arr_lat"
    private const val KEY_ACTIVE_ARR_LON = "active_arr_lon"
    private const val KEY_ACTIVE_ARR_ZONE = "active_arr_zone"
    private const val KEY_ACTIVE_WAIT3_SPOKEN = "active_wait3_spoken"
    private const val KEY_ACTIVE_WAIT5_SPOKEN = "active_wait5_spoken"
    private const val KEY_ACTIVE_CHAIN_SPOKEN = "active_chain_spoken"

    private const val KEY_QUEUED_ID = "queued_id"
    private const val KEY_QUEUED_MODALITY = "queued_modality"
    private const val KEY_QUEUED_PAYMENT = "queued_payment"
    private const val KEY_QUEUED_CONTEXT = "queued_context"
    private const val KEY_QUEUED_EST_PICKUP_MIN = "queued_est_pickup_min"
    private const val KEY_QUEUED_EST_TRIP_MIN = "queued_est_trip_min"
    private const val KEY_QUEUED_EST_PICKUP_KM = "queued_est_pickup_km"
    private const val KEY_QUEUED_EST_TRIP_KM = "queued_est_trip_km"
    private const val KEY_QUEUED_GROSS = "queued_gross"
    private const val KEY_QUEUED_RETENTION = "queued_retention"
    private const val KEY_QUEUED_CROSSTAX = "queued_crosstax"
    private const val KEY_QUEUED_NET = "queued_net"
    private const val KEY_QUEUED_T_PEND = "queued_t_pend"
    private const val KEY_QUEUED_AT = "queued_at"
  }
}
