package com.example.mumuplayer

import com.example.mumuplayer.data.LogManager

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import android.view.WindowManager
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mumuplayer.data.model.PlayerTheme
import com.example.mumuplayer.data.device.CoverScreenAdapter
import com.example.mumuplayer.data.repository.FavoritesManager
import com.example.mumuplayer.data.repository.ThemeRepository
import com.example.mumuplayer.ui.screens.LibraryKeyBridge
import com.example.mumuplayer.ui.screens.LibraryScreen
import com.example.mumuplayer.ui.screens.NowPlayingScreen
import com.example.mumuplayer.ui.screens.SettingsScreen
import com.example.mumuplayer.ui.screens.SplashScreen
import com.example.mumuplayer.ui.theme.LocalWalkmanTheme
import com.example.mumuplayer.ui.theme.MuMuPlayerTheme
import com.example.mumuplayer.ui.theme.createWalkmanColorScheme
import com.example.mumuplayer.data.repository.PlayerStateManager
import com.example.mumuplayer.ui.viewmodel.EqualizerViewModel
import com.example.mumuplayer.ui.viewmodel.LibraryViewModel
import com.example.mumuplayer.player.GamepadHelper
import com.example.mumuplayer.player.MusicService
import com.example.mumuplayer.ui.viewmodel.PlayerViewModel
import com.example.mumuplayer.data.localization.LocalAppStrings
import com.example.mumuplayer.data.localization.LocaleHelper
import com.example.mumuplayer.data.localization.currentAppStrings
import com.example.mumuplayer.data.localization.zhStrings
import com.example.mumuplayer.data.localization.enStrings
import com.example.mumuplayer.data.localization.jaStrings
import com.example.mumuplayer.data.localization.zhTwStrings
import com.example.mumuplayer.data.localization.koStrings
import com.example.mumuplayer.data.localization.frStrings
import com.example.mumuplayer.data.localization.deStrings
import com.example.mumuplayer.data.localization.ruStrings
import com.example.mumuplayer.data.localization.itStrings
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private var playerViewModel: PlayerViewModel? = null
    private var appLanguage: String = "zh"

    override fun attachBaseContext(newBase: Context) {
        appLanguage = PlayerStateManager(newBase).getLanguage()
        val wrapped = LocaleHelper.wrapContext(newBase, appLanguage)
        super.attachBaseContext(wrapped)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        LogManager.i("Startup_Timing", "┌── Activity.onCreate START")
        val createT0 = System.currentTimeMillis()
        super.onCreate(savedInstanceState)
        // 启用边缘到边缘显示
        enableEdgeToEdge()

        // 锁屏界面退出后可能设备还在唤醒过程中，允许此时接收触摸事件
        // （与 LockScreenControlActivity 的 FLAG_TOUCHABLE_WHEN_WAKING 保持一致）
        @Suppress("DEPRECATION")
        window.addFlags(WindowManager.LayoutParams.FLAG_TOUCHABLE_WHEN_WAKING)

        // 在 setContent 之前同步读取已保存的主题，让启动页与用户所选主题风格统一
        val initialTheme = kotlinx.coroutines.runBlocking {
            try {
                ThemeRepository(this@MainActivity).getCurrentTheme()
            } catch (_: Exception) { PlayerTheme.getById("classic_black") }
        }

        // 根据语言选择对应的字符串集合
        val appStrings = when (appLanguage) {
            "en" -> enStrings
            "ja" -> jaStrings
            "zh-TW" -> zhTwStrings
            "ko" -> koStrings
            "fr" -> frStrings
            "de" -> deStrings
            "ru" -> ruStrings
            "it" -> itStrings
            else -> zhStrings
        }

        setContent {
            CompositionLocalProvider(LocalAppStrings provides appStrings) {
            LogManager.i("Startup_Timing", "setContent 执行, afterCreate=" + (System.currentTimeMillis() - createT0) + "ms")
            val savedTheme = remember { initialTheme }

            var showSplash by remember { mutableStateOf(true) }

            // 3 秒后自动关闭闪屏
            LaunchedEffect(Unit) {
                delay(3000)
                LogManager.i("Startup_Timing", "闪屏关闭, afterCreate=" + (System.currentTimeMillis() - createT0) + "ms")
                showSplash = false
            }

            // ===== 主界面与闪屏共存：主界面始终存在于组合树中，闪屏作为覆盖层叠在上方 =====
            val requiredPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Manifest.permission.READ_MEDIA_AUDIO
            } else {
                Manifest.permission.READ_EXTERNAL_STORAGE
            }

            var permissionGranted by remember { mutableStateOf(
                ContextCompat.checkSelfPermission(this@MainActivity, requiredPermission) == PackageManager.PERMISSION_GRANTED
            ) }

            Box(modifier = Modifier.fillMaxSize()) {
                // 底层：主界面（始终渲染，不随 showSplash 重建）
                if (!permissionGranted) {
                    val permissionLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestPermission()
                    ) { granted ->
                        permissionGranted = granted
                    }

                    PermissionScreen(
                        onRequestPermission = { permissionLauncher.launch(requiredPermission) }
                    )
                } else {
                    // ------ ViewModel 初始化 ------
                    val pvm: PlayerViewModel = viewModel()
                    playerViewModel = pvm
                    val libraryViewModel: LibraryViewModel = viewModel()
                    val eqViewModel: EqualizerViewModel = viewModel()
                    val musicRepository = libraryViewModel.getRepository()
                    val walkmanTheme by pvm.themeRepository.currentTheme.collectAsState(initial = savedTheme)

                    pvm.setMusicRepository(musicRepository)

                    MuMuPlayerTheme(walkmanTheme = walkmanTheme) {
                        // key(Unit) 保持 MainContent 组合身份稳定
                        key(Unit) {
                            // 闪屏期间透明度为 0，但 UI 树不销毁
                            Box(modifier = Modifier.alpha(if (showSplash) 0f else 1f)) {
                                MainContent(
                                    playerViewModel = pvm,
                                    libraryViewModel = libraryViewModel,
                                    equalizerViewModel = eqViewModel
                                )
                            }
                        }
                    }
                }

                // 顶层：闪屏（始终在树上，不可见时自动不渲染）
                if (showSplash) {
                    // === 闪屏期间提前创建 ViewModel，让歌曲数据/播放状态提前准备 ===
                    val preloadPermission = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                            Manifest.permission.READ_MEDIA_AUDIO
                        else
                            Manifest.permission.READ_EXTERNAL_STORAGE
                    )
                    if (preloadPermission == PackageManager.PERMISSION_GRANTED) {
                        // viewModel() 从 Activity 的 ViewModelStore 获取/创建实例，
                        // 闪屏结束后主界面再次调用 viewModel() 会返回同一实例（数据已就绪）
                        val prePvm: PlayerViewModel = viewModel()
                        playerViewModel = prePvm
                        val preLibraryVm: LibraryViewModel = viewModel()
                        viewModel<EqualizerViewModel>()
                        prePvm.setMusicRepository(preLibraryVm.getRepository())
                    }

                    val walkmanTheme = remember { savedTheme }
                    CompositionLocalProvider(LocalWalkmanTheme provides walkmanTheme) {
                        MaterialTheme(
                            colorScheme = createWalkmanColorScheme(walkmanTheme)
                        ) {
                            SplashScreen()
                        }
                    }

                    LogManager.i("Startup_Timing", "闪屏显示, afterCreate=" + (System.currentTimeMillis() - createT0) + "ms")
                }
            }
                } // end CompositionLocalProvider
            } // end setContent
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra("CLOSE", false)) {
            finish()
        }
    }

    /**
     * 全局手柄按键处理器：由 MainContent 注册（对齐 H700 系列按键方案）。
     * 返回 true 表示按键已消费。
     */
    internal var gamepadKeyHandler: ((KeyEvent) -> Boolean)? = null

    /** 统一的按键入口：先交手柄全局分发，未消费再走系统默认 */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        gamepadKeyHandler?.let { if (it(event)) return true }
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        super.onDestroy()
        // 应用被清理后台时关闭播放
        try {
            val intent = Intent(this, MusicService::class.java).apply {
                action = "com.example.mumuplayer.action.STOP"
            }
            startService(intent)
        } catch (_: Exception) {}
    }
}

