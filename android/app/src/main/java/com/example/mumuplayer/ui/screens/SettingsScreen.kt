package com.example.mumuplayer.ui.screens

import android.media.audiofx.AudioEffect
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import android.os.Build
import android.graphics.Point
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.activity.compose.BackHandler
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TextButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.IconButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mumuplayer.data.lyrics.AlbumArtFetcher
import com.example.mumuplayer.data.lyrics.AlbumArtSourceManager
import com.example.mumuplayer.data.lyrics.AlbumArtWriter
import com.example.mumuplayer.data.lyrics.SourceOrderManager
import com.example.mumuplayer.data.repository.LyricsFontSizeSettings
import com.example.mumuplayer.data.model.Song
import com.example.mumuplayer.data.model.PlayerTheme
import com.example.mumuplayer.data.model.ScreenRatio
import com.example.mumuplayer.data.model.resolveAlbumArtUri
import com.example.mumuplayer.data.repository.PlayerStateManager
import com.example.mumuplayer.player.MusicService
import com.example.mumuplayer.ui.viewmodel.LibraryViewModel
import com.example.mumuplayer.ui.viewmodel.PlayerViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.mumuplayer.data.LogManager
import com.example.mumuplayer.data.LogSettings
import com.example.mumuplayer.R
import com.example.mumuplayer.data.localization.Language
import com.example.mumuplayer.data.localization.currentAppStrings
import com.example.mumuplayer.data.device.CoverScreenAdapter
import java.util.HashMap

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith

