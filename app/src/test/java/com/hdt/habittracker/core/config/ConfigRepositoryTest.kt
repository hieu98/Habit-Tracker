package com.hdt.habittracker.core.config

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class ConfigRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    /** [fetched] only becomes active once [online] is completed. */
    private class FakeRemoteValues(
        var active: Map<String, String> = emptyMap(),
        val fetched: Map<String, String> = active,
        val online: CompletableDeferred<Unit> = CompletableDeferred(Unit),
    ) : RemoteValues {
        override suspend fun fetchAndActivate() {
            online.await()
            active = fetched
        }

        override suspend fun active() = active
    }

    @Test
    fun `a fetch in time is used in this start of the app`() = runTest {
        withRepository(FakeRemoteValues(fetched = mapOf("free_habit_limit" to "9"))) {
            it.load(noMonetization = null)

            assertEquals(9, it.current().freeHabitLimit)
            assertEquals(0, currentTime)
        }
    }

    @Test
    fun `without a network the wait ends after 2 seconds with the values of last time`() = runTest {
        val remote = FakeRemoteValues(
            active = mapOf("free_habit_limit" to "9"),
            online = CompletableDeferred(),
        )
        withRepository(remote) {
            it.load(noMonetization = null)

            assertEquals(2_000, currentTime)
            assertEquals(9, it.current().freeHabitLimit)
        }
    }

    @Test
    fun `a late fetch only counts from the next start`() = runTest {
        val remote = FakeRemoteValues(online = CompletableDeferred())
        withRepository(remote) {
            it.load(noMonetization = null)
            remote.active = mapOf("free_habit_limit" to "9")
            assertEquals(5, it.current().freeHabitLimit)

            remote.online.complete(Unit)
        }
        withRepository(FakeRemoteValues(active = remote.active)) {
            it.load(noMonetization = null)
            assertEquals(9, it.current().freeHabitLimit)
        }
    }

    /** Android can bring back a killed app on a later screen, without the splash screen. */
    @Test
    fun `without a splash screen the active values are used, and stay`() = runTest {
        val remote = FakeRemoteValues(active = mapOf("free_habit_limit" to "9"))
        withRepository(remote) {
            assertEquals(9, it.current().freeHabitLimit)
            remote.active = emptyMap()
            assertEquals(9, it.current().freeHabitLimit)
        }
    }

    @Test
    fun `a reader during the splash screen waits for the config`() = runTest {
        val remote = FakeRemoteValues(
            fetched = mapOf("free_habit_limit" to "9"),
            online = CompletableDeferred(),
        )
        withRepository(remote) {
            val load = async { it.load(noMonetization = null) }
            testScheduler.runCurrent()
            val reader = async { it.current() }
            testScheduler.runCurrent()
            remote.online.complete(Unit)

            assertEquals(9, reader.await().freeHabitLimit)
            load.await()
        }
    }

    @Test
    fun `no_monetization works at once, is remembered, and can be turned off again`() = runTest {
        withRepository {
            it.load(noMonetization = true)
            assertEquals(AppConfig(adsEnabled = false, paywallEnabled = false), it.current())
        }
        withRepository {
            it.load(noMonetization = null)
            assertEquals(AppConfig(adsEnabled = false, paywallEnabled = false), it.current())
        }
        withRepository {
            it.load(noMonetization = false)
            assertEquals(AppConfig(), it.current())
        }
        withRepository {
            it.load(noMonetization = null)
            assertEquals(AppConfig(), it.current())
        }
    }

    @Test
    fun `a release build ignores no_monetization, also one stored by a debug build`() = runTest {
        withRepository(isDebug = false) {
            it.load(noMonetization = true)
            assertEquals(AppConfig(), it.current())
        }
        withRepository { it.load(noMonetization = true) }
        withRepository(isDebug = false) {
            it.load(noMonetization = null)
            assertEquals(AppConfig(), it.current())
        }
    }

    /** One start of the app. Closes the file afterwards: only one store may have it open. */
    private suspend fun TestScope.withRepository(
        remote: RemoteValues = FakeRemoteValues(),
        isDebug: Boolean = true,
        block: suspend (ConfigRepository) -> Unit,
    ) {
        val job = Job()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(coroutineContext + job),
        ) { File(folder.root, "settings.preferences_pb") }
        block(ConfigRepository(remote, dataStore, isDebug))
        job.cancelAndJoin()
    }
}
