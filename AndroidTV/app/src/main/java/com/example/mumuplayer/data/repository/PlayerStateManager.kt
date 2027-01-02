package com.example.mumuplayer.data.repository

import android.content.Context
import com.example.mumuplayer.data.model.PlayMode
import com.example.mumuplayer.data.model.Song

class PlayerStateManager(context: Context) {

    private val prefs = context.getSharedPreferences("player_state", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_LOCK_SCREEN = "lock_screen_enabled"
        private const val KEY_SHOW_LOCK_BUTTON = "show_lock_button"
        private const val KEY_SHOW_NOTIFICATION = "show_notification"
        private const val KEY_PAUSE_ON_VOLUME_ZERO = "pause_on_volume_zero"
        private const val KEY_AUTO_PLAY = "auto_play_on_startup"
        private const val KEY_GAMEPAD_ENABLED = "gamepad_enabled"
        private const val KEY_PREVIOUS_DOUBLE_TAP = "previous_double_tap_enabled"
        private const val KEY_PORTRAIT_MODE = "portrait_mode"
        private const val KEY_AUTO_ROTATE = "auto_rotate"
        private const val KEY_SIMPLIFIED_DISPLAY = "simplified_display"
        private const val KEY_SKIP_SHORT_LONG_SONGS = "skip_short_long_songs"
        private const val KEY_SCAN_VIDEO = "scan_video"
        private const val KEY_COMPACT_BUTTON_BAR = "compact_button_bar"
        private const val KEY_AVOID_NAV_BAR = "avoid_nav_bar"
        private const val KEY_LOW_PERFORMANCE_MODE = "low_performance_mode"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on_playback"
        private const val KEY_LANGUAGE = "app_language"

        /** 外屏小组件歌词切换动画状态：不同布局各存一份，
         *  同一设备可能同时放置多个外屏小组件，共用状态会导致切换动画被吞掉 */
        const val WIDGET_LYRICS_CURRENT = "widget_flex_lyrics"
        const val WIDGET_LYRICS_NEXT = "widget_flex_lyrics_next"
        const val WIDGET_LYRICS_LOCK = "widget_flex2_lyrics"
    }

    fun isLockScreenEnabled(): Boolean = prefs.getBoolean(KEY_LOCK_SCREEN, false)