private const val SETTINGS_TAG = "SettingsScreen"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    playerViewModel: PlayerViewModel,
    libraryViewModel: LibraryViewModel,
    audioSessionId: Int = 0,
    onBackToNowPlaying: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val currentThemeId by playerViewModel.themeRepository.currentThemeId.collectAsState(initial = "classic_black")
    val songs by libraryViewModel.songs.collectAsState()
    val isScanning by libraryViewModel.isScanning.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val sourceOrderManager = remember { SourceOrderManager(context) }
    var showThemePage by remember { mutableStateOf(false) }
    var showCustomThemePage by remember { mutableStateOf(false) }
    var showGuidePage by remember { mutableStateOf(false) }
    var showAboutPage by remember { mutableStateOf(false) }
    var showLyricsPage by remember { mutableStateOf(false) }
    var showLyricsCoverPage by remember { mutableStateOf(false) }
    var showNasPage by remember { mutableStateOf(false) }
    var showRatioPage by remember { mutableStateOf(false) }
    var showBatchCoverPage by remember { mutableStateOf(false) }
    var showManualScanPage by remember { mutableStateOf(false) }
    var showAlbumArtPage by remember { mutableStateOf(false) }
    var showLyricsFontSizePage by remember { mutableStateOf(false) }
    var showLanguagePage by remember { mutableStateOf(false) }
    var showSkipSmallFolderPage by remember { mutableStateOf(false) }
    var showSleepTimerPage by remember { mutableStateOf(false) }
    // 根页 6 项分组：null=根页；ui/audio/func/media/data=对应分组页（与 H700/MIYOO 同一分组逻辑）
    var settingsGroup by remember { mutableStateOf<String?>(null) }
    // 设置页焦点管理（手柄/方向键操作时）：
    // 分组页内容离场后 Compose 会把焦点丢给第一个可聚焦节点（底部导航「音乐库」），看着像跳页。
    // 进分组页时清掉这个漂走的焦点；B 返回时把焦点还给刚才的分组行。
    val focusManager = LocalFocusManager.current
    val groupFocusRequesters = remember {
        mapOf(
            "ui" to FocusRequester(), "audio" to FocusRequester(),
            "func" to FocusRequester(), "media" to FocusRequester(), "data" to FocusRequester()
        )
    }
    var lastSettingsGroup by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(settingsGroup) {
        val g = settingsGroup
        if (g != null) {
            lastSettingsGroup = g
            focusManager.clearFocus()
        } else if (lastSettingsGroup != null) {
            val back = lastSettingsGroup
            lastSettingsGroup = null
            withFrameNanos { }
            runCatching { groupFocusRequesters[back]?.requestFocus() }
        }
    }
    val mainScrollState = rememberScrollState()
    var refreshToggle by remember { mutableStateOf(false) }

    // 系统返回手势：二级页→回到所在分组/设置首页，设置首页→跳转播放页
    val hasDetailPage = showThemePage || showCustomThemePage || showGuidePage || showAboutPage ||
            showLyricsPage || showLyricsCoverPage || showNasPage || showRatioPage ||
            showBatchCoverPage || showManualScanPage || showAlbumArtPage || showLyricsFontSizePage || showLanguagePage || showSkipSmallFolderPage || showSleepTimerPage
    val isInSubPage = hasDetailPage || settingsGroup != null
    BackHandler(enabled = isInSubPage) {
        if (hasDetailPage) {
            showThemePage = false
            showCustomThemePage = false
            showGuidePage = false
            showAboutPage = false
            showLyricsPage = false
            showLyricsCoverPage = false
            showNasPage = false
            showRatioPage = false
            showBatchCoverPage = false
            showManualScanPage = false
            showAlbumArtPage = false
            showLyricsFontSizePage = false
            showLanguagePage = false
            showSkipSmallFolderPage = false
            showSleepTimerPage = false
        } else {
            settingsGroup = null
        }
    }
    BackHandler(enabled = !isInSubPage) {
        onBackToNowPlaying()
    }
    val enabledSources = remember(sourceOrderManager, refreshToggle) {
        sourceOrderManager.getEnabledSources()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            SettingsTopAppBar(
                showThemePage = showThemePage,
                showCustomThemePage = showCustomThemePage,
                showGuidePage = showGuidePage,
                showAboutPage = showAboutPage,
                showLyricsPage = showLyricsPage,
                showLyricsCoverPage = showLyricsCoverPage,
                showNasPage = showNasPage,
                showRatioPage = showRatioPage,
                showBatchCoverPage = showBatchCoverPage,
                showManualScanPage = showManualScanPage,
                showAlbumArtPage = showAlbumArtPage,
                showLyricsFontSizePage = showLyricsFontSizePage,
                showLanguagePage = showLanguagePage,
                showSkipSmallFolderPage = showSkipSmallFolderPage,
                showSleepTimerPage = showSleepTimerPage,
                settingsGroup = settingsGroup,
                onBack = {
                    if (hasDetailPage) {
                        showThemePage = false
                        showCustomThemePage = false
                        showGuidePage = false
                        showAboutPage = false
                        showLyricsPage = false
                        showLyricsCoverPage = false
                        showNasPage = false
                        showRatioPage = false
                        showBatchCoverPage = false
                        showManualScanPage = false
                        showAlbumArtPage = false
                        showLyricsFontSizePage = false
                        showLanguagePage = false
                        showSkipSmallFolderPage = false
                        showSleepTimerPage = false
                    } else {
                        settingsGroup = null
                    }
                }
            )
        },
        modifier = modifier
    ) { padding ->
        SettingsPageContent(
            padding = padding,
            showThemePage = showThemePage,
            showCustomThemePage = showCustomThemePage,
            showGuidePage = showGuidePage,
            showAboutPage = showAboutPage,
            showLyricsPage = showLyricsPage,
            showLyricsCoverPage = showLyricsCoverPage,
            showNasPage = showNasPage,
            showRatioPage = showRatioPage,
            showBatchCoverPage = showBatchCoverPage,
            showManualScanPage = showManualScanPage,
            currentThemeId = currentThemeId,
            showAlbumArtPage = showAlbumArtPage,
            showLyricsFontSizePage = showLyricsFontSizePage,
            showLanguagePage = showLanguagePage,
            showSkipSmallFolderPage = showSkipSmallFolderPage,
            showSleepTimerPage = showSleepTimerPage,
            settingsGroup = settingsGroup,
            onSelectGroup = { settingsGroup = it },
            groupFocusRequesters = groupFocusRequesters,
            mainScrollState = mainScrollState,
            songs = songs,
            isScanning = isScanning,
            scope = scope,
            context = context,
            sourceOrderManager = sourceOrderManager,
            refreshToggle = refreshToggle,
            enabledSources = enabledSources,
            audioSessionId = audioSessionId,
            libraryViewModel = libraryViewModel,
            playerViewModel = playerViewModel,
            onShowNasPage = { showNasPage = true },
            onShowThemePage = { showThemePage = true },
            onShowCustomThemePage = { showCustomThemePage = true },
            onShowGuidePage = { showGuidePage = true },
            onShowAboutPage = { showAboutPage = true },
            onShowLyricsPage = { showLyricsPage = true },
            onShowLyricsCoverPage = { showLyricsCoverPage = true },
            onShowRatioPage = { showRatioPage = true },
            onShowBatchCoverPage = { showBatchCoverPage = true },
            onShowManualScanPage = { showManualScanPage = true },
            onShowAlbumArtPage = { showAlbumArtPage = true },
            onShowLyricsFontSizePage = { showLyricsFontSizePage = true },
            onShowLanguagePage = { showLanguagePage = true },
            onShowSkipSmallFolderPage = { showSkipSmallFolderPage = true },
            onShowSleepTimerPage = { showSleepTimerPage = true }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsTopAppBar(
    showThemePage: Boolean,
    showCustomThemePage: Boolean,
    showGuidePage: Boolean,
    showAboutPage: Boolean,
    showLyricsPage: Boolean,
    showLyricsCoverPage: Boolean,
    showNasPage: Boolean,
    showRatioPage: Boolean,
    showBatchCoverPage: Boolean,
    showManualScanPage: Boolean,
    showAlbumArtPage: Boolean,
    showLyricsFontSizePage: Boolean,
    showLanguagePage: Boolean,
    showSkipSmallFolderPage: Boolean,
    showSleepTimerPage: Boolean,
    settingsGroup: String?,
    onBack: () -> Unit
) {
    val strings = currentAppStrings()
    Column(modifier = Modifier.statusBarsPadding().padding(top = 1.dp)) {
    TopAppBar(
        title = {
            Text(
                when {
                    showCustomThemePage -> strings.customThemeColor
                    showThemePage -> strings.themeSettings
                    showGuidePage -> strings.userGuide
                    showAboutPage -> strings.about
                    showLyricsPage -> strings.lyricsSource
                    showLyricsCoverPage -> strings.lyricsCoverManage
                    showNasPage -> strings.nasNetworkMusic
                    showRatioPage -> strings.screenSizeRatio
                    showBatchCoverPage -> strings.batchFetchCover
                    showManualScanPage -> strings.manualScan
                    showAlbumArtPage -> strings.coverSource
                    showLyricsFontSizePage -> strings.lyricsFontSize
                    showLanguagePage -> strings.language
                    showSkipSmallFolderPage -> strings.skipFewSongs
                    showSleepTimerPage -> strings.sleepTimer
                    settingsGroup == "ui" -> strings.uiSettings
                    settingsGroup == "audio" -> strings.audioSettings
                    settingsGroup == "func" -> strings.functionSettings
                    settingsGroup == "media" -> strings.lyricsAndCover
                    settingsGroup == "data" -> strings.dataAndAbout
                    else -> strings.settings
                }
            )
        },
        navigationIcon = {
            if (showThemePage || showCustomThemePage || showGuidePage || showAboutPage || showLyricsPage || showLyricsCoverPage || showNasPage || showRatioPage || showBatchCoverPage || showManualScanPage || showAlbumArtPage || showLyricsFontSizePage || showLanguagePage || showSkipSmallFolderPage || showSleepTimerPage || settingsGroup != null) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = strings.back
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        windowInsets = WindowInsets(0, 0, 0, 0)
    )
    }
}

@Composable
private fun SettingsPageContent(
    padding: PaddingValues,
    showThemePage: Boolean,
    showCustomThemePage: Boolean,
    showGuidePage: Boolean,
    showAboutPage: Boolean,
    showLyricsPage: Boolean,
    showLyricsCoverPage: Boolean,
    showNasPage: Boolean,
    showRatioPage: Boolean,
    showBatchCoverPage: Boolean,
    showManualScanPage: Boolean,
    showAlbumArtPage: Boolean,
    showLyricsFontSizePage: Boolean,
    showLanguagePage: Boolean,
    showSkipSmallFolderPage: Boolean,
    showSleepTimerPage: Boolean,
    settingsGroup: String?,
    onSelectGroup: (String?) -> Unit,
    groupFocusRequesters: Map<String, FocusRequester> = emptyMap(),
    mainScrollState: androidx.compose.foundation.ScrollState,
    currentThemeId: String,
    songs: List<Song>,
    isScanning: Boolean,
    scope: CoroutineScope,
    context: android.content.Context,
    sourceOrderManager: SourceOrderManager,
    refreshToggle: Boolean,
    enabledSources: List<String>,
    audioSessionId: Int,
    libraryViewModel: LibraryViewModel,
    playerViewModel: PlayerViewModel,
    onShowNasPage: () -> Unit,
    onShowThemePage: () -> Unit,
    onShowCustomThemePage: () -> Unit,
    onShowGuidePage: () -> Unit,
    onShowAboutPage: () -> Unit,
    onShowLyricsPage: () -> Unit,
    onShowLyricsCoverPage: () -> Unit,
    onShowRatioPage: () -> Unit,
    onShowBatchCoverPage: () -> Unit,
    onShowManualScanPage: () -> Unit,
    onShowAlbumArtPage: () -> Unit,
    onShowLyricsFontSizePage: () -> Unit,
    onShowLanguagePage: () -> Unit,
    onShowSkipSmallFolderPage: () -> Unit,
    onShowSleepTimerPage: () -> Unit
) {
    // 计算当前页面状态，用于二级页面进出动画
    val currentSettingsPage = when {
        showCustomThemePage -> "custom_theme"
        showThemePage -> "theme"
        showGuidePage -> "guide"
        showAboutPage -> "about"
        showLyricsPage -> "lyrics_source"
        showLyricsCoverPage -> "lyrics_cover"
        showNasPage -> "nas"
        showRatioPage -> "ratio"
        showBatchCoverPage -> "batch_cover"
        showManualScanPage -> "manual_scan"
        showAlbumArtPage -> "album_art"
        showLyricsFontSizePage -> "lyrics_font_size"
        showLanguagePage -> "language"
        showSkipSmallFolderPage -> "skip_small_folder"
        showSleepTimerPage -> "sleep_timer"
        settingsGroup != null -> "group_$settingsGroup"
        else -> "main"
    }
    AnimatedContent(
        targetState = currentSettingsPage,
        transitionSpec = {
            val entering = initialState == "main" && targetState != "main"
            if (entering) {
                // 进入二级页：纯淡入淡出
                fadeIn(animationSpec = tween(150)).togetherWith(fadeOut(animationSpec = tween(100)))
            } else {
                // 返回主页：纯淡入淡出
                fadeIn(animationSpec = tween(150)).togetherWith(fadeOut(animationSpec = tween(100)))
            }
        },
        label = "settings_transition"
    ) { _ ->
        when {
            showCustomThemePage -> CustomThemePage(padding = padding, scope = scope, playerViewModel = playerViewModel)
            showThemePage -> ThemePage(padding = padding, currentThemeId = currentThemeId, scope = scope, playerViewModel = playerViewModel, onShowCustomTheme = onShowCustomThemePage)
            showGuidePage -> GuidePage(padding = padding, context = context)
            showAboutPage -> AboutPage(padding = padding, context = context)
            showLyricsPage -> LyricsSourcePage(padding = padding, sourceOrderManager = sourceOrderManager, refreshToggle = refreshToggle)
            showLyricsCoverPage -> LyricsCoverManagePage(padding = padding)
            showNasPage -> NasPage(padding = padding, libraryViewModel = libraryViewModel)
            showRatioPage -> RatioPage(padding = padding, playerViewModel = playerViewModel)
            showBatchCoverPage -> BatchCoverPage(padding = padding, context = context, libraryViewModel = libraryViewModel, scope = scope)
            showManualScanPage -> com.example.mumuplayer.ui.screens.components.ManualScanPage(padding = padding, libraryViewModel = libraryViewModel, context = context, scope = scope)
            showAlbumArtPage -> AlbumArtSourcePage(padding = padding, context = context)
            showLyricsFontSizePage -> LyricsFontSizePage(padding = padding, playerViewModel = playerViewModel)
            showLanguagePage -> LanguagePage(padding = padding, context = context)
            showSkipSmallFolderPage -> SkipSmallFolderPage(padding = padding, context = context, libraryViewModel = libraryViewModel)
            showSleepTimerPage -> SleepTimerPage(padding = padding, playerViewModel = playerViewModel)
            settingsGroup != null -> SettingsGroupPage(
                group = settingsGroup,
                padding = padding,
                songs = songs,
                isScanning = isScanning,
                currentThemeId = currentThemeId,
                enabledSources = enabledSources,
                audioSessionId = audioSessionId,
                context = context,
                scope = scope,
                playerViewModel = playerViewModel,
                libraryViewModel = libraryViewModel,
                onShowNasPage = onShowNasPage,
                onShowThemePage = onShowThemePage,
                onShowGuidePage = onShowGuidePage,
                onShowAboutPage = onShowAboutPage,
                onShowLyricsPage = onShowLyricsPage,
                onShowLyricsCoverPage = onShowLyricsCoverPage,
                onShowRatioPage = onShowRatioPage,
                onShowBatchCoverPage = onShowBatchCoverPage,
                onShowManualScanPage = onShowManualScanPage,
                onShowAlbumArtPage = onShowAlbumArtPage,
                onShowLyricsFontSizePage = onShowLyricsFontSizePage,
                onShowLanguagePage = onShowLanguagePage,
                onShowSkipSmallFolderPage = onShowSkipSmallFolderPage,
                onShowSleepTimerPage = onShowSleepTimerPage
            )
            else -> MainSettingsPage(
                padding = padding,
                mainScrollState = mainScrollState,
                songs = songs,
                isScanning = isScanning,
                currentThemeId = currentThemeId,
                enabledSources = enabledSources,
                audioSessionId = audioSessionId,
                context = context,
                scope = scope,
                playerViewModel = playerViewModel,
                libraryViewModel = libraryViewModel,
                onShowNasPage = onShowNasPage,
                onShowThemePage = onShowThemePage,
                onShowGuidePage = onShowGuidePage,
                onShowAboutPage = onShowAboutPage,
                onShowLyricsPage = onShowLyricsPage,
                onShowLyricsCoverPage = onShowLyricsCoverPage,
                onShowRatioPage = onShowRatioPage,
                onShowBatchCoverPage = onShowBatchCoverPage,
                onShowManualScanPage = onShowManualScanPage,
                onShowAlbumArtPage = onShowAlbumArtPage,
                onShowLyricsFontSizePage = onShowLyricsFontSizePage,
                onShowLanguagePage = onShowLanguagePage,
                onShowSkipSmallFolderPage = onShowSkipSmallFolderPage,
                onShowSleepTimerPage = onShowSleepTimerPage,
                onSelectGroup = onSelectGroup,
                groupFocusRequesters = groupFocusRequesters
            )
        }
    }
}

@Composable
private fun BatchCoverPage(
    padding: PaddingValues,
    context: android.content.Context,
    libraryViewModel: LibraryViewModel,
    scope: kotlinx.coroutines.CoroutineScope
) {
    val strings = currentAppStrings()
    val fetcher = remember { AlbumArtFetcher() }
    val writer = remember { AlbumArtWriter(context) }
    val albumArtSourceManager = remember { AlbumArtSourceManager(context) }
    var scanState by remember { mutableStateOf("idle") } // idle | scanning | fetching | done
    var totalSongs by remember { mutableIntStateOf(0) }
    var checkedCount by remember { mutableIntStateOf(0) }
    var coverlessSongs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var successCount by remember { mutableIntStateOf(0) }
    var failCount by remember { mutableIntStateOf(0) }
    var fetchProgress by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // ---- 说明框 ----
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .padding(horizontal = 12.dp, vertical = 20.dp)
        ) {
            Text(
                text = strings.batchCoverDesc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(16.dp))

        // ---- 开始扫描 ----
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(12.dp)
                .clickable(enabled = scanState == "idle") {
                    scanState = "scanning"
                    totalSongs = 0
                    checkedCount = 0
                    coverlessSongs = emptyList()
                    successCount = 0
                    failCount = 0
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            val TAG = "BatchCover"
                            val globalT0 = System.currentTimeMillis()
                            val allSongs = libraryViewModel.songs.value
                            totalSongs = allSongs.size
                            LogManager.i(TAG, "=== 开始批量检查 ${allSongs.size} 首歌曲 ===")

                            val noCover = mutableListOf<Song>()
                            var lastUiUpdate = 0L
                            val uiThrottleMs = 120L
                            val skipShortLong = com.example.mumuplayer.data.repository.PlayerStateManager(context).isSkipShortLongSongs()

                            for ((index, song) in allSongs.withIndex()) {
                                val now = System.currentTimeMillis()
                                if (now - lastUiUpdate > uiThrottleMs) {
                                    checkedCount = index + 1
                                    lastUiUpdate = now
                                }
                                // 视频一律不联网（「听视频」）
                                if (song.isVideo) continue
                                // 跳过异常时长歌曲（<15s 或 >12min）
                                if (skipShortLong && song.duration > 0 && (song.duration < 15_000L || song.duration > 720_000L)) {
                                    continue
                                }
                                if (!checkSongHasAlbumArt(song, context)) {
                                    noCover.add(song)
                                }
                            }
                            checkedCount = allSongs.size
                            coverlessSongs = noCover

                            LogManager.i(TAG, "第一阶段完成: 共 ${allSongs.size} 首, 无封面 ${noCover.size} 首, 耗时 ${System.currentTimeMillis() - globalT0}ms")

                            // 进入第二阶段
                            scanState = "fetching"
                            fetchProgress = 0

                            // 第二阶段：逐个获取封面（下载失败自动换源重试）
                            val order = albumArtSourceManager.getEnabledSources()
                            for ((i, song) in noCover.withIndex()) {
                                fetchProgress = i + 1
                                try {
                                    LogManager.d(TAG, "[$i/${noCover.size}] 获取封面: ${song.title} - ${song.artist}")
                                    var gotCover = false
                                    var skipSources = emptySet<String>()
                                    var lastException: Exception? = null
                                    while (!gotCover) {
                                        val pair = try {
                                            fetcher.fetchAlbumArtUrl(song.title, song.artist, order, skipSources = skipSources)
                                        } catch (e: Exception) {
                                            lastException = e
                                            null
                                        }
                                        if (pair == null) break
                                        val (sourceName, foundUrl) = pair
                                        val ok = writer.writeToSongFile(song.filePath, foundUrl)
                                        if (ok) {
                                            gotCover = true
                                            successCount++
                                            LogManager.i(TAG, "[$i/${noCover.size}] 成功($sourceName): ${song.title}")
                                        } else {
                                            skipSources = skipSources + sourceName
                                            LogManager.w(TAG, "[$i/${noCover.size}] 源\u00ab$sourceName\u00bb下载失败, 尝试下一个源...")
                                        }
                                    }
                                    if (!gotCover) {
                                        failCount++
                                        val reason = if (lastException != null) "${lastException::class.simpleName}: ${lastException.message}" else "所有源均无结果或下载失败"
                                        LogManager.w(TAG, "[$i/${noCover.size}] 获取失败: ${song.title} - $reason")
                                    }
                                } catch (e: Exception) {
                                    failCount++
                                    LogManager.e(TAG, "[$i/${noCover.size}] 获取失败: ${song.title}: ${e::class.simpleName}: ${e.message}")
                                }
                                val now2 = System.currentTimeMillis()
                                if (now2 - lastUiUpdate > uiThrottleMs) {
                                    // 更新进度
                                    lastUiUpdate = now2
                                }
                            }

                            LogManager.i(TAG, "批量获取完成: 成功 $successCount, 失败 $failCount, 总计耗时 ${System.currentTimeMillis() - globalT0}ms")
                        }
                        scanState = "done"
                    }
                },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (scanState) {
                            "scanning" -> strings.batchScanning
                            "fetching" -> strings.batchFetching
                            else -> strings.batchScanIdle
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (scanState == "idle") MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                    Text(
                        text = when (scanState) {
                            "scanning" -> strings.batchCheckedFmt.format(checkedCount, totalSongs)
                            "fetching" -> strings.batchFetchFmt.format(successCount, failCount, fetchProgress, coverlessSongs.size)
                            "done" -> strings.batchDoneFmt.format(successCount, failCount, coverlessSongs.size)
                            else -> strings.batchScanAllSongs
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (scanState == "scanning" || scanState == "fetching") {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp))
                }
            }

        // ---- 进度条 ----
        if (scanState == "scanning" || scanState == "fetching") {
            Spacer(Modifier.height(8.dp))
            val progress = when (scanState) {
                "scanning" -> if (totalSongs > 0) checkedCount.toFloat() / totalSongs else 0f
                "fetching" -> if (coverlessSongs.size > 0) fetchProgress.toFloat() / coverlessSongs.size else 0f
                else -> 0f
            }
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(20.dp))

        // ---- 执行结果摘要 ----
        if (scanState == "done") {
            val allNoCover = coverlessSongs.size
            val resultText = if (allNoCover == 0) {
                strings.batchNoNeedFetch
            } else {
                strings.batchResultFmt.format(allNoCover, successCount) +
                    if (failCount > 0) ", 失败 $failCount 首" else ""
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (failCount > 0) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f)
                        else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                    )
                    .padding(horizontal = 12.dp, vertical = 20.dp)
            ) {
                Text(
                    text = resultText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (failCount > 0) MaterialTheme.colorScheme.onErrorContainer
                            else MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(Modifier.height(16.dp))
        }

        // ---- 扫描结果 ----
        if (scanState == "done") {
            if (coverlessSongs.isNotEmpty()) {
                coverlessSongs.forEach { song ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = song.artist.ifEmpty { strings.unknown },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                }
            } else if (totalSongs > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f))
                        .padding(horizontal = 12.dp, vertical = 20.dp)
                ) {
                Text(
                    text = strings.batchAllHaveCover.format(totalSongs),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

/** 设置主页面分组标题 */
@Composable
private fun SettingsGroupHeader(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(22.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.primary)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/** 使用说明分组标题 */
@Composable
private fun GuideSectionHeader(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(18.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.primary)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

/** 使用说明卡片组件 */
@Composable
private fun GuideSectionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    items: List<String>
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            items.forEachIndexed { index, item ->
                Text(
                    text = "•$item",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 20.sp
                )
                if (index < items.size - 1) {
                    Spacer(modifier = Modifier.height(2.dp))
                }
            }
        }
    }
}

/** 使用说明分割线 */
@Composable
private fun GuideDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(0.5.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    )
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector? = null,
    title: String,
    subtitle: String,
    isChecked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(if (!enabled) Modifier.alpha(0.45f) else Modifier)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = isChecked,
            onCheckedChange = if (enabled) onCheckedChange else { _ -> },
            enabled = enabled,
            colors = SwitchDefaults.colors(
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
        )
    }
}

