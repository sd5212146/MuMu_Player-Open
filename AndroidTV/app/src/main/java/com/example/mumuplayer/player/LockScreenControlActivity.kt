package com.example.mumuplayer.player

import com.example.mumuplayer.data.LogManager

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.WindowManager
import android.view.KeyEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.layout.onSizeChanged
import coil.compose.AsyncImage
import com.example.mumuplayer.R
import com.example.mumuplayer.data.lyrics.LyricsCache
import com.example.mumuplayer.data.model.PlayerTheme
import com.example.mumuplayer.data.repository.ThemeRepository
import com.example.mumuplayer.data.lyrics.LyricsFetcher
import com.example.mumuplayer.data.lyrics.SourceOrderManager
import com.example.mumuplayer.data.repository.PlayerStateManager
import com.example.mumuplayer.data.model.LyricsResult
import com.example.mumuplayer.data.model.Song
import com.example.mumuplayer.data.model.resolveAlbumArtUri
import com.example.mumuplayer.ui.screens.components.formatDuration
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 锁屏控制界面
 * 在锁屏之上显示，包含专辑封面、歌词、进度条、控制按钮和时钟
 * 屏幕关闭时自动退出，屏幕点亮且正在播放时由 MusicService 自动启动
 */
class LockScreenControlActivity : ComponentActivity() {

