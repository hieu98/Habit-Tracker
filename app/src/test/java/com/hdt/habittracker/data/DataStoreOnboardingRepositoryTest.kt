package com.hdt.habittracker.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStoreOnboardingRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `not done at first and still done after a restart`() = runTest {
        val file = File(folder.root, "settings.preferences_pb")

        withRepository(file) {
            assertFalse(it.isDone.first())
            it.setDone()
            assertTrue(it.isDone.first())
        }
        withRepository(file) { assertTrue(it.isDone.first()) }
    }

    /** Closes the file afterwards: only one store may have it open. */
    private suspend fun TestScope.withRepository(
        file: File,
        block: suspend (DataStoreOnboardingRepository) -> Unit,
    ) {
        val job = Job()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(coroutineContext + job),
        ) { file }
        block(DataStoreOnboardingRepository(dataStore))
        job.cancelAndJoin()
    }
}