/** 尝试打开系统均衡器面板 */
private fun openSystemEqualizer(context: android.content.Context, audioSessionId: Int) {
    LogManager.d("Equalizer", "openSystemEqualizer: audioSessionId=$audioSessionId")

    val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
        putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
        putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
        // 传入有效的音频会话ID（>0），否则不传
        if (audioSessionId > 0) {
            putExtra(AudioEffect.EXTRA_AUDIO_SESSION, audioSessionId)
        }
    }

    try {
        if (context is android.app.Activity) {
            // 官方文档要求使用 startActivityForResult
            context.startActivityForResult(intent, 100)
        } else {
            context.startActivity(intent)
        }
        LogManager.d("Equalizer", "startActivity 成功")
    } catch (e: Exception) {
        LogManager.e("Equalizer", "startActivity 失败: ${e::class.simpleName}: ${e.message}")
        android.widget.Toast.makeText(context, "设备无系统音效面板", android.widget.Toast.LENGTH_SHORT).show()
    }
}

/** 获取来源的显示名称 */
private fun sourceName(source: String): String = when (source) {
    "酷狗音乐" -> "酷狗音乐"
    "QQ音乐" -> "QQ音乐"
    "酷我音乐" -> "酷我音乐"
    "网易云音乐" -> "网易云音乐"
    "LRCLIB" -> "LRCLIB"
    else -> source
}

/** 根据主题ID获取本地化名称 */
private fun themeLocalizedName(themeId: String, strings: com.example.mumuplayer.data.localization.AppStrings): String = when (themeId) {
    "classic_black" -> strings.themeClassicWhite
    "retro_orange" -> strings.themeRetroOrange
    "cyber_blue" -> strings.themeCyberBlue
    "forest_green" -> strings.themeForestGreen
    "china_red" -> strings.themeChinaRed
    "walkman_classic" -> strings.themeWalkmanClassic
    "walkman_blackgold" -> strings.themeWalkmanBlackGold
    else -> themeId
}

/** 获取来源的描述文本 */
private fun sourceDesc(source: String, strings: com.example.mumuplayer.data.localization.AppStrings): String = when (source) {
    "酷狗音乐" -> strings.lyricsDesc
    "QQ音乐" -> strings.lyricsDesc
    "酷我音乐" -> strings.lyricsDesc
    "网易云音乐" -> strings.lyricsDesc
    "LRCLIB" -> strings.international
    "咪咕音乐" -> strings.lyricsDesc
    else -> ""
}

/** 检查歌曲是否有专辑封面（优先 MediaStore，兜底侧边 .jpg 文件） */
private fun checkSongHasAlbumArt(song: Song, context: android.content.Context): Boolean {
    return song.resolveAlbumArtUri(context) != null
}

