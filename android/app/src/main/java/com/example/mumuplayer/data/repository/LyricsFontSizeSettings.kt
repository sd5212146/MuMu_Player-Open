package com.example.mumuplayer.data.repository

import android.content.Context
import com.example.mumuplayer.data.localization.AppStrings

class LyricsFontSizeSettings(context: Context) {

    private val prefs = context.getSharedPreferences("lyrics_font_size", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_SCALE = "lyrics_font_scale"
        private const val DEFAULT_SCALE = 1.0f

        val SCALE_OPTIONS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f)

        fun scaleDisplayName(scale: Float, strings: AppStrings): String = when (scale) {
            0.75f -> strings.fontSmall
            1.0f -> strings.fontDefault
            1.25f -> strings.fontLarge
            1.5f -> strings.fontExtraLarge
            1.75f -> strings.fontHuge
            else -> "${(scale * 100).toInt()}%"
        }
    }

    fun getFontScale(): Float = prefs.getFloat(KEY_SCALE, DEFAULT_SCALE)

    fun setFontScale(scale: Float) {
        prefs.edit().putFloat(KEY_SCALE, scale).apply()
    }
}
