package com.example.data.repository

import com.example.data.local.DailyArchiveEntity
import com.example.data.local.NiviDao
import com.example.data.local.NiviPrefsStore
import com.example.data.local.OfferRecordEntity
import com.example.data.local.ShiftLogEntity
import com.example.data.local.TerritorialCellEntity
import com.example.data.local.TripRecordEntity
import com.example.domain.ChalcoGeography
import com.example.domain.NiviConstants
import com.example.domain.ShiftRuntimeState
import com.example.domain.ShiftStatus
import com.example.domain.TripCompletionStatus
import com.example.domain.TripLocationAccuracy
import com.example.domain.ZoneType
import kotlinx.coroutines.flow.Flow
import kotlin.math.roundToInt

class NiviRepository(
  private val dao: NiviDao,
  val prefs: NiviPrefsStore,
) {
  fun observeOffersForDate(dateKey: String): Flow<List<OfferRecordEntity>> =
    dao.observeOffersForDate(dateKey)

  fun observeAllRecentOffers(): Flow<List<OfferRecordEntity>> =
    dao.observeAllRecentOffers()

  fun observeTripsForDate(dateKey: String): Flow<List<TripRecordEntity>> =
    dao.observeTripsForDate(dateKey)

  fun observeAllRecentTrips(): Flow<List<TripRecordEntity>> =
    dao.observeAllRecentTrips()

  suspend fun getAllTripsOnce(): List<TripRecordEntity> =
    dao.getAllTripsOnce()

  fun observeShiftLogsForDate(dateKey: String): Flow<List<ShiftLogEntity>> =
    dao.observeShiftLogsForDate(dateKey)

  fun observeAllRecentShiftLogs(): Flow<List<ShiftLogEntity>> =
    dao.observeAllRecentShiftLogs()

  fun observeTerritorialCells(): Flow<List<TerritorialCellEntity>> =
    dao.observeTerritorialCells()

  fun observeDailyArchives(): Flow<List<DailyArchiveEntity>> =
    dao.observeDailyArchives()

  suspend fun seedTerritorialCellsIfNeeded() {
    val existing = dao.getAllTerritorialCellsOnce()
    val existingIds = existing.map { it.cellId }.toSet()
    val missing = ChalcoGeography.predefinedCells
      .filter { it.id !in existingIds }
      .map { cell ->
        TerritorialCellEntity(
          cellId = cell.id,
          name = cell.name,
          municipality = cell.municipality,
          zoneType = cell.zoneType.name,
          centerLat = cell.centerLat,
          centerLon = cell.centerLon,
          radiusKm = cell.radiusKm,
          learnedOutside = false,
        )
      }
    if (missing.isNotEmpty()) {
      dao.upsertTerritorialCells(missing)
    }
  }

  suspend fun recordOffer(offer: OfferRecordEntity) {
    dao.insertOffer(offer)
  }

  suspend fun recordCompletedTrip(trip: TripRecordEntity, cellName: String, zoneType: ZoneType, lat: Double?, lon: Double?) {
    dao.insertTrip(trip)
    val existing = dao.getCellById(trip.destinationZoneId)
    val tripHours = (trip.totalServiceMs.coerceAtLeast(60_000L) / 3_600_000.0)
    if (existing != null) {
      dao.upsertTerritorialCell(
        existing.copy(
          tripsCompleted = existing.tripsCompleted + 1,
          accumulatedNetMxn = existing.accumulatedNetMxn + trip.netLiquid,
          accumulatedHours = existing.accumulatedHours + tripHours,
          lastVisitedMs = trip.finishedAtMs,
        )
      )
    } else {
      dao.upsertTerritorialCell(
        TerritorialCellEntity(
          cellId = trip.destinationZoneId,
          name = cellName,
          municipality = if (zoneType == ZoneType.FORANEA) "Aprendida (Exterior)" else "Chalco",
          zoneType = zoneType.name,
          centerLat = lat ?: ChalcoGeography.NUCLEO_CHALCO_CENTER_LAT,
          centerLon = lon ?: ChalcoGeography.NUCLEO_CHALCO_CENTER_LON,
          radiusKm = 1.5,
          tripsCompleted = 1,
          accumulatedNetMxn = trip.netLiquid,
          accumulatedHours = tripHours,
          learnedOutside = zoneType == ZoneType.FORANEA,
          lastVisitedMs = trip.finishedAtMs,
        )
      )
    }
  }

  suspend fun recordCancelledTrip(trip: TripRecordEntity) {
    dao.insertTrip(trip)
  }

  suspend fun setTripLocationAccuracy(tripId: Long, cellId: String, accuracy: TripLocationAccuracy) {
    dao.updateTripLocationAccuracy(tripId, accuracy.name)
    val cell = dao.getCellById(cellId) ?: return
    val updated = when (accuracy) {
      TripLocationAccuracy.CORRECTO -> cell.copy(correctLocationVotes = cell.correctLocationVotes + 1)
      TripLocationAccuracy.INCORRECTO -> cell.copy(incorrectLocationVotes = cell.incorrectLocationVotes + 1)
      TripLocationAccuracy.PENDIENTE -> cell
    }
    dao.upsertTerritorialCell(updated)
  }

  suspend fun insertImportedTripsDeduplicated(trips: List<TripRecordEntity>): Pair<Int, Int> {
    if (trips.isEmpty()) return 0 to 0
    val existing = dao.getAllTripsOnce()
    val signatures = existing.mapTo(HashSet()) { t ->
      "${t.startedAtMs / 60_000L}|${t.netLiquid.roundToInt()}|${t.destinationZoneId}"
    }
    var imported = 0
    var skipped = 0
    for (trip in trips) {
      val sig = "${trip.startedAtMs / 60_000L}|${trip.netLiquid.roundToInt()}|${trip.destinationZoneId}"
      val altSig = "${trip.startedAtMs / 60_000L}|${trip.netLiquid.roundToInt()}"
      val hasNearMatch = sig in signatures || existing.any {
        kotlin.math.abs(it.startedAtMs - trip.startedAtMs) < 90_000L &&
          it.netLiquid.roundToInt() == trip.netLiquid.roundToInt()
      }
      if (hasNearMatch) {
        skipped++
      } else {
        signatures.add(sig)
        signatures.add(altSig)
        if (trip.tripStatus == TripCompletionStatus.COMPLETADO.name) {
          recordCompletedTrip(
            trip = trip,
            cellName = trip.destinationZoneName,
            zoneType = if (trip.destinationZoneId.startsWith("nucleo_")) ZoneType.NUCLEO else if (trip.destinationZoneId.startsWith("borde_")) ZoneType.FRIA_BORDE else ZoneType.FORANEA,
            lat = trip.destinationLat,
            lon = trip.destinationLon,
          )
        } else {
          dao.insertTrip(trip)
        }
        imported++
      }
    }
    return imported to skipped
  }

  suspend fun recordShiftLog(log: ShiftLogEntity) {
    dao.insertShiftLog(log)
  }

  suspend fun archiveAndRolloverIfNewDay(currentShift: ShiftRuntimeState, nowMs: Long): ShiftRuntimeState {
    val todayKey = prefs.currentDateKey(nowMs)
    if (currentShift.dateKey == todayKey) return currentShift

    val oldDateKey = currentShift.dateKey
    val oldTrips = dao.getTripsForDateOnce(oldDateKey)
    val oldOffers = dao.getOffersForDateOnce(oldDateKey)
    val completedTrips = oldTrips.filter { it.tripStatus == "COMPLETADO" }
    val cancelledTripsCount = oldTrips.count { it.tripStatus != "COMPLETADO" }
    val connectedMs = currentShift.effectiveConnectedMs(nowMs)
    val pausedMs = currentShift.effectivePausedMs(nowMs)
    val grossTotal = completedTrips.sumOf { it.grossShown }
    val retentionTotal = completedTrips.sumOf { it.ownRetention }
    val crossTaxTotal = completedTrips.sumOf { it.crossTaxAdjustment }
    val netTotal = completedTrips.sumOf { it.netLiquid }
    val hours = (connectedMs / 3_600_000.0).coerceAtLeast(0.0)
    val hourlyRate = if (hours > 0.01) netTotal / hours else 0.0

    if (oldTrips.isNotEmpty() || oldOffers.isNotEmpty() || connectedMs > 0L) {
      dao.upsertDailyArchive(
        DailyArchiveEntity(
          dateKey = oldDateKey,
          archivedAtMs = nowMs,
          totalTrips = completedTrips.size,
          offersAccepted = oldOffers.count { it.actionTaken == "ACEPTADA" || it.actionTaken == "EN_COLA" },
          offersRejected = oldOffers.count { it.actionTaken == "RECHAZADA" },
          connectedMs = connectedMs,
          pausedMs = pausedMs,
          grossShownTotal = grossTotal,
          ownRetentionTotal = retentionTotal,
          crossTaxTotal = crossTaxTotal,
          netLiquidTotal = netTotal,
          effectiveHourlyRate = hourlyRate,
          goalReached = netTotal >= NiviConstants.DAILY_GOAL_MXN,
          tripsCancelled = cancelledTripsCount,
        )
      )
      dao.insertShiftLog(
        ShiftLogEntity(
          dateKey = oldDateKey,
          eventType = "REINICIO_00",
          timestampMs = nowMs,
          connectedMsSnapshot = connectedMs,
          pausedMsSnapshot = pausedMs,
          netEarningsSnapshot = netTotal,
          detail = "Cierre automático 00:00 hrs. Histórico archivado (${completedTrips.size} completados, $cancelledTripsCount cancelados).",
        )
      )
    }

    val resetShift = ShiftRuntimeState(
      dateKey = todayKey,
      status = ShiftStatus.SIN_INICIAR,
      bonusConfig = currentShift.bonusConfig,
    )
    prefs.saveShiftState(resetShift)
    prefs.saveLastAlertFingerprint("")
    return resetShift
  }

  suspend fun clearCurrentShiftData(dateKey: String) {
    dao.deleteOffersForDate(dateKey)
    dao.deleteTripsForDate(dateKey)
    dao.deleteShiftLogsForDate(dateKey)
  }

  suspend fun clearAllLocalData() {
    dao.clearAllOffers()
    dao.clearAllTrips()
    dao.clearAllShiftLogs()
    dao.clearAllDailyArchives()
  }
}
