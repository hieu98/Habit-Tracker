package com.hdt.habittracker.domain

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeHabitRepository : HabitRepository {
    val stored = MutableStateFlow(emptyList<Habit>())

    override fun observeHabits(): Flow<List<Habit>> = stored

    override suspend fun add(habit: Habit): Long {
        val id = (stored.value.maxOfOrNull { it.id } ?: 0) + 1
        stored.update { it + habit.copy(id = id) }
        return id
    }

    override suspend fun update(habit: Habit) =
        stored.update { habits -> habits.map { if (it.id == habit.id) habit else it } }

    override suspend fun archive(habitId: Long) = setArchivedAt(habitId, ARCHIVED_AT)

    override suspend fun restore(habitId: Long) = setArchivedAt(habitId, null)

    /** Deleted habits are never observed, so the fake forgets them. */
    override suspend fun delete(habitId: Long) =
        stored.update { habits -> habits.filterNot { it.id == habitId } }

    private fun setArchivedAt(habitId: Long, archivedAt: Instant?) = stored.update { habits ->
        habits.map { if (it.id == habitId) it.copy(archivedAt = archivedAt) else it }
    }

    companion object {
        val ARCHIVED_AT: Instant = Instant.parse("2027-01-20T17:00:00Z")
    }
}

/** Done by default, so that the activity opens on Home after the splash screen. */
class FakeOnboardingRepository(done: Boolean = true) : OnboardingRepository {
    override val isDone = MutableStateFlow(done)

    override suspend fun setDone() {
        isDone.value = true
    }
}

class FakeSettingsRepository(initial: Settings = Settings()) : SettingsRepository {
    override val settings = MutableStateFlow(initial)

    override suspend fun setRemindersOn(on: Boolean) =
        settings.update { it.copy(remindersOn = on) }
}

class FakeHomeNoticeRepository: HomeNoticeRepository {
    val stored = MutableStateFlow(emptyMap<HomeNotice, Set<LocalDate>>())

    override fun observeShownDays(notice: HomeNotice): Flow<Set<LocalDate>> =
        stored.map { it[notice].orEmpty() }.distinctUntilChanged()

    override suspend fun markShown(notice: HomeNotice, days: Set<LocalDate>) =
        stored.update { it + (notice to it[notice].orEmpty() + days) }
}

class FakeCheckInRepository(private val clock: Clock) : CheckInRepository {
    val stored = MutableStateFlow(emptyList<CheckIn>())

    override fun observeCheckIns(): Flow<List<CheckIn>> = stored

    override suspend fun checkIn(habitId: Long) {
        val today = LocalDate.now(clock)
        stored.update { checkIns ->
            if (checkIns.any { it.habitId == habitId && it.localDate == today }) {
                checkIns
            } else {
                checkIns + CheckIn(
                    habitId = habitId,
                    localDate = today,
                    zoneId = clock.zone.id,
                    instant = clock.instant(),
                )
            }
        }
    }

    override suspend fun undoCheckIn(habitId: Long, localDate: LocalDate) =
        stored.update { checkIns ->
            checkIns.filterNot { it.habitId == habitId && it.localDate == localDate }
        }

    val freezeDates = MutableStateFlow(emptyList<LocalDate>())

    override fun observeFreezeDates(): Flow<List<LocalDate>> = freezeDates

    override suspend fun addFreezeGrant(source: FreezeSource) {
        val today = LocalDate.now(clock)
        freezeDates.update { if (today in it) it else it + today }
    }
}