    fun setLockScreenEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCK_SCREEN, enabled).apply()
    }

    /** 全屏模式下是否显示锁屏按钮，默认关闭 */
    fun isShowLockButton(): Boolean = prefs.getBoolean(KEY_SHOW_LOCK_BUTTON, false)

    fun setShowLockButton(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_LOCK_BUTTON, show).apply()
    }

    /** 通知栏控件是否开启，默认关闭 */
    fun isNotificationEnabled(): Boolean = prefs.getBoolean(KEY_SHOW_NOTIFICATION, false)

    fun setNotificationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_NOTIFICATION, enabled).apply()
    }

    /** 音量降到0时暂停播放，默认关闭 */
    fun isPauseOnVolumeZero(): Boolean = prefs.getBoolean(KEY_PAUSE_ON_VOLUME_ZERO, false)

    fun setPauseOnVolumeZero(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PAUSE_ON_VOLUME_ZERO, enabled).apply()
    }

    /** 启动后自动播放，默认关闭 */
    fun isAutoPlayEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_PLAY, false)

    fun setAutoPlayEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_PLAY, enabled).apply()
    }

    /** 游戏手柄按键控制，默认开启（按键方案对齐 H700 系列） */
    fun isGamepadEnabled(): Boolean = prefs.getBoolean(KEY_GAMEPAD_ENABLED, true)

    fun setGamepadEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_GAMEPAD_ENABLED, enabled).apply()
    }

    /** 上一曲双击确认：开启后需双击上一曲才切歌（单击从头播放），关闭后单击直接切歌，默认关闭 */
    fun isPreviousDoubleTapEnabled(): Boolean = prefs.getBoolean(KEY_PREVIOUS_DOUBLE_TAP, false)

    fun setPreviousDoubleTapEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PREVIOUS_DOUBLE_TAP, enabled).apply()
    }

    /** 播放器竖屏模式，默认关闭（横屏排布）*/
    fun isPortraitMode(): Boolean = prefs.getBoolean(KEY_PORTRAIT_MODE, false)

    fun setPortraitMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PORTRAIT_MODE, enabled).apply()
    }

    /** 自动识别屏幕方向切换布局，默认开启 */
    fun isAutoRotate(): Boolean = prefs.getBoolean(KEY_AUTO_ROTATE, true)

    fun setAutoRotate(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_ROTATE, enabled).apply()
    }

    /** 简化显示模式，默认关闭 */
    fun isSimplifiedDisplay(): Boolean = prefs.getBoolean(KEY_SIMPLIFIED_DISPLAY, false)

    fun setSimplifiedDisplay(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SIMPLIFIED_DISPLAY, enabled).apply()
    }

    /** 跳过异常时长歌曲（<15s 或 >12min），默认关闭（与“扫描视频”互斥，后者默认开） */
    fun isSkipShortLongSongs(): Boolean = prefs.getBoolean(KEY_SKIP_SHORT_LONG_SONGS, false)

    fun setSkipShortLongSongs(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SKIP_SHORT_LONG_SONGS, enabled).apply()
    }

    /** 扫描视频文件（「听视频」），默认开启；与“跳过异常时长”互斥 */
    fun isScanVideo(): Boolean = prefs.getBoolean(KEY_SCAN_VIDEO, true)

    fun setScanVideo(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SCAN_VIDEO, enabled).apply()
    }

    /** 竖屏精简控制栏（打开后隐藏倍速和全屏图标），默认开启 */
    fun isCompactButtonBar(): Boolean = prefs.getBoolean(KEY_COMPACT_BUTTON_BAR, true)

    fun setCompactButtonBar(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_COMPACT_BUTTON_BAR, enabled).apply()
    }

    /** 避让系统导航栏（底部三键导航），默认关闭 */
    fun isAvoidNavBar(): Boolean = prefs.getBoolean(KEY_AVOID_NAV_BAR, false)

    fun setAvoidNavBar(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AVOID_NAV_BAR, enabled).apply()
    }

    /** 播放时保持屏幕常亮（Z Flip5 外屏等场景可避免 30 秒自动息屏），默认关闭 */
    fun isKeepScreenOnEnabled(): Boolean = prefs.getBoolean(KEY_KEEP_SCREEN_ON, false)

    fun setKeepScreenOnEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_KEEP_SCREEN_ON, enabled).apply()
    }

    /** 低性能设备省电模式：加大通知刷新间隔、降低日志级别，默认关闭 */
    fun isLowPerformanceMode(): Boolean = prefs.getBoolean(KEY_LOW_PERFORMANCE_MODE, false)

    fun setLowPerformanceMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOW_PERFORMANCE_MODE, enabled).apply()
    }

    /** 低性能模式下通知刷新间隔（ms），普通模式 3s，省电模式 10s */
    fun getNotificationRefreshInterval(): Long = if (isLowPerformanceMode()) 10000L else 3000L

    /** 低性能模式下前台切换执行冷却（ms），普通模式 1.5s，省电模式 3s */
    fun getToggleExecutionCooldown(): Long = if (isLowPerformanceMode()) 3000L else 1500L

    /** 应用语言代码（zh/en/ja），默认 zh */
    fun getLanguage(): String = prefs.getString(KEY_LANGUAGE, "zh") ?: "zh"

    fun setLanguage(lang: String) {
        prefs.edit().putString(KEY_LANGUAGE, lang).apply()
    }

    fun saveState(playlist: List<Song>, index: Int, playMode: PlayMode, position: Long) {
        prefs.edit()
            .putString("playlist_ids", playlist.joinToString(",") { it.id.toString() })
            .putInt("current_index", index)
            .putString("play_mode", playMode.name)
            .putLong("current_position", position)
            .apply()
    }

    fun loadPlaylistIds(): List<Long> {
        val ids = prefs.getString("playlist_ids", "") ?: ""
        return if (ids.isNotEmpty()) ids.split(",").mapNotNull { it.toLongOrNull() } else emptyList()
    }

    fun getCurrentIndex(): Int = prefs.getInt("current_index", 0)

    fun getPlayMode(): PlayMode {
        val name = prefs.getString("play_mode", PlayMode.REPEAT_FOLDER.name) ?: PlayMode.REPEAT_FOLDER.name
        return try { PlayMode.valueOf(name) } catch (_: Exception) { PlayMode.REPEAT_FOLDER }
    }

    fun getPosition(): Long = prefs.getLong("current_position", 0L)

    fun hasSavedState(): Boolean = prefs.contains("playlist_ids") &&
            prefs.getString("playlist_ids", "")?.isNotEmpty() == true

    fun clear() {
        prefs.edit().clear().apply()
    }

    /** 只保存当前播放索引和位置（不覆盖歌单和模式）。用于服务销毁时的快速保存 */
    fun savePosition(index: Int, position: Long) {
        prefs.edit()
            .putInt("current_index", index)
            .putLong("current_position", position)
            .apply()
    }

    /** 只保存播放模式（不覆盖其他状态）。用于通知栏切换播放模式 */
    fun savePlayMode(playMode: PlayMode) {
        prefs.edit()
            .putString("play_mode", playMode.name)
            .apply()
    }

    // ─── 睡眠定时器 ───

    /** 保存定时器到期时间戳（0 表示未启用） */
    fun saveSleepTimer(endAt: Long) {
        prefs.edit().putLong("sleep_timer_end_at", endAt).apply()
    }

    /** 获取定时器到期时间戳 */
    fun getSleepTimerEndAt(): Long = prefs.getLong("sleep_timer_end_at", 0L)

    // ─── 小插件数据 ───

    /** 保存当前歌曲信息供小插件读取 */
    fun saveWidgetSongInfo(title: String, artist: String, songId: Long) {
        prefs.edit()
            .putString("widget_title", title)
            .putString("widget_artist", artist)
            .putLong("widget_song_id", songId)
            .apply()
    }

    /** 保存播放状态供小插件读取 */
    fun saveWidgetPlayingState(isPlaying: Boolean) {
        prefs.edit().putBoolean("widget_is_playing", isPlaying).apply()
    }

    /** 保存当前歌词行供小插件读取 */
    fun saveWidgetLyrics(lyrics: String) {
        prefs.edit().putString("widget_lyrics", lyrics).apply()
    }

    /** 保存下一句歌词供双行歌词小插件读取 */
    fun saveWidgetLyricsNext(lyrics: String) {
        prefs.edit().putString("widget_lyrics_next", lyrics).apply()
    }

    /** 保存完整歌词数据（JSON 格式）供小插件根据进度显示当前行 */
    fun saveWidgetLyricsData(linesJson: String) {
        prefs.edit().putString("widget_lyrics_data", linesJson).apply()
    }

    fun getWidgetLyricsData(): String? = prefs.getString("widget_lyrics_data", null)

    // ─── 外屏小组件歌词切换状态（ViewFlipper 交替子视图） ───

    /** 当前显示的子视图下标（0/1），默认 1 使首次显示落在初始子视图 0 上，不播切换动画 */
    fun getWidgetLyricsFlip(key: String): Int = prefs.getInt("${key}_flip", 1)

    fun saveWidgetLyricsFlip(key: String, child: Int) {
        prefs.edit().putInt("${key}_flip", child).apply()
    }

    /** 上一次真正显示的歌词文本，用于判断是否发生了换行 */
    fun getWidgetLyricsShown(key: String): String = prefs.getString("${key}_shown", "") ?: ""

    fun saveWidgetLyricsShown(key: String, text: String) {
        prefs.edit().putString("${key}_shown", text).apply()
    }

    /** 切歌/清空歌词时复位：让下一句从初始子视图开始，避免状态与宿主实际显示错位 */
    fun resetWidgetLyricsFlip() {
        val editor = prefs.edit()
        for (key in listOf(WIDGET_LYRICS_CURRENT, WIDGET_LYRICS_NEXT, WIDGET_LYRICS_LOCK)) {
            editor.putInt("${key}_flip", 1)
            editor.putString("${key}_shown", "")
        }
        editor.apply()
    }

    fun getWidgetTitle(): String = prefs.getString("widget_title", "") ?: ""
    fun getWidgetArtist(): String = prefs.getString("widget_artist", "") ?: ""
    fun getWidgetSongId(): Long = prefs.getLong("widget_song_id", -1L)
    fun isWidgetPlaying(): Boolean = prefs.getBoolean("widget_is_playing", false)
    fun getWidgetLyrics(): String = prefs.getString("widget_lyrics", "") ?: ""
    fun getWidgetLyricsNext(): String = prefs.getString("widget_lyrics_next", "") ?: ""
    fun getWidgetArtworkUri(): String? = prefs.getString("widget_artwork_uri", null)

    /** 保存播放进度供小插件进度条使用
     *  时长无效（0/负数，播放器未加载或空闲释放后误刷新）时不覆盖旧值，
     *  保持小组件进度条/时间在暂停、空闲时仍显示最后一次有效进度 */
    fun saveWidgetProgress(position: Long, duration: Long) {
        if (duration <= 0L) return
        prefs.edit()
            .putLong("widget_position", position)
            .putLong("widget_duration", duration)
            .apply()
    }

    fun getWidgetPosition(): Long = prefs.getLong("widget_position", 0L)
    fun getWidgetDuration(): Long = prefs.getLong("widget_duration", 0L)

    /** 保存封面 URI 供小插件读取 */
    fun saveWidgetArtworkUri(uri: String?) {
        prefs.edit().putString("widget_artwork_uri", uri).apply()
    }

    /** 保存当前歌曲索引和播放列表大小供小插件计数器使用 */
    fun saveWidgetCounter(currentIndex: Int, playlistSize: Int) {
        prefs.edit()
            .putInt("widget_current_index", currentIndex)
            .putInt("widget_playlist_size", playlistSize)
            .apply()
    }

    fun getWidgetCurrentIndex(): Int = prefs.getInt("widget_current_index", 0)
    fun getWidgetPlaylistSize(): Int = prefs.getInt("widget_playlist_size", 0)
}