/** 权限申请界面 - 首次启动时显示 */
@Composable
private fun PermissionScreen(onRequestPermission: () -> Unit) {
    val strings = currentAppStrings()
    val walkmanTheme = LocalWalkmanTheme.current
    val context = LocalContext.current
    val appName = context.getString(R.string.app_name)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(walkmanTheme.backgroundColor),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp)
        ) {
            Icon(
                imageVector = Icons.Default.MusicNote,
                contentDescription = null,
                modifier = Modifier.size(72.dp),
                tint = walkmanTheme.textColor.copy(alpha = 0.7f)
            )
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = strings.permissionRequired,
                style = MaterialTheme.typography.titleLarge,
                color = walkmanTheme.textColor
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = String.format(strings.permissionDesc, appName),
                style = MaterialTheme.typography.bodyMedium,
                color = walkmanTheme.textColor.copy(alpha = 0.6f),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(32.dp))
            Button(
                onClick = onRequestPermission,
                colors = ButtonDefaults.buttonColors(
                    containerColor = walkmanTheme.primaryColor
                )
            ) {
                Icon(
                    imageVector = Icons.Default.LibraryMusic,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.grantPermission, color = Color.White)
            }
        }
    }
}

@Composable
fun MainContent(
    playerViewModel: PlayerViewModel,
    libraryViewModel: LibraryViewModel,
    equalizerViewModel: EqualizerViewModel
) {
    val strings = currentAppStrings()
    LogManager.i("Startup_Timing", "┌── MainContent 首次 composition")
    var selectedTab by remember { mutableIntStateOf(if (playerViewModel.hasSavedPlayState()) 1 else 0) }
    var restored by remember { mutableStateOf(false) }
    var nowPlayingFirstRender by remember { mutableStateOf(true) }

    // 监听 selectedTab 和 restored 变化，用于调试重建问题
    val compositionTime = remember { System.currentTimeMillis() }
    var settledLogged by remember { mutableStateOf(false) }
    LaunchedEffect(selectedTab, restored) {
        LogManager.i("MainContent_State", "selectedTab=$selectedTab, restored=$restored")
        if (restored && !settledLogged) {
            settledLogged = true
            LogManager.i("Startup_Timing", "└── 初始状态稳定, 距composition=" + (System.currentTimeMillis() - compositionTime) + "ms")
        }
    }

    val isPlaying by playerViewModel.isPlaying.collectAsState()
    val walkmanTheme = LocalWalkmanTheme.current
    // 播放页的 Walkman 金属质感背景需在窗口级统一绘制（含外屏顶部留白与底部导航栏），
    // 否则内容区渐变与边界纯色之间会出现一道浅色“白边”
    val showMetalBackground = selectedTab == 1

    // 根据 Walkman 主题自动调整系统状态栏/导航栏图标颜色
    // 深色背景（如黑金）使用浅色图标（白色），浅色背景使用深色图标（黑色）
    val activity = LocalContext.current as? android.app.Activity
    SideEffect {
        val window = activity?.window ?: return@SideEffect
        val bg = walkmanTheme.backgroundColor
        val luminance = 0.299f * bg.red + 0.587f * bg.green + 0.114f * bg.blue
        val useLightIcons = luminance < 0.5f  // 背景深色 → 需要浅色图标
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = !useLightIcons
        controller.isAppearanceLightNavigationBars = !useLightIcons
    }

    // 播放时保持屏幕常亮：Z Flip5 外屏等场景系统默认 30 秒锁屏，
    // 设置开启后只要正在播放就不熄灭（Activity 退到后台时窗口不可见，不影响系统息屏）
    val keepScreenOn by playerViewModel.keepScreenOn.collectAsState()
    DisposableEffect(activity, keepScreenOn, isPlaying) {
        val window = activity?.window
        if (keepScreenOn && isPlaying) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // 歌曲加载完成后尝试恢复上次播放状态
    // 延迟一帧切换 tab，让首帧的 LibraryScreen 先完成渲染和 JIT 编译
    // 避免 NowPlayingScreen 的 JIT 编译（1200+行）阻塞首帧导致 6s+ 卡顿
    val songs by libraryViewModel.songs.collectAsState()
    val songsReadyTime = remember { System.currentTimeMillis() }
    LaunchedEffect(songs) {
        if (songs.isNotEmpty() && !restored) {
            LogManager.i("Startup_Timing", "songs就绪, 数量=" + songs.size + ", 距composition=" + (System.currentTimeMillis() - songsReadyTime) + "ms")
            restored = true
            val repo = libraryViewModel.getRepository()
            if (playerViewModel.tryRestore(repo)) {
                LogManager.i("Startup_Timing", "播放状态恢复成功, tab→1")
                delay(1)
                LogManager.i("Startup_Timing", "延迟结束, 切换至播放页 tab")
                selectedTab = 1
            } else {
                LogManager.i("Startup_Timing", "无播放状态需要恢复")
            }
        }
    }

    // 检测播放器是否已被空闲释放（服务停止后播放器为空），自动静默恢复
    // 场景：息屏暂停→30s空闲释放→解锁→Activity恢复→自动恢复播放器
    val autoRestorePlaylist by playerViewModel.playlist.collectAsState()
    LaunchedEffect(restored) {
        if (restored && autoRestorePlaylist.isNotEmpty()) {
            playerViewModel.restorePlayerIfNeeded()
        }
    }

    var isFullScreen by remember { mutableStateOf(false) }
    // 全屏歌词层状态提升到这里：手柄的 SELECT / MENU 键要能控制它（对齐 H700）
    var showLyricsOverlay by remember { mutableStateOf(false) }

    // ===== 手柄全局按键（方案对齐 H700 系列；入口 MainActivity.dispatchKeyEvent）=====
    // L1/R1 切页 · L2/R2 切歌(双击确认) · START 暂停/播放 · SELECT 全屏 ·
    // X 收藏(音乐库=排序) · Y 模式(音乐库=搜索) · MENU 模式/歌词层 · 长按 MENU 退出
    val gamepadContext = LocalContext.current

    // 设置页 B 键防抖：按住手柄键时系统会发 repeatCount>0 的重复 DOWN，
    // 一次长按会把「二级页→设置根→播放页→音乐库」连跳多级；250ms 内只认一次。
    var lastSettingsBackAt by remember { mutableLongStateOf(0L) }

    fun seekRelativeBy(deltaMs: Long) {
        var target = playerViewModel.currentPosition.value + deltaMs
        if (target < 0L) target = 0L
        val dur = playerViewModel.duration.value
        if (dur > 0L && target > dur) target = dur
        playerViewModel.seekTo(target)
    }

    /** 播放页 ↑↓ 调系统媒体音量（与无硬件音量键的掌机版本一致） */
    fun adjustMediaVolume(up: Boolean) {
        try {
            val am = gamepadContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            am.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
                AudioManager.FLAG_SHOW_UI
            )
            LogManager.d("GamepadKey", if (up) "↑ → 音量+" else "↓ → 音量-")
        } catch (_: Exception) { }
    }

    fun handleGamepadKey(event: KeyEvent): Boolean {
        if (!PlayerStateManager(gamepadContext).isGamepadEnabled()) return false

        val kc = event.keyCode
        val down = event.action == KeyEvent.ACTION_DOWN

        // 音乐库页内按键（方向键 / A / B / X 排序 / Y 搜索）交给 LibraryScreen（它持有游标等状态）
        if (selectedTab == 0 && LibraryKeyBridge.handle(event)) return true

        val callbacks = GamepadHelper.Callbacks(
            onPlayPause = { playerViewModel.togglePlayPause() },
            onPrevious = { playerViewModel.skipToPrevious() },
            onNext = { playerViewModel.playNext() },
            onPagePrev = {
                selectedTab = (selectedTab + 2) % 3
                isFullScreen = false
                showLyricsOverlay = false
            },
            onPageNext = {
                selectedTab = (selectedTab + 1) % 3
                isFullScreen = false
                showLyricsOverlay = false
            },
            onToggleFullScreen = {
                if (isFullScreen) {
                    isFullScreen = false
                    showLyricsOverlay = false
                } else if (playerViewModel.currentSong.value != null) {
                    selectedTab = 1
                    isFullScreen = true
                    showLyricsOverlay = true   // H700：SELECT 进全屏默认带歌词层
                }
            },
            onX = {
                val song = playerViewModel.currentSong.value
                if (song != null) FavoritesManager(gamepadContext).toggle(song.id)
            },
            onY = { playerViewModel.togglePlayMode() },
            onMenu = {
                if (isFullScreen) showLyricsOverlay = !showLyricsOverlay
                else playerViewModel.togglePlayMode()
            },
            onMenuHold = {
                LogManager.i("GamepadKey", "长按 MENU → 退出程序")
                try {
                    gamepadContext.stopService(Intent(gamepadContext, MusicService::class.java))
                } catch (_: Exception) { }
                (activity as? android.app.Activity)?.finishAffinity()
            },
            l2Hint = strings.pressL2Again,
            r2Hint = strings.pressR2Again,
            toast = { Toast.makeText(gamepadContext, it, Toast.LENGTH_SHORT).show() }
        )
        if (GamepadHelper.handleGlobalKey(event, callbacks)) return true

        if (isFullScreen) {
            // 全屏（对齐 H700 _handle_full）：A 暂停/播放 · B 退出 · ↑↓ 切歌 · ←→ 快退/快进 10 秒
            when (kc) {
                KeyEvent.KEYCODE_BUTTON_A -> { if (down && event.repeatCount == 0) playerViewModel.togglePlayPause(); return true }
                KeyEvent.KEYCODE_BUTTON_B -> {
                    if (down && event.repeatCount == 0) { isFullScreen = false; showLyricsOverlay = false }
                    return true
                }
                KeyEvent.KEYCODE_DPAD_UP -> { if (down) playerViewModel.playPrevious(); return true }
                KeyEvent.KEYCODE_DPAD_DOWN -> { if (down) playerViewModel.playNext(); return true }
                KeyEvent.KEYCODE_DPAD_LEFT -> { if (down) seekRelativeBy(-10_000L); return true }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { if (down) seekRelativeBy(10_000L); return true }
            }
            return false
        }

        if (selectedTab == 1) {
            // 播放页：↑↓ 音量加/减 · A 暂停/播放 · B 回音乐库 · ←→ 快退/快进 10 秒
            when (kc) {
                KeyEvent.KEYCODE_BUTTON_A -> { if (down && event.repeatCount == 0) playerViewModel.togglePlayPause(); return true }
                KeyEvent.KEYCODE_BUTTON_B -> { if (down && event.repeatCount == 0) selectedTab = 0; return true }
                KeyEvent.KEYCODE_DPAD_UP -> { if (down) adjustMediaVolume(up = true); return true }
                KeyEvent.KEYCODE_DPAD_DOWN -> { if (down) adjustMediaVolume(up = false); return true }
                KeyEvent.KEYCODE_DPAD_LEFT -> { if (down) seekRelativeBy(-10_000L); return true }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { if (down) seekRelativeBy(10_000L); return true }
            }
            return false
        }

        if (selectedTab == 2 && kc == KeyEvent.KEYCODE_BUTTON_B) {
            // 设置页：B = 系统返回（与 H700 的“B 返回上一层 / 回播放页”一致）。
            // 只在首次按下触发：丢掉按住产生的 repeat 事件，且 250ms 内连击只算一次，
            // 否则一次长按/连击会把 二级页→设置根→播放页→音乐库 连弹好几级。
            if (down && event.repeatCount == 0) {
                val now = android.os.SystemClock.uptimeMillis()
                if (now - lastSettingsBackAt > 250L) {
                    lastSettingsBackAt = now
                    (activity as? androidx.activity.ComponentActivity)?.onBackPressedDispatcher?.onBackPressed()
                }
            }
            return true
        }
        return false
    }

    val currentGamepadKeyHandler = rememberUpdatedState(newValue = { e: KeyEvent -> handleGamepadKey(e) })
    DisposableEffect(activity) {
        val registered: (KeyEvent) -> Boolean = { e -> currentGamepadKeyHandler.value(e) }
        if (activity is MainActivity) activity.gamepadKeyHandler = registered
        onDispose {
            if (activity is MainActivity && activity.gamepadKeyHandler === registered) {
                activity.gamepadKeyHandler = null
            }
        }
    }

    // 导航到播放页时启动进度更新协程
    LaunchedEffect(isPlaying, selectedTab) {
        if (selectedTab == 1) {
            while (isPlaying) {
                playerViewModel.updateProgress()
                delay(1000)
            }
        }
    }

    val navItems = remember {
        listOf(
            Icons.Default.LibraryMusic to strings.musicLibrary,
            Icons.Default.MusicNote to strings.play,
            Icons.Default.Settings to strings.settings
        )
    }

    // 避让系统导航栏：开启后底部导航栏上移（不用 remember，确保设置变更后立即生效）
    val avoidNavContext = LocalContext.current
    val avoidNavBar = PlayerStateManager(avoidNavContext).isAvoidNavBar()
    val navBarExtraHeight = if (avoidNavBar) 48.dp else 0.dp

    // ===== 折叠屏外屏（Z Flip5 748×720）适配 =====
    // 检测到外屏且开关开启时启用专属安全区：顶部留白防贴边，右/底避让摄像头死区
    val flipAdaptEnabled by playerViewModel.flipAdaptEnabled.collectAsState()
    val isFlipCover = remember(avoidNavContext) { CoverScreenAdapter.isFlipCoverScreen(avoidNavContext) }
    val flipActive = flipAdaptEnabled && isFlipCover
    val flipDensity = avoidNavContext.resources.displayMetrics.density
    val flipWinSize = remember(isFlipCover) { CoverScreenAdapter.currentWindowSizePx(avoidNavContext) }
    val flipTopPad = if (flipActive) CoverScreenAdapter.Insets.topPadDp.dp else 0.dp
    val flipEndAvoid = if (flipActive) (flipWinSize.first / flipDensity * CoverScreenAdapter.Insets.endAvoidFraction).dp else 0.dp
    val flipBottomAvoid = if (flipActive) (flipWinSize.second / flipDensity * CoverScreenAdapter.Insets.bottomAvoidFraction).dp else 0.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(walkmanTheme.backgroundColor),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                containerColor = Color.Transparent,
                modifier = Modifier
                    .fillMaxSize()
                    .background(walkmanTheme.backgroundColor)
                    .drawBehind {
                        // 播放页背景统一铺满整个窗口：金属渐变覆盖顶部留白/底部导航栏，消除外屏上下白边
                        if (showMetalBackground) {
                            walkmanTheme.metallicHighlightBrush(size)?.let { drawRect(brush = it, size = size) }
                            walkmanTheme.metallicSheenBrush()?.let { drawRect(brush = it, size = size) }
                            walkmanTheme.metallicVignetteBrush(size)?.let { drawRect(brush = it, size = size) }
                        }
                    },
                bottomBar = {
                    AnimatedVisibility(
                        visible = selectedTab != 1 || !isFullScreen,
                        enter = fadeIn(animationSpec = tween(250, easing = FastOutSlowInEasing)),
                        exit = fadeOut(animationSpec = tween(200, easing = FastOutSlowInEasing))
                    ) {
                        // 播放页背景为整体金属渐变，导航栏透明以保持连续；其他页面保持纯色
                        val barBg = if (showMetalBackground) Color.Transparent else walkmanTheme.backgroundColor
                        Column(modifier = Modifier.background(barBg)) {
                        NavigationBar(
                            containerColor = barBg,
                            contentColor = walkmanTheme.textColor,
                            windowInsets = WindowInsets(0, 0, 0, 0),
                            // 外屏模式：右侧避让摄像头死区，把三个 tab 推回可触摸区
                            modifier = Modifier.height(41.dp).padding(end = flipEndAvoid)
                        ) {
                            navItems.forEachIndexed { index, (icon, label) ->
                                NavigationBarItem(
                                    icon = {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = label,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    },
                                    label = null,
                                    selected = selectedTab == index,
                                    onClick = { selectedTab = index },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = walkmanTheme.primaryColor,
                                        unselectedIconColor = walkmanTheme.textColor.copy(alpha = 0.55f),
                                        indicatorColor = walkmanTheme.primaryColor.copy(alpha = 0.12f)
                                    ),
                                    modifier = Modifier.height(52.dp)
                                )
                            }
                        }
                        // 避让空白区：将导航栏与系统按键隔开
                        if (navBarExtraHeight > 0.dp) {
                            Spacer(modifier = Modifier
                                .fillMaxWidth()
                                .height(navBarExtraHeight)
                                .background(barBg))
                        }
                        }
                    }
                }
            ) { padding ->
                // 外屏模式：顶部统一留白，避免内容贴边（外屏无状态栏，statusBarsPadding 为 0）
                // swipeToSwitchTab：左右滑动在 音乐库 ↔ 播放页 ↔ 设置页 之间切换
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = flipTopPad)
                        .swipeToSwitchTab(
                            selectedTab = selectedTab,
                            onSwipeLeft = {
                                if (selectedTab < 2) {
                                    LogManager.i("TabSwipe", "左滑: $selectedTab -> ${selectedTab + 1}")
                                    selectedTab++
                                }
                            },
                            onSwipeRight = {
                                if (selectedTab > 0) {
                                    LogManager.i("TabSwipe", "右滑: $selectedTab -> ${selectedTab - 1}")
                                    selectedTab--
                                }
                            }
                        )
                ) {
                    when (selectedTab) {
                        0 -> {
                            LibraryTab(
                                libraryViewModel = libraryViewModel,
                                playerViewModel = playerViewModel,
                                equalizerViewModel = equalizerViewModel,
                                padding = padding,
                                onSwitchToNowPlaying = { selectedTab = 1 }
                            )
                        }
                        1 -> {
                            if (nowPlayingFirstRender) {
                                nowPlayingFirstRender = false
                                LogManager.i("Startup_Timing", "┌── 首次渲染 NowPlayingScreen")
                            }
                            NowPlayingTab(
                                playerViewModel = playerViewModel,
                                walkmanTheme = walkmanTheme,
                                isFullScreen = isFullScreen,
                                padding = padding,
                                onFullScreenChange = { fs ->
                                    isFullScreen = fs
                                    if (!fs) showLyricsOverlay = false
                                },
                                onBackToLibrary = { selectedTab = 0 },
                                showLyricsOverlay = showLyricsOverlay,
                                onToggleLyrics = { showLyricsOverlay = !showLyricsOverlay }
                            )
                        }
                        2 -> {
                            SettingsTab(
                                playerViewModel = playerViewModel,
                                libraryViewModel = libraryViewModel,
                                padding = padding,
                                onBackToNowPlaying = { selectedTab = 1 }
                            )
                        }
                    }
                }
            }
        }

        // 外屏调试网格：坐标线 + 死区（红）/安全区（绿框）示意，用于真机截图校准
        // 开关：设置 → 屏幕比例 → 长按分辨率框
        if (flipActive && CoverScreenAdapter.isDebugGridEnabled(avoidNavContext)) {
            FlipDebugGridOverlay(modifier = Modifier.fillMaxSize())
        }
    }
}

