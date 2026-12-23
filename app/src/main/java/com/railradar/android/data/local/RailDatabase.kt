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
    TrainHaltEntity::class,
  ],
  version = 7,
  exportSchema = true,
)
abstract class RailDatabase : RoomDatabase() {
  abstract fun trainDao(): TrainDao
  abstract fun passportDao(): PassportDao

  companion object {
    val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
      override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        // Ensure v2 columns/tables exist without destroying any v1 user data.
        db.execSQL("DELETE FROM trains")
        db.execSQL("DELETE FROM rail_search_fts")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS mystery_progress (
            dateKey TEXT NOT NULL PRIMARY KEY,
            stationCode TEXT NOT NULL,
            isSolved INTEGER NOT NULL,
            attemptsUsed INTEGER NOT NULL
          )
          """.trimIndent(),
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS pnr_records (
            pnrNumber TEXT NOT NULL PRIMARY KEY,
            trainNumber TEXT NOT NULL,
            trainName TEXT NOT NULL,
            journeyDateLabel TEXT NOT NULL,
            fromCode TEXT NOT NULL,
            toCode TEXT NOT NULL,
            boardingClass TEXT NOT NULL,
            bookingStatus TEXT NOT NULL,
            currentStatus TEXT NOT NULL,
            coachCode TEXT NOT NULL,
            berthNumber INTEGER NOT NULL,
            chartPrepared INTEGER NOT NULL,
            lastCheckedMillis INTEGER NOT NULL,
            isDemoSimulated INTEGER NOT NULL
          )
          """.trimIndent(),
        )
      }
    }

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

    val MIGRATION_6_7 = object : androidx.room.migration.Migration(6, 7) {
      override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS train_halts (
            trainNumber TEXT NOT NULL,
            haltSeq INTEGER NOT NULL,
            stationCode TEXT NOT NULL,
            stationName TEXT NOT NULL,
            regionalName TEXT NOT NULL,
            distanceKm INTEGER NOT NULL,
            scheduledArrival TEXT NOT NULL,
            scheduledDeparture TEXT NOT NULL,
            dayOffset INTEGER NOT NULL,
            platformNumber TEXT NOT NULL,
            expectedDelayMinutes INTEGER NOT NULL,
            PRIMARY KEY(trainNumber, haltSeq)
          )
          """.trimIndent(),
        )
        db.execSQL(
          "CREATE INDEX IF NOT EXISTS index_train_halts_stationCode_trainNumber ON train_halts (stationCode, trainNumber)",
        )
        db.execSQL(
          "CREATE INDEX IF NOT EXISTS index_train_halts_trainNumber_haltSeq ON train_halts (trainNumber, haltSeq)",
        )
        db.execSQL(
          "CREATE INDEX IF NOT EXISTS index_telemetry_observations_stationCode_source_recordedAtMillis ON telemetry_observations (stationCode, source, recordedAtMillis)",
        )
        db.execSQL("ALTER TABLE pnr_records ADD COLUMN passengersJson TEXT NOT NULL DEFAULT '[]'")
        db.execSQL("ALTER TABLE pnr_records ADD COLUMN quota TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE pnr_records ADD COLUMN boardingPoint TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE pnr_records ADD COLUMN reservationUpto TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE pnr_records ADD COLUMN chartStatus TEXT NOT NULL DEFAULT ''")
        // Clear catalog tables so ensureSeeded() repopulates normalized train_halts cleanly.
        db.execSQL("DELETE FROM trains")
        db.execSQL("DELETE FROM stations")
        db.execSQL("DELETE FROM rail_search_fts")
      }
    }

    fun create(context: Context): RailDatabase {
      return Room.databaseBuilder(
        context.applicationContext,
        RailDatabase::class.java,
        "railradar_offline.db",
      )
        .addMigrations(
          MIGRATION_1_2,
          MIGRATION_2_3,
          MIGRATION_3_4,
          MIGRATION_4_5,
          MIGRATION_5_6,
          MIGRATION_6_7,
        )
        .build()
    }
  }
}
