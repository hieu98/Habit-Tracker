package com.hdt.habittracker.data

import com.hdt.habittracker.domain.CheckIn
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.FreezeSource
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomCheckInRepository(
    private val checkInDao: CheckInDao,
    private val clock: Clock,
) : CheckInRepository {

    override fun observeCheckIns(): Flow<List<CheckIn>> =
        checkInDao.observeAll().map { checkIns -> checkIns.map { it.toDomain() } }

    override suspend fun checkIn(habitId: Long) {
        val zone = clock.zone
        val instant = clock.instant()
        checkInDao.insert(
            CheckInEntity(
                habitId = habitId,
                localDate = instant.atZone(zone).toLocalDate(),
                zoneId = zone.id,
                instant = instant,
            ),
        )
    }

    override suspend fun undoCheckIn(habitId: Long, localDate: LocalDate) =
        checkInDao.delete(habitId, localDate)

    override fun observeFreezeDates(): Flow<List<LocalDate>> = checkInDao.observeFreezeDates()

    override suspend fun addFreezeGrant(source: FreezeSource) = checkInDao.insert(
        FreezeGrantEntity(date = LocalDate.now(clock), source = source.name.lowercase()),
    )
}
