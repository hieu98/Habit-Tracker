package com.hdt.habittracker.core.ads

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.libraries.ads.mobile.sdk.nativead.MediaView
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAd
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdView
import com.hdt.habittracker.R
import kotlin.math.roundToInt

/** The native ad of section 3.9, built in code as the app has no XML layouts. 200dp high. */
internal class AdMobNativeContent(private val ad: NativeAd) : NativeContent {

    private var adView: NativeAdView? = null

    override fun view(context: Context, style: NativeStyle): View {
        // Every step of the onboarding moves the same view into its own layout.
        adView?.takeIf { it.context === context }?.let { old ->
            (old.parent as? ViewGroup)?.removeView(old)
            return old
        }
        fun dp(value: Int) = (value * context.resources.displayMetrics.density).roundToInt()
        fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }

        val medium = context.resources.getFont(R.font.figtree_medium)
        val bold = context.resources.getFont(R.font.figtree_bold)

        fun text(value: String?, color: Int, size: Float, lines: Int) = TextView(context).apply {
            text = value
            typeface = medium
            setTextColor(color)
            textSize = size
            maxLines = lines
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
        }

        val media = MediaView(context)
        val badge = text(context.getString(R.string.ad_label), style.surface, 11f, 1).apply {
            background = rounded(style.ink2, 4)
            setPadding(dp(6), dp(2), dp(6), dp(2))
        }
        val headline = text(ad.headline, style.ink, 14f, 2).apply { typeface = bold }
        val body = text(ad.body, style.ink2, 12f, 2)
        val button = text(ad.callToAction, style.ink, 14f, 1).apply {
            typeface = bold
            gravity = Gravity.CENTER
            background = rounded(style.button, 16)
        }

        val texts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(badge, LinearLayout.LayoutParams(WRAP, WRAP))
            addView(headline, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(4) })
            addView(body, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(4) })
        }
        val top = LinearLayout(context).apply {
            addView(media, LinearLayout.LayoutParams(dp(120), dp(120)))
            addView(texts, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = dp(12) })
        }
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(style.surface, 20)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            addView(top, LinearLayout.LayoutParams(MATCH, WRAP))
            addView(button, LinearLayout.LayoutParams(MATCH, dp(48)).apply { topMargin = dp(8) })
        }
        return NativeAdView(context).also { view ->
            view.addView(content, MATCH, MATCH)
            view.headlineView = headline
            view.bodyView = body
            view.callToActionView = button
            view.registerNativeAd(ad, media)
            adView = view
        }
    }

    override fun destroy() {
        adView?.destroy()
        adView = null
        ad.destroy()
    }

    private companion object {
        const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
