package com.hdt.habittracker.core.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.net.toUri
import com.hdt.habittracker.R

fun Context.openPrivacyPolicy() {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, getString(R.string.settings_privacy_url).toUri()))
    } catch (_: ActivityNotFoundException) {
        // The browser can be disabled, for example by parental controls.
        Toast.makeText(this, R.string.settings_no_browser, Toast.LENGTH_SHORT).show()
    }
}
