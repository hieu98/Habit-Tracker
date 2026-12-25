package com.hdt.habittracker.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.hdt.habittracker.domain.HomeNotice
import com.hdt.habittracker.domain.HomeNoticeRepository
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val HomeNotice.key: Preferences.Key<Set<String>>
    get() = when (this) {
        HomeNotice.FREEZE_USED -> stringSetPreferencesKey("freeze_banner_days")
        HomeNotice.STREAK_LOST -> stringSetPreferencesKey("lost_streak_banner_days")
        HomeNotice.ALL_DONE -> stringSetPreferencesKey("celebrated_days")
        HomeNotice.ALL_DONE_LOGGED -> stringSetPreferencesKey("all_done_logged_days")
        HomeNotice.STREAK_LOST_LOGGED -> stringSetPreferencesKey("lost_streak_logged_days")
    }

// ponytail: old days are never removed, about 4 KB a year. Drop those of last year if it matters.
class DataStoreHomeNoticeRepository(
    private val dataStore: DataStore<Preferences>,
) : HomeNoticeRepository {

    override fun observeShownDays(notice: HomeNotice): Flow<Set<LocalDate>> = dataStore.data
        .map { it[notice.key].orEmpty() }
        .distinctUntilChanged()
        .map { days -> days.map(LocalDate::parse).toSet() }

    override suspend fun markShown(notice: HomeNotice, days: Set<LocalDate>) {
        dataStore.edit { it[notice.key] = it[notice.key].orEmpty() + days.map(LocalDate::toString) }
    }
}
