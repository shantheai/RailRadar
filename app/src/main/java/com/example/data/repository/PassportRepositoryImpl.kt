package com.example.data.repository

import com.example.data.local.DestinationAlarmEntity
import com.example.data.local.JourneyLogEntity as LocalJourneyEntity
import com.example.data.local.PassportDao
import com.example.data.local.SpottedStationEntity as LocalSpottedEntity
import com.example.domain.model.DestinationAlarm
import com.example.domain.model.JourneyLogEntry
import com.example.domain.model.RakeType
import com.example.domain.model.SpottedStationEntry
import com.example.domain.repository.PassportRepository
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

  private fun DestinationAlarmEntity.toDomain() = DestinationAlarm(
    id = id,
    trainNumber = trainNumber,
    trainName = trainName,
    targetStationCode = targetStationCode,
    targetStationName = targetStationName,
    leadMinutes = leadMinutes,
    triggerAtMillis = triggerAtMillis,
    isActive = isActive,
  )
}
