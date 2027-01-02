package com.example.mumuplayer

import com.example.mumuplayer.data.LogManager

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts

import androidx.compose.ui.graphics.Color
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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import android.view.WindowManager
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mumuplayer.data.model.PlayerTheme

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

    // ===== 遥控/手柄全局按键（入口 MainActivity.dispatchKeyEvent）=====
    // TV 方案：MENU 短按=三页循环 · BACK 短按=退全屏/双击退出 · OK 短按=播放暂停, 长按=全屏切换 ·
    // 播放页 ↑=切播放模式 · ↓=收藏 · ←→=快退/快进(双击切歌) · 手柄 X=收藏 Y=模式
    // （电视上长按 BACK/MENU 不可用，模式/收藏已改绑 ↑/↓ 单按）
    val gamepadContext = LocalContext.current

    // ===== TV 遥控器专用状态 =====
    // 长按检测：DOWN 记时间，UP 时判断时长是否 >= 阈值
    var backDownTime by remember { mutableLongStateOf(0L) }
    var menuDownTime by remember { mutableLongStateOf(0L) }
    var okDownTime by remember { mutableLongStateOf(0L) }
    val longPressThreshold = 600L // ms
    // BACK 双击退出检测（播放页 2s 内两次短按 BACK → 退出）
    var lastBackAt by remember { mutableLongStateOf(0L) }
    // 播放页 ←/→ 双击切歌（500ms 内同方向二次按下 → 切歌）
    var lastSeekLeftAt by remember { mutableLongStateOf(0L) }
    var lastSeekRightAt by remember { mutableLongStateOf(0L) }

    fun seekRelativeBy(deltaMs: Long) {
        var target = playerViewModel.currentPosition.value + deltaMs
        if (target < 0L) target = 0L
        val dur = playerViewModel.duration.value
        if (dur > 0L && target > dur) target = dur
        playerViewModel.seekTo(target)
    }

    // 保留 adjustMediaVolume 供其他潜在调用（TV 音量由系统遥控器控制，不在此处理）

    fun handleGamepadKey(event: KeyEvent): Boolean {
        // AndroidTV 强制启用遥控/手柄分发
        val kc = event.keyCode
        val down = event.action == KeyEvent.ACTION_DOWN
        val up = event.action == KeyEvent.ACTION_UP
        val firstDown = down && event.repeatCount == 0
        val now = android.os.SystemClock.uptimeMillis()

        // ---- MENU: 短按切页循环 · 长按(播放页)=收藏 ----
        if (kc == KeyEvent.KEYCODE_MENU) {
            if (firstDown) menuDownTime = now
            if (up && menuDownTime > 0L) {
                val hold = now - menuDownTime
                menuDownTime = 0L
                if (hold >= longPressThreshold && selectedTab == 1) {
                    // 长按 MENU: 收藏当前曲
                    val song = playerViewModel.currentSong.value
                    if (song != null) FavoritesManager(gamepadContext).toggle(song.id)
                    LogManager.i("TvKey", "MENU long(${hold}ms) → 收藏")
                } else {
                    // 短按: 切页循环
                    selectedTab = (selectedTab + 1) % 3
                    isFullScreen = false
                    showLyricsOverlay = false
                    LogManager.i("TvKey", "MENU → tab=$selectedTab")
                }
            }
            return true
        }

        // ---- BACK: 播放页短按=双击退出 / 全屏退出; 长按(播放页)=切换播放模式 ----
        if (kc == KeyEvent.KEYCODE_BACK) {
            // 音乐库/设置页: 不消费任何 BACK 事件，让系统 BackHandler 正常触发
            // (isFullScreen 仅在 tab==1 时为 true，此处安全直接放行)
            if (selectedTab == 0 || selectedTab == 2) return false

            if (firstDown) backDownTime = now
            if (up && backDownTime > 0L) {
                val hold = now - backDownTime
                backDownTime = 0L
                if (hold >= longPressThreshold && selectedTab == 1) {
                    // 长按 BACK: 播放页切换播放模式
                    playerViewModel.togglePlayMode()
                    LogManager.i("TvKey", "BACK long(${hold}ms) → 切模式")
                } else {
                    // 短按 BACK
                    if (isFullScreen) {
                        isFullScreen = false
                        showLyricsOverlay = false
                        LogManager.i("TvKey", "BACK → exit fullscreen")
                    } else if (selectedTab == 1) {
                        // 播放页: 双击 BACK 退出应用
                        if (now - lastBackAt <= 2000L) {
                            LogManager.i("TvKey", "BACK×2 → exit app")
                            try { gamepadContext.stopService(Intent(gamepadContext, MusicService::class.java)) } catch (_: Exception) {}
                            (activity as? android.app.Activity)?.finishAffinity()
                        } else {
                            lastBackAt = now
                            Toast.makeText(gamepadContext, "再按一次返回键退出", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            return true
        }

        // ---- 音乐库页：方向键 / OK 交给 LibraryScreen（它持有游标） ----
        if (selectedTab == 0 && LibraryKeyBridge.handle(event)) return true

        // ---- 确认键映射：DPAD_CENTER / ENTER / NUMPAD_ENTER / BUTTON_A ----
        val isConfirm = kc == KeyEvent.KEYCODE_DPAD_CENTER ||
                kc == KeyEvent.KEYCODE_ENTER ||
                kc == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                kc == KeyEvent.KEYCODE_BUTTON_A

        // ---- OK: 短按=播放/暂停; 长按(播放页)=全屏切换 ----
        if (isConfirm) {
            if (firstDown) okDownTime = now
            if (up && okDownTime > 0L) {
                val hold = now - okDownTime
                okDownTime = 0L
                if (hold >= longPressThreshold && (selectedTab == 1 || isFullScreen)) {
                    // 长按 OK: 切换全屏
                    isFullScreen = !isFullScreen
                    if (!isFullScreen) showLyricsOverlay = false
                    LogManager.i("TvKey", "OK long(${hold}ms) → fullscreen=$isFullScreen")
                } else {
                    // 短按: 播放/暂停
                    if (selectedTab == 1 || isFullScreen) {
                        playerViewModel.togglePlayPause()
                        return true
                    }
                    // 其他页不消费，让 Compose 焦点元素响应点击
                    return false
                }
            }
            if (selectedTab == 1 || isFullScreen) return true
            return false
        }

        if (selectedTab == 1 || isFullScreen) {
            // 播放页/全屏 TV 方案（两者统一）：
            // ↑ = 切换播放模式 · ↓ = 收藏/取消收藏（电视遥控器上长按 BACK/MENU 不可用，改用单按方向键）
            // ←→ → 快退/快进 10 秒；双击←→ 上一首/下一首
            when {
                kc == KeyEvent.KEYCODE_DPAD_UP -> {
                    if (firstDown) {
                        playerViewModel.togglePlayMode()
                        LogManager.i("TvKey", "↑ → 切播放模式")
                    }
                    return true
                }
                kc == KeyEvent.KEYCODE_DPAD_DOWN -> {
                    if (firstDown) {
                        val song = playerViewModel.currentSong.value
                        if (song != null) {
                            val added = FavoritesManager(gamepadContext).toggle(song.id)
                            Toast.makeText(
                                gamepadContext,
                                if (added) "已收藏: ${song.title}" else "已取消收藏: ${song.title}",
                                Toast.LENGTH_SHORT
                            ).show()
                            LogManager.i("TvKey", "↓ → 收藏=$added")
                        }
                    }
                    return true
                }
                kc == KeyEvent.KEYCODE_DPAD_LEFT -> {
                    if (firstDown) {
                        if (now - lastSeekLeftAt <= 500L) {
                            lastSeekLeftAt = 0L
                            playerViewModel.playPrevious()
                            LogManager.i("TvKey", "←×2 → 上一首")
                        } else {
                            lastSeekLeftAt = now
                            seekRelativeBy(-10_000L)
                        }
                    }
                    return true
                }
                kc == KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (firstDown) {
                        if (now - lastSeekRightAt <= 500L) {
                            lastSeekRightAt = 0L
                            playerViewModel.playNext()
                            LogManager.i("TvKey", "→×2 → 下一首")
                        } else {
                            lastSeekRightAt = now
                            seekRelativeBy(10_000L)
                        }
                    }
                    return true
                }
                kc == KeyEvent.KEYCODE_BUTTON_X -> {
                    if (firstDown) {
                        val song = playerViewModel.currentSong.value
                        if (song != null) FavoritesManager(gamepadContext).toggle(song.id)
                    }
                    return true
                }
                kc == KeyEvent.KEYCODE_BUTTON_Y -> {
                    if (firstDown) playerViewModel.togglePlayMode()
                    return true
                }
                else -> return false
            }
        }

        if (selectedTab == 2) {
            // 设置页：↑↓←→ OK 全部不拦截 → 交给 Compose 默认焦点遍历与点击
            // BACK / MENU 已在上面处理
            return false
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

    // TV 场景无需导航栏避让/外屏适配，保留 context 给其他逻辑使用
    val avoidNavContext = LocalContext.current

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
                            modifier = Modifier.height(41.dp)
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

                        }
                    }
                }
            ) { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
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
    val simplifiedDisplay by playerViewModel.simplifiedDisplay.collectAsState()
    val playlist by playerViewModel.playlist.collectAsState()
    val currentIndex = playlist.indexOfFirst { it.id == currentSong?.id }.coerceAtLeast(0)
    val playlistSize = playlist.size
    val coverSizePercent by playerViewModel.coverSizePercent.collectAsState()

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