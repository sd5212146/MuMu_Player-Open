package com.example.mumuplayer.data.lyrics

import android.content.Context

/**
 * 管理歌词获取源的启用/禁用状态
 * 固定搜索顺序: 网易云音乐, QQ音乐, LRCLIB, 酷我音乐, 酷狗音乐
 */
class SourceOrderManager(context: Context) {
    private val prefs = context.getSharedPreferences("source_order", Context.MODE_PRIVATE)

    companion object {
        // 固定搜索顺序（不可修改）
        val DEFAULT_ORDER = listOf("网易云音乐", "QQ音乐", "LRCLIB", "酷我音乐", "酷狗音乐", "咪咕音乐")
    }

    /** 获取启用的来源列表（按固定顺序返回） */
    fun getEnabledSources(): List<String> {
        migrateLegacyDefaultIfNeeded()
        val disabled = getDisabledSet()
        return DEFAULT_ORDER.filter { it !in disabled }
    }

    /** 判断某个源是否启用 */
    fun isEnabled(source: String): Boolean {
        return source !in getDisabledSet()
    }

    /** 设置某个源的启用/禁用状态 */
    fun setEnabled(source: String, enabled: Boolean) {
        val disabled = getDisabledSet().toMutableSet()
        if (enabled) {
            disabled.remove(source)
        } else {
            // 至少保留一个源，不允许全关
            val remaining = DEFAULT_ORDER.filter { it != source && it !in disabled }
            if (remaining.isEmpty()) return
            disabled.add(source)
        }
        prefs.edit().putStringSet("disabled_sources", disabled).apply()
    }

    private fun getDisabledSet(): Set<String> {
        if (!prefs.contains("disabled_sources")) {
            // 首次使用：默认全部启用（各源接口已修正，且会自动按匹配度重试）
            prefs.edit().putStringSet("disabled_sources", emptySet()).apply()
            return emptySet()
        }
        return prefs.getStringSet("disabled_sources", emptySet()) ?: emptySet()
    }

    /**
     * 旧版本首次使用默认关闭了酷我/酷狗/咪咕；接口修正后做一次性迁移，
     * 若禁用集合恰好等于旧默认值（说明用户没自定义过），则恢复为全部启用。
     */
    private fun migrateLegacyDefaultIfNeeded() {
        if (prefs.getBoolean("migrated_all_sources_v2", false)) return
        val legacyDefault = setOf("酷我音乐", "酷狗音乐", "咪咕音乐")
        val disabled = prefs.getStringSet("disabled_sources", null)
        if (disabled != null && disabled == legacyDefault) {
            prefs.edit().putStringSet("disabled_sources", emptySet()).apply()
        }
        prefs.edit().putBoolean("migrated_all_sources_v2", true).apply()
    }
}