/**
 * 主页面水平滑动切换：左滑（手指从右往左）到下一个页面，右滑到上一个页面。
 *
 * 顺序为 音乐库(0) → 播放页(1) → 设置页(2)，所以在播放页左滑进设置、右滑回音乐库；
 * 在音乐库左滑回播放页、设置页右滑回播放页。
 *
 * 子级已消费的水平拖动（Slider、horizontalScroll、全屏播放页的划动手势等）
 * 会让 detectHorizontalDragGestures 自动取消，不会与页面内操作冲突。
 */
private fun Modifier.swipeToSwitchTab(
    selectedTab: Int,
    onSwipeLeft: () -> Unit,
    onSwipeRight: () -> Unit
): Modifier = this.pointerInput(selectedTab) {
    // 触发阈值：屏幕宽度的 18%，两侧窄屏/外屏都能自然触发
    val threshold = size.width * 0.18f
    var totalX = 0f
    detectHorizontalDragGestures(
        onDragStart = { totalX = 0f },
        onHorizontalDrag = { _, dragAmount -> totalX += dragAmount },
        onDragEnd = {
            when {
                totalX <= -threshold -> onSwipeLeft()
                totalX >= threshold -> onSwipeRight()
            }
        }
    )
}

/** 外屏安全区调试网格（仅 Flip5 校准用）：10% 坐标线 + 右下死区红色示意 + 安全区绿框 */
@Composable
private fun FlipDebugGridOverlay(modifier: Modifier = Modifier) {
    val endF = CoverScreenAdapter.Insets.endAvoidFraction
    val bottomF = CoverScreenAdapter.Insets.bottomAvoidFraction
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // 10% 网格线
        val gridColor = Color.White.copy(alpha = 0.25f)
        for (i in 1..9) {
            val x = w * i / 10f
            val y = h * i / 10f
            drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
            drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
        }
        // 死区：右下角矩形（摄像头缺口估算区）
        val deadLeft = w * (1f - endF)
        val deadTop = h * (1f - bottomF)
        drawRect(Color.Red.copy(alpha = 0.22f), topLeft = Offset(deadLeft, deadTop), size = Size(w - deadLeft, h - deadTop))
        // 死区边界延长线（方便截图读数）
        drawLine(Color.Red, Offset(0f, deadTop), Offset(w, deadTop), strokeWidth = 2f)
        drawLine(Color.Red, Offset(deadLeft, 0f), Offset(deadLeft, h), strokeWidth = 2f)
        // 安全区边框
        drawRect(Color.Green.copy(alpha = 0.9f), topLeft = Offset.Zero, size = Size(deadLeft, deadTop), style = Stroke(width = 3f))
    }
}

