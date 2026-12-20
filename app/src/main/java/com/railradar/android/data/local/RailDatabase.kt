package com.railradar.android.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [
    TrainEntity::class,
    StationEntity::class,
    RailSearchFtsEntity::class,
    TelemetryObservationEntity::class,
    JourneyLogEntity::class,
    SpottedStationEntity::class,
    DestinationAlarmEntity::class,
    PnrRecordEntity::class,
    MysteryProgressEntity::class,
  ],
  version = 3,
  exportSchema = false,
)
abstract class RailDatabase : RoomDatabase() {
  abstract fun trainDao(): TrainDao
  abstract fun passportDao(): PassportDao

  companion object {
    val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
      override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        // Clear stale synthetic catalog rows while preserving all user Passport/alarm/PNR tables.
        db.execSQL("DELETE FROM trains")
        db.execSQL("DELETE FROM rail_search_fts")
      }
    }

    fun create(context: Context): RailDatabase {
      return Room.databaseBuilder(
        context.applicationContext,
        RailDatabase::class.java,
        "railradar_offline.db",
      )
        .addMigrations(MIGRATION_2_3)
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()
    }
  }
}
