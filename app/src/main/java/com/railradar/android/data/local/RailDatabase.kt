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
    SavedBookmarkEntity::class,
  ],
  version = 6,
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

    val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
      override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE journey_logs ADD COLUMN journeyDateLabel TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE journey_logs ADD COLUMN zoneCode TEXT NOT NULL DEFAULT ''")
        // Re-seed curated Mumbai/Chennai/Kolkata suburban + Northeast/Assam/Bihar routes cleanly
        db.execSQL("DELETE FROM trains")
        db.execSQL("DELETE FROM stations")
        db.execSQL("DELETE FROM rail_search_fts")
      }
    }

    val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
      override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS saved_bookmarks (
            bookmarkKey TEXT NOT NULL PRIMARY KEY,
            itemType TEXT NOT NULL,
            codeOrNumber TEXT NOT NULL,
            label TEXT NOT NULL,
            savedAtMillis INTEGER NOT NULL
          )
          """.trimIndent()
        )
      }
    }

    val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
      override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE telemetry_observations ADD COLUMN source TEXT NOT NULL DEFAULT 'DEMO'")
      }
    }

    fun create(context: Context): RailDatabase {
      return Room.databaseBuilder(
        context.applicationContext,
        RailDatabase::class.java,
        "railradar_offline.db",
      )
        .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
        .build()
    }
  }
}