// ─── Tab 包装 Composable（隔离状态读取，减少 MainContent 全函数重组） ───

@Composable
private fun LibraryTab(
    libraryViewModel: LibraryViewModel,
    playerViewModel: PlayerViewModel,
    equalizerViewModel: EqualizerViewModel,
    padding: PaddingValues,
    onSwitchToNowPlaying: () -> Unit
) {
    val currentSong by playerViewModel.currentSong.collectAsState()
    val isPlaying by playerViewModel.isPlaying.collectAsState()

    LibraryScreen(
        libraryViewModel = libraryViewModel,
        currentSongId = currentSong?.id,
        isPlaying = isPlaying,
        onSongClick = { song, folderSongs ->
            val clickT0 = System.currentTimeMillis()
            LogManager.i("MainClick", "[${song.id}] 点击歌曲: ${song.title}")
            // 清空搜索查询，确保返回音乐库时显示所有文件夹
            libraryViewModel.search("")
            val playlist = if (!folderSongs.isNullOrEmpty()) {
                folderSongs
            } else {
                libraryViewModel.songs.value
            }
            val realIndex = playlist.indexOfFirst { it.id == song.id }
            if (realIndex < 0) return@LibraryScreen
            playerViewModel.setPlaylist(playlist, realIndex)
            playerViewModel.equalizerController?.let {
                equalizerViewModel.loadFromController(it)
            }
            onSwitchToNowPlaying()
            val switchElapsed = System.currentTimeMillis() - clickT0
            LogManager.i("MainClick", "[${song.id}] 切换到播放页, 耗时=${switchElapsed}ms")
        },
        onSortChanged = { sortedSongs, currentIndex ->
            playerViewModel.reorderPlaylist(sortedSongs, currentIndex)
        },
        onBackToNowPlaying = { onSwitchToNowPlaying() },
        modifier = Modifier.padding(padding)
    )
}

