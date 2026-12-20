package com.example.mumuplayer.data.localization

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import java.util.Locale

/**
 * 应用语言切换工具类
 * 通过 ContextWrapper 包装 Context 来实现运行时 Locale 切换
 */
object LocaleHelper {

    /**
     * 根据语言代码创建包装后的 Context
     */
    fun wrapContext(context: Context, langCode: String): Context {
        val locale = when (langCode) {
            "en" -> Locale.ENGLISH
            "ja" -> Locale.JAPANESE
            "zh-TW" -> Locale.TRADITIONAL_CHINESE
            "ko" -> Locale.KOREAN
            "fr" -> Locale.FRENCH
            "de" -> Locale.GERMAN
            "ru" -> Locale.forLanguageTag("ru")
            "it" -> Locale.ITALIAN
            else -> Locale.CHINESE
        }

        Locale.setDefault(locale)

        val config = context.resources.configuration
        config.setLocale(locale)

        return context.createConfigurationContext(config)
    }

    /**
     * 在 Activity 的 base context 上应用 Locale（在 super.onCreate 之前调用）
     */
    fun applyLocale(activity: Activity, langCode: String) {
        val context = wrapContext(activity, langCode)
        // 通过反射替换 Activity 内部的 mBase 字段，实现 Locale 切换
        try {
            val field = ContextWrapper::class.java.getDeclaredField("mBase")
            field.isAccessible = true
            field.set(activity, context)
        } catch (_: Exception) {
            // 反射失败时静默处理
        }
    }
}
