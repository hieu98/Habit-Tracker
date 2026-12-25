package com.hdt.habittracker.core.ads

import android.app.Activity
import android.app.Application
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.DisplayMetrics
import android.view.DisplayCutout
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.annotation.RequiresApi
import kotlin.math.roundToInt

/**
 * Puts the content of each activity that starts during [block] in the middle of the screen. An SDK can
 * hide the navigation bar while its window still starts below the status bar, whatever the theme says,
 * so this measures the space instead of guessing it.
 */
internal suspend fun <T> Application.withCenteredAds(block: suspend () -> T): T {
    val callbacks = CenteredAds()
    registerActivityLifecycleCallbacks(callbacks)
    return try {
        block()
    } finally {
        unregisterActivityLifecycleCallbacks(callbacks)
    }
}

private class CenteredAds : Application.ActivityLifecycleCallbacks {

    private val created = mutableSetOf<Activity>()

    override fun onActivityCreated(activity: Activity, state: Bundle?) {
        created += activity
    }

    // Not in onActivityCreated: that is before setContentView, and looking for the content there makes a
    // later requestWindowFeature crash.
    override fun onActivityStarted(activity: Activity) {
        if (!created.remove(activity)) return
        val content = activity.findViewById<View>(android.R.id.content) ?: return
        content.viewTreeObserver.addOnGlobalLayoutListener {
            if (!activity.isInMultiWindowMode) content.center(activity.window)
        }
    }

    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}

/**
 * Moves the content without making it smaller: Pangle keeps the height that its ad had at first, so a
 * smaller area cuts the ad off. Neither the shift nor the padding changes what this measures, so it
 * settles after one more layout.
 */
private fun View.center(window: Window) {
    // Otherwise the window ends at the cutout and cuts off what moves up. Only after the first layout,
    // so that the SDK measures its ad in the window that it expects.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val shortEdges = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        val attributes = window.attributes
        if (attributes.layoutInDisplayCutoutMode != shortEdges) {
            attributes.layoutInDisplayCutoutMode = shortEdges
            window.attributes = attributes
        }
    }
    val metrics = DisplayMetrics()
    @Suppress("DEPRECATION")
    display?.getRealMetrics(metrics) ?: return
    // The whole child of the decor view, as each parent clips what leaves it.
    val root = generateSequence(this) { it.parent as? View }.takeWhile { it !== window.decorView }.last()
    val (left, top) = IntArray(2).also(::getLocationOnScreen)
    val x = left - root.translationX.roundToInt()
    val y = top - root.translationY.roundToInt()
    val cutout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) rootWindowInsets?.displayCutout?.safeInsets() else null
    val horizontal = placement(x, metrics.widthPixels - x - width, cutout?.left ?: 0, cutout?.right ?: 0)
    val vertical = placement(y, metrics.heightPixels - y - height, cutout?.top ?: 0, cutout?.bottom ?: 0)
    root.translationX = horizontal.shift.toFloat()
    root.translationY = vertical.shift.toFloat()
    setPadding(horizontal.padding, vertical.padding, horizontal.padding, vertical.padding)
}

@RequiresApi(Build.VERSION_CODES.P)
private fun DisplayCutout.safeInsets() = Rect(safeInsetLeft, safeInsetTop, safeInsetRight, safeInsetBottom)

/** What to do with the content on one axis. The [padding] is for each of the two sides. */
internal data class Placement(val shift: Int, val padding: Int)

/**
 * For content with the space [before] and [after] it. It ends up in the middle, as large as if it had
 * stayed clear of the cutout.
 */
internal fun placement(before: Int, after: Int, cutBefore: Int, cutAfter: Int): Placement {
    val margin = (maxOf(before, cutBefore) + maxOf(after, cutAfter)) / 2
    return Placement(shift = (after - before) / 2, padding = margin - (before + after) / 2)
}