@Composable
private fun NowPlayingTab(
    playerViewModel: PlayerViewModel,
    walkmanTheme: PlayerTheme,
    isFullScreen: Boolean,
    padding: PaddingValues,
    onFullScreenChange: (Boolean) -> Unit,
    onBackToLibrary: () -> Unit,
    showLyricsOverlay: Boolean = false,
    onToggleLyrics: () -> Unit = {}
) {
    val currentSong by playerViewModel.currentSong.collectAsState()
    val isPlaying by playerViewModel.isPlaying.collectAsState()
    val currentPosition by playerViewModel.currentPosition.collectAsState()
    val duration by playerViewModel.duration.collectAsState()
    val playMode by playerViewModel.playMode.collectAsState()
    val lyricsFontScale by playerViewModel.lyricsFontScale.collectAsState()
    val playbackSpeed by playerViewModel.playbackSpeed.collectAsState()
    val portraitMode by playerViewModel.portraitMode.collectAsState()
    val simplifiedDisplay by playerViewModel.simplifiedDisplay.collectAsState()
    val autoRotate by playerViewModel.autoRotate.collectAsState()
    val playlist by playerViewModel.playlist.collectAsState()
    val currentIndex = playlist.indexOfFirst { it.id == currentSong?.id }.coerceAtLeast(0)
    val playlistSize = playlist.size
    val coverSizePercent by playerViewModel.coverSizePercent.collectAsState()
    val configuration = LocalConfiguration.current
    // 自动识别方向时根据屏幕宽高比决定，否则使用手动设置
    val effectivePortraitMode = if (autoRotate) {
        configuration.screenWidthDp < configuration.screenHeightDp
    } else {
        portraitMode
    }

    NowPlayingScreen(
        song = currentSong,
        isPlaying = isPlaying,
        currentPosition = currentPosition,
        duration = duration,
        playMode = playMode,
        playerTheme = walkmanTheme,
        isFullScreen = isFullScreen,
        showLyricsOverlay = showLyricsOverlay,
        onToggleLyrics = onToggleLyrics,
        lyricsFontScale = lyricsFontScale,
        playbackSpeed = playbackSpeed,
        isPortraitMode = effectivePortraitMode,
        currentIndex = currentIndex,
        playlistSize = playlistSize,
        coverSizePercent = coverSizePercent,
        simplifiedDisplay = simplifiedDisplay,
        onSpeedChange = { playerViewModel.setPlaybackSpeed(it) },
        onPlayPause = { playerViewModel.togglePlayPause() },
        onNext = { playerViewModel.playNext() },
        onPrevious = { playerViewModel.playPrevious() },
        onSeek = { playerViewModel.seekTo(it) },
        onTogglePlayMode = { playerViewModel.togglePlayMode() },
        onFullScreenChange = onFullScreenChange,
        onBackToLibrary = onBackToLibrary,
        modifier = Modifier.padding(padding)
    )
}

@Composable
private fun SettingsTab(
    playerViewModel: PlayerViewModel,
    libraryViewModel: LibraryViewModel,
    padding: PaddingValues,
    onBackToNowPlaying: () -> Unit
) {
    @Suppress("UnstableApiUsage")
    val audioSessionId = playerViewModel.player.audioSessionId
    SettingsScreen(
        playerViewModel = playerViewModel,
        libraryViewModel = libraryViewModel,
        audioSessionId = audioSessionId,
        onBackToNowPlaying = onBackToNowPlaying,
        modifier = Modifier.padding(padding)
    )
}