    private var screenOffReceiver: BroadcastReceiver? = null
    private var userPresentReceiver: BroadcastReceiver? = null
    // 手势检测器（用于滑动解锁）
    private lateinit var gestureDetector: GestureDetector

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 隐藏系统状态栏（全屏模式），保持屏幕常亮确保触控正常
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_FULLSCREEN or
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_TOUCHABLE_WHEN_WAKING
        )

        setShowWhenLocked(true)
        setTurnScreenOn(true)

        // 初始化手势检测器，用于检测滑动解锁（从左向右滑动）
        gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float
            ): Boolean {
                // 检测从左向右的滑动手势（水平滑动距离 > 100dp，速度 > 500）
                if (e1 != null) {
                    val deltaX = e2.x - e1.x
                    val deltaY = e2.y - e1.y
                    val density = resources.displayMetrics.density
                    val minSwipeDistance = 100 * density // 100dp
                    val minSwipeVelocity = 500 * density // 500dp/s

                    // 水平滑动距离大于垂直滑动距离，且满足最小距离和速度要求
                    if (Math.abs(deltaX) > Math.abs(deltaY) &&
                        deltaX > minSwipeDistance &&
                        Math.abs(velocityX) > minSwipeVelocity) {
                        // 从左向右滑动，触发解锁
                        LogManager.i("LockScreen", "检测到从左向右滑动手势，触发解锁")
                        finishAndGoToApp()
                        return true
                    }
                }
                return false
            }
        })

        val player = PlayerController.getInstance(this)
        if (player.mediaItemCount == 0) {
            finish()
            return
        }

        // 屏幕关闭时自动退出锁屏界面
        screenOffReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                    finish()
                }
            }
        }
        registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))

        // 用户解锁时自动退出锁屏界面，同时启动主界面防止程序最小化
        userPresentReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (!isFinishing) {
                    finishAndGoToApp()
                }
            }
        }
        registerReceiver(userPresentReceiver, IntentFilter(Intent.ACTION_USER_PRESENT))

        setContent {
            LockScreenControlUI(onDismiss = { finishAndGoToApp() })
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            screenOffReceiver?.let { unregisterReceiver(it) }
        } catch (_: Exception) {}
        try {
            userPresentReceiver?.let { unregisterReceiver(it) }
        } catch (_: Exception) {}
    }

    /**
     * 拦截主页手势（上划/Home 键），锁屏控件不最小化，直接回到主界面
     */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!isFinishing) {
            launchMainAndFinish()
        }
    }

    /**
     * 退出锁屏控件并启动主界面，同时解除系统锁屏（非安全锁屏下直接跳过）
     */
    private fun finishAndGoToApp() {
        // 尝试解除系统锁屏，让锁屏控件退出后直接进入应用
        val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    launchMainAndFinish()
                }

                override fun onDismissError() {
                    // 解除失败时直接进入主界面
                    launchMainAndFinish()
                }

                override fun onDismissCancelled() {
                    // 用户取消时也直接进入主界面
                    launchMainAndFinish()
                }
            })
        } else {
            @Suppress("DEPRECATION")
            km.newKeyguardLock("LockScreenControl").disableKeyguard()
            launchMainAndFinish()
        }
    }

    private fun launchMainAndFinish() {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
        if (intent != null) {
            // 不创建新任务，把现有主界面任务带到前台
            intent.flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            startActivity(intent)
        }
        finish()
    }

    /** 拦截游戏手柄按键（按键方案对齐 H700：L2/R2 切歌，START/A 暂停/播放，B 退出锁屏） */
    @Suppress("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val player = PlayerController.getInstance(this)
        if (player.mediaItemCount == 0) return super.dispatchKeyEvent(event)

        // 用户关闭了游戏手柄控制时跳过按键处理
        val stateManager = PlayerStateManager(this)
        if (!stateManager.isGamepadEnabled()) return super.dispatchKeyEvent(event)

        val togglePlay = {
            if (player.isPlaying) player.pause() else player.play()
        }
        val callbacks = GamepadHelper.Callbacks(
            onPlayPause = togglePlay,
            onPrevious = { player.seekToPreviousMediaItem() },
            onNext = { player.seekToNextMediaItem() },
            onPagePrev = { },
            onPageNext = { },
            onToggleFullScreen = { },
            onX = { },
            onY = { },
            onMenu = { },
            onMenuHold = { },
            l2Hint = "再按一次 L2 切上一曲",
            r2Hint = "再按一次 R2 切下一曲",
            toast = { android.widget.Toast.makeText(this, it, android.widget.Toast.LENGTH_SHORT).show() }
        )
        if (GamepadHelper.handleGlobalKey(event, callbacks)) return true

        // A = 暂停/播放，B = 退出锁屏回主界面
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_BUTTON_A -> { togglePlay(); return true }
                KeyEvent.KEYCODE_BUTTON_B -> { finishAndGoToApp(); return true }
            }
        }

        return super.dispatchKeyEvent(event)
    }

    /** 拦截触摸事件，传递给手势检测器（用于滑动解锁） */
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        gestureDetector.onTouchEvent(event)
        return super.dispatchTouchEvent(event)
    }

    companion object {
        fun createIntent(context: Context): Intent {
            return Intent(context, LockScreenControlActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
        }
    }
}

