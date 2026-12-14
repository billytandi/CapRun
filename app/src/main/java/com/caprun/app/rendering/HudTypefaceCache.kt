package com.caprun.app.rendering

import android.content.Context
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.caprun.app.R
import com.caprun.app.domain.model.HudFontFamily
import com.caprun.app.domain.model.HudFontWeight

class HudTypefaceCache(context: Context) {

    private val appContext = context.applicationContext
    private val cache = mutableMapOf<Pair<HudFontFamily, HudFontWeight>, Typeface>()

    fun get(family: HudFontFamily, weight: HudFontWeight): Typeface {
        return cache.getOrPut(family to weight) { load(family, weight) }
    }

    private fun load(family: HudFontFamily, weight: HudFontWeight): Typeface {
        val resId = when (family) {
            HudFontFamily.CONDENSED_SANS -> when (weight) {
                HudFontWeight.MEDIUM -> R.font.barlow_condensed_medium
                HudFontWeight.SEMIBOLD -> R.font.barlow_condensed_semibold
                HudFontWeight.BOLD -> R.font.barlow_condensed_bold
            }
            HudFontFamily.CLEAN_SANS -> when (weight) {
                HudFontWeight.MEDIUM -> R.font.barlow_medium
                HudFontWeight.SEMIBOLD -> R.font.barlow_semibold
                HudFontWeight.BOLD -> R.font.barlow_bold
            }
            HudFontFamily.MONO -> R.font.roboto_mono_medium
        }
        return runCatching {
            val base = ResourcesCompat.getFont(appContext, resId)
            if (base != null && family == HudFontFamily.MONO && weight == HudFontWeight.BOLD) {
                Typeface.create(base, Typeface.BOLD)
            } else {
                base ?: fallback(family, weight)
            }
        }.getOrElse { fallback(family, weight) }
    }

    private fun fallback(family: HudFontFamily, weight: HudFontWeight): Typeface {
        val style = if (weight == HudFontWeight.BOLD) Typeface.BOLD else Typeface.NORMAL
        return when (family) {
            HudFontFamily.CONDENSED_SANS -> Typeface.create("sans-serif-condensed", style)
            HudFontFamily.CLEAN_SANS -> Typeface.create("sans-serif", style)
            HudFontFamily.MONO -> Typeface.create("monospace", style)
        }
    }
}
