package com.hdt.habittracker.core.ads

import android.app.Activity
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

private val UPDATE_TIMEOUT = 2.seconds

/** The user does not see anything yet, so the form must not take for ever to load. */
private val FORM_LOAD_TIMEOUT = 5.seconds

private val CanRequestAdsKey = booleanPreferencesKey("can_request_ads")

/** The consent SDK. [UmpConsentSdk] is the real one. */
interface ConsentSdk {
    /** False when the update failed. */
    suspend fun update(activity: Activity): Boolean

    /** True after an update when the user has to answer a form. */
    val isFormRequired: Boolean

    /** Null when there is no form. */
    suspend fun loadForm(activity: Activity): ConsentForm?

    fun canRequestAds(): Boolean

    val isPrivacyOptionsRequired: Boolean

    fun showPrivacyOptions(activity: Activity)
}

fun interface ConsentForm {
    /** Returns when the user has closed it, or when [activity] is destroyed. */
    suspend fun show(activity: Activity)
}

/** SPEC-MONETIZATION section 1.2. */
class AdConsent(private val sdk: ConsentSdk, private val dataStore: DataStore<Preferences>) {

    /** True when the last start of the app allowed ads, so that this one need not wait to load. */
    suspend fun wasAllowed(): Boolean = dataStore.data.first()[CanRequestAdsKey] == true

    /**
     * False only when the update worked and the SDK does not allow ads. An error or a slow network
     * allows them. [onFormVisible] is around the time in which the app waits for the user.
     *
     * [screens] has the newest activity of the splash. No form comes up once [mayShowForm] is false,
     * the next start asks then.
     */
    suspend fun gather(
        screens: Flow<Activity?>,
        mayShowForm: () -> Boolean,
        onFormVisible: (Boolean) -> Unit,
    ): Boolean {
        val activity = screens.firstAlive()
        val isUpdated = orNull { withTimeoutOrNull(UPDATE_TIMEOUT) { sdk.update(activity) } } == true
        if (isUpdated) {
            try {
                // Again when turning the phone took the form away before the user has answered.
                while (orNull { sdk.isFormRequired } == true && mayShowForm()) {
                    // The two halves of loadAndShowConsentFormIfRequired: only a form on the screen
                    // may be waited for without a limit.
                    val loadScreen = screens.firstAlive()
                    val form = orNull { withTimeoutOrNull(FORM_LOAD_TIMEOUT) { sdk.loadForm(loadScreen) } }
                    if (form == null || !mayShowForm()) break
                    val screen = screens.firstAlive()
                    onFormVisible(true)
                    orNull { form.show(screen) }
                    if (!screen.isDestroyed) break
                }
            } finally {
                onFormVisible(false)
            }
        }
        val isAllowed = !isUpdated || orNull { sdk.canRequestAds() } != false
        // Not stored after a failed update: the next start waits for consent again.
        dataStore.edit { it[CanRequestAdsKey] = isUpdated && isAllowed }
        return isAllowed
    }

    private suspend fun Flow<Activity?>.firstAlive() = filterNotNull().first { !it.isDestroyed }

    /** A broken SDK must not keep the user on the splash. */
    private inline fun <T> orNull(block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AdLog.step("consent failed: $e")
        null
    }
}