@Composable
private fun LockScreenControlUI(onDismiss: () -> Unit = {}) {
    val context = LocalContext.current
    // 播放器实例可能被服务空闲释放后重建:remember 住旧实例会让锁屏一直读到
    // 过期的 isPlaying(用户报的“点了播放三角不消失、切歌后唱片也不转”)。
    val player = PlayerController.getInstance(context)

    // 从主题仓库获取当前主题，同步锁屏颜色与设置页一致
    val themeRepository = remember { ThemeRepository(context) }
    val currentTheme by themeRepository.currentTheme.collectAsState(initial = PlayerTheme.getById("classic_black"))

    // ---- 播放器状态 ----
    var isPlaying by remember { mutableStateOf(player.isPlaying) }
    var currentPosition by remember { mutableStateOf(player.currentPosition) }
    var duration by remember { mutableStateOf(player.duration) }
    var artworkUri by remember { mutableStateOf(player.mediaMetadata.artworkUri) }
    var title by remember { mutableStateOf(player.mediaMetadata.title?.toString() ?: "") }
    var artist by remember { mutableStateOf(player.mediaMetadata.artist?.toString() ?: "") }
    var currentIndex by remember { mutableIntStateOf(player.currentMediaItemIndex) }
    var playlistSize by remember { mutableIntStateOf(player.mediaItemCount) }
    
    // 上一曲双击检测（与播放页逻辑一致）
    var lastPreviousPressTime by remember { mutableStateOf(0L) }
    val previousDoubleTapTimeout = 800L

    // 简化显示设置 - 每次显示时重新读取
    val stateManager = remember { PlayerStateManager(context) }
    var simplifiedDisplay by remember { mutableStateOf(stateManager.isSimplifiedDisplay()) }
    
    // 监听设置变化
    LaunchedEffect(Unit) {
        while (true) {
            simplifiedDisplay = stateManager.isSimplifiedDisplay()
            delay(1000) // 每秒检查一次设置变化
        }
    }

    // ---- 歌词 ----
    val lyricsFetcher = remember { LyricsFetcher() }
    val lyricsCache = remember { LyricsCache(context) }
    val sourceOrderManager = remember { SourceOrderManager(context) }
    var lyricsResult by remember { mutableStateOf(LyricsResult(emptyList(), "")) }
    var lastLyricsKey by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    // 预加载 widget 歌词数据（启动时异步读取 SharedPreferences，加速锁屏歌词显示）
    val preloadedWidgetLyrics = remember {
        val sm = PlayerStateManager(context)
        val data = sm.getWidgetLyricsData()
        if (!data.isNullOrEmpty()) {
            try {
                val arr = org.json.JSONArray(data)
                val lines = mutableListOf<com.example.mumuplayer.data.model.LyricsLine>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    lines.add(com.example.mumuplayer.data.model.LyricsLine(obj.getLong("time"), obj.getString("text")))
                }
                if (lines.isNotEmpty()) com.example.mumuplayer.data.model.LyricsResult(lines, "widget_cache") else null
            } catch (_: Exception) { null }
        } else null
    }
    // 启动时若预加载有数据，直接显示；同时异步加载完整歌词（缓存+网络）
    LaunchedEffect(Unit) {
        if (preloadedWidgetLyrics != null && lyricsResult.lines.isEmpty()) {
            lyricsResult = preloadedWidgetLyrics
        }
    }

    // 备用：从 player MediaItem 自行解析封面（解决 MediaMetadata.artworkUri 为空的情况）
    var resolvedArtworkUri by remember { mutableStateOf<Uri?>(null) }
    // 标记当前歌曲是否已尝试过 fallback 解析，避免重复调用 resolveAlbumArtUri
    var artworkResolutionAttempted by remember { mutableStateOf(false) }
    // 歌曲变化时保留旧封面，直到新封面就绪，避免切歌闪黑屏
    var fallbackArtworkUri by remember { mutableStateOf<Uri?>(null) }
    // ---- 封面切歌动画 ----
    var prevArtworkUri by remember { mutableStateOf<Uri?>(null) }
    val coverAnimProgress = remember { Animatable(1f) }
    val coverCapturedDirection = remember { mutableIntStateOf(1) }
    var hasCoverPreviousSong by remember { mutableStateOf(false) }
    // 追踪上一首歌实际展示的封面 URI
    var lastCoverSongKey by remember { mutableStateOf("") }
    // 优先用 MediaMetadata 的封面，否则用自行解析的，兜底用旧封面避免闪黑
    val displayArtworkUri = artworkUri ?: resolvedArtworkUri ?: fallbackArtworkUri
    // 电池电量（单独协程，每30秒查询一次，避免频繁IPC）
    var batteryPct by remember { mutableStateOf(-1) }
    LaunchedEffect(Unit) {
        while (true) {
            val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (level >= 0 && scale > 0) {
                batteryPct = level * 100 / scale
            }
            delay(30000)  // 30秒查询一次
        }
    }

    // 每 500ms 刷新播放状态，同时尝试解析封面
    // 暂停时改成 3 秒间隔，减少不必要的 CPU 唤醒
    LaunchedEffect(Unit) {
        var miss = 0
        while (true) {
            // 检测播放器是否已被服务空闲释放（暂停 30s 后），若是则退出锁屏
            if (!PlayerController.hasPlayer()) {
                // ⚠ 不能直接 return:轮询一停,UI 就永远停在最后一次读到的状态上
                // (表现为暂停后再点播放三角不消失、唱片不再转)。先等重建,连空
                // 续 6 次(约 3s)才真的退出。
                miss++
                if (miss >= 6) {
                    (context as? LockScreenControlActivity)?.finish()
                    return@LaunchedEffect
                }
                delay(500L)
                continue
            }
            miss = 0
            // 每轮重新取单例:协程捕获的是外层 val,不重新取会一直用旧实例
            val player = PlayerController.getInstance(context)

            val currentPlaying = player.isPlaying
            // 检测歌曲变化，保存旧封面供切歌动画使用
            val newTitle = player.mediaMetadata.title?.toString() ?: ""
            if (newTitle != title && hasCoverPreviousSong) {
                prevArtworkUri = artworkUri ?: resolvedArtworkUri
            }
            // 歌曲变化时重置解析标记，允许重新尝试
            // 但保留旧封面作为 fallback，直到新封面就绪
            if (newTitle != title) {
                artworkResolutionAttempted = false
                fallbackArtworkUri = artworkUri ?: resolvedArtworkUri
                resolvedArtworkUri = null
            }

            isPlaying = currentPlaying
            currentPosition = player.currentPosition
            duration = player.duration
            artworkUri = player.mediaMetadata.artworkUri
            title = player.mediaMetadata.title?.toString() ?: ""
            artist = player.mediaMetadata.artist?.toString() ?: ""
            currentIndex = player.currentMediaItemIndex
            playlistSize = player.mediaItemCount

            // 如果 MediaMetadata 无封面，自行解析（每个歌曲只尝试一次，避免重复 IPC）
            if (artworkUri == null && resolvedArtworkUri == null && !artworkResolutionAttempted) {
                artworkResolutionAttempted = true
                val currentItem = player.currentMediaItem
                val filePath = currentItem?.localConfiguration?.uri?.toString() ?: ""
                val songId = currentItem?.mediaId?.toLongOrNull() ?: 0L
                LogManager.i("LockScreen", "fallback 解析封面: filePath=$filePath, songId=$songId")
                if (filePath.isNotEmpty()) {
                    val resolved = withContext(Dispatchers.IO) {
                        Song(id = songId, title = title, filePath = filePath).resolveAlbumArtUri(context)
                    }
                    if (resolved != null) {
                        LogManager.i("LockScreen", "fallback 封面解析成功: $resolved")
                        resolvedArtworkUri = resolved
                    } else {
                        LogManager.w("LockScreen", "fallback 封面解析失败，跳过后续重试")
                    }
                }
            }

            delay(if (currentPlaying) 500L else 1200L)
        }
    }

    // 歌曲变化时获取歌词（先缓存，后网络）+ 触发封面切歌动画
    LaunchedEffect(title, artist) {
        if (title.isEmpty()) return@LaunchedEffect
        val cacheKey = "$title|$artist"
        if (cacheKey != lastLyricsKey) {
            lastLyricsKey = cacheKey

            // 触发封面切换动画（此时 prevArtworkUri 已在轮询中保存为旧封面）
            if (hasCoverPreviousSong) {
                coverCapturedDirection.intValue = 1
                coverAnimProgress.snapTo(0f)
                coverAnimProgress.animateTo(1f, animationSpec = tween(600))
            }
            hasCoverPreviousSong = true

            // 优先使用 widget 歌词缓存（秒出），无则清空
            lyricsResult = preloadedWidgetLyrics ?: LyricsResult(emptyList(), "")

            // 视频一律不联网(「听视频」):扫描时视频曲目的 artist 固定写「视频」。
            // ⚠ 不能直接 return —— 那样会把伴生 .lrc / 内嵌歌词一起挡掉,
            // 锁屏就再也不显示歌词了(上一版就是这么坏的)。只断网络来源。
            val isVideo = artist == "视频" || title.contains(".mp4") || title.contains(".mkv")

            // 异步加载：缓存 + 网络（在 IO 线程执行，避免阻塞 UI）
            // ⚠ 这里绝对不碰 player:ExoPlayer 只能主线程访问,在 IO 协程里读
            // currentMediaItem 会直接 IllegalStateException(“锁屏屡次停止运行”的根因)。
            // 视频只是不联网(sourceOrder 传空),不再去读伴生 .lrc。
            scope.launch(Dispatchers.IO) {
                val cached = lyricsCache.get(cacheKey)
                if (cached != null) {
                    lyricsResult = cached
                } else {
                    // emptyList() 让 fetchLyrics 的 orderedSources 为空 → 不访问任何在线源;
                    // 传 null 反而会回退到“全部来源”,那样还是会联网。
                    val sourceOrder = if (isVideo) emptyList() else sourceOrderManager.getEnabledSources()
                    val fetched = lyricsFetcher.fetchLyrics(
                        title = title,
                        artist = artist,
                        sourceOrder = sourceOrder
                    )
                    if (fetched.lines.isNotEmpty()) {
                        lyricsCache.put(cacheKey, fetched.rawLrc, fetched.source)
                    }
                    lyricsResult = fetched
                }
            }
        }
    }

    // 当前歌词行
    val currentLineIndex = if (lyricsResult.lines.isNotEmpty()) {
        lyricsResult.lines.indexOfLast { it.time <= currentPosition }
    } else -1
    val currentLineText = if (currentLineIndex >= 0) {
        lyricsResult.lines[currentLineIndex].text
    } else ""

    // 拖拽进度（null=未拖拽，否则为 0f~1f），用于平滑拖动进度条
    var draggingFraction by remember { mutableStateOf<Float?>(null) }
    val displayProgress = draggingFraction ?: (if (duration > 0) (currentPosition.toFloat() / duration).coerceIn(0f, 1f) else 0f)
    val displayPosition = if (draggingFraction != null) (draggingFraction!! * duration).toLong() else currentPosition

    // 播放结束或无内容时自动退出
    LaunchedEffect(title) {
        if (title.isEmpty()) {
            delay(1000)
            (context as? LockScreenControlActivity)?.finish()
        }
    }

    BackHandler {
        onDismiss()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // 背景半透明专辑图
        if (displayArtworkUri != null) {
            AsyncImage(
                model = displayArtworkUri,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.25f),
                contentScale = ContentScale.Crop
            )
        }

        // 暗色渐变（降低透明度，封面色调更明显）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.18f),
                            Color.Black.copy(alpha = 0.06f),
                            Color.Black.copy(alpha = 0.14f),
                            Color.Black.copy(alpha = 0.30f)
                        )
                    )
                )
        )

        // ===== 顶部信息栏：时钟 + 歌曲序号 + 电量&关闭 =====
        var clockText by remember { mutableStateOf("") }
        LaunchedEffect(Unit) {
            while (true) {
                clockText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                delay(60000)  // 从1秒改为1分钟，时钟只需分钟级精度
            }
        }
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 左侧：时钟（固定宽度，使标题居中）- 简化模式下隐藏
            if (!simplifiedDisplay) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    Text(
                        text = clockText,
                        color = Color.White.copy(alpha = 0.4f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            // 中间：歌名（大号加粗）+ 歌手（小号，换行显示）
            Column(
                modifier = Modifier.weight(2f),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MarqueeTitle(
                    text = title,
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                if (artist.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    MarqueeTitle(
                        text = artist,
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal
                    )
                }
            }

            // 右侧：电量（隐藏 X 关闭按钮和 N/N）- 简化模式下隐藏
            if (!simplifiedDisplay) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    Text(
                        text = "${batteryPct}%",
                        color = Color.White.copy(alpha = 0.4f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
        }

        // ===== 专辑封面（独立居中，支持切歌淡入淡出动画） =====
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.6f)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(Color.DarkGray.copy(alpha = 0.5f))
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // 旧封面（淡出）
                if (coverAnimProgress.value < 1f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = 1f - coverAnimProgress.value }
                    ) {
                        val oldUri = prevArtworkUri
                        if (oldUri != null) {
                            AsyncImage(
                                model = oldUri,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            // 锁屏按用户要求回到最初:无封面就给一张静态唱片图。
                            // (三层动画图在锁屏页反复触发崩溃,锁屏不值得这么画)
                            Image(
                                painter = painterResource(id = R.drawable.disk),
                                contentDescription = null,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(12.dp),
                                contentScale = ContentScale.Fit
                            )
                        }
                    }
                }
                // 新封面（淡入 + 水平滑动，与横屏模式动画一致）
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = coverAnimProgress.value
                            val slidePx = (1f - coverAnimProgress.value) * size.width
                            translationX = if (coverCapturedDirection.intValue == 1) slidePx else -slidePx
                        }
                ) {
                    if (displayArtworkUri != null) {
                        AsyncImage(
                            model = displayArtworkUri,
                            contentDescription = "专辑封面",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Image(
                            painter = painterResource(id = R.drawable.disk),
                            contentDescription = null,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                }
            }
        }

        // ===== 底部：歌词 =====
        if (currentLineText.isNotEmpty()) {
            Text(
                text = currentLineText,
                color = Color.White.copy(alpha = 0.4f),
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 55.dp) // 与底部进度条拉开间距
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 24.dp)
                .size(64.dp)
                .clickable {
                    // 双击开关开启：双击上一曲，单击从头播放；关闭（默认）：单击直接上一曲
                    if (PlayerStateManager(context).isPreviousDoubleTapEnabled()) {
                        val now = System.currentTimeMillis()
                        val timeSinceLastPress = now - lastPreviousPressTime
                        lastPreviousPressTime = now
                        if (timeSinceLastPress in 1..previousDoubleTapTimeout) {
                            player.seekToPreviousMediaItem()
                        } else {
                            player.seekTo(0L)
                        }
                    } else {
                        player.seekToPreviousMediaItem()
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.SkipPrevious,
                contentDescription = "上一首",
                tint = Color.White.copy(alpha = 0.20f),
                modifier = Modifier.size(36.dp)
            )
        }
        

        
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxHeight(0.35f)
                .fillMaxWidth(0.3f)
                .clickable {
                    val p = PlayerController.getInstance(context)
                    if (p.isPlaying) p.pause() else p.play()
                    // 立即同步一次:暂停态轮询间隔是 3s,不等的话点了播放后
                    // 三角图标会“赖着不走”,看起来就像卡住了。
                    isPlaying = p.isPlaying
                },
            contentAlignment = Alignment.Center
        ) {
            if (!isPlaying) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "播放",
                    tint = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.size(56.dp)
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 24.dp)
                .size(64.dp)
                .clickable {
                    player.seekToNextMediaItem()
                    isPlaying = PlayerController.getInstance(context).isPlaying
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.SkipNext,
                contentDescription = "下一首",
                tint = Color.White.copy(alpha = 0.20f),
                modifier = Modifier.size(36.dp)
            )
        }

        // ===== 底部进度条 =====
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 16.dp)
        ) {
            if (duration > 0) {
                val density = LocalDensity.current

                // 进度条触控区域
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(20.dp)
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val fraction = (offset.x / size.width).coerceIn(0f, 1f)
                                player.seekTo((fraction * duration).toLong())
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    draggingFraction = (offset.x / size.width).coerceIn(0f, 1f)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    draggingFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                                },
                                onDragEnd = {
                                    val f = draggingFraction ?: return@detectDragGestures
                                    val targetPos = (f * duration).toLong()
                                    player.seekTo(targetPos)
                                    currentPosition = targetPos
                                    draggingFraction = null
                                },
                                onDragCancel = {
                                    draggingFraction = null
                                }
                            )
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val trackY = size.height / 2
                        val trackLeft = 0f
                        val trackRight = size.width
                        val activeEnd = trackLeft + (trackRight - trackLeft) * displayProgress

                        drawLine(
                            color = Color.White.copy(alpha = 0.15f),
                            start = Offset(trackLeft, trackY),
                            end = Offset(trackRight, trackY),
                            strokeWidth = 2.dp.toPx()
                        )
                        drawLine(
                            color = currentTheme.accentColor.copy(alpha = 0.45f),
                            start = Offset(trackLeft, trackY),
                            end = Offset(activeEnd, trackY),
                            strokeWidth = 2.dp.toPx()
                        )
                        val thumbX = activeEnd.coerceIn(
                            with(density) { 6.dp.toPx() },
                            size.width - with(density) { 6.dp.toPx() }
                        )
                        drawCircle(
                            color = currentTheme.accentColor.copy(alpha = 0.85f),
                            radius = with(density) { 5.dp.toPx() },
                            center = Offset(thumbX, trackY)
                        )
                    }
                }

                // 时间文字 + 计数器（进度条下方，同一行）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp)
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatDuration(displayPosition),
                        color = Color.White.copy(alpha = 0.45f),
                        fontSize = 12.sp
                    )
                    // 计数器 - 简化模式下隐藏
                    if (playlistSize > 0 && !simplifiedDisplay) {
                        Text(
                            text = "${currentIndex + 1}/$playlistSize",
                            color = Color.White.copy(alpha = 0.4f),
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        text = formatDuration(duration),
                        color = Color.White.copy(alpha = 0.45f),
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

/**
 * 滚动标题组件：文本超出容器宽度时自动平滑滚动（跑马灯效果）
 */
@Composable
private fun MarqueeTitle(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    fontSize: TextUnit = 15.sp,
    fontWeight: FontWeight = FontWeight.Bold
) {
    var containerWidth by remember { mutableStateOf(0f) }
    var textWidth by remember { mutableStateOf(0f) }
    val density = LocalDensity.current
    val needsScroll = textWidth > containerWidth && containerWidth > 0f

    val offsetAnim = remember { Animatable(0f) }

    LaunchedEffect(needsScroll) {
        if (needsScroll) {
            val scrollDistance = textWidth - containerWidth
            while (true) {
                // 在起始位置暂停 2 秒
                delay(2000)
                // 平滑滚动到末端（速度约 0.8 px/ms）
                offsetAnim.animateTo(
                    targetValue = -scrollDistance,
                    animationSpec = tween(
                        durationMillis = (scrollDistance / 0.8f).toInt().coerceIn(3000, 12000),
                        easing = LinearEasing
                    )
                )
                // 在末端暂停 2 秒
                delay(2000)
                // 瞬间回到起始位置重新开始
                offsetAnim.snapTo(0f)
            }
        } else {
            offsetAnim.snapTo(0f)
        }
    }

    Box(
        modifier = modifier
            .graphicsLayer(clip = true)
            .onSizeChanged { containerWidth = it.width.toFloat() },
        contentAlignment = if (needsScroll) Alignment.CenterStart else Alignment.Center
    ) {
        Text(
            text = text,
            color = color,
            fontSize = fontSize,
            fontWeight = fontWeight,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .onSizeChanged { textWidth = it.width.toFloat() }
                .offset(x = with(density) { offsetAnim.value.toDp() })
        )
    }
}
