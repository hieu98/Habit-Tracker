package com.hdt.habittracker.core.ads

import android.content.Context
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.libraries.ads.mobile.sdk.nativead.MediaView
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAd
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdView
import com.hdt.habittracker.R
import com.hdt.habittracker.core.config.NativeLayout
import kotlin.math.roundToInt

/** The native ad of section 3.12, built in code as the app has no XML layouts. */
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

        val isMediaTop = style.layout == NativeLayout.MEDIUM_MEDIA_TOP
        val media = MediaView(context).apply {
            imageScaleType = ImageView.ScaleType.CENTER_CROP
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) =
                    outline.setRoundRect(0, 0, view.width, view.height, dp(8).toFloat())
            }
            clipToOutline = true
        }
        val badge = text(context.getString(R.string.ad_label), style.ink, 11f, 1).apply {
            background = rounded(style.badge, 4).apply { setStroke(dp(1), style.badgeBorder) }
            setPadding(dp(6), dp(2), dp(6), dp(2))
        }
        val headline = text(ad.headline, style.ink, 14f, if (isMediaTop) 1 else 2).apply { typeface = bold }
        val advertiser = ad.advertiser?.takeIf { isMediaTop }?.let { text(it, style.ink2, 11f, 1) }
        val body = text(ad.body, style.ink2, 12f, if (isMediaTop) 2 else 3)
        val button = text(ad.callToAction, style.ink, 14f, 1).apply {
            typeface = bold
            gravity = Gravity.CENTER
            background = rounded(style.button, 22)
        }

        fun column() = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        fun below(margin: Int, height: Int = WRAP) =
            LinearLayout.LayoutParams(MATCH, height).apply { topMargin = dp(margin) }

        val titles = column().apply {
            addView(headline, MATCH, WRAP)
            advertiser?.let { addView(it, MATCH, WRAP) }
        }
        // The label is to the right of the headline.
        val title = LinearLayout(context).apply {
            addView(titles, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(badge, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(8) })
        }
        val content = column().apply {
            setBackgroundColor(style.background)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            if (isMediaTop) {
                addView(title, MATCH, WRAP)
                addView(body, below(6))
                // Takes what an ad without an advertiser leaves, so that the button stays at the bottom.
                addView(View(context), LinearLayout.LayoutParams(MATCH, 0, 1f))
                addView(media, below(8, dp(style.mediaHeight)))
                addView(button, below(8, dp(44)))
            } else {
                val texts = column().apply {
                    addView(title, MATCH, WRAP)
                    addView(body, below(4))
                }
                val top = LinearLayout(context).apply {
                    addView(media, LinearLayout.LayoutParams(dp(130), dp(130)))
                    addView(texts, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = dp(12) })
                }
                addView(top, MATCH, WRAP)
                addView(button, below(12, dp(44)))
            }
        }
        return NativeAdView(context).also { view ->
            view.addView(content, MATCH, MATCH)
            view.headlineView = headline
            view.bodyView = body
            view.callToActionView = button
            advertiser?.let { view.advertiserView = it }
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
