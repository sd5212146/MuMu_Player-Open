package com.example.mumuplayer.player

import com.example.mumuplayer.data.LogManager

import android.app.Notification
import android.app.PendingIntent
import android.widget.RemoteViews
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import androidx.media3.common.Player
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.mumuplayer.MainActivity
import com.example.mumuplayer.R
import com.example.mumuplayer.MuMuPlayerApplication
import com.example.mumuplayer.data.repository.PlayerStateManager
import com.example.mumuplayer.data.repository.FavoritesManager
import com.example.mumuplayer.data.model.PlayMode
import com.example.mumuplayer.ui.viewmodel.PlayerViewModel

class MusicService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    // 上一曲双击检测
    private var lastPreviousPressTime = 0L
    private val PREVIOUS_DOUBLE_TAP_TIMEOUT = 800L

    // 缓存上次的封面 Bitmap 和歌曲标识，避免每 3 秒重读磁盘
    private var cachedTitle: String = ""
    private var cachedArtist: String = ""
    private var cachedArtwork: android.graphics.Bitmap? = null
    // 标记当前歌曲是否已确认无封面（失败后不再每秒重试，等切歌再重新尝试）
    private var artworkFailedForCurrentSong: Boolean = false

    private val progressHandler = Handler(Looper.getMainLooper())
    private val progressUpdater = object : Runnable {
        override fun run() {
            val session = mediaSession ?: return
            // 优先解析实时单例：ExoPlayer 被空闲释放后重建时，session.player 可能仍指向旧的
            // 僵尸实例（isPlaying 恒 false / currentPosition 恒 0），导致小插件进度冻结在 0:00。
            val player = if (PlayerController.hasPlayer()) PlayerController.getInstance(this@MusicService) else session.player
            if (!player.isPlaying) {
                // 暂停时不继续轮询，由 onIsPlayingChanged 恢复时重新启动
                return
            }

            val metadata = player.mediaMetadata
            val title = metadata.title?.toString() ?: "MuMu Player"
            val artist = metadata.artist?.toString() ?: ""

            // 仅在歌曲变化时重读封面（省去磁盘 I/O）
            if (title != cachedTitle || artist != cachedArtist) {
                cachedTitle = title
                cachedArtist = artist
                artworkFailedForCurrentSong = false
                cachedArtwork = loadArtwork(player)
                if (cachedArtwork == null) {
                    artworkFailedForCurrentSong = true
                    LogManager.w("AlbumArt", "loadArtwork 首次失败，标记当前歌曲无封面，切歌后重试")
                }
            } else if (cachedArtwork == null && !artworkFailedForCurrentSong) {
                // 封面可能尚未异步更新完成，仅首次额外尝试一次（失败后不再重试）
                cachedArtwork = loadArtwork(player)
                if (cachedArtwork == null) {
                    artworkFailedForCurrentSong = true
                }
            }

            val notification = createNotification(title, artist, session)
            startForeground(1, notification)

            // 更新小插件进度和当前歌词行
            val stateMgr = PlayerStateManager(this@MusicService)
            var nextRefreshDelay = stateMgr.getNotificationRefreshInterval()
            // 距下一句歌词切换的剩余时间，用于把下一次刷新对齐到换行时刻（-1 表示无下一句）
            var nextLineDelay = -1L
            try {
                val pos = player.currentPosition.coerceAtLeast(0L)
                val dur = player.duration.coerceAtLeast(0L)
                stateMgr.saveWidgetProgress(pos, dur)
                stateMgr.saveWidgetPlayingState(player.isPlaying)
                stateMgr.saveWidgetCounter(player.currentMediaItemIndex, player.mediaItemCount)
                // 根据播放进度找到当前歌词行和下一句（双行歌词小插件用）
                val lyricsJson = stateMgr.getWidgetLyricsData()
                if (lyricsJson != null && lyricsJson.isNotEmpty()) {
                    try {
                        val arr = org.json.JSONArray(lyricsJson)
                        var currentIndex = -1
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            val time = obj.getLong("time")
                            if (pos >= time) {
                                currentIndex = i
                            } else break
                        }
                        if (currentIndex >= 0) {
                            stateMgr.saveWidgetLyrics(arr.getJSONObject(currentIndex).getString("text"))
                            // 下一句：已到末句时置空，避免残留
                            val nextLine = if (currentIndex + 1 < arr.length()) {
                                arr.getJSONObject(currentIndex + 1).getString("text")
                            } else ""
                            stateMgr.saveWidgetLyricsNext(nextLine)
                            if (currentIndex + 1 < arr.length()) {
                                nextLineDelay = arr.getJSONObject(currentIndex + 1).getLong("time") - pos
                            }
                        } else {
                            // 前奏（未到第一句）：当前句留空，下一句显示首句
                            stateMgr.saveWidgetLyrics("")
                            stateMgr.saveWidgetLyricsNext(arr.getJSONObject(0).getString("text"))
                            nextLineDelay = arr.getJSONObject(0).getLong("time") - pos
                        }
                    } catch (_: Exception) {}
                }
                MusicWidgetCompactProvider.updateAllWidgets(this@MusicService)
                MusicWidgetFullProvider.updateAllWidgets(this@MusicService)
                MusicWidgetFlexProvider.updateAllWidgets(this@MusicService)
                MusicWidgetFlex2Provider.updateAllWidgets(this@MusicService)

                // 低性能模式下拉长刷新间隔（10s），普通模式 3s
                val interval = stateMgr.getNotificationRefreshInterval()
                // 普通模式把刷新对齐到下一句切换时刻，避免歌词最多滞后一整轮刷新而显得卡顿
                nextRefreshDelay = if (interval <= 3000L && nextLineDelay in 1 until interval) {
                    (nextLineDelay + 120L).coerceAtLeast(300L)
                } else {
                    interval
                }
            } catch (_: Exception) {}

            progressHandler.postDelayed(this, nextRefreshDelay)
        }
    }

    // 监听播放/暂停状态变化以管理前台服务和轮询
    private var playbackListener: Player.Listener? = null

    /** 封面兜底缓存：按 mediaId 缓存内嵌提取结果，每首歌最多提取一次 */
    private var artworkFallbackMediaId: String? = null
    private var artworkFallbackBitmap: android.graphics.Bitmap? = null

    /**
     * 读取当前播放歌曲封面。
     * 1. 优先读 mediaMetadata.artworkUri（PlayerViewModel 异步解析后回填）
     * 2. 兜底：直接从当前播放文件提取内嵌封面
     *    切歌瞬间 artworkUri 尚未就绪（异步解析中），若只依赖它，小组件/通知栏封面会滞后或不更新；
     *    直接从文件提取并按 mediaId 缓存，保证切歌后每次刷新都能拿到新封面
     */
    private fun loadArtwork(player: androidx.media3.common.Player): android.graphics.Bitmap? {
        try {
            val artworkUri = player.mediaMetadata.artworkUri
            if (artworkUri != null) {
                // 先读取图片尺寸（不分配像素），避免超大图片 OOM
                val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                contentResolver.openInputStream(artworkUri)?.use {
                    android.graphics.BitmapFactory.decodeStream(it, null, opts)
                }
                if (opts.outWidth > 0 && opts.outHeight > 0) {
                    // 记录大图尺寸
                    if (opts.outWidth > 1024 || opts.outHeight > 1024) {
                        LogManager.w("AlbumArt", "loadArtwork 大图: ${opts.outWidth}x${opts.outHeight}, uri=$artworkUri")
                    }
                    // 通知栏封面不需要太高分辨率，降采样到 512px 以内
                    opts.inSampleSize = 1
                    while (opts.outWidth / opts.inSampleSize > 512 || opts.outHeight / opts.inSampleSize > 512) {
                        opts.inSampleSize *= 2
                    }
                    if (opts.inSampleSize > 1) {
                        LogManager.i("AlbumArt", "loadArtwork 降采样: inSampleSize=${opts.inSampleSize}, 最终尺寸=${opts.outWidth / opts.inSampleSize}x${opts.outHeight / opts.inSampleSize}")
                    }
                    opts.inJustDecodeBounds = false
                    // 重新打开流进行实际解码
                    contentResolver.openInputStream(artworkUri)?.use {
                        val decoded = android.graphics.BitmapFactory.decodeStream(it, null, opts)
                        if (decoded != null) return decoded
                    }
                }
            }
        } catch (_: Throwable) {
            LogManager.w("AlbumArt", "loadArtwork 解码异常(OOM/Error)，已兜住")
        }
        // 兜底：从当前播放文件提取内嵌封面
        return loadEmbeddedArtworkFallback(player)
    }

    /** 从当前播放文件提取内嵌封面（按 mediaId 缓存，每首歌最多提取一次） */
    private fun loadEmbeddedArtworkFallback(player: androidx.media3.common.Player): android.graphics.Bitmap? {
        val item = player.currentMediaItem ?: return null
        val mediaId = item.mediaId
        // 同一首歌：直接用缓存（包括“确认无封面”的 null 结果）
        if (mediaId == artworkFallbackMediaId) return artworkFallbackBitmap
        artworkFallbackMediaId = mediaId
        artworkFallbackBitmap = null
        val uri = item.localConfiguration?.uri ?: return null
        var mmr: android.media.MediaMetadataRetriever? = null
        try {
            mmr = android.media.MediaMetadataRetriever()
            if (uri.scheme == "file") {
                mmr.setDataSource(uri.path)
            } else {
                mmr.setDataSource(this, uri)
            }
            val bytes = mmr.embeddedPicture ?: return null
            val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
            opts.inSampleSize = 1
            while (opts.outWidth / opts.inSampleSize > 512 || opts.outHeight / opts.inSampleSize > 512) {
                opts.inSampleSize *= 2
            }
            opts.inJustDecodeBounds = false
            val bitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            if (bitmap != null) {
                LogManager.i("AlbumArt", "内嵌封面兜底提取成功: mediaId=$mediaId, ${bitmap.width}x${bitmap.height}")
                artworkFallbackBitmap = bitmap
            }
            return bitmap
        } catch (t: Throwable) {
            LogManager.w("AlbumArt", "内嵌封面兜底提取异常: ${t.message}")
            return null
        } finally {
            try { mmr?.release() } catch (_: Exception) {}
        }
    }

    private var screenOnReceiver: BroadcastReceiver? = null

    // 跟踪 startForeground() 是否已被当前服务实例调用，防止 ForegroundServiceDidNotStartInTimeException
    private var foregroundStarted = false

    // 防抖机制：避免播放状态快速切换导致前台/后台频繁切换
    private var lastForegroundToggleTime = 0L
    private val FOREGROUND_TOGGLE_DEBOUNCE_MS = 500L  // 500ms 防抖间隔
    private var pendingForegroundState: Boolean? = null
    // 执行冷却：前台切换实际执行后，在此期间忽略所有新切换请求
    // 解决低性能设备 BUFFERING↔READY 快速循环导致前台反复切换的问题
    private var lastToggleExecutedTime = 0L
    // 执行冷却时长由低性能模式决定：普通 1.5s，低性能 3s
    private fun getToggleCooldown(): Long = PlayerStateManager(this@MusicService).getToggleExecutionCooldown()
    // 持续暂停检测：播放暂停后延迟退出前台，避免 BUFFERING↔READY 循环触发反复切换
    private var pendingExitForegroundRunnable: Runnable? = null
    private val EXIT_FOREGROUND_DELAY_MS = 5000L  // 5秒后确认真的暂停了才退出前台
    
    private fun cancelPendingExitForeground() {
        pendingExitForegroundRunnable?.let { foregroundToggleHandler.removeCallbacks(it) }
        pendingExitForegroundRunnable = null
    }
    
    private fun scheduleExitForeground() {
        cancelPendingExitForeground()
        pendingExitForegroundRunnable = Runnable {
            val player = mediaSession?.player ?: return@Runnable
            if (!player.isPlaying) {
                LogManager.i("MusicService", "[scheduleExitForeground] 5秒内未恢复播放，退出前台")
                exitForeground()
            } else {
                LogManager.d("MusicService", "[scheduleExitForeground] 播放已恢复，取消退出")
            }
        }
        foregroundToggleHandler.postDelayed(pendingExitForegroundRunnable!!, EXIT_FOREGROUND_DELAY_MS)
    }
    private val foregroundToggleHandler = Handler(Looper.getMainLooper())
    private val foregroundToggleRunnable = Runnable {
        pendingForegroundState?.let { _ ->
            pendingForegroundState = null
            val player = mediaSession?.player ?: return@Runnable
            // 执行冷却检查
            val now = System.currentTimeMillis()
            if (now - lastToggleExecutedTime < getToggleCooldown()) {
                LogManager.d("MusicService", "[foregroundToggle] 执行冷却中，跳过（实际状态: isPlaying=${player.isPlaying}）")
                return@Runnable
            }
            // 重新校验播放器实际状态，不依赖过期的 pending 值
            val shouldEnterForeground = player.isPlaying
            if (shouldEnterForeground) {
                doEnterForeground()
            } else {
                doExitForeground()
            }
        }
    }

    // 空闲超时：暂停后自动释放播放器资源
    private var idleHandler: Handler? = null
    private val idleTimeoutMs = 1800000L
    private val idleRunnable = Runnable {
        // 双重校验：播放器还在播放则跳过释放（防止旧 Service 实例残留的 idleRunnable 误释放当前播放器）
        if (PlayerController.hasPlayer() && PlayerController.getInstance(this@MusicService).isPlaying) {
            LogManager.i("MusicService", "[idleRunnable] 播放器正在播放，跳过释放")
            return@Runnable
        }
        LogManager.i("MusicService", "[idleRunnable] 空闲 $idleTimeoutMs ms，释放播放器资源")
        // 允许下次播放时重新创建服务
        PlayerViewModel.resetServiceStarted()
        try {
            playbackListener?.let { PlayerController.getInstance(this).removeListener(it) }
        } catch (_: Exception) {}
        playbackListener = null
        PlayerController.release()
        mediaSession?.release()
        mediaSession = null
        LogManager.i("MusicService", "[idleRunnable] 释放完成，stopForeground + stopSelf")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun enterForeground() {
        val now = System.currentTimeMillis()

        // 执行冷却：前台切换实际执行后忽略所有新切换请求
        if (now - lastToggleExecutedTime < getToggleCooldown()) {
            LogManager.d("MusicService", "[enterForeground] 执行冷却中，跳过")
            return
        }

        val timeSinceLastToggle = now - lastForegroundToggleTime

        // 防抖：如果距离上次切换不到 500ms，延迟执行
        if (timeSinceLastToggle < FOREGROUND_TOGGLE_DEBOUNCE_MS) {
            LogManager.d("MusicService", "[enterForeground] 防抖拦截，${FOREGROUND_TOGGLE_DEBOUNCE_MS - timeSinceLastToggle}ms 后重试")
            pendingForegroundState = true
            foregroundToggleHandler.removeCallbacks(foregroundToggleRunnable)
            foregroundToggleHandler.postDelayed(foregroundToggleRunnable, FOREGROUND_TOGGLE_DEBOUNCE_MS - timeSinceLastToggle)
            return
        }

        doEnterForeground()
    }

    private fun doEnterForeground() {
        val t0 = System.currentTimeMillis()
        // 无论是否走下面的冷却跳过分支，都必须先确保进度轮询处于运行状态：
        // progressUpdater 读到一次 isPlaying=false（缓冲区瞬时抖动即会）就会自行终止，
        // 只能靠本方法恢复。若被下面的冷却 return 拦掉而不重启轮询，小插件的播放态会永久
        // 停在“暂停”、进度停在 0:00，只有强杀重启才恢复（BUG：外屏插件与播放页不同步 / 进度恒为 0）。
        // removeCallbacks+post 天然去重，重复调用安全。
        progressHandler.removeCallbacks(progressUpdater)
        progressHandler.post(progressUpdater)

        // 如果已在前台且最近刚刷新过，跳过后续通知刷新（避免 BUFFERING↔READY 循环重复执行）
        if (foregroundStarted && (t0 - lastToggleExecutedTime) < 2000L) {
            LogManager.d("MusicService", "[doEnterForeground] 已在前台且刚刷新，跳过通知刷新（已重启进度轮询）")
            return
        }
        LogManager.i("MusicService", "[enterForeground] 进入前台")
        lastForegroundToggleTime = t0
        lastToggleExecutedTime = t0
        // 取消空闲超时（用户恢复播放）
        idleHandler?.removeCallbacks(idleRunnable)

        refreshNotification()

        // 播放时注册屏幕点亮广播（暂停时已注销）
        registerScreenOnReceiver()

        LogManager.i("MusicService", "[enterForeground] 完成, 耗时=${System.currentTimeMillis()-t0}ms")
    }

    private fun exitForeground() {
        val now = System.currentTimeMillis()

        // 执行冷却：前台切换实际执行后忽略所有新切换请求
        if (now - lastToggleExecutedTime < getToggleCooldown()) {
            LogManager.d("MusicService", "[exitForeground] 执行冷却中，跳过")
            return
        }

        val timeSinceLastToggle = now - lastForegroundToggleTime

        // 防抖：如果距离上次切换不到 500ms，延迟执行
        if (timeSinceLastToggle < FOREGROUND_TOGGLE_DEBOUNCE_MS) {
            LogManager.d("MusicService", "[exitForeground] 防抖拦截，${FOREGROUND_TOGGLE_DEBOUNCE_MS - timeSinceLastToggle}ms 后重试")
            pendingForegroundState = false
            foregroundToggleHandler.removeCallbacks(foregroundToggleRunnable)
            foregroundToggleHandler.postDelayed(foregroundToggleRunnable, FOREGROUND_TOGGLE_DEBOUNCE_MS - timeSinceLastToggle)
            return
        }

        doExitForeground()
    }

    private fun doExitForeground() {
        val t0 = System.currentTimeMillis()
        LogManager.i("MusicService", "[exitForeground] 退出前台（保留通知）")
        lastForegroundToggleTime = t0
        lastToggleExecutedTime = t0
        progressHandler.removeCallbacks(progressUpdater)
        // 暂停时不移除通知，更新为暂停状态，让用户仍可通过通知栏控制
        refreshNotification()

        // 暂停时注销屏幕点亮广播，减少不必要的系统唤醒
        unregisterScreenOnReceiver()

        // 启动空闲超时：暂停 30 秒后自动释放播放器
        idleHandler = Handler(Looper.getMainLooper())
        idleHandler?.removeCallbacks(idleRunnable)
        idleHandler?.postDelayed(idleRunnable, idleTimeoutMs)
        LogManager.i("MusicService", "[exitForeground] 完成, idleRunnable 已排队 $idleTimeoutMs ms, 耗时=${System.currentTimeMillis()-t0}ms")
    }

    /** 注册屏幕点亮广播（仅在播放时调用） */
    private fun registerScreenOnReceiver() {
        if (screenOnReceiver != null) return  // 已注册
        screenOnReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_SCREEN_ON) {
                    val player = PlayerController.getInstance(this@MusicService)
                    if (player.isPlaying && player.mediaItemCount > 0) {
                        if (PlayerStateManager(this@MusicService).isLockScreenEnabled()) {
                            startActivity(LockScreenControlActivity.createIntent(this@MusicService))
                        }
                    }
                }
            }
        }
        registerReceiver(screenOnReceiver, IntentFilter(Intent.ACTION_SCREEN_ON))
        LogManager.i("MusicService", "[registerScreenOnReceiver] 已注册")
    }

    /** 注销屏幕点亮广播（暂停时调用，减少系统唤醒） */
    private fun unregisterScreenOnReceiver() {
        screenOnReceiver?.let {
            try {
                unregisterReceiver(it)
            } catch (_: Exception) {}
            screenOnReceiver = null
            LogManager.i("MusicService", "[unregisterScreenOnReceiver] 已注销")
        }
    }

    override fun onCreate() {
        super.onCreate()
        LogManager.i("MusicService", "[onCreate] 服务创建")

        val player = PlayerController.getInstance(this)

        mediaSession = MediaSession.Builder(this, player)
            .setCallback(object : MediaSession.Callback {
                override fun onMediaButtonEvent(
                    session: MediaSession,
                    controllerInfo: MediaSession.ControllerInfo,
                    intent: Intent
                ): Boolean {
                    val keyEvent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT) as? KeyEvent
                    }
                    if (keyEvent != null) {
                        // 优先处理线控耳机按钮（单击暂停/播放, 双击下一首, 三击上一首）
                        // 线控耳机的上一曲直接执行，不需要双击检测
                        val headsetHandled = GamepadHelper.handleHeadsetButton(
                            keyEvent,
                            onPlayPause = {
                                if (player.isPlaying) player.pause() else player.play()
                            },
                            onNext = { player.seekToNextMediaItem() },
                            onPrevious = { player.seekToPreviousMediaItem() }
                        )
                        if (headsetHandled) return true

                        // 游戏手柄按键：L1 单击/双击行为由上一曲双击开关决定
                        val handled = GamepadHelper.handleLRKeyEvent(
                            keyEvent,
                            onPrevious = {
                                val prevIndex = player.currentMediaItemIndex
                                player.seekToPreviousMediaItem()
                                // 索引没变 → 已到列表开头，手动循环到最后一首
                                if (player.currentMediaItemIndex == prevIndex && player.mediaItemCount > 0) {
                                    player.seekToDefaultPosition(player.mediaItemCount - 1)
                                }
                            },
                            onNext = { player.seekToNextMediaItem() },
                            onPlayPause = {
                                if (player.isPlaying) player.pause() else player.play()
                            },
                            singleTapPrevious = !PlayerStateManager(this@MusicService).isPreviousDoubleTapEnabled()
                        )
                        if (handled) return true
                    }
                    return super.onMediaButtonEvent(session, controllerInfo, intent)
                }
            })
            .build()

        // 监听播放状态：播放时进入前台，暂停时退出前台
        playbackListener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    // BUG2 修复：主页面图标用同一个 isPlaying 值即时刷新，而小插件此前只靠
                    // progressUpdater 轮询 / 退前台后的 refreshNotification 写回。恢复播放那一刻
                    // 若轮询被冷却跳过或尚未跑一轮，外屏图标会滞后甚至永久停在“暂停”。
                    // 这里用与主页面一致的 isPlaying 立即写回并刷新小组件，保证两者同步。
                    try {
                        PlayerStateManager(this@MusicService).saveWidgetPlayingState(true)
                        MusicWidgetCompactProvider.updateAllWidgets(this@MusicService)
                        MusicWidgetFullProvider.updateAllWidgets(this@MusicService)
                        MusicWidgetFlexProvider.updateAllWidgets(this@MusicService)
                        MusicWidgetFlex2Provider.updateAllWidgets(this@MusicService)
                    } catch (_: Exception) {}
                    // 播放恢复：取消待退出，直接执行进入前台
                    cancelPendingExitForeground()
                    foregroundToggleHandler.removeCallbacks(foregroundToggleRunnable)
                    pendingForegroundState = null
                    doEnterForeground()
                } else {
                    // 播放暂停：延迟 5 秒再退出前台
                    // 短暂 BUFFERING 状态（<5秒）不会触发退出，避免死循环
                    scheduleExitForeground()
                    // BUG2 修复：仅当 playWhenReady==false（用户确实暂停，而非缓冲区瞬时抖动）时，
                    // 立即把“暂停”态同步到小插件，无需等 5 秒退前台，使外屏图标与主页面同步。
                    // 用 playWhenReady 判定可避免纯 BUFFERING 时外屏图标闪烁。
                    val genuinePause = !PlayerController.hasPlayer() ||
                        !PlayerController.getInstance(this@MusicService).playWhenReady
                    if (genuinePause) {
                        try {
                            PlayerStateManager(this@MusicService).saveWidgetPlayingState(false)
                            MusicWidgetCompactProvider.updateAllWidgets(this@MusicService)
                            MusicWidgetFullProvider.updateAllWidgets(this@MusicService)
                            MusicWidgetFlexProvider.updateAllWidgets(this@MusicService)
                            MusicWidgetFlex2Provider.updateAllWidgets(this@MusicService)
                        } catch (_: Exception) {}
                    }
                }
            }
        }
        player.addListener(playbackListener!!)

        // 必须始终调用 startForeground 满足系统要求（否则 startForegroundService 会崩溃）
        LogManager.i("MusicService", "[onCreate] enterForeground 初始")
        enterForeground()
        // 如果当前未播放，立即退出前台（移除通知和轮询）
        if (!player.isPlaying) {
            LogManager.i("MusicService", "[onCreate] 未播放，exitForeground")
            exitForeground()
        }
        LogManager.i("MusicService", "[onCreate] 完成，foregroundStarted=$foregroundStarted")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val actionT0 = System.currentTimeMillis()
        LogManager.i("MusicService", "[onStartCommand] action=${intent?.action}, foregroundStarted=$foregroundStarted")

        // ！！！！必须第一时间调用 startForeground() ！！！！
        // Android 12+ 在 startForegroundService() 启动的服务中，若任意 onStartCommand
        // 未及时调用 startForeground()，系统会抛 ForegroundServiceDidNotStartInTimeException
        if (!foregroundStarted) {
            try {
                // 先调 startForeground 满足系统要求，占位通知后续由 handleAction/refreshNotification 更新
                startForeground(1, createPlaceholderNotification("正在启动"))
                foregroundStarted = true
                LogManager.i("MusicService", "[onStartCommand] startForeground 初始完成")
            } catch (_: Exception) {
                LogManager.e("MusicService", "[onStartCommand] startForeground 初始失败，继续处理")
            }
        }

        when (intent?.action) {
            ACTION_PLAY_PAUSE -> {
                val player = PlayerController.getInstance(this)
                if (player.isPlaying) player.pause() else player.play()
                refreshNotification()
            }
            ACTION_SKIP_NEXT -> {
                PlayerController.getInstance(this).seekToNextMediaItem()
                refreshNotification()
            }
            ACTION_SKIP_PREV -> {
                val player = PlayerController.getInstance(this)
                val stateManager = PlayerStateManager(this)
                // 双击开关关闭（默认）：单击直接切歌；开启：单击从头播放，双击切上一曲
                val goPrevious = if (stateManager.isPreviousDoubleTapEnabled()) {
                    val now = System.currentTimeMillis()
                    val timeSinceLastPress = now - lastPreviousPressTime
                    lastPreviousPressTime = now
                    val isDoubleTap = timeSinceLastPress in 1..PREVIOUS_DOUBLE_TAP_TIMEOUT
                    LogManager.i("MusicService", "ACTION_SKIP_PREV: timeSinceLastPress=" + timeSinceLastPress + "ms, isDoubleTap=" + isDoubleTap)
                    isDoubleTap
                } else true
                if (goPrevious) {
                    val prevIndex = player.currentMediaItemIndex
                    player.seekToPreviousMediaItem()
                    // 索引没变 → 已到列表开头，手动循环到最后一首
                    if (player.currentMediaItemIndex == prevIndex && player.mediaItemCount > 0) {
                        player.seekToDefaultPosition(player.mediaItemCount - 1)
                    }
                } else {
                    player.seekTo(0L)
                }
                refreshNotification()
            }
            ACTION_TOGGLE_FAVORITE -> {
                val player = PlayerController.getInstance(this)
                val songId = player.currentMediaItem?.mediaId?.toLongOrNull()
                if (songId != null) {
                    FavoritesManager(this).toggle(songId)
                }
                refreshNotification()
            }
            ACTION_TOGGLE_PLAY_MODE -> {
                val player = PlayerController.getInstance(this)
                val stateManager = PlayerStateManager(this)
                val currentMode = stateManager.getPlayMode()
                val newMode = when (currentMode) {
                    PlayMode.NORMAL -> PlayMode.REPEAT_FOLDER
                    PlayMode.REPEAT_FOLDER -> PlayMode.REPEAT_ONE
                    PlayMode.REPEAT_ONE -> PlayMode.SHUFFLE
                    PlayMode.SHUFFLE -> PlayMode.NORMAL
                }
                // 先保存到 SharedPreferences，再设置 ExoPlayer
                // 顺序关键：savePlayMode 在先，这样 onRepeatModeChanged 回调能读到新值
                stateManager.savePlayMode(newMode)
                when (newMode) {
                    PlayMode.NORMAL -> {
                        player.repeatMode = Player.REPEAT_MODE_OFF
                        player.shuffleModeEnabled = false
                    }
                    PlayMode.REPEAT_FOLDER -> {
                        player.repeatMode = Player.REPEAT_MODE_ALL
                        player.shuffleModeEnabled = false
                    }
                    PlayMode.REPEAT_ONE -> {
                        player.repeatMode = Player.REPEAT_MODE_ONE
                        player.shuffleModeEnabled = false
                    }
                    PlayMode.SHUFFLE -> {
                        player.repeatMode = Player.REPEAT_MODE_ALL
                        player.shuffleModeEnabled = false
                    }
                }
                LogManager.i("MusicService", "通知栏切换播放模式: " + currentMode.label + " -> " + newMode.label)
                refreshNotification()
            }
            ACTION_REFRESH_NOTIFICATION -> {
                if (!refreshNotification()) {
                    LogManager.i("MusicService", "[onStartCommand] refreshNotification 返回 false，停止服务")
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
            ACTION_STOP_PLAYBACK -> {
                LogManager.i("MusicService", "[onStartCommand] ACTION_STOP_PLAYBACK")
                val player = PlayerController.getInstance(this)
                player.stop()
                exitForeground()
                stopSelf()
            }
            ACTION_CLOSE_APP -> {
                LogManager.i("MusicService", "[onStartCommand] ACTION_CLOSE_APP")
                try {
                    val player = PlayerController.getInstance(this)
                    player.stop()
                } catch (_: Exception) {}
                exitForeground()
                stopSelf()
                // 结束 MainActivity
                val closeIntent = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    putExtra("CLOSE", true)
                }
                startActivity(closeIntent)
            }
        }
        LogManager.i("MusicService", "[onStartCommand] 完成 action=${intent?.action}, 耗时=${System.currentTimeMillis()-actionT0}ms")
        return super.onStartCommand(intent, flags, startId)
    }

    /** 创建包含封面、进度条、媒体按钮和关闭按钮的前台通知 */
    @Suppress("DEPRECATION")
    private fun createNotification(
        title: String,
        content: String,
        session: MediaSession
    ): Notification {
        val player = session.player

        // 播放/暂停图标
        val playIcon = if (player.isPlaying)
            android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val playLabel = if (player.isPlaying) "暂停" else "播放"

        // 使用缓存的封面 Bitmap（避免每秒读磁盘）
        var largeIcon = cachedArtwork
        if (largeIcon == null) {
            try {
                largeIcon = BitmapFactory.decodeResource(resources, R.drawable.disk)
            } catch (_: Throwable) {}
        }

        val showFullNotification = PlayerStateManager(this).isNotificationEnabled()

        // 进度信息
        val duration = player.duration.coerceAtLeast(0L)
        val position = player.currentPosition.coerceAtLeast(0L)

        val builder = Notification.Builder(this, MuMuPlayerApplication.CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(content)
            .setSubText("MuMu Player")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentIntent(buildPendingIntent(this))
            .setOngoing(true)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)

        if (showFullNotification) {
            // 米白色背景
            val bgColor = Color.parseColor("#FDF5E6")
            val iconTint = Color.parseColor("#555555")

            // 展开态：自定义布局（封面 + 信息 + 全部控制按钮）
            val contentView = RemoteViews(packageName, R.layout.notification_content)
            contentView.setImageViewBitmap(R.id.notification_album_art, largeIcon)
            contentView.setTextViewText(R.id.notification_title, title)
            contentView.setTextViewText(R.id.notification_artist, content)

            if (duration > 0) {
                val scaledProgress = ((position.toFloat() / duration.toFloat()) * 1000).toInt()
                contentView.setProgressBar(
                    R.id.notification_progress,
                    1000,
                    scaledProgress,
                    false
                )
            }

            // 控制按钮：设置图标颜色
            contentView.setInt(R.id.notification_btn_prev, "setColorFilter", iconTint)
            contentView.setInt(R.id.notification_btn_next, "setColorFilter", iconTint)
            val playIconRes = if (player.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            contentView.setImageViewResource(R.id.notification_btn_play, playIconRes)
            contentView.setInt(R.id.notification_btn_play, "setColorFilter", iconTint)

            // 播放模式图标按当前状态切换
            val stateManager = PlayerStateManager(this)
            val playMode = stateManager.getPlayMode()
            val playModeIcon = when (playMode) {
                PlayMode.SHUFFLE -> R.drawable.ic_play_mode_shuffle
                PlayMode.REPEAT_ONE -> R.drawable.ic_play_mode_repeat_one
                PlayMode.REPEAT_FOLDER -> R.drawable.ic_play_mode_repeat
                PlayMode.NORMAL -> R.drawable.ic_play_mode_order
            }
            contentView.setImageViewResource(R.id.notification_btn_play_mode, playModeIcon)
            contentView.setInt(R.id.notification_btn_play_mode, "setColorFilter", iconTint)

            // 红心图标按收藏状态切换
            val songId = player.currentMediaItem?.mediaId?.toLongOrNull()
            val isFav = if (songId != null) FavoritesManager(this).isFavorite(songId) else false
            contentView.setImageViewResource(
                R.id.notification_btn_favorite,
                if (isFav) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline
            )
            contentView.setInt(R.id.notification_btn_favorite, "setColorFilter",
                if (isFav) Color.parseColor("#E53935") else iconTint)

            // 自定义布局按钮点击事件
            contentView.setOnClickPendingIntent(R.id.notification_btn_play_mode, buildServicePI(20, ACTION_TOGGLE_PLAY_MODE))
            contentView.setOnClickPendingIntent(R.id.notification_btn_prev, buildServicePI(21, ACTION_SKIP_PREV))
            contentView.setOnClickPendingIntent(R.id.notification_btn_play, buildServicePI(22, ACTION_PLAY_PAUSE))
            contentView.setOnClickPendingIntent(R.id.notification_btn_next, buildServicePI(23, ACTION_SKIP_NEXT))
            contentView.setOnClickPendingIntent(R.id.notification_btn_favorite, buildServicePI(24, ACTION_TOGGLE_FAVORITE))

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                builder
                    .setColor(bgColor)
                    .setColorized(true)
            }

            builder
                .setLargeIcon(largeIcon)
                .setStyle(
                    Notification.MediaStyle()
                        .setShowActionsInCompactView(0, 1, 2)
                )
                .setCustomBigContentView(contentView)

            // 折叠态系统按钮（所有 Android 版本均可靠显示）
            builder.addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_previous,
                    "上一首",
                    PendingIntent.getService(
                        this, 0,
                        Intent(this, MusicService::class.java).apply { action = ACTION_SKIP_PREV },
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                ).build()
            )
            builder.addAction(
                Notification.Action.Builder(
                    playIcon,
                    playLabel,
                    PendingIntent.getService(
                        this, 1,
                        Intent(this, MusicService::class.java).apply { action = ACTION_PLAY_PAUSE },
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                ).build()
            )
            builder.addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_next,
                    "下一首",
                    PendingIntent.getService(
                        this, 2,
                        Intent(this, MusicService::class.java).apply { action = ACTION_SKIP_NEXT },
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                ).build()
            )
        } else {
            // 通知栏控件关闭时：显示歌曲播放状态
            val statusText = if (player.isPlaying) "正在播放：$title" else "已暂停：$title"
            builder.setContentTitle(title)
                .setContentText(statusText)
                .setStyle(Notification.MediaStyle())
        }

        return builder.build()
    }

    /** 构建服务 PendingIntent（供自定义布局按钮点击使用） */
    private fun buildServicePI(requestCode: Int, action: String): PendingIntent {
        val intent = Intent(this, MusicService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this, requestCode, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    /** 创建占位通知，用于在播放器尚未就绪时满足 startForeground 系统要求 */
    private fun createPlaceholderNotification(subtitle: String): Notification {
        return Notification.Builder(this, MuMuPlayerApplication.CHANNEL_ID)
            .setContentTitle("MuMuPlayer")
            .setContentText(subtitle)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setOngoing(true)
            .setShowWhen(false)
            .build()
    }

    /** 刷新前台通知。返回 false 表示 mediaSession 已释放（而非暂停），调用方应停止服务 */
    private fun refreshNotification(): Boolean {
        val t0 = System.currentTimeMillis()
        val session = mediaSession
        if (session == null) {
            // 服务已空闲释放，无法刷新
            LogManager.w("MusicService", "[refreshNotification] mediaSession=null")
            return false
        }
        val player = session.player
        // 优先解析实时单例，与 progressUpdater 一致，避免旧僵尸实例导致小插件进度/时长冻结
        val livePlayer = if (PlayerController.hasPlayer()) PlayerController.getInstance(this) else player
        val metadata = livePlayer.mediaMetadata
        val title = metadata.title?.toString() ?: "MuMu Player"
        val artist = metadata.artist?.toString() ?: ""
        cachedTitle = title
        cachedArtist = artist
        cachedArtwork = loadArtwork(livePlayer)
        val notification = createNotification(title, artist, session)
        startForeground(1, notification)
        foregroundStarted = true

        // 保存小插件数据并刷新小插件
        val stateManager = PlayerStateManager(this)
        val songId = livePlayer.currentMediaItem?.mediaId?.toLongOrNull() ?: -1L
        stateManager.saveWidgetSongInfo(title, artist, songId)
        stateManager.saveWidgetPlayingState(livePlayer.isPlaying)
        // 保存播放进度
        stateManager.saveWidgetProgress(livePlayer.currentPosition.coerceAtLeast(0L), livePlayer.duration.coerceAtLeast(0L))
        // 保存歌曲索引供小插件计数器使用
        stateManager.saveWidgetCounter(livePlayer.currentMediaItemIndex, livePlayer.mediaItemCount)
        // 保存封面到文件供小插件读取（widget 无法访问 app 私有缓存）
        // 无封面时不覆盖旧路径：记住最后一次播放的封面，避免小组件退回黑胶占位图
        try {
            val art = cachedArtwork
            if (art != null) {
                val artDir = java.io.File(cacheDir, "widget_art")
                artDir.mkdirs()
                val artFile = java.io.File(artDir, "cover.jpg")
                artFile.outputStream().use { out ->
                    art.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
                }
                stateManager.saveWidgetArtworkUri(artFile.absolutePath)
            }
        } catch (_: Exception) {}
        // 刷新所有尺寸的小插件
        try {
            MusicWidgetCompactProvider.updateAllWidgets(this)
            MusicWidgetFullProvider.updateAllWidgets(this)
            MusicWidgetFlexProvider.updateAllWidgets(this)
            MusicWidgetFlex2Provider.updateAllWidgets(this)
        } catch (_: Exception) {}

        LogManager.i("MusicService", "[refreshNotification] 完成: $title, 耗时=${System.currentTimeMillis()-t0}ms")
        return true
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onUpdateNotification(session: MediaSession) {
        refreshNotification()
    }

    override fun onDestroy() {
        LogManager.i("MusicService", "[onDestroy] 服务销毁, hasPlayer=${PlayerController.hasPlayer()}")
        progressHandler.removeCallbacks(progressUpdater)
        foregroundToggleHandler.removeCallbacks(foregroundToggleRunnable)
        cancelPendingExitForeground()
        if (PlayerController.hasPlayer()) {
            playbackListener?.let {
                try { PlayerController.getInstance(this).removeListener(it) } catch (_: Exception) {}
            }
        }
        try {
            screenOnReceiver?.let { unregisterReceiver(it) }
        } catch (_: Exception) {}
        // 保存最终播放位置（只在播放器尚未被 idleRunnable 释放时有效）
        try {
            if (PlayerController.hasPlayer()) {
                val p = PlayerController.getInstance(this)
                if (p.mediaItemCount > 0) {
                    LogManager.i("MusicService", "[onDestroy] 保存播放位置")
                    PlayerStateManager(this).savePosition(
                        p.currentMediaItemIndex,
                        p.currentPosition.coerceAtLeast(0L)
                    )
                }
            }
        } catch (_: Exception) {}
        // 只在播放器未被 idleRunnable 释放时才执行停止和释放，
        // 否则 getInstance() 会创建新 ExoPlayer，立即释放会导致 MediaCodec handler 线程崩溃
        if (PlayerController.hasPlayer()) {
            LogManager.i("MusicService", "[onDestroy] 播放器存在，停止并释放")
            try {
                exitForeground()
                PlayerController.getInstance(this).stop()
                PlayerController.release()
            } catch (_: Exception) {}
        } else {
            LogManager.i("MusicService", "[onDestroy] 播放器已被释放，跳过停止")
        }
        mediaSession?.run {
            LogManager.i("MusicService", "[onDestroy] 释放 mediaSession")
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    companion object {
        private const val ACTION_PLAY_PAUSE = "com.example.mumuplayer.action.PLAY_PAUSE"
        private const val ACTION_SKIP_NEXT = "com.example.mumuplayer.action.SKIP_NEXT"
        private const val ACTION_SKIP_PREV = "com.example.mumuplayer.action.SKIP_PREV"
        private const val ACTION_TOGGLE_FAVORITE = "com.example.mumuplayer.action.TOGGLE_FAVORITE"
        private const val ACTION_REFRESH_NOTIFICATION = "com.example.mumuplayer.action.REFRESH_NOTIFICATION"
        private const val ACTION_TOGGLE_PLAY_MODE = "com.example.mumuplayer.action.TOGGLE_PLAY_MODE"
        const val ACTION_STOP_PLAYBACK = "com.example.mumuplayer.action.STOP_PLAYBACK"
        private const val ACTION_CLOSE_APP = "com.example.mumuplayer.action.CLOSE_APP"

        /** 从外部（如设置页）触发通知栏立刻刷新 */
        fun requestRefresh(context: Context) {
            val intent = Intent(context, MusicService::class.java).apply {
                action = ACTION_REFRESH_NOTIFICATION
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {}
        }

        fun buildPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            return PendingIntent.getActivity(
                context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        /** 构建服务 PendingIntent，供自定义布局按钮点击使用 */
        @JvmStatic
        private fun buildServicePI(context: Context, requestCode: Int, action: String): PendingIntent {
            val intent = Intent(context, MusicService::class.java).apply {
                this.action = action
            }
            return PendingIntent.getService(
                context, requestCode, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }
    }
}
