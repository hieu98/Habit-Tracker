package com.hdt.habittracker.core.ads

import android.app.Activity
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.yield

/** Google UMP. All calls belong on the main thread. */
class UmpConsentSdk(private val context: Context) : ConsentSdk {

    private val information get() = UserMessagingPlatform.getConsentInformation(context)

    override suspend fun update(activity: Activity): Boolean = suspendCancellableCoroutine { waiting ->
        information.requestConsentInfoUpdate(
            activity,
            ConsentRequestParameters.Builder().build(),
            { if (waiting.isActive) waiting.resume(true) },
            {
                AdLog.step("consent update failed: ${it.message}")
                if (waiting.isActive) waiting.resume(false)
            },
        )
    }

    override val isFormRequired: Boolean
        get() = information.consentStatus == ConsentInformation.ConsentStatus.REQUIRED

    override suspend fun loadForm(activity: Activity): ConsentForm? = suspendCancellableCoroutine { waiting ->
        UserMessagingPlatform.loadConsentForm(
            context,
            { form -> if (waiting.isActive) waiting.resume(ConsentForm { form.showAndWait(it) }) },
            {
                AdLog.step("consent form failed: ${it.message}")
                if (waiting.isActive) waiting.resume(null)
            },
        )
    }

    override fun canRequestAds() = information.canRequestAds()

    override val isPrivacyOptionsRequired: Boolean
        get() = information.privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    override fun showPrivacyOptions(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { error ->
            if (error != null) AdLog.step("privacy options failed: ${error.message}")
        }
    }
}

/** See [ConsentForm.show]. */
internal suspend fun com.google.android.ump.ConsentForm.showAndWait(activity: Activity) {
    suspendCancellableCoroutine { waiting ->
        val lifecycle = (activity as ComponentActivity).lifecycle
        // A destroyed activity takes the form with it, maybe without a word from the SDK.
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_DESTROY && waiting.isActive) waiting.resume(Unit)
        }
        lifecycle.addObserver(observer)
        show(activity) {
            lifecycle.removeObserver(observer)
            if (waiting.isActive) waiting.resume(Unit)
        }
    }
    // ON_DESTROY comes just before isDestroyed is true, and the caller looks at that.
    yield()
}
