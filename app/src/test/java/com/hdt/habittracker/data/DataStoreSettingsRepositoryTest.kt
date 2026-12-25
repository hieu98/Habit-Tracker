package com.hdt.habittracker.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.hdt.habittracker.domain.Settings
import java.io.File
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

class DataStoreSettingsRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `starts with reminders on, and keeps changes after a restart`() = runTest {
        val file = File(folder.root, "settings.preferences_pb")

        withRepository(file) {
            assertEquals(Settings(remindersOn = true), it.settings.first())
            it.setRemindersOn(false)
        }
        withRepository(file) {
            assertEquals(Settings(remindersOn = false), it.settings.first())
        }
    }

    /** Closes the file afterwards: only one store may have it open. */
    private suspend fun TestScope.withRepository(
        file: File,
        block: suspend (DataStoreSettingsRepository) -> Unit,
    ) {
        val job = Job()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(coroutineContext + job),
        ) { file }
        block(DataStoreSettingsRepository(dataStore))
        job.cancelAndJoin()
    }
}
