package com.railradar.android.data.repository

import com.railradar.android.data.local.DestinationAlarmEntity
import com.railradar.android.data.local.JourneyLogEntity as LocalJourneyEntity
import com.railradar.android.data.local.PassportDao
import com.railradar.android.data.local.SavedBookmarkEntity
import com.railradar.android.data.local.SpottedStationEntity as LocalSpottedEntity
import com.railradar.android.domain.model.DestinationAlarm
import com.railradar.android.domain.model.JourneyLogEntry
import com.railradar.android.domain.model.RakeType
import com.railradar.android.domain.model.SpottedStationEntry
import com.railradar.android.domain.repository.PassportRepository
import com.railradar.android.domain.repository.SavedBookmark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class PassportRepositoryImpl(
  private val passportDao: PassportDao,
) : PassportRepository {

  override fun observeJourneys(): Flow<List<JourneyLogEntry>> =
    passportDao.observeJourneys().map { rows ->
      rows.map {
        JourneyLogEntry(
          id = it.id,
          trainNumber = it.trainNumber,
          trainName = it.trainName,
          fromCode = it.fromCode,
          toCode = it.toCode,
          distanceKm = it.distanceKm,
          loggedAtMillis = it.loggedAtMillis,
          isGpsVerified = it.isGpsVerified,
          rakeType = runCatching { RakeType.valueOf(it.rakeType) }.getOrDefault(RakeType.EXPRESS_LHB),
          cellTowerSummary = it.cellTowerSummary,
          journeyDateLabel = it.journeyDateLabel,
          zoneCode = it.zoneCode,
        )
      }
    }

  override fun observeSpottedStations(): Flow<List<SpottedStationEntry>> =
    passportDao.observeSpottedStations().map { rows ->
      rows.map {
        SpottedStationEntry(
          stationCode = it.stationCode,
          stationName = it.stationName,
          spottedAtMillis = it.spottedAtMillis,
          verifiedByGps = it.verifiedByGps,
        )
      }
    }

  override fun observeAlarms(): Flow<List<DestinationAlarm>> =
    passportDao.observeAlarms().map { rows -> rows.map { it.toDomain() } }

  override suspend fun logJourney(entry: JourneyLogEntry) = withContext(Dispatchers.IO) {
    passportDao.insertJourney(
      LocalJourneyEntity(
        id = entry.id,
        trainNumber = entry.trainNumber,
        trainName = entry.trainName,
        fromCode = entry.fromCode,
        toCode = entry.toCode,
        distanceKm = entry.distanceKm,
        loggedAtMillis = entry.loggedAtMillis,
        isGpsVerified = entry.isGpsVerified,
        rakeType = entry.rakeType.name,
        cellTowerSummary = entry.cellTowerSummary,
        journeyDateLabel = entry.journeyDateLabel,
        zoneCode = entry.zoneCode,
      ),
    )
    Unit
  }

  override suspend fun spotStation(station: SpottedStationEntry) = withContext(Dispatchers.IO) {
    passportDao.insertSpottedStation(
      LocalSpottedEntity(
        stationCode = station.stationCode,
        stationName = station.stationName,
        spottedAtMillis = station.spottedAtMillis,
        verifiedByGps = station.verifiedByGps,
      ),
    )
  }

  override suspend fun saveAlarm(alarm: DestinationAlarm): Long = withContext(Dispatchers.IO) {
    passportDao.insertAlarm(
      DestinationAlarmEntity(
        id = alarm.id,
        trainNumber = alarm.trainNumber,
        trainName = alarm.trainName,
        targetStationCode = alarm.targetStationCode,
        targetStationName = alarm.targetStationName,
        leadMinutes = alarm.leadMinutes,
        triggerAtMillis = alarm.triggerAtMillis,
        isActive = alarm.isActive,
        geofenceLatitude = alarm.geofenceLatitude,
        geofenceLongitude = alarm.geofenceLongitude,
        geofenceRadiusMeters = alarm.geofenceRadiusMeters,
      ),
    )
  }

  override suspend fun toggleAlarm(alarmId: Long, active: Boolean) = withContext(Dispatchers.IO) {
    passportDao.setAlarmActive(alarmId, active)
  }

  override suspend fun deleteAlarm(alarmId: Long) = withContext(Dispatchers.IO) {
    passportDao.deleteAlarm(alarmId)
  }

  override suspend fun getActiveAlarms(): List<DestinationAlarm> = withContext(Dispatchers.IO) {
    passportDao.getActiveAlarms().map { it.toDomain() }
  }

  override fun observeBookmarks(): Flow<List<SavedBookmark>> =
    passportDao.observeBookmarks().map { rows ->
      rows.map {
        SavedBookmark(
          bookmarkKey = it.bookmarkKey,
          itemType = it.itemType,
          codeOrNumber = it.codeOrNumber,
          label = it.label,
          savedAtMillis = it.savedAtMillis,
        )
      }
    }

  override suspend fun toggleBookmark(
    itemType: String,
    codeOrNumber: String,
    label: String,
    currentlySaved: Boolean,
  ) = withContext(Dispatchers.IO) {
    val upperType = itemType.uppercase(java.util.Locale.US)
    val upperCode = codeOrNumber.uppercase(java.util.Locale.US)
    val key = "$upperType:$upperCode"
    if (currentlySaved) {
      passportDao.deleteBookmark(key)
    } else {
      passportDao.upsertBookmark(
        SavedBookmarkEntity(
          bookmarkKey = key,
          itemType = upperType,
          codeOrNumber = upperCode,
          label = label,
          savedAtMillis = System.currentTimeMillis(),
        ),
      )
    }
  }

  private fun DestinationAlarmEntity.toDomain() = DestinationAlarm(
    id = id,
    trainNumber = trainNumber,
    trainName = trainName,
    targetStationCode = targetStationCode,
    targetStationName = targetStationName,
    leadMinutes = leadMinutes,
    triggerAtMillis = triggerAtMillis,
    isActive = isActive,
    geofenceLatitude = geofenceLatitude,
    geofenceLongitude = geofenceLongitude,
    geofenceRadiusMeters = geofenceRadiusMeters,
  )
}
