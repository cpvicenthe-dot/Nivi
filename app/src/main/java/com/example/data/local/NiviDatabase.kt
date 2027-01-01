package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [
    OfferRecordEntity::class,
    TripRecordEntity::class,
    ShiftLogEntity::class,
    TerritorialCellEntity::class,
    DailyArchiveEntity::class,
  ],
  version = 2,
  exportSchema = false,
)
abstract class NiviDatabase : RoomDatabase() {
  abstract fun niviDao(): NiviDao

  companion object {
    @Volatile
    private var INSTANCE: NiviDatabase? = null

    @Volatile
    private var instanceApp: Context? = null

    private val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE trip_records ADD COLUMN tripStatus TEXT NOT NULL DEFAULT 'COMPLETADO'")
        db.execSQL("ALTER TABLE daily_archives ADD COLUMN tripsCancelled INTEGER NOT NULL DEFAULT 0")
      }
    }

    fun getInstance(context: Context): NiviDatabase {
      val appCtx = context.applicationContext ?: context
      val current = INSTANCE
      if (current != null && instanceApp === appCtx) {
        return current
      }
      return synchronized(this) {
        val checked = INSTANCE
        if (checked != null && instanceApp === appCtx) {
          checked
        } else {
          runCatching { checked?.close() }
          Room.databaseBuilder(
            appCtx,
            NiviDatabase::class.java,
            "nivi_copiloto_v16.db",
          )
            .addMigrations(MIGRATION_1_2)
            .build()
            .also {
              INSTANCE = it
              instanceApp = appCtx
            }
        }
      }
    }
  }
}