@Composable
private fun ThemePage(
    padding: PaddingValues,
    currentThemeId: String,
    scope: kotlinx.coroutines.CoroutineScope,
    playerViewModel: PlayerViewModel,
    onShowCustomTheme: () -> Unit = {}
) {
    val strings = currentAppStrings()
    val isCustomSelected = currentThemeId == com.example.mumuplayer.data.repository.ThemeRepository.CUSTOM_THEME_ID
    val customTheme = remember { kotlinx.coroutines.runBlocking { playerViewModel.themeRepository.getCustomColors() } }
    Column(
        modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)
    ) {
        Text(strings.walkmanThemeDesc, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 12.dp))
        PlayerTheme.PRESETS.forEach { theme ->
            val isSelected = currentThemeId == theme.id
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { scope.launch { playerViewModel.themeRepository.setTheme(theme.id) } }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(24.dp).clip(CircleShape).background(theme.primaryColor))
                    Box(Modifier.size(24.dp).clip(CircleShape).background(theme.accentColor))
                    Box(Modifier.size(24.dp).clip(CircleShape).background(theme.buttonColor))
                }
                Spacer(Modifier.width(16.dp))
                Text(themeLocalizedName(theme.id, strings), style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
                if (isSelected) Text(strings.inUse, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(8.dp))
        }
        // ---- 自定义主题入口 ----
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
        Spacer(Modifier.height(8.dp))
        Text(strings.custom, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(if (isCustomSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                .clickable { onShowCustomTheme() }.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(24.dp).clip(CircleShape).background(customTheme.primaryColor))
                Box(Modifier.size(24.dp).clip(CircleShape).background(customTheme.accentColor))
                Box(Modifier.size(24.dp).clip(CircleShape).background(customTheme.buttonColor))
            }
            Spacer(Modifier.width(16.dp))
            Text(strings.customColor, style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isCustomSelected) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
            if (isCustomSelected) Text(strings.inUse, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            else Text(strings.configure, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}

// ====== 自定义主题颜色页 ======

private val COLOR_PRESETS = listOf(
    // 红/粉系列
    Color(0xFFB71C1C) to "深红", Color(0xFFD32F2F) to "暗红", Color(0xFFF44336) to "红",
    Color(0xFFE91E63) to "玫红", Color(0xFFAD1457) to "深粉", Color(0xFFF06292) to "浅粉",
    // 紫系列
    Color(0xFF4A148C) to "深紫", Color(0xFF9C27B0) to "紫",   Color(0xFF7C4DFF) to "亮紫",
    Color(0xFF673AB7) to "暗紫", Color(0xFF9370DB) to "中紫",
    // 靛/蓝系列
    Color(0xFF1A237E) to "藏青", Color(0xFF3F51B5) to "靛",   Color(0xFF536DFE) to "亮靛",
    Color(0xFF1565C0) to "深蓝", Color(0xFF2196F3) to "蓝",   Color(0xFF03A9F4) to "浅蓝",
    Color(0xFF0277BD) to "钴蓝", Color(0xFF87CEEB) to "天蓝", Color(0xFF4682B4) to "钢蓝",
    // 青/绿系列
    Color(0xFF00BCD4) to "青",   Color(0xFF26C6DA) to "亮青", Color(0xFF00838F) to "暗青",
    Color(0xFF009688) to "青绿", Color(0xFF26A69A) to "亮绿", Color(0xFF00695C) to "墨绿",
    Color(0xFF1B5E20) to "深绿", Color(0xFF2E7D32) to "暗绿", Color(0xFF4CAF50) to "绿",
    Color(0xFF66BB6A) to "浅绿", Color(0xFF8BC34A) to "草绿", Color(0xFF689F38) to "橄榄绿",
    Color(0xFF00BFA5) to "薄荷", Color(0xFF2E8B57) to "海绿",
    // 黄/琥珀系列
    Color(0xFFFDD835) to "黄",   Color(0xFFFFEB3B) to "亮黄", Color(0xFFF9A825) to "暗黄",
    Color(0xFFFFC107) to "琥珀", Color(0xFFFFCA28) to "亮琥珀", Color(0xFFFFA000) to "深琥珀",
    // 橙系列
    Color(0xFFFF9800) to "橙",   Color(0xFFFB8C00) to "暗橙", Color(0xFFEF6C00) to "深橙",
    Color(0xFFFF5722) to "橘红", Color(0xFFE65100) to "赤橙", Color(0xFFBF360C) to "焦橙",
    Color(0xFFFF6F00) to "亮橙", Color(0xFFFF6347) to "番茄", Color(0xFFFA8072) to "三文鱼",
    // 棕/褐色系列
    Color(0xFF795548) to "棕",   Color(0xFF6D4C41) to "暗棕", Color(0xFF4E342E) to "深棕",
    Color(0xFF3E2723) to "咖啡", Color(0xFF8D6E63) to "褐",   Color(0xFFD2691E) to "巧克力",
    Color(0xFFBC8F8F) to "玫瑰棕",
    // 灰/蓝灰系列
    Color(0xFF607D8B) to "蓝灰", Color(0xFF546E7A) to "暗蓝灰", Color(0xFF455A64) to "深蓝灰",
    Color(0xFF9E9E9E) to "浅灰", Color(0xFFBDBDBD) to "灰",   Color(0xFF757575) to "中灰",
    Color(0xFF424242) to "暗灰", Color(0xFF333333) to "深灰", Color(0xFF212121) to "碳灰",
    // 黑白系列
    Color(0xFFFFFFFF) to "白",   Color(0xFFF5F5F5) to "烟白", Color(0xFFE0E0E0) to "银灰",
    Color(0xFFC0C0C0) to "银",   Color(0xFF000000) to "黑",
    // 金色
    Color(0xFFC9A84C) to "金",   Color(0xFFD4AF37) to "亮金", Color(0xFFB8860B) to "暗金",
    // 特殊色
    Color(0xFF6495ED) to "矢车菊", Color(0xFFFF6B6B) to "珊瑚", Color(0xFFCD5C5C) to "印度红",
    Color(0xFF6A5ACD) to "石板蓝", Color(0xFF001F3F) to "海军蓝", Color(0xFF722F37) to "酒红",
    Color(0xFF40E0D0) to "绿松", Color(0xFFE6E6FA) to "薰衣草", Color(0xFF800000) to "栗色",
    Color(0xFF808000) to "橄榄", Color(0xFFBDB76B) to "暗卡其"
)

private data class ColorRole(val label: String, val get: (PlayerTheme) -> Color, val set: (PlayerTheme, Color) -> PlayerTheme)

private val COLOR_ROLES = listOf(
    ColorRole("主色", { it.primaryColor }, { t, c -> t.copy(primaryColor = c) }),
    ColorRole("辅色", { it.accentColor }, { t, c -> t.copy(accentColor = c) }),
    ColorRole("背景色", { it.backgroundColor }, { t, c -> t.copy(backgroundColor = c) }),
    ColorRole("文字色", { it.textColor }, { t, c -> t.copy(textColor = c) }),
    ColorRole("按钮色", { it.buttonColor }, { t, c -> t.copy(buttonColor = c) }),
    ColorRole("次要色", { it.secondaryColor }, { t, c -> t.copy(secondaryColor = c) })
)

@Composable
private fun CustomThemePage(
    padding: PaddingValues,
    scope: kotlinx.coroutines.CoroutineScope,
    playerViewModel: PlayerViewModel
) {
    val strings = currentAppStrings()
    var currentCustomTheme by remember { mutableStateOf(kotlinx.coroutines.runBlocking { playerViewModel.themeRepository.getCustomColors() }) }
    Column(
        modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)
    ) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).padding(12.dp)
        ) {
            Text(strings.selectColorRoleDesc, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(16.dp))
        // ---- 预览 ----
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(currentCustomTheme.backgroundColor).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(currentCustomTheme.primaryColor))
                Box(Modifier.size(28.dp).clip(CircleShape).background(currentCustomTheme.accentColor))
                Box(Modifier.size(28.dp).clip(CircleShape).background(currentCustomTheme.buttonColor))
            }
            Spacer(Modifier.width(16.dp))
            Text(strings.previewText, style = MaterialTheme.typography.bodyLarge,
                color = currentCustomTheme.textColor, modifier = Modifier.weight(1f))
            Box(Modifier.size(32.dp).clip(RoundedCornerShape(6.dp)).background(currentCustomTheme.primaryColor))
        }
        Spacer(Modifier.height(20.dp))
        // ---- 各颜色角色 ----
        COLOR_ROLES.forEach { role ->
            val currentColor = role.get(currentCustomTheme)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                COLOR_PRESETS.forEach { (color, _) ->
                    val isPicked = currentColor == color
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(color)
                            .border(
                                width = if (isPicked) 3.dp else 0.dp,
                                color = if (color.luminance() > 0.5f) Color.Black.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.8f),
                                shape = CircleShape
                            )
                            .clickable {
                                currentCustomTheme = role.set(currentCustomTheme, color)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isPicked) {
                            Text("✓", color = if (color.luminance() > 0.5f) Color.Black else Color.White,
                                fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(8.dp))
        // ---- 保存按钮 ----
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primary)
                .clickable {
                    scope.launch {
                        playerViewModel.themeRepository.saveCustomColors(currentCustomTheme)
                        playerViewModel.themeRepository.setTheme(com.example.mumuplayer.data.repository.ThemeRepository.CUSTOM_THEME_ID)
                    }
                }.padding(14.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            Text(strings.saveAndApply, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

/** 计算颜色亮度 (0~1)，用于判断应使用黑色还是白色文字 */
private fun Color.luminance(): Float {
    return 0.299f * red + 0.587f * green + 0.114f * blue
}

@Composable
private fun GuidePage(padding: PaddingValues, context: android.content.Context) {
    val strings = currentAppStrings()
    var isLogEnabled by remember { mutableStateOf(LogSettings.isEnabled(context)) }
    val scope = rememberCoroutineScope()

    // SAF 导出日志：合并所有日志文件后让用户选择保存位置
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    val allFiles = LogManager.getAllLogFiles()
                    if (allFiles.isNotEmpty()) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            allFiles.forEachIndexed { index, file ->
                                if (index > 0) {
                                    out.write("\n\n".toByteArray())
                                }
                                file.inputStream().use { inp -> inp.copyTo(out) }
                            }
                        }
                    }
                } catch (_: Exception) {}
            }
            scope.launch(Dispatchers.Main) {
                Toast.makeText(context, "日志已导出", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
            Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Image(painter = painterResource(R.drawable.mumu), contentDescription = null,
                    modifier = Modifier.size(64.dp))
                Spacer(Modifier.height(8.dp))
                Text("MuMu Player ${strings.userGuide}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Spacer(Modifier.height(8.dp))
                Text(strings.guideAppDesc,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f), textAlign = TextAlign.Center)
            }
        }
        Spacer(Modifier.height(24.dp))
        GuideSectionHeader(icon = Icons.Default.LibraryMusic, title = strings.guideMusic)
        GuideSectionCard(icon = Icons.Default.LibraryMusic, title = strings.guideMusicLibrary, items = strings.guideMusicLibraryItems)
        Spacer(Modifier.height(8.dp))
        GuideSectionCard(icon = Icons.Default.LibraryMusic, title = strings.guideSupportedFormats, items = strings.guideSupportedFormatsItems)
        Spacer(Modifier.height(24.dp))
        GuideSectionHeader(icon = Icons.Default.PlayArrow, title = strings.guidePlayAndLyrics)
       GuideSectionCard(icon = Icons.Default.PlayArrow, title = strings.guidePlayback, items = strings.guidePlaybackItems)
        Spacer(Modifier.height(8.dp))
        GuideSectionCard(icon = Icons.Default.Subtitles, title = strings.guideLyricsDisplay, items = strings.guideLyricsDisplayItems)
        Spacer(Modifier.height(8.dp))
        GuideSectionCard(icon = Icons.Default.MusicNote, title = strings.guideLyricsFetch, items = strings.guideLyricsFetchItems)
        Spacer(Modifier.height(8.dp))
        GuideSectionCard(icon = Icons.Default.Album, title = strings.guideAlbumCover, items = strings.guideAlbumCoverItems)
        Spacer(Modifier.height(24.dp))
        GuideSectionHeader(icon = Icons.Default.Repeat, title = strings.guidePlayControl)
        GuideSectionCard(icon = Icons.Default.Repeat, title = strings.guidePlayMode, items = strings.guidePlayModeItems)
        Spacer(Modifier.height(8.dp))
        GuideSectionCard(icon = Icons.Default.FastForward, title = strings.guideSpeedPlay, items = strings.guideSpeedPlayItems)
        Spacer(Modifier.height(8.dp))
        GuideSectionCard(icon = Icons.Default.Favorite, title = strings.guideFavorites, items = strings.guideFavoritesItems)
        Spacer(Modifier.height(24.dp))
        GuideSectionHeader(icon = Icons.Default.Lock, title = strings.guideLockAndNotification)
        GuideSectionCard(icon = Icons.Default.Lock, title = strings.guideLockControl, items = strings.guideLockControlItems)
        Spacer(Modifier.height(8.dp))
        GuideSectionCard(icon = Icons.Default.Notifications, title = strings.guideNotification, items = strings.guideNotificationItems)
        Spacer(Modifier.height(8.dp))
        GuideSectionCard(icon = Icons.Default.Lock, title = strings.guideFullScreenLock, items = strings.guideFullScreenLockItems)
        Spacer(Modifier.height(24.dp))
        GuideSectionHeader(icon = Icons.Default.Gamepad, title = strings.guideGamepad)
        GuideSectionCard(icon = Icons.Default.Gamepad, title = strings.guideGamepad, items = strings.guideGamepadItems)
        Spacer(Modifier.height(24.dp))
        GuideSectionHeader(icon = Icons.Default.PlayArrow, title = strings.guideStartup)
        GuideSectionCard(icon = Icons.Default.PlayArrow, title = strings.guideStartup, items = strings.guideStartupItems)
        Spacer(Modifier.height(24.dp))
        GuideSectionHeader(icon = Icons.Default.Settings, title = strings.guideSettings)
        GuideSectionCard(icon = Icons.Default.Settings, title = strings.guideSettings, items = strings.guideSettingsItems)
        Spacer(Modifier.height(8.dp))
        GuideSectionCard(icon = Icons.Default.ColorLens, title = strings.guideTheme, items = strings.guideThemeItems)
        Spacer(Modifier.height(8.dp))
        GuideSectionCard(icon = Icons.Default.Equalizer, title = strings.guideEqualizer, items = strings.guideEqualizerItems)
        Spacer(Modifier.height(8.dp))
        GuideSectionCard(icon = Icons.Default.Cloud, title = strings.guideNas, items = strings.guideNasItems)
        Spacer(Modifier.height(24.dp))

        // ===== 日志输出控制 =====
        GuideSectionHeader(icon = Icons.Default.BugReport, title = "日志")
        Spacer(Modifier.height(8.dp))

        // 开启日志输出开关（与设置页其他开关风格一致）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.BugReport, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "日志输出",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (isLogEnabled) "已开启，日志写入缓存文件" else "关闭",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Switch(
                checked = isLogEnabled,
                onCheckedChange = { enabled ->
                    isLogEnabled = enabled
                    if (enabled) {
                        LogManager.enableFileLog(context)
                    } else {
                        LogManager.disableFileLog(context)
                    }
                },
                colors = SwitchDefaults.colors(
                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
            )
        }

        Spacer(Modifier.height(8.dp))

        // 导出日志（可点击行，与其他设置项风格一致）
        val hasLogFile = LogManager.getCurrentLogFile() != null
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .then(if (hasLogFile) Modifier.clickable {
                    val ts = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.getDefault())
                        .format(java.util.Date())
                    exportLauncher.launch("MuMuPlayer-log-$ts.txt")
                } else Modifier.alpha(0.45f))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Share, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "导出日志",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (hasLogFile) "点击导出当前日志" else "暂无日志",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

