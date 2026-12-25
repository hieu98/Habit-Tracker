package com.hdt.habittracker.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.hdt.habittracker.domain.HomeNotice
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStoreHomeNoticeRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val monday = LocalDate.of(2027, 1, 4)
    private val tuesday = LocalDate.of(2027, 1, 5)

    @Test
    fun `keeps the days of each notice apart and after a restart`() = runTest {
        val file = File(folder.root, "settings.preferences_pb")

        withRepository(file) {
            assertEquals(emptySet<LocalDate>(), it.observeShownDays(HomeNotice.FREEZE_USED).first())
            it.markShown(HomeNotice.FREEZE_USED, setOf(monday))
            it.markShown(HomeNotice.FREEZE_USED, setOf(tuesday))
            it.markShown(HomeNotice.ALL_DONE, setOf(tuesday))
        }
        withRepository(file) {
            assertEquals(setOf(monday, tuesday), it.observeShownDays(HomeNotice.FREEZE_USED).first())
            assertEquals(setOf(tuesday), it.observeShownDays(HomeNotice.ALL_DONE).first())
            assertEquals(emptySet<LocalDate>(), it.observeShownDays(HomeNotice.STREAK_LOST).first())
        }
    }

    /** Closes the file afterwards: only one store may have it open. */
    private suspend fun TestScope.withRepository(
        file: File,
        block: suspend (DataStoreHomeNoticeRepository) -> Unit,
    ) {
        val job = Job()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(coroutineContext + job),
        ) { file }
        block(DataStoreHomeNoticeRepository(dataStore))
        job.cancelAndJoin()
    }
}
