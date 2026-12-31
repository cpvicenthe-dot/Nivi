package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "offer_records")
data class OfferRecordEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val dateKey: String,
  val timestampMs: Long,
  val modality: String,
  val paymentMethod: String,
  val context: String,
  val pickupMin: Double,
  val tripMin: Double,
  val pickupKm: Double,
  val tripKm: Double,
  val offeredFare: Double,
  val suggestedFare: Double,
  val netEstimatedFare: Double,
  val verdict: String,
  val actionTaken: String, // ACEPTADA, RECHAZADA, EN_COLA
  val noResponsibility: Boolean,
  val isChained: Boolean,
  val zoneName: String,
  val certaintyTag: String,
  val note: String,
)

@Entity(tableName = "trip_records")
data class TripRecordEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val dateKey: String,
  val startedAtMs: Long,
  val finishedAtMs: Long,
  val modality: String,
  val paymentMethod: String,
  val context: String,
  val estPickupMin: Double,
  val estTripMin: Double,
  val actualPickupMs: Long,
  val actualWaitMs: Long,
  val actualTripMs: Long,
  val totalServiceMs: Long,
  val totalKm: Double,
  val grossShown: Double,
  val ownRetention: Double,
  val crossTaxAdjustment: Double,
  val netLiquid: Double,
  val destinationZoneId: String,
  val destinationZoneName: String,
  val destinationLat: Double?,
  val destinationLon: Double?,
  val locationAccuracy: String, // PENDIENTE, CORRECTO, INCORRECTO
  val tripStatus: String = "COMPLETADO", // COMPLETADO, CANCELADO, CANCELADO_SIN_RESP
)

@Entity(tableName = "shift_logs")
data class ShiftLogEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val dateKey: String,
  val eventType: String, // INICIO, PAUSA, REANUDAR, AUTO_PAUSA, FIN, REINICIO_00
  val timestampMs: Long,
  val connectedMsSnapshot: Long,
  val pausedMsSnapshot: Long,
  val netEarningsSnapshot: Double,
  val detail: String,
)

@Entity(tableName = "territorial_cells")
data class TerritorialCellEntity(
  @PrimaryKey val cellId: String,
  val name: String,
  val municipality: String,
  val zoneType: String, // NUCLEO, FRIA_BORDE, FORANEA
  val centerLat: Double,
  val centerLon: Double,
  val radiusKm: Double,
  val tripsCompleted: Int = 0,
  val correctLocationVotes: Int = 0,
  val incorrectLocationVotes: Int = 0,
  val accumulatedNetMxn: Double = 0.0,
  val accumulatedHours: Double = 0.0,
  val learnedOutside: Boolean = false,
  val lastVisitedMs: Long = 0L,
)

@Entity(tableName = "daily_archives")
data class DailyArchiveEntity(
  @PrimaryKey val dateKey: String,
  val archivedAtMs: Long,
  val totalTrips: Int,
  val offersAccepted: Int,
  val offersRejected: Int,
  val connectedMs: Long,
  val pausedMs: Long,
  val grossShownTotal: Double,
  val ownRetentionTotal: Double,
  val crossTaxTotal: Double,
  val netLiquidTotal: Double,
  val effectiveHourlyRate: Double,
  val goalReached: Boolean,
  val tripsCancelled: Int = 0,
)