/** 版本变化说明（关于页展示，最新在前）—— 口径与 H700/MIYOO 的 Updata.txt 一致 */
private val CHANGELOG: List<Pair<String, List<String>>> = listOf(
    "v1.0.12c" to listOf(
        "手柄按键方案对齐 H700 系列：L1/R1 切页、L2/R2 切歌（连按两次确认）、START 暂停/播放、SELECT 全屏、X 收藏（音乐库内=换排序）、Y 模式（音乐库内=搜索）、MENU 歌词层/模式（长按退出程序）",
        "音乐库：方向键 ←→ 整页翻页，A 确认，B 返回（根目录连按两次退出程序），X 切换排序，Y 搜索",
        "播放页：↑↓ 音量加/减、←→ 快退/快进 10 秒、A 暂停/播放、B 返回音乐库；全屏：↑↓ 切歌、←→ 快退/快进 10 秒、A 暂停/播放、B 退出",
        "「游戏手柄」开关默认开启；锁屏页按键同步（L2/R2 切歌、START/A 暂停、B 退出锁屏）",
        "修复：设置页用方向键/手柄进入二级菜单再按 B 返回时，焦点跑到「音乐库」的问题（现在会回到原来的分组行）",
        "修复：设置页二级菜单按 B 偶尔连跳多级（跑到播放页/音乐库）的问题——按住产生的重复键/连击现在只算一次"
    ),
    "v1.0.12" to listOf(
        "新增「扫描视频文件(听视频)」：mp4/mkv 等视频也能入库，只放声音；视频一律不联网取歌词/封面",
        "「跳过异常时长歌曲」改为异常时长（<15s 或 >12min）不入库也不联网，与扫描视频互斥",
        "无封面唱片占位图三端统一（黑胶 · 同心环深红）",
        "切歌封面动画：旧封面淡出 + 新封面按方向滑入（600ms）",
        "设置页重排为 6 项分组，末项为「退出程序」",
        "版本号与 H700 / MIYOO 统一为 1.0.12"
    ),
    "v1.2.66" to listOf(
        "包名改为 com.example.mumuplayer，应用改名 MuMu Player",
        "许可证对齐 GPL-3.0"
    )
)

