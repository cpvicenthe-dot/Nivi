package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface NiviDao {
  @Query("SELECT * FROM offer_records WHERE dateKey = :dateKey ORDER BY timestampMs DESC")
  fun observeOffersForDate(dateKey: String): Flow<List<OfferRecordEntity>>

  @Query("SELECT * FROM offer_records ORDER BY timestampMs DESC LIMIT 120")
  fun observeAllRecentOffers(): Flow<List<OfferRecordEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertOffer(offer: OfferRecordEntity): Long

  @Query("SELECT * FROM trip_records WHERE dateKey = :dateKey ORDER BY finishedAtMs DESC")
  fun observeTripsForDate(dateKey: String): Flow<List<TripRecordEntity>>

  @Query("SELECT * FROM trip_records ORDER BY finishedAtMs DESC LIMIT 150")
  fun observeAllRecentTrips(): Flow<List<TripRecordEntity>>

  @Query("SELECT * FROM trip_records ORDER BY startedAtMs ASC")
  suspend fun getAllTripsOnce(): List<TripRecordEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertTrip(trip: TripRecordEntity): Long

  @Query("UPDATE trip_records SET locationAccuracy = :accuracy WHERE id = :tripId")
  suspend fun updateTripLocationAccuracy(tripId: Long, accuracy: String)

  @Query("SELECT * FROM shift_logs WHERE dateKey = :dateKey ORDER BY timestampMs DESC")
  fun observeShiftLogsForDate(dateKey: String): Flow<List<ShiftLogEntity>>

  @Query("SELECT * FROM shift_logs ORDER BY timestampMs DESC LIMIT 120")
  fun observeAllRecentShiftLogs(): Flow<List<ShiftLogEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertShiftLog(log: ShiftLogEntity): Long

  @Query("SELECT * FROM territorial_cells ORDER BY zoneType ASC, tripsCompleted DESC, name ASC")
  fun observeTerritorialCells(): Flow<List<TerritorialCellEntity>>

  @Query("SELECT * FROM territorial_cells")
  suspend fun getAllTerritorialCellsOnce(): List<TerritorialCellEntity>

  @Query("SELECT * FROM territorial_cells WHERE cellId = :cellId LIMIT 1")
  suspend fun getCellById(cellId: String): TerritorialCellEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertTerritorialCells(cells: List<TerritorialCellEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertTerritorialCell(cell: TerritorialCellEntity)

  @Query("SELECT * FROM daily_archives ORDER BY dateKey DESC")
  fun observeDailyArchives(): Flow<List<DailyArchiveEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertDailyArchive(archive: DailyArchiveEntity)

  @Query("SELECT * FROM trip_records WHERE dateKey = :dateKey")
  suspend fun getTripsForDateOnce(dateKey: String): List<TripRecordEntity>

  @Query("SELECT * FROM offer_records WHERE dateKey = :dateKey")
  suspend fun getOffersForDateOnce(dateKey: String): List<OfferRecordEntity>

  @Query("DELETE FROM offer_records WHERE dateKey = :dateKey")
  suspend fun deleteOffersForDate(dateKey: String)

  @Query("DELETE FROM trip_records WHERE dateKey = :dateKey")
  suspend fun deleteTripsForDate(dateKey: String)

  @Query("DELETE FROM shift_logs WHERE dateKey = :dateKey")
  suspend fun deleteShiftLogsForDate(dateKey: String)

  @Query("DELETE FROM offer_records")
  suspend fun clearAllOffers()

  @Query("DELETE FROM trip_records")
  suspend fun clearAllTrips()

  @Query("DELETE FROM shift_logs")
  suspend fun clearAllShiftLogs()

  @Query("DELETE FROM daily_archives")
  suspend fun clearAllDailyArchives()
}
