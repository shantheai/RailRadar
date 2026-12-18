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
  version = 2,
  exportSchema = false,
)
abstract class RailDatabase : RoomDatabase() {
  abstract fun trainDao(): TrainDao
  abstract fun passportDao(): PassportDao

  companion object {
    fun create(context: Context): RailDatabase {
      return Room.databaseBuilder(
        context.applicationContext,
        RailDatabase::class.java,
        "railradar_offline.db",
      ).fallbackToDestructiveMigration(dropAllTables = true).build()
    }
  }
}