@Composable
private fun AboutPage(padding: PaddingValues, context: android.content.Context) {
    val strings = currentAppStrings()
    Column(modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(24.dp))
        Image(painter = painterResource(R.drawable.mumu), contentDescription = null,
            modifier = Modifier.size(64.dp))
        Spacer(Modifier.height(16.dp))
        Text("MuMu Player", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        val appVersion = remember {
            try { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: strings.unknown }
            catch (_: Exception) { strings.unknown }
        }
        Text("v$appVersion", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(32.dp))
        listOf(strings.author to "沐木SD (Hua Miller)", strings.lyricsSourceLabel to strings.lyricsSourceList, strings.coverSourceLabel to strings.coverSourceList).forEach { (label, value) ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.3f))
                Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(0.7f))
            }
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(24.dp))
        // 版本变化说明（与 H700/MIYOO 的 Updata.txt 同一口径，最新在前）
        Text(strings.versionHistory, style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp)
        ) {
            CHANGELOG.forEachIndexed { idx, (ver, items) ->
                if (idx > 0) Spacer(Modifier.height(10.dp))
                Text(ver, style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                items.forEach { line ->
                    Text("· $line", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        // 鸣谢
        Text(strings.specialThanks, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp)
        ) {
            Text(strings.thanksTesters, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(6.dp))
            Text("1. 眼明手快身体好", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface)
            Text("2. 熊发飙", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface)
            Text("3. 网忙忙", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(8.dp))
            Text(strings.andOthers, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(24.dp))
        Text(strings.thanksForUsing, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
    }
}

@Composable
private fun LyricsSourcePage(padding: PaddingValues, sourceOrderManager: SourceOrderManager, refreshToggle: Boolean) {
    val strings = currentAppStrings()
    val currentEnabled = remember { mutableStateOf(sourceOrderManager.getEnabledSources()) }
    Column(modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(strings.lyricsSourceDesc,
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 16.dp))
        SourceOrderManager.DEFAULT_ORDER.forEachIndexed { index, source ->
            val isEnabled = source in currentEnabled.value
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { sourceOrderManager.setEnabled(source, !isEnabled); currentEnabled.value = sourceOrderManager.getEnabledSources() }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${index + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold,
                    modifier = Modifier.size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).padding(4.dp))
                Spacer(Modifier.width(12.dp))
                Text(sourceName(source), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Text(sourceDesc(source, strings), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 12.dp))
                Checkbox(checked = isEnabled, onCheckedChange = { sourceOrderManager.setEnabled(source, it); currentEnabled.value = sourceOrderManager.getEnabledSources() })
            }
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).padding(12.dp)) {
            Text(strings.lrclibTip,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AlbumArtSourcePage(padding: PaddingValues, context: android.content.Context) {
    val strings = currentAppStrings()
    val albumArtSourceManager = remember { AlbumArtSourceManager(context) }
    val enabledSources = remember { mutableStateOf(albumArtSourceManager.getEnabledSources()) }
    Column(modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(strings.coverSourceDesc,
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 16.dp))
        AlbumArtSourceManager.DEFAULT_ORDER.forEachIndexed { index, source ->
            val isEnabled = source in enabledSources.value
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { albumArtSourceManager.setEnabled(source, !isEnabled); enabledSources.value = albumArtSourceManager.getEnabledSources() }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${index + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold,
                    modifier = Modifier.size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).padding(4.dp))
                Spacer(Modifier.width(12.dp))
                Text(sourceName(source), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Checkbox(checked = isEnabled, onCheckedChange = { albumArtSourceManager.setEnabled(source, it); enabledSources.value = albumArtSourceManager.getEnabledSources() })
            }
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).padding(12.dp)) {
            Text(strings.coverSourceTip,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun LyricsCoverManagePage(padding: PaddingValues) {
    val strings = currentAppStrings()
    val context = LocalContext.current
    val lyricsCoverSettings = remember { com.example.mumuplayer.data.repository.LyricsCoverSettings(context) }
    var writeLyrics by remember { mutableStateOf(lyricsCoverSettings.isWriteLyricsToFile()) }
    var loadEmbeddedLyrics by remember { mutableStateOf(lyricsCoverSettings.isLoadEmbeddedLyrics()) }
    Column(modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
        SettingsToggleRow(title = strings.writeLyricsToFile, subtitle = strings.writeLyricsToFileDesc,
            isChecked = writeLyrics, onCheckedChange = { writeLyrics = it; lyricsCoverSettings.setWriteLyricsToFile(it) })
        Spacer(Modifier.height(8.dp))
        SettingsToggleRow(title = strings.loadEmbeddedLyrics, subtitle = strings.loadEmbeddedLyricsDesc,
            isChecked = loadEmbeddedLyrics, onCheckedChange = { loadEmbeddedLyrics = it; lyricsCoverSettings.setLoadEmbeddedLyrics(it) })
       Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).padding(12.dp)) {
            Text(strings.coverAutoSaveTip,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ====== 音乐设置子项 ======
@Composable
private fun MusicSettingsSection(
    songs: List<Song>,
    isScanning: Boolean,
    context: android.content.Context,
    scope: kotlinx.coroutines.CoroutineScope,
    libraryViewModel: LibraryViewModel,
    onShowNasPage: () -> Unit,
    onShowManualScanPage: () -> Unit,
    onShowSkipSmallFolderPage: () -> Unit
) {
    val strings = currentAppStrings()
    var autoScanEnabled by remember { mutableStateOf(com.example.mumuplayer.ui.viewmodel.LibraryViewModel.isAutoScanEnabled(context)) }
    var minSongs by remember { mutableIntStateOf(com.example.mumuplayer.ui.viewmodel.LibraryViewModel.getMinSongsThreshold(context)) }

    SettingsGroupHeader(icon = Icons.Default.LibraryMusic, title = strings.scanSettings)

    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        .clickable {
            LogManager.d(SETTINGS_TAG, "点击: NAS 网络音乐")
            onShowNasPage()
        }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Cloud, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(strings.networkMusic, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(strings.networkMusicDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(strings.manage, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }

    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        .clickable {
            LogManager.d(SETTINGS_TAG, "\u70b9\u51fb: \u624b\u52a8\u626b\u63cf")
            onShowManualScanPage()
        }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Refresh, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(strings.manualScan, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(strings.manualScanDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(strings.manage, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }

    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        .clickable(enabled = !isScanning) {
            LogManager.d(SETTINGS_TAG, "点击: 重新扫描歌曲")
            scope.launch { libraryViewModel.getRepository().forceRefresh(); libraryViewModel.refreshMusic() }
            com.example.mumuplayer.ui.viewmodel.LibraryViewModel.setAutoScanEnabled(context, true)
        }
        .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Refresh, null, Modifier.size(24.dp),
            tint = if (isScanning) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(if (isScanning) strings.scanning else strings.rescanSongs, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold,
                color = if (isScanning) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.onSurface)
            Text(strings.totalSongsFmt.format(songs.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Refresh, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(strings.autoScanOnEnter, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(if (autoScanEnabled) strings.autoScanDescOn else strings.autoScanDescOff,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = autoScanEnabled, onCheckedChange = {
            autoScanEnabled = it
            com.example.mumuplayer.ui.viewmodel.LibraryViewModel.setAutoScanEnabled(context, it)
        },
            colors = SwitchDefaults.colors(uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)))
    }

    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        .clickable {
            LogManager.d(SETTINGS_TAG, "点击: 跳过歌曲过少的目录")
            onShowSkipSmallFolderPage()
        }.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Folder, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = strings.skipFewSongs,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (minSongs <= 0) strings.skipFewSongsDesc
                       else strings.skipFewSongsDescFmt.format(minSongs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(strings.manage, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }

    // 「扫描视频文件 / 跳过异常时长」放在数据设置里(用户要求,与库扫描相关)
    Spacer(Modifier.height(8.dp))
    val stateManager = remember { com.example.mumuplayer.data.repository.PlayerStateManager(context) }
    var scanVideo by remember { mutableStateOf(stateManager.isScanVideo()) }
    var skipShortLongSongs by remember { mutableStateOf(stateManager.isSkipShortLongSongs()) }
    SettingsToggleRow(
        icon = Icons.Default.PlayArrow,
        title = strings.scanVideoTitle,
        subtitle = strings.scanVideoDesc,
        isChecked = scanVideo,
        onCheckedChange = { checked ->
            scanVideo = checked
            stateManager.setScanVideo(checked)
            // 两个开关互斥：开「扫描视频」自动关「跳过异常时长」（视频普遍长于 12min）
            if (checked) {
                skipShortLongSongs = false
                stateManager.setSkipShortLongSongs(false)
            }
            libraryViewModel.refreshMusic()
        }
    )
    Spacer(Modifier.height(8.dp))
    SettingsToggleRow(
        icon = Icons.Default.Timer,
        title = strings.skipAbnormalDuration,
        subtitle = strings.skipAbnormalDurationDesc,
        isChecked = skipShortLongSongs,
        onCheckedChange = { checked ->
            skipShortLongSongs = checked
            stateManager.setSkipShortLongSongs(checked)
            if (checked) {
                scanVideo = false
                stateManager.setScanVideo(false)
            }
            libraryViewModel.refreshMusic()
        }
    )
}

// ====== 音效设置子项（从功能设置里拆出来，与 H700/MIYOO 的 6 项分组对齐）======
@Composable
private fun AudioSettingsSection(
    context: android.content.Context,
    audioSessionId: Int
) {
    val strings = currentAppStrings()
    SettingsGroupHeader(icon = Icons.Default.Equalizer, title = strings.audioSettings)

    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        .clickable {
            LogManager.d(SETTINGS_TAG, "点击: 打开系统均衡器")
            openSystemEqualizer(context, audioSessionId)
        }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Equalizer, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(strings.openSystemEqualizer, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(strings.openSystemEqualizerDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ====== 清空缓存（数据与关于）======
@Composable
private fun CacheClearSection(context: android.content.Context, scope: CoroutineScope) {
    val strings = currentAppStrings()
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        .clickable {
            LogManager.d(SETTINGS_TAG, "点击: 清空缓存")
            scope.launch(Dispatchers.IO) {
                try {
                    context.cacheDir.listFiles()?.forEach { file ->
                        if (file.isDirectory) file.deleteRecursively()
                        else file.delete()
                    }
                } catch (_: Exception) { }
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "缓存已清空", Toast.LENGTH_SHORT).show()
                }
            }
        }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Delete, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(strings.clearCache, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(strings.clearCacheDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(strings.clear, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }
}

// ====== 功能设置子项 ======
@Composable
private fun FunctionSettingsSection(
    audioSessionId: Int,
    context: android.content.Context,
    scope: kotlinx.coroutines.CoroutineScope,
    playerViewModel: PlayerViewModel,
    onShowSleepTimerPage: () -> Unit
) {
    val strings = currentAppStrings()
    val stateManager = remember { PlayerStateManager(context) }
    var lockScreenEnabled by remember { mutableStateOf(stateManager.isLockScreenEnabled()) }
    var notifEnabled by remember { mutableStateOf(stateManager.isNotificationEnabled()) }
    var gamepadEnabled by remember { mutableStateOf(stateManager.isGamepadEnabled()) }

    SettingsGroupHeader(icon = Icons.Default.Settings, title = strings.functionSettings)

    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Lock, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(strings.lockScreenControl, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(strings.lockScreenControlDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = lockScreenEnabled, onCheckedChange = { lockScreenEnabled = it; stateManager.setLockScreenEnabled(it) },
            colors = SwitchDefaults.colors(uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)))
    }

    Spacer(Modifier.height(8.dp))

    // 播放时保持屏幕常亮（Z Flip5 外屏默认 30 秒锁屏，开启后播放中不息屏）
    val keepScreenOn by playerViewModel.keepScreenOn.collectAsState()
    SettingsToggleRow(
        icon = Icons.Default.LightMode,
        title = strings.keepScreenOn,
        subtitle = strings.keepScreenOnDesc,
        isChecked = keepScreenOn,
        onCheckedChange = { playerViewModel.setKeepScreenOn(it) }
    )

    Spacer(Modifier.height(8.dp))

    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Notifications, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(strings.notificationWidget, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(strings.notificationWidgetDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = notifEnabled, onCheckedChange = {
            notifEnabled = it
            stateManager.setNotificationEnabled(it)
            MusicService.requestRefresh(context)
        },
            colors = SwitchDefaults.colors(uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)))
    }

    Spacer(Modifier.height(8.dp))

    // Flex Window 外屏小组件（Galaxy Z Flip5）：点击弹出添加引导
    var showFlipWidgetGuide by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        .clickable { showFlipWidgetGuide = true }.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Widgets, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(strings.flipWidgetTitle, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(strings.flipWidgetDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(strings.view, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }

    if (showFlipWidgetGuide) {
        val isFlipCover = remember { CoverScreenAdapter.isFlipCoverScreen(context) }
        AlertDialog(
            onDismissRequest = { showFlipWidgetGuide = false },
            title = { Text(strings.flipWidgetGuideTitle) },
            text = {
                Text(if (isFlipCover) strings.flipWidgetGuideBody else strings.flipWidgetUnsupported)
            },
            confirmButton = {
                TextButton(onClick = { showFlipWidgetGuide = false }) {
                    Text(strings.confirm)
                }
            }
        )
    }

    Spacer(Modifier.height(8.dp))

    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.AutoMirrored.Filled.VolumeDown, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(strings.pauseOnVolumeZero, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(strings.pauseOnVolumeZeroDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        var pauseOnVolumeZero by remember { mutableStateOf(stateManager.isPauseOnVolumeZero()) }
        Switch(checked = pauseOnVolumeZero, onCheckedChange = { pauseOnVolumeZero = it; stateManager.setPauseOnVolumeZero(it); playerViewModel.setPauseOnVolumeZero(it) },
            colors = SwitchDefaults.colors(uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)))
    }

    Spacer(Modifier.height(8.dp))

    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.PlayArrow, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(strings.autoPlayOnStart, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(strings.autoPlayOnStartDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        var autoPlay by remember { mutableStateOf(stateManager.isAutoPlayEnabled()) }
       Switch(checked = autoPlay, onCheckedChange = { autoPlay = it; stateManager.setAutoPlayEnabled(it) },
            colors = SwitchDefaults.colors(uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)))
    }

    Spacer(Modifier.height(8.dp))

    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Gamepad, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(strings.gamepadControl, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(strings.gamepadControlDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = gamepadEnabled, onCheckedChange = { gamepadEnabled = it; stateManager.setGamepadEnabled(it) },
            colors = SwitchDefaults.colors(uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)))
    }

    Spacer(Modifier.height(8.dp))

    var previousDoubleTap by remember { mutableStateOf(stateManager.isPreviousDoubleTapEnabled()) }
    SettingsToggleRow(
        icon = Icons.Default.SkipPrevious,
        title = strings.previousDoubleTap,
        subtitle = strings.previousDoubleTapDesc,
        isChecked = previousDoubleTap,
        onCheckedChange = { previousDoubleTap = it; stateManager.setPreviousDoubleTapEnabled(it) }
    )

    Spacer(Modifier.height(8.dp))

    var lowPerfMode by remember { mutableStateOf(stateManager.isLowPerformanceMode()) }
    SettingsToggleRow(
        icon = Icons.Default.Speed,
        title = strings.lowPerformanceMode,
        subtitle = strings.lowPerformanceModeDesc,
        isChecked = lowPerfMode,
        onCheckedChange = { lowPerfMode = it; stateManager.setLowPerformanceMode(it) }
    )

    Spacer(Modifier.height(8.dp))

    // 睡眠定时器入口
    val sleepTimerRemaining by playerViewModel.sleepTimerRemaining.collectAsState()
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        .clickable { onShowSleepTimerPage() }.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Timer, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(strings.sleepTimer, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(strings.sleepTimerDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (sleepTimerRemaining > 0) {
            val totalSec = (sleepTimerRemaining / 1000).toInt()
            val h = totalSec / 3600
            val m = (totalSec % 3600) / 60
            val s = totalSec % 60
            val timeStr = if (h > 0) "${"%02d".format(h)}:${"%02d".format(m)}:${"%02d".format(s)}" else "${"%02d".format(m)}:${"%02d".format(s)}"
            Text(timeStr, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        } else {
            Text(strings.sleepTimerNotEnabled, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    Spacer(Modifier.height(8.dp))
}

// ====== 界面设置子项 ======
@Composable
private fun UiSettingsSection(
    currentThemeId: String,
    context: android.content.Context,
    playerViewModel: PlayerViewModel,
    onShowThemePage: () -> Unit,
    onShowRatioPage: () -> Unit,
    onShowLanguagePage: () -> Unit
) {
    val strings = currentAppStrings()
    var showLockButton by remember { mutableStateOf(com.example.mumuplayer.data.repository.PlayerStateManager(context).isShowLockButton()) }

    SettingsGroupHeader(icon = Icons.Default.Palette, title = strings.uiSettings)

    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        .clickable {
            LogManager.d(SETTINGS_TAG, "\u70b9\u51fb: \u8bed\u8a00")
            onShowLanguagePage()
        }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Language, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Language", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text("Choose your language", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(strings.select, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }

    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        .clickable {
            LogManager.d(SETTINGS_TAG, "\u70b9\u51fb: \u4e3b\u9898\u8bbe\u7f6e")
            onShowThemePage()
        }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.ColorLens, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(strings.themeSetting, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(strings.currentThemeFmt.format(if (currentThemeId == com.example.mumuplayer.data.repository.ThemeRepository.CUSTOM_THEME_ID) strings.custom else themeLocalizedName(currentThemeId, strings)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(strings.select, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }

    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        .clickable {
            LogManager.d(SETTINGS_TAG, "\u70b9\u51fb: \u5c4f\u5e55\u6bd4\u4f8b")
            onShowRatioPage()
        }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Settings, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(strings.screenRatio, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(strings.screenRatioDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(strings.set, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }

    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Lock, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(strings.showLockButton, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(strings.showLockButtonDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = showLockButton, onCheckedChange = { showLockButton = it; com.example.mumuplayer.data.repository.PlayerStateManager(context).setShowLockButton(it) },
            colors = SwitchDefaults.colors(uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)))
    }

    Spacer(Modifier.height(8.dp))
    val portraitMode by playerViewModel.portraitMode.collectAsState()
    val autoRotate by playerViewModel.autoRotate.collectAsState()
    SettingsToggleRow(
        icon = Icons.Default.PhoneAndroid,
        title = strings.enablePortraitMode,
        subtitle = strings.portraitModeDesc,
        isChecked = portraitMode,
        enabled = !autoRotate,
        onCheckedChange = { playerViewModel.setPortraitMode(it) }
    )
    Spacer(Modifier.height(8.dp))
    SettingsToggleRow(
        icon = Icons.Default.ScreenRotation,
        title = strings.autoRotateOrientation,
        subtitle = strings.autoRotateDesc,
        isChecked = autoRotate,
        onCheckedChange = { playerViewModel.setAutoRotate(it) }
    )

    Spacer(Modifier.height(8.dp))
    val simplifiedDisplay by playerViewModel.simplifiedDisplay.collectAsState()
    SettingsToggleRow(
        icon = Icons.Default.Visibility,
        title = strings.simplifiedDisplay,
        subtitle = strings.simplifiedDisplayDesc,
        isChecked = simplifiedDisplay,
        onCheckedChange = { playerViewModel.setSimplifiedDisplay(it) }
    )

    Spacer(Modifier.height(8.dp))
    var compactButtonBar by remember { mutableStateOf(com.example.mumuplayer.data.repository.PlayerStateManager(context).isCompactButtonBar()) }
    SettingsToggleRow(
        icon = Icons.Default.Visibility,
        title = strings.compactButtonBar,
        subtitle = strings.compactButtonBarDesc,
        isChecked = compactButtonBar,
        onCheckedChange = { compactButtonBar = it; com.example.mumuplayer.data.repository.PlayerStateManager(context).setCompactButtonBar(it) }
    )

    Spacer(Modifier.height(8.dp))
    var avoidNavBar by remember { mutableStateOf(com.example.mumuplayer.data.repository.PlayerStateManager(context).isAvoidNavBar()) }
    SettingsToggleRow(
        icon = Icons.Default.PhoneAndroid,
        title = strings.avoidNavBar,
        subtitle = strings.avoidNavBarDesc,
        isChecked = avoidNavBar,
        onCheckedChange = { avoidNavBar = it; com.example.mumuplayer.data.repository.PlayerStateManager(context).setAvoidNavBar(it) }
    )
}

// ====== 歌词与封面子项 ======
@Composable
private fun LyricsCoverSection(
    context: android.content.Context,
    enabledSources: List<String>,
    libraryViewModel: LibraryViewModel,
    onShowLyricsPage: () -> Unit,
    onShowAlbumArtPage: () -> Unit,
    onShowLyricsCoverPage: () -> Unit,
    onShowBatchCoverPage: () -> Unit,
    onShowLyricsFontSizePage: () -> Unit
) {
    val strings = currentAppStrings()
    SettingsGroupHeader(icon = Icons.Default.Subtitles, title = strings.lyricsAndCover)

    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        .clickable {
            LogManager.d(SETTINGS_TAG, "\u70b9\u51fb: \u6b4c\u8bcd\u6765\u6e90")
            onShowLyricsPage()
        }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.MusicNote, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(strings.lyricsSourceManage, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(strings.enabledCount.format(enabledSources.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(strings.manage, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }

    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        .clickable {
            LogManager.d(SETTINGS_TAG, "\u70b9\u51fb: \u5c01\u9762\u6765\u6e90")
            onShowAlbumArtPage()
        }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Album, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(strings.coverSourceManage, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(strings.coverSourceManageDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(strings.manage, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }

    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        .clickable {
            LogManager.d(SETTINGS_TAG, "\u70b9\u51fb: \u6b4c\u8bcd/\u5c01\u9762\u7ba1\u7406")
            onShowLyricsCoverPage()
        }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.MusicNote, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(strings.lyricsCoverManage, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(strings.lyricsCoverManageDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(strings.manage, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }

    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        .clickable {
            LogManager.d(SETTINGS_TAG, "\u70b9\u51fb: \u6279\u91cf\u83b7\u53d6\u5c01\u9762")
            onShowBatchCoverPage()
        }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Album, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(strings.batchFetchCover, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(strings.batchFetchCoverDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(strings.start, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }

    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        .clickable {
            LogManager.d(SETTINGS_TAG, "\u70b9\u51fb: \u6b4c\u8bcd\u5b57\u4f53")
            onShowLyricsFontSizePage()
        }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Subtitles, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(strings.lyricsFontSize, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(strings.lyricsFontSizeDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(strings.set, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }
}

// ====== 关于子项 ======
@Composable
private fun AboutSection(
    onShowGuidePage: () -> Unit,
    onShowAboutPage: () -> Unit
) {
    val strings = currentAppStrings()
    SettingsGroupHeader(icon = Icons.Default.Info, title = strings.aboutSection)

    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        .clickable {
            LogManager.d(SETTINGS_TAG, "\u70b9\u51fb: \u64cd\u4f5c\u6307\u5357")
            onShowGuidePage()
        }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Info, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(strings.userGuide, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(strings.userGuideDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(strings.view, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }

    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        .clickable {
            LogManager.d(SETTINGS_TAG, "\u70b9\u51fb: \u5173\u4e8e\u5e94\u7528")
            onShowAboutPage()
        }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Info, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(strings.aboutApp, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(strings.aboutAppDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(strings.view, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }
}


@Composable
private fun NasPage(padding: PaddingValues, libraryViewModel: LibraryViewModel) {
    val strings = currentAppStrings()
    val context = LocalContext.current
    val nasSettings = remember { com.example.mumuplayer.data.repository.NasSettings(context) }
    var nasEnabled by remember { mutableStateOf(nasSettings.isEnabled()) }
    var serverUrl by remember { mutableStateOf(nasSettings.getServerUrl()) }
    var username by remember { mutableStateOf(nasSettings.getUsername()) }
    var password by remember { mutableStateOf(nasSettings.getPassword()) }
    val isNasScanning by libraryViewModel.isNasScanning.collectAsState()
    val nasError by libraryViewModel.nasError.collectAsState()
    val nasSongs by libraryViewModel.nasSongs.collectAsState()
    Column(modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
        SettingsToggleRow(title = strings.enableNas, subtitle = strings.enableNasDesc,
            isChecked = nasEnabled, onCheckedChange = { nasEnabled = it; nasSettings.setEnabled(it) })
        Spacer(Modifier.height(20.dp))
        SectionTitle(strings.serverAddress)
        OutlinedTextField(value = serverUrl, onValueChange = { serverUrl = it; nasSettings.setServerUrl(it) },
            label = { Text(strings.serverAddressHint) }, placeholder = { Text("http://...") },
            enabled = nasEnabled, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(16.dp))
        SectionTitle(strings.authOptional)
        OutlinedTextField(value = username, onValueChange = { username = it; nasSettings.setUsername(it) },
            label = { Text(strings.username) }, enabled = nasEnabled, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(value = password, onValueChange = { password = it; nasSettings.setPassword(it) },
            label = { Text(strings.password) }, enabled = nasEnabled, modifier = Modifier.fillMaxWidth(), singleLine = true,
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
        Spacer(Modifier.height(20.dp))
        SectionTitle("操作")
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(enabled = nasEnabled && !isNasScanning && serverUrl.isNotBlank()) { libraryViewModel.scanNas() }.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (isNasScanning) CircularProgressIndicator(Modifier.size(24.dp))
            else Icon(Icons.Default.Refresh, null, Modifier.size(24.dp),
                tint = if (nasEnabled && serverUrl.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (isNasScanning) strings.scanningNas else strings.scanNasServer, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold,
                    color = if (nasEnabled && serverUrl.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                Text(if (nasSongs.isNotEmpty()) strings.nasFoundFmt.format(nasSongs.size) else strings.nasClickToScan,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (nasError != null) { Spacer(Modifier.height(8.dp)); Text(nasError!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        Spacer(Modifier.height(8.dp))
        if (nasSongs.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { libraryViewModel.clearNas() }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Close, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(12.dp))
                Text(strings.clearNasCache, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
            }
        }
        Spacer(Modifier.height(20.dp))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).padding(12.dp)) {
            Text(strings.nasUsageGuide,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RatioPage(padding: PaddingValues, playerViewModel: PlayerViewModel) {
    val strings = currentAppStrings()
    val adaptiveEnabled by playerViewModel.adaptiveEnabled.collectAsState()
    val flipAdaptEnabled by playerViewModel.flipAdaptEnabled.collectAsState()
    val context = LocalContext.current
    // 检测当前是否运行在 Flip5 外屏（748×720）
    val isFlipCover = remember { CoverScreenAdapter.isFlipCoverScreen(context) }
    var debugGridOn by remember { mutableStateOf(CoverScreenAdapter.isDebugGridEnabled(context)) }
    Column(modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
        // 折叠屏外屏自动适配开关（如 Z Flip5 748×720）
        SettingsToggleRow(
            icon = Icons.Default.Star,
            title = strings.flipAdaptTitle,
            subtitle = strings.flipAdaptDesc,
            isChecked = flipAdaptEnabled,
            onCheckedChange = { playerViewModel.setFlipAdaptEnabled(it) }
        )
        if (flipAdaptEnabled) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (isFlipCover) strings.flipDetected else strings.flipNotDetected,
                style = MaterialTheme.typography.labelSmall,
                color = if (isFlipCover) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp)
            )
        }

        SettingsToggleRow(title = strings.adaptive, subtitle = strings.adaptiveDesc,
            isChecked = adaptiveEnabled, onCheckedChange = { playerViewModel.setAdaptiveEnabled(it) })

        // 显示当前设备屏幕比例和分辨率（使用真实物理分辨率）
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val physicalWidthPx: Int
        val physicalHeightPx: Int
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            physicalWidthPx = bounds.width()
            physicalHeightPx = bounds.height()
        } else {
            @Suppress("DEPRECATION")
            val point = Point().also { windowManager.defaultDisplay?.getRealSize(it) }
            physicalWidthPx = point.x
            physicalHeightPx = point.y
        }
        val realWidthPx = maxOf(physicalWidthPx, physicalHeightPx)
        val realHeightPx = minOf(physicalWidthPx, physicalHeightPx)
        // 约分得到最简整数比
        fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
        val g = gcd(realWidthPx, realHeightPx)
        val simplifiedW = realWidthPx / g
        val simplifiedH = realHeightPx / g
        val ratioLabel = "${simplifiedW} : ${simplifiedH}"
        Spacer(Modifier.height(8.dp))
        // 长按分辨率框切换外屏调试网格（用于校准 Flip5 安全区数值）
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).padding(horizontal = 14.dp, vertical = 10.dp)
            .pointerInput(Unit) {
                detectTapGestures(onLongPress = {
                    debugGridOn = CoverScreenAdapter.toggleDebugGrid(context)
                    Toast.makeText(context, if (debugGridOn) "调试网格: ON" else "调试网格: OFF", Toast.LENGTH_SHORT).show()
                })
            }) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(strings.screenRatioLabel + "  ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(ratioLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(strings.resolution + "    ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${realWidthPx} × ${realHeightPx} px", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        if (!adaptiveEnabled) {
            Spacer(Modifier.height(20.dp))
            // 封面大小占比滑块
            SectionTitle(strings.coverSizePercent)
            val currentCoverPercent = remember { mutableFloatStateOf(playerViewModel.getCoverSizePercent("default")) }
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp)) {
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(strings.shortEdgePercentFmt.format((currentCoverPercent.floatValue * 100).toInt()),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Spacer(Modifier.height(8.dp))
                    Slider(
                        value = currentCoverPercent.floatValue,
                        onValueChange = { currentCoverPercent.floatValue = (it * 20).toInt() / 20f },
                        onValueChangeFinished = { playerViewModel.setCoverSizePercent("default", currentCoverPercent.floatValue) },
                        valueRange = 0.15f..0.85f,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(strings.smaller, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.Start))
                }
            }
        }
    }
}

@Composable
private fun SleepTimerPage(
    padding: PaddingValues,
    playerViewModel: PlayerViewModel
) {
    val strings = currentAppStrings()
    val remaining by playerViewModel.sleepTimerRemaining.collectAsState()
    val isEnabled = remaining > 0
    val options = listOf(15, 30, 60, 90, 120)

    // 计算当前选中的分钟数
    val currentMinutes = if (isEnabled) {
        val totalSec = remaining / 1000
        val totalMin = (totalSec + 59) / 60  // 向上取整
        options.minByOrNull { kotlin.math.abs(it - totalMin.toInt()) } ?: 30
    } else 0

    Column(modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
        // 说明文字
        Text(strings.sleepTimerDesc,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 16.dp))

        // 开关
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Timer, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(strings.sleepTimer, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                if (isEnabled) {
                    val totalSec = (remaining / 1000).toInt()
                    val h = totalSec / 3600
                    val m = (totalSec % 3600) / 60
                    val s = totalSec % 60
                    val timeStr = if (h > 0) "${"%02d".format(h)}:${"%02d".format(m)}:${"%02d".format(s)}" else "${"%02d".format(m)}:${"%02d".format(s)}"
                    Text("${strings.sleepTimerActive}: $timeStr", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                } else {
                    Text(strings.sleepTimerNotEnabled, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Switch(
                checked = isEnabled,
                onCheckedChange = { enabled ->
                    if (enabled) {
                        // 开启时默认选择30分钟
                        playerViewModel.startSleepTimer(30)
                    } else {
                        playerViewModel.cancelSleepTimer()
                    }
                },
                colors = SwitchDefaults.colors(
                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
            )
        }

        if (isEnabled) {
            Spacer(Modifier.height(20.dp))

            // 时长选项
            SectionTitle(strings.select)
            options.forEach { minutes ->
                val isSelected = currentMinutes == minutes
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { playerViewModel.startSleepTimer(minutes) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = isSelected,
                        onClick = { playerViewModel.startSleepTimer(minutes) },
                        colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text("${minutes} min", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.weight(1f))
                    if (isSelected) {
                        Text(strings.inUse, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun MainSettingsPage(
    padding: PaddingValues,
    mainScrollState: androidx.compose.foundation.ScrollState,
    songs: List<Song>,
    isScanning: Boolean,
    currentThemeId: String,
    enabledSources: List<String>,
    audioSessionId: Int,
    context: android.content.Context,
    scope: kotlinx.coroutines.CoroutineScope,
    playerViewModel: PlayerViewModel,
    libraryViewModel: LibraryViewModel,
    onShowNasPage: () -> Unit,
    onShowThemePage: () -> Unit,
    onShowGuidePage: () -> Unit,
    onShowAboutPage: () -> Unit,
    onShowLyricsPage: () -> Unit,
    onShowLyricsCoverPage: () -> Unit,
    onShowRatioPage: () -> Unit,
    onShowBatchCoverPage: () -> Unit,
    onShowManualScanPage: () -> Unit,
    onShowAlbumArtPage: () -> Unit,
    onShowLyricsFontSizePage: () -> Unit,
    onShowLanguagePage: () -> Unit,
    onShowSkipSmallFolderPage: () -> Unit,
    onShowSleepTimerPage: () -> Unit,
    onSelectGroup: (String?) -> Unit,
    groupFocusRequesters: Map<String, FocusRequester> = emptyMap()
) {
    val strings = currentAppStrings()
    fun groupModifier(key: String): Modifier =
        groupFocusRequesters[key]?.let { Modifier.focusRequester(it) } ?: Modifier
    Column(modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(mainScrollState).padding(horizontal = 16.dp, vertical = 8.dp)) {
        // 根页只放 6 项分组（2026-12-21 与 H700/MIYOO 统一）；点进去才是具体选项
        SettingGroupRow(Icons.Default.Palette, strings.uiSettings, modifier = groupModifier("ui")) { onSelectGroup("ui") }
        SettingGroupRow(Icons.Default.Equalizer, strings.audioSettings, modifier = groupModifier("audio")) { onSelectGroup("audio") }
        SettingGroupRow(Icons.Default.Settings, strings.functionSettings, modifier = groupModifier("func")) { onSelectGroup("func") }
        SettingGroupRow(Icons.Default.Subtitles, strings.lyricsAndCover, modifier = groupModifier("media")) { onSelectGroup("media") }
        SettingGroupRow(Icons.Default.Info, strings.dataAndAbout, modifier = groupModifier("data")) { onSelectGroup("data") }
        // 末项：退出程序（与 H700/MIYOO 一致，直接执行不走二级页）
        SettingGroupRow(Icons.Default.Close, strings.exitApp,
            tint = MaterialTheme.colorScheme.error) {
            LogManager.i(SETTINGS_TAG, "点击: 退出程序")
            try {
                context.stopService(android.content.Intent(context,
                    com.example.mumuplayer.player.MusicService::class.java))
            } catch (_: Exception) { }
            (context as? android.app.Activity)?.finishAffinity()
        }
    }
}

/** 设置根页的分组入口行（图标 + 标题 + 右箭头） */
@Composable
private fun SettingGroupRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier.fillMaxWidth().padding(vertical = 4.dp)
            .heightIn(min = 68.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(26.dp), tint = tint)
        Spacer(Modifier.width(14.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Text("\u203a", style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 分组页：点根页 6 项之一进来，里面就是原来的各个 Section */
@Composable
private fun SettingsGroupPage(
    group: String,
    padding: PaddingValues,
    songs: List<Song>,
    isScanning: Boolean,
    currentThemeId: String,
    enabledSources: List<String>,
    audioSessionId: Int,
    context: android.content.Context,
    scope: CoroutineScope,
    playerViewModel: PlayerViewModel,
    libraryViewModel: LibraryViewModel,
    onShowNasPage: () -> Unit,
    onShowThemePage: () -> Unit,
    onShowGuidePage: () -> Unit,
    onShowAboutPage: () -> Unit,
    onShowLyricsPage: () -> Unit,
    onShowLyricsCoverPage: () -> Unit,
    onShowRatioPage: () -> Unit,
    onShowBatchCoverPage: () -> Unit,
    onShowManualScanPage: () -> Unit,
    onShowAlbumArtPage: () -> Unit,
    onShowLyricsFontSizePage: () -> Unit,
    onShowLanguagePage: () -> Unit,
    onShowSkipSmallFolderPage: () -> Unit,
    onShowSleepTimerPage: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        when (group) {
            "ui" -> UiSettingsSection(
                currentThemeId = currentThemeId,
                context = context,
                playerViewModel = playerViewModel,
                onShowThemePage = onShowThemePage,
                onShowRatioPage = onShowRatioPage,
                onShowLanguagePage = onShowLanguagePage
            )
            "audio" -> AudioSettingsSection(context = context, audioSessionId = audioSessionId)
            "func" -> FunctionSettingsSection(
                audioSessionId = audioSessionId,
                context = context,
                scope = scope,
                playerViewModel = playerViewModel,
                onShowSleepTimerPage = onShowSleepTimerPage
            )
            "media" -> LyricsCoverSection(
                context = context,
                enabledSources = enabledSources,
                libraryViewModel = libraryViewModel,
                onShowLyricsPage = onShowLyricsPage,
                onShowAlbumArtPage = onShowAlbumArtPage,
                onShowLyricsCoverPage = onShowLyricsCoverPage,
                onShowBatchCoverPage = onShowBatchCoverPage,
                onShowLyricsFontSizePage = onShowLyricsFontSizePage
            )
            "data" -> {
                MusicSettingsSection(
                    songs = songs,
                    isScanning = isScanning,
                    context = context,
                    scope = scope,
                    libraryViewModel = libraryViewModel,
                    onShowNasPage = onShowNasPage,
                    onShowManualScanPage = onShowManualScanPage,
                    onShowSkipSmallFolderPage = onShowSkipSmallFolderPage
                )
                Spacer(Modifier.height(14.dp))
                CacheClearSection(context = context, scope = scope)
                Spacer(Modifier.height(14.dp))
                AboutSection(onShowGuidePage = onShowGuidePage, onShowAboutPage = onShowAboutPage)
            }
        }
    }
}

@Composable
private fun LyricsFontSizePage(
    padding: PaddingValues,
    playerViewModel: PlayerViewModel
) {
    val strings = currentAppStrings()
    val context = LocalContext.current
    val lyricsFontSizeSettings = remember { LyricsFontSizeSettings(context) }
    val currentScale by playerViewModel.lyricsFontScale.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text(
            text = strings.lyricsFontTip,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        SectionTitle(strings.currentFont.format(LyricsFontSizeSettings.scaleDisplayName(currentScale, strings)))

        LyricsFontSizeSettings.SCALE_OPTIONS.forEach { scale ->
            val isSelected = currentScale == scale
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
                    .clickable { playerViewModel.setLyricsFontScale(scale) }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 预览文本
                Text(
                    text = LyricsFontSizeSettings.scaleDisplayName(scale, strings),
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = (16 * scale).sp),
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (isSelected) {
                    Text(
                        text = strings.inUse,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Spacer(Modifier.height(16.dp))

        // 说明框
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .padding(12.dp)
        ) {
            Text(
                text = strings.lyricsFontTip,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ====== 语言设置二级页 ======
@Composable
private fun LanguagePage(
    padding: PaddingValues,
    context: android.content.Context
) {
    val strings = currentAppStrings()
    val stateManager = remember { PlayerStateManager(context) }
    val currentLangCode = remember { mutableStateOf(stateManager.getLanguage()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text(
            "Language",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        Text(
            "Choose your language",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        Language.entries.forEach { lang ->
            val isSelected = currentLangCode.value == lang.code
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
                    .clickable {
                        if (!isSelected) {
                            currentLangCode.value = lang.code
                            stateManager.setLanguage(lang.code)
                            (context as? Activity)?.recreate()
                        }
                    }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    lang.displayName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.weight(1f),
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface
                )
                if (isSelected) Text(
                    strings.inUse,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

// ====== 跳过歌曲过少的目录二级页 ======
@Composable
private fun SkipSmallFolderPage(
    padding: PaddingValues,
    context: android.content.Context,
    libraryViewModel: LibraryViewModel
) {
    val strings = currentAppStrings()
    var minSongs by remember { mutableIntStateOf(com.example.mumuplayer.ui.viewmodel.LibraryViewModel.getMinSongsThreshold(context)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // 说明卡片
        Text(
            text = strings.skipFewSongs,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (minSongs <= 0) strings.skipFewSongsDesc
                   else strings.skipFewSongsDescFmt.format(minSongs),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))

        // 选项列表
        val options = listOf(0, 2, 5, 10, 20)
        options.forEach { value ->
            val isSelected = minSongs == value
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                    .clickable {
                        minSongs = value
                        com.example.mumuplayer.ui.viewmodel.LibraryViewModel.setMinSongsThreshold(context, value)
                        libraryViewModel.recomputeFolderGroups()
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = isSelected,
                    onClick = {
                        minSongs = value
                        com.example.mumuplayer.ui.viewmodel.LibraryViewModel.setMinSongsThreshold(context, value)
                        libraryViewModel.recomputeFolderGroups()
                    },
                    colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = if (value == 0) strings.unlimited else strings.songCount.format(value),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                )
            }
            if (value != options.last()) Spacer(Modifier.height(8.dp))
        }
    }
}
