package com.example.mumuplayer.ui.screens

import com.example.mumuplayer.data.LogManager
import com.example.mumuplayer.data.device.CoverScreenAdapter

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.ui.res.painterResource
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import com.example.mumuplayer.data.localization.currentAppStrings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Popup
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import coil.compose.AsyncImage
import androidx.compose.ui.graphics.painter.Painter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.example.mumuplayer.R
import com.example.mumuplayer.data.lyrics.AlbumArtCache
import com.example.mumuplayer.data.lyrics.AlbumArtFetcher
import com.example.mumuplayer.data.lyrics.LyricsCache
import com.example.mumuplayer.data.lyrics.LyricsFetcher
import com.example.mumuplayer.data.lyrics.AlbumArtWriter
import com.example.mumuplayer.data.lyrics.SourceOrderManager
import com.example.mumuplayer.data.model.LyricsResult
import com.example.mumuplayer.data.model.PlayMode
import com.example.mumuplayer.data.model.PlayerTheme
import com.example.mumuplayer.data.model.Song
import com.example.mumuplayer.data.model.resolveAlbumArtUri
import com.example.mumuplayer.data.repository.LyricsOffsetManager
import com.example.mumuplayer.data.repository.FavoritesManager
import com.example.mumuplayer.data.repository.LyricsCoverSettings
import com.example.mumuplayer.player.PlayerController
import com.example.mumuplayer.player.MusicService
import com.example.mumuplayer.ui.screens.components.LyricsDisplay
import com.example.mumuplayer.ui.screens.components.formatDuration

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun NowPlayingScreen(
    song: Song?,
    isPlaying: Boolean,
    currentPosition: Long,
    duration: Long,
    playMode: PlayMode,
    playerTheme: PlayerTheme,
    isFullScreen: Boolean,
    lyricsFontScale: Float = 1f,
    playbackSpeed: Float = 1f,
    isPortraitMode: Boolean = false,
    currentIndex: Int = 0,
    playlistSize: Int = 0,
    coverSizePercent: Float = 0.5f,
    simplifiedDisplay: Boolean = false,
    onSpeedChange: (Float) -> Unit = {},
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onTogglePlayMode: () -> Unit,
    onFullScreenChange: (Boolean) -> Unit,
    onBackToLibrary: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = currentAppStrings()
    val lyricsFetcher = remember { LyricsFetcher() }
    val albumArtFetcher = remember { AlbumArtFetcher() }
    val albumArtWriter = remember { AlbumArtWriter(context) }
    val lyricsCache = remember { LyricsCache(context) }
    val albumArtCache = remember { AlbumArtCache(context) }
    val sourceOrderManager = remember { SourceOrderManager(context) }
    val lyricsOffsetManager = remember { LyricsOffsetManager(context) }
    val lyricsCoverSettings = remember { LyricsCoverSettings(context) }
    val scope = rememberCoroutineScope()
    var showLyricsOverlay by remember { mutableStateOf(false) }
    var lyricsResult by remember { mutableStateOf(LyricsResult(emptyList(), "")) }
    var networkAlbumArtUrl by remember { mutableStateOf<String?>(null) }
    var isAlbumArtLoading by remember { mutableStateOf(false) }
    var searchTrigger by remember { mutableIntStateOf(0) }
    var lyricsTimeOffset by remember { mutableLongStateOf(0L) }
    var showOffsetDialog by remember { mutableStateOf(false) }
    var lastSongId by remember { mutableLongStateOf(-1L) }
    val favoritesManager = remember { FavoritesManager(context) }
    var favoriteIds by remember { mutableStateOf(favoritesManager.getIds()) }
    var showLyricsSourcePicker by remember { mutableStateOf(false) }
    var refetchSource by remember { mutableStateOf<String?>(null) }
    // 新增：歌词搜索流程状态
    var showSearchModePicker by remember { mutableStateOf(false) }
    var pendingSearchSource by remember { mutableStateOf<String?>(null) }
    var isSearching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf(emptyList<com.example.mumuplayer.data.model.LyricSearchResult>()) }
    var showSearchResults by remember { mutableStateOf(false) }
    var pendingOverwriteResult by remember { mutableStateOf<com.example.mumuplayer.data.model.LyricSearchResult?>(null) }
    var showOverwriteConfirm by remember { mutableStateOf(false) }
    val stateManager = remember { com.example.mumuplayer.data.repository.PlayerStateManager(context) }
    var showLockButton by remember { mutableStateOf(stateManager.isShowLockButton()) }
    val compactButtonBar = remember { stateManager.isCompactButtonBar() }
    var slideDirection by remember { mutableIntStateOf(0) }

    // 歌词专用的细粒度播放位置追踪（100ms间隔，不影响其他UI）
    val player = remember { PlayerController.getInstance(context) }
    var finePosition by remember { mutableLongStateOf(0L) }
    var seekPending by remember { mutableStateOf(false) }
    LaunchedEffect(song?.id) {  // 只在切歌时重启，seek 时 isPlaying 短暂变 false 不会中断协程
        finePosition = 0L  // 切歌时立即重置，防止上一首进度残留
        seekPending = false
        while (true) {
            // 始终解析实时单例：若 ExoPlayer 被空闲释放后重建，remember 缓存的旧实例会永远
            // 返回 isPlaying=false / currentPosition=0，导致主页面进度冻结在 0:00（切歌仍正常，
            // 因 ViewModel 用的是新实例），只有强杀重启才恢复。hasPlayer 兜底避免此时误建实例。
            val livePlayer = if (PlayerController.hasPlayer()) PlayerController.getInstance(context) else player
            if (livePlayer.isPlaying) {  // 用 ExoPlayer 实际状态，而非捕获的快照
                val pos = livePlayer.currentPosition.coerceAtLeast(0L)
                if (!seekPending) {
                    finePosition = pos
                } else if (pos > 0L && pos >= finePosition - 500L) {
                    // seek 完成后恢复自动追踪（pos 追上目标附近）
                    seekPending = false
                    finePosition = pos
                }
            }
            delay(100)
        }
    }

    // 切歌后将 slideDirection 重置为 0（自动下一曲时默认方向=1，不受上次按钮影响）
    LaunchedEffect(song?.id) {
        slideDirection = 0
    }

    // 监听通知栏可能修改的收藏状态，双向同步
    DisposableEffect(Unit) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "ids") {
                favoriteIds = favoritesManager.getIds()
            }
        }
        favoritesManager.registerOnChangeListener(listener)
        onDispose { favoritesManager.unregisterOnChangeListener(listener) }
    }

    // 包裹 onSeek：暂停时拖动进度条也能即时更新 finePosition
    val wrappedOnSeek: (Long) -> Unit = { pos ->
        seekPending = true
        finePosition = pos
        onSeek(pos)
    }

    val onNextWithDirection: () -> Unit = {
        LogManager.i("AnimDir", "onNextWithDirection: 设置 slideDirection=1")
        slideDirection = 1; onNext()
    }
    val onPreviousWithDirection: () -> Unit = {
        LogManager.i("AnimDir", "onPreviousWithDirection: 设置 slideDirection=-1")
        slideDirection = -1; onPrevious()
    }

    val onSearchLyrics: () -> Unit = {
        // 视频一律不联网(「听视频」):手动点搜索也不发请求,与 H700/MIYOO 一致
        if (song?.isVideo == true) {
            LogManager.i("NowPlaying_Load", "视频文件: 手动搜索已拦截,不联网")
        } else {
            searchTrigger++
            lyricsResult = LyricsResult(emptyList(), "", isLoading = true)
        }
    }

    // 切换歌曲时恢复偏移量并自动获取歌词和封面
    LaunchedEffect(song?.id, searchTrigger) {
        val logTag = "NowPlaying_Load"
        val tStart = System.currentTimeMillis()

        // === 切歌时立即重置封面状态，防止旧封面残留 ===
        val isNewSong = song?.id != lastSongId
        if (isNewSong) {
            networkAlbumArtUrl = null
            isAlbumArtLoading = false
        }

        // 快速跳过检查——如果歌词已加载且非手动搜索
        val skipReason = when {
            song == null -> "song==null"
            lyricsResult.lines.isNotEmpty() && searchTrigger == 0 && song.id == lastSongId -> "歌词已加载，跳过重复加载"
            else -> null
        }
        if (skipReason != null) {
            if (song == null) lyricsResult = LyricsResult(emptyList(), "")
            LogManager.i(logTag, "[${song?.id}] LaunchedEffect 跳过: $skipReason, searchTrigger=$searchTrigger")
            return@LaunchedEffect
        }

        // song 保证非null
        val s = song ?: return@LaunchedEffect

        // 视频文件一律不联网（「听视频」）：文件名多是动漫/影片标题，搜也白搜
        if (s.isVideo) {
            LogManager.i(logTag, "[${s.id}] 视频文件: 不联网取歌词/封面")
            lyricsResult = LyricsResult(emptyList(), "", isLoading = false)   // 清掉上一首的歌词/残留
            networkAlbumArtUrl = null
            lastSongId = s.id
            return@LaunchedEffect
        }

        // 跳过异常时长歌曲（<15s 或 >12min）：不获取歌词和封面
        if (stateManager.isSkipShortLongSongs() && s.duration > 0) {
            if (s.duration < 15_000L || s.duration > 720_000L) {
                LogManager.i(logTag, "[${s.id}] 跳过获取: 时长=${s.duration / 1000}s, 不符合要求")
                lastSongId = s.id
                return@LaunchedEffect
            }
        }

        // === 切歌：立即清空旧歌词，防止显示上一首歌的歌词 ===
        if (s.id != lastSongId) {
            lyricsResult = LyricsResult(emptyList(), "", isLoading = true)
        }

        val isFromSearch = searchTrigger > 0
        LogManager.i(logTag, "[${s.id}] ─── 开始加载歌词和封面: ${s.title}, isNewSong=${s.id != lastSongId}, searchTrigger=$searchTrigger ───")

        // 判断是否为新歌曲（切歌），手动搜索时绕过缓存
        lastSongId = s.id

        // 恢复该歌曲的歌词偏移??
        val offsetKey = LyricsOffsetManager.getKey(s.title, s.artist)
        // 仅新切歌时恢复偏移量；searchTrigger>0 说明是保存触发的重载，LRC 已含调整后时间戳，无需再恢复
        if (searchTrigger == 0) {
            lyricsTimeOffset = lyricsOffsetManager.getOffset(offsetKey)
        }
        // searchTrigger>0 时保持 lyricsTimeOffset=0（已在 onTimeOffsetChanged(0L) 中设置）
        LogManager.d(logTag, "restored offset: offsetKey=$offsetKey, lyricsTimeOffset=$lyricsTimeOffset, searchTrigger=$searchTrigger")

        // 尝试读缓存（切歌或手动搜索均先读缓存??
        val cacheKey = "${s.title}|${s.artist}|${s.filePath}"
        val cached = lyricsCache.get(cacheKey)
        val sourceOrder = sourceOrderManager.getEnabledSources()
        val writeLyricsToFile = lyricsCoverSettings.isWriteLyricsToFile()
        val loadEmbeddedLyrics = lyricsCoverSettings.isLoadEmbeddedLyrics()

        // 标记是否发起了网络请??
        var usedNetworkLyrics = false
        var usedNetworkCover = false

        // ====== 第一步：伴生 .lrc 文件（最高优先级） ======
        val companionLrcFile = if (s.filePath.isNotEmpty()) {
            lyricsFetcher.findCompanionLrcFile(s.filePath, s.title, s.artist)
        } else null

        LogManager.d(logTag, "companionLrcFile=${companionLrcFile?.absolutePath}, exists=${companionLrcFile?.exists()}")

        if (companionLrcFile != null) {
            try {
                val rawLrc = companionLrcFile.readText()
                LogManager.d(logTag, "companion rawLrc.length=${rawLrc.length}, first100=${rawLrc.take(100)}")
                val lines = lyricsFetcher.parseLrc(rawLrc)
                if (lines.isNotEmpty()) {
                    lyricsResult = LyricsResult(lines, "伴生文件", rawLrc = rawLrc)
                    lyricsCache.put(cacheKey, rawLrc, "伴生文件")
                    LogManager.i(logTag, "[${s.id}] 歌词来自伴生文件(最高优先级): ${companionLrcFile.name}, lines=${lines.size}")
                }
            } catch (e: Exception) {
                LogManager.e(logTag, "read companion file failed", e)
            }
        }

        // ====== 第二步：缓存（仅当伴生 .lrc 未命中时） ======
        if (lyricsResult.lines.isEmpty()) {
            LogManager.d(logTag, "companion miss, cached=${cached != null}, cached.source=${cached?.source}, cached.lines=${cached?.lines?.size}, isFromSearch=$isFromSearch")
            if (cached != null && cached.lines.isNotEmpty()) {
                lyricsResult = cached
                LogManager.i(logTag, "[${s.id}] 歌词命中缓存, 来源=${cached.source}")
            } else if (cached != null && !isFromSearch) {
                lyricsResult = cached
                LogManager.i(logTag, "[${s.id}] 歌词缓存为空（之前获取失败），跳过网络获取")
            }
        }

        // ====== 第三步：网络获取 ======
        if (lyricsResult.lines.isEmpty() && !(cached != null && !isFromSearch)) {
            lyricsResult = LyricsResult(emptyList(), "", isLoading = true)
            lyricsResult = lyricsFetcher.fetchLyrics(
                title = s.title,
                artist = s.artist,
                filePath = if (loadEmbeddedLyrics) s.filePath else "",
                sourceOrder = sourceOrder,
                onSourceProgress = { sourceName ->
                    if (lyricsResult.source != sourceName) {
                        lyricsResult = LyricsResult(emptyList(), sourceName, isLoading = true)
                    }
                }
            )
            usedNetworkLyrics = lyricsResult.source.isNotEmpty() && lyricsResult.source != "伴生文件"
            // 缓存获取到的歌词（不论有无结果，避免重复请求）
            lyricsCache.put(cacheKey, lyricsResult.rawLrc, lyricsResult.source)

            // 如果启用「歌词写入文件」且有歌词结果，写入伴生 .lrc 文件
            if (writeLyricsToFile && lyricsResult.lines.isNotEmpty() && s.filePath.isNotEmpty()) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    try {
                        val audioFile = java.io.File(s.filePath)
                        val parent = audioFile.parentFile
                        if (parent != null) {
                            val lrcFile = java.io.File(parent, "${audioFile.nameWithoutExtension}.lrc")
                            lrcFile.writeText(lyricsResult.rawLrc)
                        }
                    } catch (_: Exception) { }
                }
            }
        }
        val lyricsElapsed = System.currentTimeMillis() - tStart
        LogManager.i(logTag, "[${s.id}] 歌词加载完成: ${lyricsResult.lines.size}行, 来源=${lyricsResult.source}, 耗时=${lyricsElapsed}ms")

        // 保存歌词到小插件（保存完整数据，由 progressUpdater 根据进度显示当前行）
        if (lyricsResult.lines.isNotEmpty()) {
            // 保存完整歌词 JSON：[{"time":12345,"text":"歌词内容"}, ...]
            try {
                val arr = org.json.JSONArray()
                for (line in lyricsResult.lines) {
                    val obj = org.json.JSONObject()
                    obj.put("time", line.time)
                    obj.put("text", line.text)
                    arr.put(obj)
                }
                stateManager.saveWidgetLyricsData(arr.toString())
            } catch (_: Exception) {}
            // 同时保存前两句作为默认显示（双行歌词小组件）
            stateManager.saveWidgetLyrics(lyricsResult.lines.first().text)
            stateManager.saveWidgetLyricsNext(lyricsResult.lines.getOrNull(1)?.text ?: "")
            try {
                com.example.mumuplayer.player.MusicWidgetCompactProvider.updateAllWidgets(context)
                com.example.mumuplayer.player.MusicWidgetFullProvider.updateAllWidgets(context)
                com.example.mumuplayer.player.MusicWidgetFlexProvider.updateAllWidgets(context)
                com.example.mumuplayer.player.MusicWidgetFlex2Provider.updateAllWidgets(context)
            } catch (_: Exception) {}
        } else {
            // 无歌词：清空小组件歌词数据，避免残留上一首的内容
            stateManager.saveWidgetLyricsData("")
            stateManager.saveWidgetLyrics("")
            stateManager.saveWidgetLyricsNext("")
            stateManager.resetWidgetLyricsFlip()
            try {
                com.example.mumuplayer.player.MusicWidgetCompactProvider.updateAllWidgets(context)
                com.example.mumuplayer.player.MusicWidgetFullProvider.updateAllWidgets(context)
                com.example.mumuplayer.player.MusicWidgetFlexProvider.updateAllWidgets(context)
                com.example.mumuplayer.player.MusicWidgetFlex2Provider.updateAllWidgets(context)
            } catch (_: Exception) {}
        }

        // 专辑图解析：MediaStore/侧边图片文件(.jpg)
        var hasLocalArt = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                s.resolveAlbumArtUri(context) != null
            } catch (_: Throwable) { false }
        }

        if (hasLocalArt) {
            LogManager.i(logTag, "[${s.id}] 本地封面已存(MediaStore/侧边.jpg), 跳过网络获取")
        }

        if (!hasLocalArt) {
            LogManager.i("AlbumArt", "[${s.id}] 本地封面无效，进入网络搜索")
            isAlbumArtLoading = true
            val artKey = "${s.title}|${s.artist}|${s.filePath}"
            val cachedArt = albumArtCache.get(artKey)
            if (cachedArt != null) {
                val downloadOk = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    albumArtWriter.writeToSongFile(s.filePath, cachedArt)
                }
                if (downloadOk) {
                    networkAlbumArtUrl = cachedArt
                } else {
                    albumArtCache.remove(artKey)
                    LogManager.w("AlbumArt", "[${s.id}] 缓存URL下载失败，清除缓存重新搜索")
                }
            }

            if (networkAlbumArtUrl == null) {
                // 搜索封面，下载失败时换源重试（最多3次）
                var skipSources = emptySet<String>()
                var attempts = 0
                while (attempts < 3) {
                    attempts++
                    val result = albumArtFetcher.fetchAlbumArtUrl(s.title, s.artist, sourceOrder, skipSources = skipSources)
                    val url = result?.second
                    val sourceName = result?.first
                    if (url == null) break

                    val downloadOk = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        albumArtWriter.writeToSongFile(s.filePath, url)
                    }
                    if (downloadOk) {
                        networkAlbumArtUrl = url
                        albumArtCache.put(artKey, url)
                        LogManager.i("AlbumArt", "[${s.id}] 封面获取成功($sourceName): $url")
                        break
                    } else {
                        if (sourceName != null) skipSources = skipSources + sourceName
                        LogManager.w("AlbumArt", "[${s.id}] 源«$sourceName»下载失败，换源重试 (skipSources=$skipSources)")
                    }
                }
            }
            isAlbumArtLoading = false
        } else {
            isAlbumArtLoading = false
        }
        val totalElapsed = System.currentTimeMillis() - tStart
        LogManager.i(logTag, "[${s.id}] ─── 全部加载完成, 耗时=${totalElapsed}ms, hasLocalArt=${hasLocalArt}, networkUrl=${networkAlbumArtUrl != null} ───")
    }

    // 从指定歌词源重新获取歌词
    LaunchedEffect(refetchSource) {
        val source = refetchSource ?: return@LaunchedEffect
        val s = song ?: return@LaunchedEffect
        val logTag = "NowPlaying_Refetch"
        val cacheKey = "${s.title}|${s.artist}|${s.filePath}"

        // 先清空当前的歌词显示和缓存
        lyricsResult = LyricsResult(emptyList(), source, isLoading = true)
        lyricsCache.remove(cacheKey)

        // 删除伴生 .lrc 文件，确保从网络重新获取而非复用本地文件
        if (s.filePath.isNotEmpty()) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                try {
                    val audioFile = java.io.File(s.filePath)
                    val parent = audioFile.parentFile
                    if (parent != null) {
                        val lrcFile = java.io.File(parent, "${audioFile.nameWithoutExtension}.lrc")
                        if (lrcFile.exists()) {
                            lrcFile.delete()
                            LogManager.i(logTag, "[${s.id}] 已删除伴生 .lrc: ${lrcFile.name}")
                        }
                    }
                } catch (_: Exception) { }
            }
        }
        LogManager.i(logTag, "[${s.id}] 重新获取歌词: ${s.title}, 指定??$source")

        val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            lyricsFetcher.fetchLyrics(
                title = s.title,
                artist = s.artist,
                filePath = s.filePath,
                sourceOrder = listOf(source)
            )
        }

        lyricsResult = result
        if (result.rawLrc.isNotEmpty()) {
            lyricsCache.put(cacheKey, result.rawLrc, result.source)
        }
        LogManager.i(logTag, "[${s.id}] 重取完成: ${result.lines.size}?? 来源=${result.source}")
        refetchSource = null
    }

    // 将偏移量直接应用到歌词时间戳（最可靠，避免了 timeOffset 传递链路的同步问题）
    val adjustedLyricsResult = remember(lyricsResult, lyricsTimeOffset) {
        LogManager.d("LyricsOffset", "adjustedLyricsResult: lyricsTimeOffset=$lyricsTimeOffset, lines=${lyricsResult.lines.size}")
        if (lyricsTimeOffset != 0L && lyricsResult.lines.isNotEmpty()) {
            lyricsResult.copy(
                lines = lyricsResult.lines.map { it.copy(time = (it.time + lyricsTimeOffset).coerceAtLeast(0L)) }
            )
        } else {
            lyricsResult
        }
    }

   // ===== 全屏/普通模式切换动画：缩放过渡 =====
    AnimatedContent(
        targetState = isFullScreen,
        transitionSpec = {
            if (targetState) {
                // 进入全屏：fadeIn稍快，fadeOut稍慢，平滑过渡
                fadeIn(animationSpec = tween(350, easing = FastOutSlowInEasing))
                    .togetherWith(fadeOut(animationSpec = tween(250, easing = FastOutSlowInEasing)))
                    .using(SizeTransform(clip = true))
            } else {
                // 退出全屏：fadeIn稍慢，让新画面缓缓显现，避免闪烁
                fadeIn(animationSpec = tween(350, easing = FastOutSlowInEasing))
                    .togetherWith(fadeOut(animationSpec = tween(250, easing = FastOutSlowInEasing)))
                    .using(SizeTransform(clip = true))
            }
        },
        label = "fullscreen_transition"
    ) { fullScreen ->
        if (fullScreen) {
            BackHandler { onFullScreenChange(false) }
            FullScreenMode(
                song = song,
                showLockButton = showLockButton,
                slideDirection = slideDirection,
                isPlaying = isPlaying,
                currentPosition = finePosition,
                duration = duration,
                playMode = playMode,
                playerTheme = playerTheme,
                lyricsResult = adjustedLyricsResult,
                networkAlbumArtUrl = networkAlbumArtUrl,
                isAlbumArtLoading = isAlbumArtLoading,
                showLyricsOverlay = showLyricsOverlay,
                timeOffset = 0L,
                onRequestOffsetDialog = { showOffsetDialog = true },
                onToggleLyrics = { showLyricsOverlay = !showLyricsOverlay },
                onSearchLyrics = onSearchLyrics,
                onFullScreenChange = onFullScreenChange,
                onPlayPause = onPlayPause,
                onNext = onNextWithDirection,
                onPrevious = onPreviousWithDirection,
                onSeek = wrappedOnSeek,
                onTogglePlayMode = onTogglePlayMode,
                onBackToLibrary = onBackToLibrary,
                favoriteIds = favoriteIds,
                onToggleFavorite = { id ->
                    favoritesManager.toggle(id)
                    favoriteIds = favoritesManager.getIds()
                    try { MusicService.requestRefresh(context) } catch (_: Exception) {}
                },
                lyricsFontScale = lyricsFontScale,
                playbackSpeed = playbackSpeed,
                onSpeedChange = onSpeedChange,
                currentIndex = currentIndex,
                playlistSize = playlistSize,
                simplifiedDisplay = simplifiedDisplay,
                compactButtonBar = compactButtonBar
            )
        } else if (isPortraitMode) {
            PortraitMode(
                song = song,
                isPlaying = isPlaying,
                currentPosition = finePosition,
                duration = duration,
                playMode = playMode,
                playerTheme = playerTheme,
                lyricsResult = adjustedLyricsResult,
                networkAlbumArtUrl = networkAlbumArtUrl,
                isAlbumArtLoading = isAlbumArtLoading,
                slideDirection = slideDirection,
                currentIndex = currentIndex,
                playlistSize = playlistSize,
                simplifiedDisplay = simplifiedDisplay,
                onRequestOffsetDialog = { showOffsetDialog = true },
                onShowSourcePicker = { showLyricsSourcePicker = true },
                onSearchLyrics = onSearchLyrics,
                onEnterFullScreen = { onFullScreenChange(true) },
                onPlayPause = onPlayPause,
                onNext = onNextWithDirection,
                onPrevious = onPreviousWithDirection,
                onSeek = wrappedOnSeek,
                onTogglePlayMode = onTogglePlayMode,
                favoriteIds = favoriteIds,
                onToggleFavorite = { id ->
                    favoritesManager.toggle(id)
                    favoriteIds = favoritesManager.getIds()
                    try { MusicService.requestRefresh(context) } catch (_: Exception) {}
                },
                lyricsFontScale = lyricsFontScale,
                playbackSpeed = playbackSpeed,
                onSpeedChange = onSpeedChange,
                compactButtonBar = compactButtonBar,
                modifier = modifier
            )
        } else {
            NormalMode(
                song = song,
                isPlaying = isPlaying,
                currentPosition = finePosition,
                duration = duration,
                playMode = playMode,
                playerTheme = playerTheme,
                lyricsResult = adjustedLyricsResult,
                networkAlbumArtUrl = networkAlbumArtUrl,
                isAlbumArtLoading = isAlbumArtLoading,
                slideDirection = slideDirection,
                timeOffset = 0L,
                onRequestOffsetDialog = { showOffsetDialog = true },
                onShowSourcePicker = { showLyricsSourcePicker = true },
                onSearchLyrics = onSearchLyrics,
                onEnterFullScreen = { onFullScreenChange(true) },
                onPlayPause = onPlayPause,
                onNext = onNextWithDirection,
                onPrevious = onPreviousWithDirection,
                onSeek = wrappedOnSeek,
                onTogglePlayMode = onTogglePlayMode,
                favoriteIds = favoriteIds,
                onToggleFavorite = { id ->
                    favoritesManager.toggle(id)
                    favoriteIds = favoritesManager.getIds()
                    try { MusicService.requestRefresh(context) } catch (_: Exception) {}
                },
                lyricsFontScale = lyricsFontScale,
                playbackSpeed = playbackSpeed,
                onSpeedChange = onSpeedChange,
                coverSizePercent = coverSizePercent,
                currentIndex = currentIndex,
                playlistSize = playlistSize,
                simplifiedDisplay = simplifiedDisplay,
                modifier = modifier,
                compactButtonBar = compactButtonBar
            )
        }
    }

    // 歌词偏移弹窗
    if (showOffsetDialog && song != null) {
        LyricsOffsetDialog(
            song = song,
            lyricsTimeOffset = lyricsTimeOffset,
            lyricsResult = lyricsResult,
            lyricsCache = lyricsCache,
            scope = scope,
            showDialog = true,
            lyricsOffsetManager = lyricsOffsetManager,
            onDismiss = { showOffsetDialog = false },
            onTimeOffsetChanged = { lyricsTimeOffset = it },
            onSaveComplete = { searchTrigger++ }
        )
    }

    // 歌词源选择弹窗（半透明，列出所有歌词来源）
    if (showLyricsSourcePicker && song != null) {
        LyricsSourcePickerDialog(
            song = song,
            showDialog = true,
            currentSource = lyricsResult.source,
            sourceOrderManager = sourceOrderManager,
            onSourceSelected = { source ->
                // 选源后弹出搜索方式选择
                pendingSearchSource = source
                showSearchModePicker = true
            },
            onDismiss = { showLyricsSourcePicker = false }
        )
    }

    // 搜索方式选择弹窗（TAG / 文件名）
    if (showSearchModePicker && song != null) {
        SearchModePickerDialog(
            song = song,
            showDialog = true,
            onSearchByTag = {
                showSearchModePicker = false
                val source = pendingSearchSource ?: return@SearchModePickerDialog
                scope.launch {
                    isSearching = true
                    showSearchResults = true
                    searchResults = lyricsFetcher.searchLyrics(
                        source = source,
                        title = song.title,
                        artist = song.artist,
                        filename = song.filePath,
                        useFilename = false
                    )
                    isSearching = false
                }
            },
            onSearchByFilename = {
                showSearchModePicker = false
                val source = pendingSearchSource ?: return@SearchModePickerDialog
                scope.launch {
                    isSearching = true
                    showSearchResults = true
                    searchResults = lyricsFetcher.searchLyrics(
                        source = source,
                        title = song.title,
                        artist = song.artist,
                        filename = song.filePath,
                        useFilename = true
                    )
                    isSearching = false
                }
            },
            onDismiss = {
                showSearchModePicker = false
                pendingSearchSource = null
            }
        )
    }

    // 搜索结果列表弹窗
    if (showSearchResults && song != null) {
        SearchResultListDialog(
            song = song,
            showDialog = true,
            results = searchResults,
            isSearching = isSearching,
            onSelectResult = { result ->
                // 选择结果后弹出覆盖确认
                pendingOverwriteResult = result
                showSearchResults = false
                showOverwriteConfirm = true
            },
            onDismiss = {
                showSearchResults = false
                searchResults = emptyList()
                pendingSearchSource = null
            }
        )
    }

    // 覆盖确认弹窗
    if (showOverwriteConfirm && song != null) {
        OverwriteConfirmDialog(
            song = song,
            showDialog = true,
            newResult = pendingOverwriteResult,
            currentSource = lyricsResult.source,
            onConfirm = {
                showOverwriteConfirm = false
                val result = pendingOverwriteResult ?: return@OverwriteConfirmDialog
                // 清空当前歌词并重新获取
                val cacheKey = "${song.title}|${song.artist}|${song.filePath}"
                lyricsResult = com.example.mumuplayer.data.model.LyricsResult(
                    emptyList(), result.source, isLoading = true
                )
                lyricsCache.remove(cacheKey)
                // 删除伴生 .lrc 文件
                if (song.filePath.isNotEmpty()) {
                    scope.launch(Dispatchers.IO) {
                        try {
                            val audioFile = java.io.File(song.filePath)
                            val parent = audioFile.parentFile
                            if (parent != null) {
                                val lrcFile = java.io.File(
                                    parent,
                                    "${audioFile.nameWithoutExtension}.lrc"
                                )
                                if (lrcFile.exists()) {
                                    lrcFile.delete()
                                    LogManager.i(
                                        "NowPlaying_Search",
                                        "已删除伴生 .lrc: ${lrcFile.name}"
                                    )
                                }
                            }
                        } catch (_: Exception) {}
                    }
                }
                // 获取歌词
                scope.launch {
                    val lyricsResultData = withContext(Dispatchers.IO) {
                        lyricsFetcher.fetchLyricsForSearchResult(result)
                    }
                    lyricsResult = lyricsResultData
                    if (lyricsResultData.rawLrc.isNotEmpty()) {
                        lyricsCache.put(
                            cacheKey,
                            lyricsResultData.rawLrc,
                            lyricsResultData.source
                        )
                    }
                    LogManager.i(
                        "NowPlaying_Search",
                        "搜索结果歌词获取完成: ${lyricsResultData.lines.size}行, 来源=${lyricsResultData.source}"
                    )
                }
                pendingOverwriteResult = null
                pendingSearchSource = null
            },
            onDismiss = {
                showOverwriteConfirm = false
                pendingOverwriteResult = null
            }
        )
    }
}

// ==================== 竖屏播放模式 ====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PortraitMode(
    song: Song?,
    isPlaying: Boolean,
    currentPosition: Long,
    duration: Long,
    playMode: PlayMode,
    playerTheme: PlayerTheme,
    lyricsResult: LyricsResult,
    networkAlbumArtUrl: String?,
    isAlbumArtLoading: Boolean = false,
    slideDirection: Int = 0,
    currentIndex: Int = 0,
    playlistSize: Int = 0,
    simplifiedDisplay: Boolean = false,
    onRequestOffsetDialog: (() -> Unit)? = null,
    onShowSourcePicker: () -> Unit = {},
    onSearchLyrics: () -> Unit = {},
    onEnterFullScreen: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onTogglePlayMode: () -> Unit,
    favoriteIds: Set<Long> = emptySet(),
    onToggleFavorite: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
    lyricsFontScale: Float = 1f,
    playbackSpeed: Float = 1f,
    onSpeedChange: (Float) -> Unit = {},
    compactButtonBar: Boolean = false
) {
    val strings = currentAppStrings()
    val context = LocalContext.current
    var currentUri by remember { mutableStateOf<Uri?>(null) }
    var prevUri by remember { mutableStateOf<Uri?>(null) }
    val animProgress = remember { Animatable(1f) }
    val capturedDirection = remember { mutableIntStateOf(1) }
    var hasPreviousSong by remember { mutableStateOf(false) }
    var uriInitialized by remember { mutableStateOf(false) }

    // 合并 URI 解析和动画：先保存旧 URI → 解析新 URI → 再播动画
    LaunchedEffect(song?.id, song?.albumArtUri, networkAlbumArtUrl) {
        try {
            prevUri = currentUri
            val localUri = withContext(Dispatchers.IO) { song?.resolveAlbumArtUri(context) }
            currentUri = networkAlbumArtUrl?.let { Uri.parse(it) } ?: localUri
            uriInitialized = true

            if (song?.id != null && hasPreviousSong) {
                capturedDirection.intValue = if (slideDirection != 0) slideDirection else 1
                animProgress.snapTo(0f)
                animProgress.animateTo(1f, animationSpec = tween(600))
            }
            hasPreviousSong = true
        } catch (_: Exception) { }
    }

    val thumbInteractionSource = remember { MutableInteractionSource() }
    val config = LocalConfiguration.current
    val maxTitleWidthDp = (minOf(config.screenWidthDp, config.screenHeightDp) * 0.6f).dp

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .drawBehind {
                // Walkman 主题金属质感层叠
                // 金属质感背景改由 MainActivity 按窗口统一绘制（含外屏顶部留白/底部导航栏），避免上下白边
            }
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        // ---- 顶部：左上角 (N/N)，居中歌名 + 换行歌手，右侧歌词按钮 ----
        Box(modifier = Modifier.fillMaxWidth()) {
            // 计数器 - 简化模式下隐藏
            if (!simplifiedDisplay) {
                Text(
                    text = "${currentIndex + 1}/${playlistSize}",
                    style = MaterialTheme.typography.labelMedium,
                    color = playerTheme.textColor.copy(alpha = 0.5f),
                    modifier = Modifier.align(Alignment.CenterStart)
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.align(Alignment.Center).widthIn(max = maxTitleWidthDp)
            ) {
                Text(
                    text = song?.title ?: strings.noSongSelected,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = playerTheme.textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                song?.let {
                    Text(
                        text = it.artist.ifEmpty { strings.unknownArtist },
                        style = MaterialTheme.typography.bodySmall,
                        color = playerTheme.textColor.copy(alpha = 0.6f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            // 右上角：歌词偏移/重新获取按钮
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                horizontalArrangement = Arrangement.End
            ) {
                if (onRequestOffsetDialog != null) {
                    IconButton(onClick = onRequestOffsetDialog, modifier = Modifier.size(26.dp)) {
                        Icon(
                            imageVector = Icons.Default.Timer,
                            contentDescription = strings.lyricsOffset,
                            tint = playerTheme.textColor.copy(alpha = 0.5f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(onClick = onShowSourcePicker, modifier = Modifier.size(26.dp)) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = strings.refetchLyrics,
                            tint = playerTheme.textColor.copy(alpha = 0.5f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // ---- 专辑封面（正方形，可点击进入全屏）----
        // 宽取 min(屏幕宽度, 屏幕高度×55%)，确保 4:3 等矮屏有足够剩余空间给底部控件
        val coverSize = minOf(config.screenWidthDp, (config.screenHeightDp * 0.55f).toInt())
        Box(
            modifier = Modifier
                .width(coverSize.dp)
                .aspectRatio(1f)
                .align(Alignment.CenterHorizontally)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(playerTheme.primaryColor.copy(alpha = 0.15f))
                    .clickable(onClick = onEnterFullScreen),
                contentAlignment = Alignment.Center
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // 旧封面（淡出）
                    if (animProgress.value < 1f && uriInitialized) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = 1f - animProgress.value }
                        ) {
                            AlbumCover(
                                displayUri = prevUri,
                                isPlaying = isPlaying,
                                isAlbumArtLoading = isAlbumArtLoading,
                                networkAlbumArtUrl = networkAlbumArtUrl,
                                progress = armSlide(currentPosition, duration)
                            )
                        }
                    }
                    // 新封面（淡入 + 水平滑动）
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = animProgress.value
                                val slidePx = (1f - animProgress.value) * size.width
                                translationX = if (capturedDirection.intValue == 1) slidePx else -slidePx
                            }
                    ) {
                        AlbumCover(
                            displayUri = currentUri,
                            isPlaying = isPlaying,
                            isAlbumArtLoading = isAlbumArtLoading,
                            networkAlbumArtUrl = networkAlbumArtUrl,
                            progress = armSlide(currentPosition, duration)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // ---- 歌词区域 ----
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            LyricsDisplay(
                lyrics = lyricsResult,
                currentPosition = currentPosition,
                onRequestOffsetDialog = null,
                onSearchLyrics = onSearchLyrics,
                fontScale = lyricsFontScale,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        // ---- 进度条 ----
        Slider(
            value = if (duration > 0) (currentPosition.toFloat() / duration) else 0f,
            onValueChange = { fraction -> onSeek((fraction * duration).toLong()) },
            modifier = Modifier.fillMaxWidth(),
            colors = SliderDefaults.colors(
                thumbColor = playerTheme.accentColor,
                activeTrackColor = playerTheme.accentColor
            ),
            thumb = {
                SliderDefaults.Thumb(
                    modifier = Modifier.size(14.dp),
                    interactionSource = thumbInteractionSource
                )
            },
            track = { sliderState ->
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                    ) {
                        val trackY = size.height / 2
                        val activeEnd = size.width * sliderState.value
                        drawLine(
                            color = playerTheme.textColor.copy(alpha = 0.15f),
                            start = Offset(0f, trackY),
                            end = Offset(size.width, trackY),
                            strokeWidth = 2.dp.toPx()
                        )
                        drawLine(
                            color = playerTheme.accentColor.copy(alpha = 0.45f),
                            start = Offset(0f, trackY),
                            end = Offset(activeEnd, trackY),
                            strokeWidth = 2.dp.toPx()
                        )
                    }
                }
        )

        // ---- 时间 ----
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatDuration(currentPosition),
                style = MaterialTheme.typography.labelSmall,
                color = playerTheme.textColor.copy(alpha = 0.5f)
            )
            Text(
                text = formatDuration(duration),
                style = MaterialTheme.typography.labelSmall,
                color = playerTheme.textColor.copy(alpha = 0.5f)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        // ---- 控制栏（复用 NormalModeButtonBar）----
        NormalModeButtonBar(
            playerTheme = playerTheme,
            playMode = playMode,
            isPlaying = isPlaying,
            song = song,
            favoriteIds = favoriteIds,
            onTogglePlayMode = onTogglePlayMode,
            onPrevious = onPrevious,
            onPlayPause = onPlayPause,
            onNext = onNext,
            onToggleFavorite = onToggleFavorite,
            onEnterFullScreen = onEnterFullScreen,
            playbackSpeed = playbackSpeed,
            onSpeedChange = onSpeedChange,
            compactButtonBar = compactButtonBar
        )
    }
}

// ==================== 正常播放模式 ====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NormalMode(
    song: Song?,
    isPlaying: Boolean,
    currentPosition: Long,
    duration: Long,
    playMode: PlayMode,
    playerTheme: PlayerTheme,
    lyricsResult: LyricsResult,
    networkAlbumArtUrl: String?,
    isAlbumArtLoading: Boolean = false,
    slideDirection: Int = 0,
    timeOffset: Long = 0L,
    onRequestOffsetDialog: (() -> Unit)? = null,
    onShowSourcePicker: () -> Unit = {},
    onSearchLyrics: () -> Unit = {},
    onEnterFullScreen: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onTogglePlayMode: () -> Unit,
    favoriteIds: Set<Long> = emptySet(),
    onToggleFavorite: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
    lyricsFontScale: Float = 1f,
    playbackSpeed: Float = 1f,
    onSpeedChange: (Float) -> Unit = {},
    coverSizePercent: Float = 0.5f,
    currentIndex: Int = 0,
    playlistSize: Int = 0,
    simplifiedDisplay: Boolean = false,
    compactButtonBar: Boolean = false
) {

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .drawBehind {
                // Walkman 主题金属质感?? 层叠??
                // 金属质感背景改由 MainActivity 按窗口统一绘制（含外屏顶部留白/底部导航栏），避免上下白边
            }
            .padding(horizontal = 12.dp)
        .statusBarsPadding()
        .padding(bottom = 4.dp)
    ) {
        val thumbInteractionSource = remember { MutableInteractionSource() }

        NormalModeAlbumInfoRow(
            modifier = Modifier.weight(1f),
            song = song,
            isPlaying = isPlaying,
            currentPosition = currentPosition,
            duration = duration,
            playerTheme = playerTheme,
            lyricsResult = lyricsResult,
            networkAlbumArtUrl = networkAlbumArtUrl,
            isAlbumArtLoading = isAlbumArtLoading,
            slideDirection = slideDirection,
            timeOffset = timeOffset,
            onRequestOffsetDialog = onRequestOffsetDialog,
            onShowSourcePicker = onShowSourcePicker,
            onSearchLyrics = onSearchLyrics,
            onEnterFullScreen = onEnterFullScreen,
            lyricsFontScale = lyricsFontScale,
            coverSizePercent = coverSizePercent
        )

        Spacer(modifier = Modifier.height(4.dp))

        // 进度条（小圆点指示器）
        Slider(
            value = if (duration > 0) (currentPosition.toFloat() / duration) else 0f,
            onValueChange = { fraction -> onSeek((fraction * duration).toLong()) },
            modifier = Modifier.fillMaxWidth(),
            colors = SliderDefaults.colors(
                thumbColor = playerTheme.accentColor,
                activeTrackColor = playerTheme.accentColor
            ),
            thumb = {
                SliderDefaults.Thumb(
                    modifier = Modifier.size(14.dp),
                    interactionSource = thumbInteractionSource
                )
            },
            track = { sliderState ->
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                    ) {
                        val trackY = size.height / 2
                        val activeEnd = size.width * sliderState.value
                        drawLine(
                            color = playerTheme.textColor.copy(alpha = 0.15f),
                            start = Offset(0f, trackY),
                            end = Offset(size.width, trackY),
                            strokeWidth = 2.dp.toPx()
                        )
                        drawLine(
                            color = playerTheme.accentColor.copy(alpha = 0.45f),
                            start = Offset(0f, trackY),
                            end = Offset(activeEnd, trackY),
                            strokeWidth = 2.dp.toPx()
                        )
                    }
                }
        )

        // 时间 + 计数器 (同一行)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatDuration(currentPosition),
                style = MaterialTheme.typography.labelSmall,
                color = playerTheme.textColor.copy(alpha = 0.5f)
            )
            // 计数器 - 简化模式下隐藏
            if (playlistSize > 0 && !simplifiedDisplay) {
                Text(
                    text = "${currentIndex + 1}/$playlistSize",
                    style = MaterialTheme.typography.labelSmall,
                    color = playerTheme.textColor.copy(alpha = 0.4f)
                )
            }
            Text(
                text = formatDuration(duration),
                style = MaterialTheme.typography.labelSmall,
                color = playerTheme.textColor.copy(alpha = 0.5f)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        NormalModeButtonBar(
            playerTheme = playerTheme,
            playMode = playMode,
            isPlaying = isPlaying,
            song = song,
            favoriteIds = favoriteIds,
            onTogglePlayMode = onTogglePlayMode,
            onPrevious = onPrevious,
            onPlayPause = onPlayPause,
            onNext = onNext,
            onToggleFavorite = onToggleFavorite,
            onEnterFullScreen = onEnterFullScreen,
            playbackSpeed = playbackSpeed,
            onSpeedChange = onSpeedChange,
            compactButtonBar = compactButtonBar
        )
    }
}

// ==================== 全屏播放模式 ====================

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun FullScreenMode(
    song: Song?,
    showLockButton: Boolean = true,
    slideDirection: Int = 0,
    isPlaying: Boolean,
    currentPosition: Long,
    duration: Long,
    playMode: PlayMode,
    playerTheme: PlayerTheme,
    lyricsResult: LyricsResult,
    networkAlbumArtUrl: String?,
    isAlbumArtLoading: Boolean = false,
    showLyricsOverlay: Boolean,
    timeOffset: Long = 0L,
    onRequestOffsetDialog: (() -> Unit)? = null,
    onToggleLyrics: () -> Unit,
    onSearchLyrics: () -> Unit = {},
    onFullScreenChange: (Boolean) -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onTogglePlayMode: () -> Unit,
    onBackToLibrary: () -> Unit,
    favoriteIds: Set<Long> = emptySet(),
    onToggleFavorite: (Long) -> Unit = {},
    lyricsFontScale: Float = 1f,
    playbackSpeed: Float = 1f,
    onSpeedChange: (Float) -> Unit = {},
    currentIndex: Int = 0,
    playlistSize: Int = 0,
    simplifiedDisplay: Boolean = false,
    compactButtonBar: Boolean = false
) {
    val thumbInteractionSource = remember { MutableInteractionSource() }
    val fsContext = LocalContext.current
    val fsSpeedPlayer = remember { PlayerController.getInstance(fsContext) }
    var fsShowSpeedDialog by remember { mutableStateOf(false) }
    var isScreenLocked by remember { mutableStateOf(false) }

    // 竖屏模式：封面略微上移，避免与底部歌词重叠
    val fsConfig = LocalConfiguration.current
    val isPortrait = fsConfig.screenHeightDp > fsConfig.screenWidthDp
    val coverVerticalOffset = if (isPortrait) -(fsConfig.screenHeightDp * 0.10f).dp else 0.dp

    // 全屏专辑封面：动画处理（放在分支外，歌词层 bgUri 也需要 fsCurrentUri）
    var fsCurrentUri by remember { mutableStateOf<Uri?>(null) }
    var fsPrevUri by remember { mutableStateOf<Uri?>(null) }
    val fsAnimProgress = remember { Animatable(1f) }
    val fsCapturedDirection = remember { mutableIntStateOf(1) }
    // 标记是否首次进入全屏，首次不播切歌动画
    var fsHasPreviousSong by remember { mutableStateOf(false) }
    // URI 是否至少解析过一次，防止第一次显示黑胶
    var fsUriInitialized by remember { mutableStateOf(false) }

    // 合并 URI 解析和动画：先保存旧 URI → 解析新 URI → 再播动画
    LaunchedEffect(song?.id, song?.albumArtUri) {
        try {
            fsPrevUri = fsCurrentUri
            val localUri = withContext(Dispatchers.IO) { song?.resolveAlbumArtUri(fsContext) }
            fsCurrentUri = networkAlbumArtUrl?.let { android.net.Uri.parse(it) } ?: localUri
            fsUriInitialized = true

            if (song?.id != null && fsHasPreviousSong) {
                fsCapturedDirection.intValue = if (slideDirection != 0) slideDirection else 1
                fsAnimProgress.snapTo(0f)
                fsAnimProgress.animateTo(1f, animationSpec = tween(600))
            }
            fsHasPreviousSong = true
        } catch (_: Exception) { }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .drawBehind {
                // Walkman 主题金属质感?? 层叠??
                // 金属质感背景改由 MainActivity 按窗口统一绘制（含外屏顶部留白/底部导航栏），避免上下白边
            }
        ) {
        // 背景层（上划进入歌词/右划退出全屏）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(onToggleLyrics, onFullScreenChange) {
                    var totalY = 0f
                    var totalX = 0f
                    detectDragGestures(
                        onDragStart = { totalY = 0f; totalX = 0f },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            totalY += dragAmount.y
                            totalX += dragAmount.x
                        },
                        onDragEnd = {
                            when {
                                totalY < -150f -> {  // 上划进入歌词模式
                                    onToggleLyrics()
                                }
                                totalX > 150f -> {  // 右划：歌词模式→全屏封面，全屏封面→普通页
                                    if (showLyricsOverlay) {
                                        onToggleLyrics()
                                    } else {
                                        onFullScreenChange(false)
                                    }
                                }
                            }
                        }
                    )
                }
        ) {
            if (showLyricsOverlay) {
                // 歌词模式：有封面则模糊显示，无封面则使用主题??
                val bgUri = networkAlbumArtUrl?.let { android.net.Uri.parse(it) }
                    ?: fsCurrentUri

                if (bgUri != null) {
                    val bgPainter = rememberAsyncImagePainter(
                        model = ImageRequest.Builder(fsContext)
                            .data(bgUri)
                            .size(1024)
                            .crossfade(true)
                            .build()
                    )
                    if (bgPainter.state is coil.compose.AsyncImagePainter.State.Success) {
                        Image(
                            painter = bgPainter,
                            contentDescription = null,
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(0.30f),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        // 加载??失败 ??主题色背??
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(playerTheme.primaryColor.copy(alpha = 0.15f))
                        )
                    }
                } else {
                    // 无封????主题色背??
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(playerTheme.primaryColor.copy(alpha = 0.15f))
                    )
                }
                // 深色遮罩，压低背景亮度保证歌词可读性，同时仍可看清专辑封面??
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.32f))
                )
            } else {
                Box(modifier = Modifier.fillMaxSize().offset(y = coverVerticalOffset)) {
                    // 旧封面（淡出）
                    if (fsAnimProgress.value < 1f && fsUriInitialized) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = 1f - fsAnimProgress.value }
                        ) {
                            AlbumCover(
                                displayUri = fsPrevUri,
                                isPlaying = isPlaying,
                                isAlbumArtLoading = isAlbumArtLoading,
                                networkAlbumArtUrl = networkAlbumArtUrl,
                                requestSize = 1024,
                                contentScale = ContentScale.Fit,
                                progress = armSlide(currentPosition, duration)
                            )
                        }
                    }
                    // 新封面（滑入）
                    if (fsUriInitialized) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    if (fsAnimProgress.value < 1f) {
                                        val slidePx = (1f - fsAnimProgress.value) * size.width
                                        translationX = if (fsCapturedDirection.intValue == 1) slidePx else -slidePx
                                    }
                                }
                        ) {
                            AlbumCover(
                                displayUri = fsCurrentUri,
                                isPlaying = isPlaying,
                                isAlbumArtLoading = isAlbumArtLoading,
                                networkAlbumArtUrl = networkAlbumArtUrl,
                                requestSize = 1024,
                                contentScale = ContentScale.Fit,
                                progress = armSlide(currentPosition, duration)
                            )
                        }
                    }
                }
            }
        }

        // 歌词层（右划返回专辑全屏）
        if (showLyricsOverlay) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 100.dp, bottom = 180.dp)
                    .pointerInput(onToggleLyrics) {
                        var totalX = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { totalX = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                if (dragAmount > 0f) {
                                    change.consume()
                                    totalX += dragAmount
                                }
                            },
                            onDragEnd = {
                                if (totalX > 150f) {  // 右划返回专辑全屏
                                    onToggleLyrics()
                                }
                            }
                        )
                    }
            ) {
                LyricsDisplay(
                    lyrics = lyricsResult,
                    currentPosition = currentPosition + timeOffset,
                    isFullScreen = true,
                    onRequestOffsetDialog = onRequestOffsetDialog,
                    onSearchLyrics = onSearchLyrics,
                    accentColor = playerTheme.primaryColor,
                    fontScale = lyricsFontScale,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // 底部暗色渐变（在歌词层之上，保证底部控件可读性）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.7f)
                        )
                    )
                )
        )

        // 顶部歌名 + 歌手（合并为一行，格式：歌曲-歌手）
        if (song != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(top = 12.dp)
                    .statusBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (song.artist.isNotEmpty()) "${song.artist} - ${song.title}" else song.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                // 与下方歌词/封面空出间距
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        // 底部半透明控件区域（在最上层，不被任何点击拦截）
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 12.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 歌曲信息
            val currentLineIndex = lyricsResult.lines.indexOfLast { it.time <= currentPosition }
            if (!showLyricsOverlay && lyricsResult.lines.isNotEmpty() && currentLineIndex >= 0) {
                // 专辑封面模式 + 有歌词：当前行加粗 + 下一行普通，做出区分
                val nextLineIndex = currentLineIndex + 1
                Text(
                    text = lyricsResult.lines[currentLineIndex].text,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White.copy(alpha = 0.95f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                if (nextLineIndex < lyricsResult.lines.size) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = lyricsResult.lines[nextLineIndex].text,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Normal
                        ),
                        color = Color.White.copy(alpha = 0.55f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 进度??
            Slider(
                value = if (duration > 0) (currentPosition.toFloat() / duration) else 0f,
                onValueChange = { fraction -> onSeek((fraction * duration).toLong()) },
                modifier = Modifier.fillMaxWidth(),
                colors = SliderDefaults.colors(
                    thumbColor = Color.Red.copy(alpha = 0.7f),
                    activeTrackColor = Color.White.copy(alpha = 0.6f),
                    inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                ),
                thumb = {
                    SliderDefaults.Thumb(
                        modifier = Modifier.size(14.dp),
                        interactionSource = thumbInteractionSource
                    )
                },
                track = { sliderState ->
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                    ) {
                        val trackY = size.height / 2
                        val activeEnd = size.width * sliderState.value
                        drawLine(
                            color = Color.White.copy(alpha = 0.2f),
                            start = Offset(0f, trackY),
                            end = Offset(size.width, trackY),
                            strokeWidth = 2.dp.toPx()
                        )
                        drawLine(
                            color = Color.White.copy(alpha = 0.6f),
                            start = Offset(0f, trackY),
                            end = Offset(activeEnd, trackY),
                            strokeWidth = 2.dp.toPx()
                        )
                    }
                }
            )

            // 时间 + 计数器 (同一行)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatDuration(currentPosition),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.5f)
                )
                // 计数器 - 简化模式下隐藏
                if (playlistSize > 0 && !simplifiedDisplay) {
                    Text(
                        text = "${currentIndex + 1}/$playlistSize",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.4f)
                    )
                }
                Text(
                    text = formatDuration(duration),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.5f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 控制按钮（半透明，适当缩小避免窄屏贴在一起）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 倍速按钮（左侧??
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clickable(onClick = { fsShowSpeedDialog = true }),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${"%.2f".format(playbackSpeed).trimEnd('0').trimEnd('.')}x",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (playbackSpeed != 1.0f) Color.Red else Color.White.copy(alpha = 0.65f)
                    )

                    // 倍速选择弹窗（按钮上方弹出）
                    if (fsShowSpeedDialog) {
                        Popup(
                            alignment = Alignment.BottomCenter,
                            onDismissRequest = { fsShowSpeedDialog = false }
                        ) {
                            Column(
                                modifier = Modifier
                                    .background(Color(0xFF1A1A1A), shape = RoundedCornerShape(8.dp))
                                    .padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f).forEach { speed ->
                                    val isSelected = speed == playbackSpeed
                                    TextButton(onClick = {
                                        fsSpeedPlayer.setPlaybackSpeed(speed)
                                        onSpeedChange(speed)
                                        fsShowSpeedDialog = false
                                    }) {
                                        Text(
                                            text = "${"%.2f".format(speed).trimEnd('0').trimEnd('.')}x",
                                            fontSize = if (isSelected) 15.sp else 13.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) Color.Red else Color.White.copy(alpha = 0.8f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 播放模式
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clickable(onClick = onTogglePlayMode),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = when (playMode) {
                            PlayMode.SHUFFLE -> painterResource(R.drawable.ic_play_mode_shuffle)
                            PlayMode.REPEAT_ONE -> painterResource(R.drawable.ic_play_mode_repeat_one)
                            PlayMode.REPEAT_FOLDER -> painterResource(R.drawable.ic_play_mode_repeat)
                            PlayMode.NORMAL -> painterResource(R.drawable.ic_play_mode_order)
                        },
                        contentDescription = playMode.label,
                        modifier = Modifier.size(18.dp),
                        tint = Color.White.copy(alpha = if (playMode != PlayMode.NORMAL) 0.9f else 0.4f)
                    )
                }

                // 上一??
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.15f))
                        .clickable(onClick = onPrevious),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = "上一首",
                        modifier = Modifier.size(18.dp),
                        tint = Color.White.copy(alpha = 0.9f)
                    )
                }

                // 播放/暂停（与其余按钮统一为 36dp，靠颜色区分主次）
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF7C4DFF).copy(alpha = 0.8f))
                        .clickable(onClick = onPlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "暂停" else "播放",
                        modifier = Modifier.size(20.dp),
                        tint = Color.White
                    )
                }

                // 下一首
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.15f))
                        .clickable(onClick = onNext),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "下一首",
                        modifier = Modifier.size(18.dp),
                        tint = Color.White.copy(alpha = 0.9f)
                    )
                }

                // 红心按钮
                val isFav = song?.id?.let { it in favoriteIds } ?: false
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clickable(enabled = song != null) { song?.id?.let { onToggleFavorite(it) } },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = if (isFav) "取消收藏" else "收藏",
                        modifier = Modifier.size(18.dp),
                        tint = Color.Red.copy(alpha = if (isFav) 1f else 0.5f)
                    )
                }

                // 退出???全屏/歌词模式
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clickable {
                            if (showLyricsOverlay) {
                                onToggleLyrics()
                            } else {
                                onFullScreenChange(false)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "退出全屏",
                        modifier = Modifier.size(18.dp),
                        tint = Color.White.copy(alpha = 0.5f)
                    )
                }
            }
        }

        // ===== 锁定遮罩（锁定后拦截所有触控，在底部控件之上、锁按钮之下）=====
        if (isScreenLocked) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Transparent)
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            // 持续消费所有触控事件，阻止传递到底层组件
                            while (true) {
                                awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Main)
                            }
                        }
                    }
            )
        }

        // ===== 屏幕锁按钮（右侧中间）- 可由设置页控制显示 =====
        if (showLockButton) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 4.dp)
                .size(40.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable { isScreenLocked = !isScreenLocked },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isScreenLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                contentDescription = if (isScreenLocked) "解锁屏幕" else "锁定屏幕",
                tint = Color.White.copy(alpha = if (isScreenLocked) 0.9f else 0.65f),
                modifier = Modifier.size(20.dp)
            )
        }
        }
    }
}

/** 无封面时显示的旋转黑胶唱??*/
/** 专辑封面内容（支持不同尺寸和裁切模式） */
// 无封面时的“唱机”分层图(与掌机 ui/app.py 的 DECK_* 以及 Dev/tools/gen_deck.py 保持同步)。
// 整张图不能直接旋转 —— 那会把木纹底板和唱臂一起转起来。
private const val DECK_VINYL_FRACTION = 0.84f   // 唱片直径 / 面板边长(= 2 * DISK_R)
private const val DECK_PIVOT_X = 0.900f         // 唱臂枢轴在面板图上的归一化坐标
private const val DECK_PIVOT_Y = 0.130f
private const val ARM_SWEEP_DEG = 31.47f        // 曲首→曲尾唱臂扫过的角度
private const val ARM_LIFT_DEG = 20f            // 暂停时唱臂抬起角度

/** 唱针位置:严格按进度走(20 分钟的歌走 20 分钟),不做封顶。 */
private fun armSlide(posMs: Long, durMs: Long): Float =
    if (durMs > 0L) (posMs.toFloat() / durMs).coerceIn(0f, 1f) else 0f

@Composable
private fun AlbumCover(
    displayUri: Uri?,
    isPlaying: Boolean,
    isAlbumArtLoading: Boolean,
    networkAlbumArtUrl: String?,
    requestSize: Int = 300,
    contentScale: ContentScale = ContentScale.Crop,
    progress: Float = 0f
) {
    val context = LocalContext.current
    // 缓存最后成功加载的封面，切歌时用旧封面过渡，避免闪黑胶
    // 绑定 displayUri，URI 变化时自动清空，防止上一首歌的封面残留
    var lastCover by remember(displayUri) { mutableStateOf<Painter?>(null) }
    if (displayUri != null) {
        val painter = rememberAsyncImagePainter(
            model = ImageRequest.Builder(context)
                .data(displayUri)
                .size(requestSize)
                .crossfade(true)
                .build()
        )
        if (painter.state is coil.compose.AsyncImagePainter.State.Success) {
            lastCover = painter
            Image(
                painter = painter,
                contentDescription = "专辑封面",
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale
            )
        } else if (painter.state is coil.compose.AsyncImagePainter.State.Loading) {
            val prevCover = lastCover
            if (prevCover != null) {
                // 新封面还在加载，先显示旧封面过渡
                Image(
                    painter = prevCover,
                    contentDescription = "专辑封面",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = contentScale
                )
            } else {
                RotatingVinyl(
                    isPlaying = isPlaying,
                    isLoading = isAlbumArtLoading && networkAlbumArtUrl == null,
                    progress = progress,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            // Error / Empty：加载失败且无缓存回退时显示黑胶
            if (painter.state is coil.compose.AsyncImagePainter.State.Error) {
                val err = painter.state as coil.compose.AsyncImagePainter.State.Error
                LogManager.w("AlbumCover", "Coil 加载封面失败: uri=$displayUri, error=${err.result.throwable?.message}")
            }
            RotatingVinyl(
                isPlaying = isPlaying,
                isLoading = isAlbumArtLoading && networkAlbumArtUrl == null,
                progress = progress,
                modifier = Modifier.fillMaxSize()
            )
        }
    } else {
        RotatingVinyl(
            isPlaying = isPlaying,
            isLoading = isAlbumArtLoading && networkAlbumArtUrl == null,
            progress = progress,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun RotatingVinyl(
    isPlaying: Boolean,
    isLoading: Boolean = false,
    progress: Float = 0f,
    modifier: Modifier = Modifier
) {
    var rotation by remember { mutableFloatStateOf(0f) }

    // 播放时持续旋转，暂停/停止时冻结角??
    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            while (true) {
                rotation = (rotation + 1f) % 360f
                kotlinx.coroutines.delay(36)  // 50ms（20fps）
            }
        }
    }
    // 唱臂:暂停抬起、播放落下(250ms),并按播放进度从外圈扫向内圈
    val armLift by animateFloatAsState(if (isPlaying) 0f else 1f, tween(250), label = "armLift")
    val armAngle = ARM_SWEEP_DEG * progress.coerceIn(0f, 1f) - ARM_LIFT_DEG * armLift

    // 三层共用一个正方形基准,否则非正方形容器里会错位
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, maxHeight)
        Image(
            painter = painterResource(id = R.drawable.deck),
            contentDescription = "默认唱机",
            modifier = Modifier.size(side).align(Alignment.Center),
            contentScale = ContentScale.Fit
        )
        Image(
            painter = painterResource(id = R.drawable.vinyl),
            contentDescription = "唱片",
            modifier = Modifier
                .size(side * DECK_VINYL_FRACTION)
                .align(Alignment.Center)
                .rotate(rotation),
            contentScale = ContentScale.Fit
        )
        Image(
            painter = painterResource(id = R.drawable.arm),
            contentDescription = "唱臂",
            // arm.png 把枢轴画在图正中心,所以先把图中心对齐到面板上的枢轴,
            // 再绕自身中心旋转 —— 等价于绕枢轴转(直接 rotate 会让转轴本身打转)。
            modifier = Modifier
                .size(side)
                .align(Alignment.Center)
                .offset(
                    x = ((DECK_PIVOT_X - 0.5f) * side.value).dp,
                    y = ((DECK_PIVOT_Y - 0.5f) * side.value).dp
                )
                .rotate(armAngle),
            contentScale = ContentScale.Fit
        )
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                color = Color.White.copy(alpha = 0.7f),
                strokeWidth = 2.dp
            )
        }
    }
}

/**
 * 调整 LRC 歌词文本的所有时间戳，应用毫秒级偏移
 * @param rawLrc 原始 LRC 文本
 * @param offsetMs 偏移量（毫秒），正数=延后，负??提前
 * @return 调整后的 LRC 文本
 */
private fun adjustLrcTimestamps(rawLrc: String, offsetMs: Long): String {
    if (offsetMs == 0L) return rawLrc
    val offsetSec = offsetMs / 1000.0
    val regex = Regex("""\[(\d+):(\d+(?:[.:]\d+)?)]""")
    return rawLrc.lines().joinToString("\n") { line ->
        regex.replace(line) { match ->
            val minutes = match.groupValues[1].toIntOrNull() ?: return@replace match.value
            val secStr = match.groupValues[2].replace(':', '.')
            val totalSec = minutes * 60.0 + (secStr.toDoubleOrNull() ?: return@replace match.value)
            val adjusted = (totalSec + offsetSec).coerceAtLeast(0.0)
            val newMinutes = (adjusted / 60).toInt()
            val newSeconds = adjusted % 60
            "[${String.format("%02d:%05.2f", newMinutes, newSeconds)}]"
        }
    }
}

// ==================== NormalMode 子组件 ====================

@Composable
private fun NormalModeAlbumInfoRow(
    modifier: Modifier = Modifier,
    song: Song?,
    isPlaying: Boolean,
    currentPosition: Long,
    duration: Long = 0L,
    playerTheme: PlayerTheme,
    lyricsResult: LyricsResult,
    networkAlbumArtUrl: String?,
    isAlbumArtLoading: Boolean = false,
    slideDirection: Int = 0,
    timeOffset: Long = 0L,
    onRequestOffsetDialog: (() -> Unit)? = null,
    onShowSourcePicker: () -> Unit = {},
    onSearchLyrics: () -> Unit = {},
    onEnterFullScreen: () -> Unit,
    lyricsFontScale: Float = 1f,
    coverSizePercent: Float = 0.5f
) {
    val strings = currentAppStrings()
    val context = LocalContext.current
    // 封面尺寸基于屏幕短边计算：短边 × coverSizePercent
    val config = LocalConfiguration.current
    val shortSideDp = minOf(config.screenWidthDp, config.screenHeightDp)
    // Z Flip5 外屏横向空间紧张：封面占比封顶 0.50，把宽度让给右侧歌词；
    // Activity 声明了 configChanges，内外屏切换不重建，故按窗口尺寸变化重新判定
    val isFlipCover = remember(config.screenWidthDp, config.screenHeightDp) {
        CoverScreenAdapter.isFlipCoverScreen(context)
    }
    val effectiveCoverPercent = if (isFlipCover) coverSizePercent.coerceAtMost(0.50f) else coverSizePercent
    val coverSizeDp = (shortSideDp * effectiveCoverPercent).dp

    Row(
        modifier = modifier
            .fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        // 左侧：专辑封面
        Box(
            modifier = Modifier
                .width(coverSizeDp)
                .aspectRatio(1f)
        ) {
            // 专辑封面（点击进入全屏）
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(playerTheme.primaryColor.copy(alpha = 0.15f))
                    .clickable(onClick = onEnterFullScreen),
                contentAlignment = Alignment.Center
            ) {
                var currentUri by remember { mutableStateOf<Uri?>(null) }
                var prevUri by remember { mutableStateOf<Uri?>(null) }
                val animProgress = remember { Animatable(1f) }
                val capturedDirection = remember { mutableIntStateOf(1) }
                // 标记是否首次进入该页面，首次不播切歌动画
                var hasPreviousSong by remember { mutableStateOf(false) }
                // URI 是否至少解析过一次（即使结果为 null），防止 URI 未加载时显示黑胶
                var uriInitialized by remember { mutableStateOf(false) }

                // 合并 URI 解析和动画：先保存旧 URI → 解析新 URI → 再播动画
                LaunchedEffect(song?.id, song?.albumArtUri) {
                    val capturedSongId = song?.id
                    try {
                        prevUri = currentUri
                        val localUri = withContext(Dispatchers.IO) { song?.resolveAlbumArtUri(context) }
                        // 检查歌曲是否已变化（防止竞态条件显示旧封面）
                        if (song?.id != capturedSongId) return@LaunchedEffect
                        currentUri = networkAlbumArtUrl?.let { android.net.Uri.parse(it) } ?: localUri
                        uriInitialized = true

                        if (song?.id != null && hasPreviousSong) {
                            capturedDirection.intValue = if (slideDirection != 0) slideDirection else 1
                            animProgress.snapTo(0f)
                            animProgress.animateTo(1f, animationSpec = tween(600))
                        }
                        hasPreviousSong = true
                    } catch (_: Exception) { }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    // 旧封面（淡出）
                    if (animProgress.value < 1f && uriInitialized) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = 1f - animProgress.value }
                        ) {
                            AlbumCover(
                                displayUri = prevUri,
                                isPlaying = isPlaying,
                                isAlbumArtLoading = isAlbumArtLoading,
                                networkAlbumArtUrl = networkAlbumArtUrl,
                                progress = armSlide(currentPosition, duration)
                            )
                        }
                    }
                    // 新封面（滑入）
                    if (uriInitialized) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    if (animProgress.value < 1f) {
                                        val slidePx = (1f - animProgress.value) * size.width
                                        translationX = if (capturedDirection.intValue == 1) slidePx else -slidePx
                                    }
                                }
                        ) {
                            AlbumCover(
                                displayUri = currentUri,
                                isPlaying = isPlaying,
                                isAlbumArtLoading = isAlbumArtLoading,
                                networkAlbumArtUrl = networkAlbumArtUrl,
                                progress = armSlide(currentPosition, duration)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(if (isFlipCover) 4.dp else 8.dp))

        // 右侧：歌曲信息居中，歌词占据剩余空间
        Column(modifier = Modifier.weight(1f)) {
            // 上半部：顶部对齐的歌名和信息（与左侧封面顶部对齐，仅占实际高度）
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(horizontalAlignment = Alignment.Start) {
                    // 歌名左对齐，偏移/搜索按钮靠右对齐
                    Box(modifier = Modifier.fillMaxWidth()) {
                        // 左对齐显示的歌名（加右间距避免压到偏移按钮）
                        Text(
                            text = song?.title ?: strings.noSongSelected,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = playerTheme.textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.CenterStart).padding(end = 64.dp)
                        )
                        // 靠右的偏移/搜索按钮
                        if (onRequestOffsetDialog != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.align(Alignment.CenterEnd)
                            ) {
                                IconButton(onClick = onRequestOffsetDialog, modifier = Modifier.size(26.dp)) {
                                    Icon(
                                        imageVector = Icons.Default.Timer,
                                        contentDescription = strings.lyricsOffset,
                                        tint = playerTheme.textColor.copy(alpha = 0.5f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(onClick = onShowSourcePicker, modifier = Modifier.size(26.dp)) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = strings.refetchLyrics,
                                        tint = playerTheme.textColor.copy(alpha = 0.5f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                    song?.let {
                        Text(
                            text = "${it.artist} - ${it.album}",
                            style = MaterialTheme.typography.bodySmall,
                            color = playerTheme.textColor.copy(alpha = 0.6f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
                            textAlign = TextAlign.Start
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // 下半部：歌词区域
            Box(modifier = Modifier.weight(1f)) {
                LyricsDisplay(
                    lyrics = lyricsResult,
                    currentPosition = currentPosition + timeOffset,
                    onRequestOffsetDialog = null,
                    onSearchLyrics = onSearchLyrics,
                    fontScale = lyricsFontScale,
                    horizontalPadding = if (isFlipCover) 4.dp else 16.dp,
                    compact = isFlipCover,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun NormalModeButtonBar(
    playerTheme: PlayerTheme,
    playMode: PlayMode,
    isPlaying: Boolean,
    song: Song?,
    favoriteIds: Set<Long>,
    onTogglePlayMode: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onEnterFullScreen: () -> Unit,
    playbackSpeed: Float = 1f,
    onSpeedChange: (Float) -> Unit = {},
    compactButtonBar: Boolean = false
) {
    var showSpeedDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val speedPlayer = remember { PlayerController.getInstance(context) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
       // 倍速按钮（左侧）
        if (!compactButtonBar) {
        Box(
            modifier = Modifier.size(48.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "${"%.2f".format(playbackSpeed).trimEnd('0').trimEnd('.')}x",
                color = if (playbackSpeed != 1.0f) playerTheme.accentColor else playerTheme.textColor.copy(alpha = 0.65f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clickable(onClick = { showSpeedDialog = true })
                    .padding(horizontal = 5.dp, vertical = 6.dp)
            )

            // 倍速选择弹窗（按钮上方弹出）
            if (showSpeedDialog) {
                Popup(
                    alignment = Alignment.BottomCenter,
                    onDismissRequest = { showSpeedDialog = false }
                ) {
                    Column(
                        modifier = Modifier
                            .background(Color(0xFF1A1A1A), shape = RoundedCornerShape(8.dp))
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f).forEach { speed ->
                            val isSelected = speed == playbackSpeed
                            TextButton(onClick = {
                                speedPlayer.setPlaybackSpeed(speed)
                                onSpeedChange(speed)
                                showSpeedDialog = false
                            }) {
                                Text(
                                    text = "${"%.2f".format(speed).trimEnd('0').trimEnd('.')}x",
                                    fontSize = if (isSelected) 15.sp else 13.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) playerTheme.accentColor else Color.White.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                }
            }
        }
        }

        // 播放模式
        IconButton(onClick = onTogglePlayMode) {
            Icon(
                painter = when (playMode) {
                    PlayMode.SHUFFLE -> painterResource(R.drawable.ic_play_mode_shuffle)
                    PlayMode.REPEAT_ONE -> painterResource(R.drawable.ic_play_mode_repeat_one)
                    PlayMode.REPEAT_FOLDER -> painterResource(R.drawable.ic_play_mode_repeat)
                    PlayMode.NORMAL -> painterResource(R.drawable.ic_play_mode_order)
                },
                contentDescription = playMode.label,
                tint = if (playMode != PlayMode.NORMAL)
                    playerTheme.accentColor
                else
                    playerTheme.textColor.copy(alpha = 0.4f)
            )
        }

        // 上一首
        IconButton(onClick = onPrevious) {
            Icon(
                imageVector = Icons.Default.SkipPrevious,
                contentDescription = "上一首",
                tint = playerTheme.textColor
            )
        }

        // 播放/暂停
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(playerTheme.accentColor)
                .clickable(onClick = onPlayPause),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "暂停" else "播放",
                modifier = Modifier.size(26.dp),
                tint = Color.White
            )
        }

        // 下一首
        IconButton(onClick = onNext) {
            Icon(
                imageVector = Icons.Default.SkipNext,
                contentDescription = "下一首",
                tint = playerTheme.textColor
            )
        }

        // 红心按钮
        val isFav = song?.id?.let { it in favoriteIds } ?: false
        IconButton(
            onClick = { song?.id?.let { onToggleFavorite(it) } },
            enabled = song != null
        ) {
            Icon(
                imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = if (isFav) "取消收藏" else "收藏",
                tint = if (isFav) Color.Red else playerTheme.textColor.copy(alpha = 0.5f)
            )
        }

        // 全屏按钮（最右侧）
        if (!compactButtonBar) {
        IconButton(onClick = onEnterFullScreen) {
            Icon(
                imageVector = Icons.Default.Fullscreen,
                contentDescription = "全屏",
                tint = playerTheme.textColor.copy(alpha = 0.5f)
            )
        }
        }
    }
}

// ==================== 歌词偏移弹窗（已拆分，降低主函数 JIT 编译量） ====================

@Composable
private fun LyricsOffsetDialog(
    song: Song,
    lyricsTimeOffset: Long,
    lyricsResult: LyricsResult,
    lyricsCache: com.example.mumuplayer.data.lyrics.LyricsCache,
    scope: kotlinx.coroutines.CoroutineScope,
    showDialog: Boolean,
    lyricsOffsetManager: LyricsOffsetManager,
    onDismiss: () -> Unit,
    onTimeOffsetChanged: (Long) -> Unit,
    onSaveComplete: () -> Unit = {}
) {
    if (!showDialog) return
    val strings = currentAppStrings()
    val offsetKey = LyricsOffsetManager.getKey(song.title, song.artist)
    // 从 SharedPreferences 直接读取已保存的偏移量，确保弹窗打开时显示真实值
    val savedOffset = remember { mutableLongStateOf(lyricsOffsetManager.getOffset(offsetKey)) }
    val initAdvance = remember { mutableLongStateOf(maxOf(0L, -savedOffset.longValue)) }
    val initDelay = remember { mutableLongStateOf(maxOf(0L, savedOffset.longValue)) }
    var advanceMs by initAdvance
    var delayMs by initDelay
    val effectiveOffset = delayMs - advanceMs

    LogManager.d("LyricsOffset", "dialog opened: offsetKey=$offsetKey, lyricsTimeOffset=$lyricsTimeOffset, advanceMs=$advanceMs, delayMs=$delayMs, effectiveOffset=$effectiveOffset")

    fun applyOffset() {
        LogManager.d("LyricsOffset", "applyOffset: effectiveOffset=$effectiveOffset")
        lyricsOffsetManager.setOffset(offsetKey, effectiveOffset)
        onTimeOffsetChanged(effectiveOffset)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.15f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .background(
                    Color(0xE6333333),
                    shape = RoundedCornerShape(16.dp)
                )
                .clickable { }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 标题
            Text(
                text = strings.lyricsSyncAdjust,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            // 显示当前已保存的偏移量
            if (savedOffset.longValue != 0L) {
                Text(
                    text = String.format("%s: %s%.1fs", strings.currentOffset, if (savedOffset.longValue > 0) "+" else "", savedOffset.longValue / 1000.0),
                    color = Color.White,
                    fontSize = 11.sp
                )
            }

            // 提前：设置正值使歌词提前显示（偏移量变为负数，时间轴前移）
            OffsetControlRow(
                label = strings.advanceLabel,
                hint = strings.advanceHint,
                valueMs = advanceMs,
                onDecrement = { deltaMs -> delayMs = 0L; advanceMs = maxOf(0L, advanceMs - deltaMs) },
                onIncrement = { deltaMs -> delayMs = 0L; advanceMs = minOf(30000L, advanceMs + deltaMs) }
            )

            HorizontalDivider(
                thickness = 0.5.dp,
                color = Color.White.copy(alpha = 0.1f),
                modifier = Modifier.padding(vertical = 8.dp)
            )

            // 延后：设置正值使歌词延后显示（偏移量变为正数，时间轴后移）
            OffsetControlRow(
                label = strings.delayLabel,
                hint = strings.delayHint,
                valueMs = delayMs,
                onDecrement = { deltaMs -> advanceMs = 0L; delayMs = maxOf(0L, delayMs - deltaMs) },
                onIncrement = { deltaMs -> advanceMs = 0L; delayMs = minOf(30000L, delayMs + deltaMs) }
            )

            Spacer(modifier = Modifier.height(8.dp))

            // 底部：有效偏移 + 重置 + 保存
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = String.format(strings.effectiveOffsetFmt, "${if (effectiveOffset >= 0) "+" else ""}${String.format("%.1f", effectiveOffset / 1000.0)}s"),
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 13.sp
                )
                Row {
                    TextButton(
                        onClick = {
                            advanceMs = 0L
                            delayMs = 0L
                            applyOffset()
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(strings.reset, fontSize = 12.sp, color = Color.White)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(
                        onClick = {
                            // 先保存偏移到本地状态
                            applyOffset()
                            scope.launch {
                                val cacheKey = "${song.title}|${song.artist}|${song.filePath}"
                                LogManager.d("LyricsOffset", "saving: cacheKey=$cacheKey, effectiveOffset=$effectiveOffset, rawLrc.length=${lyricsResult.rawLrc.length}")
                                if (song.filePath.isNotEmpty() && lyricsResult.rawLrc.isNotEmpty()) {
                                    withContext(Dispatchers.IO) {
                                        try {
                                            val audioFile = java.io.File(song.filePath)
                                            val parent = audioFile.parentFile
                                            if (parent != null) {
                                                val lrcFile = java.io.File(parent, "${audioFile.nameWithoutExtension}.lrc")
                                                val adjustedLrc = adjustLrcTimestamps(lyricsResult.rawLrc, effectiveOffset)
                                                lrcFile.writeText(adjustedLrc)
                                                LogManager.d("LyricsOffset", "wrote lrc file: ${lrcFile.absolutePath}, length=${adjustedLrc.length}")
                                                // 同时更新缓存，确保切歌后读取到修改后的歌词
                                                lyricsCache.put(cacheKey, adjustedLrc, "伴生文件")
                                                LogManager.d("LyricsOffset", "cache updated")
                                            }
                                        } catch (e: Exception) {
                                            LogManager.e("LyricsOffset", "save failed", e)
                                        }
                                    }
                                }
                                // 偏移量已写入 LRC 文件，保留 SharedPreferences 中的值供弹窗显示
                                // 不再重置为 0，避免弹窗重新打开时读到 0
                                onTimeOffsetChanged(0L)
                                LogManager.d("LyricsOffset", "offset kept in prefs, in-memory reset to 0, triggering reload")
                                onSaveComplete()
                                onDismiss()
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(strings.saveBtn, fontSize = 12.sp, color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun OffsetControlRow(
    label: String,
    hint: String,
    valueMs: Long,
    onDecrement: (Long) -> Unit,
    onIncrement: (Long) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = hint,
                color = Color.White.copy(alpha = 0.4f),
                fontSize = 10.sp
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 快速减小按钮 (-1s)
            TextButton(
                onClick = { onDecrement(1000L) },
                modifier = Modifier.size(32.dp),
                contentPadding = PaddingValues(0.dp)
            ) {
                Text("--", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White)
            }
            // 精确减小按钮 (-0.5s)
            TextButton(
                onClick = { onDecrement(500L) },
                modifier = Modifier.size(32.dp),
                contentPadding = PaddingValues(0.dp)
            ) {
                Text("-", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
            }
            Text(
                text = "${String.format("%.1f", valueMs / 1000.0)}s",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            // 精确增大按钮 (+0.5s)
            TextButton(
                onClick = { onIncrement(500L) },
                modifier = Modifier.size(32.dp),
                contentPadding = PaddingValues(0.dp)
            ) {
                Text("+", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
            }
            // 快速增大按钮 (+1s)
            TextButton(
                onClick = { onIncrement(1000L) },
                modifier = Modifier.size(32.dp),
                contentPadding = PaddingValues(0.dp)
            ) {
                Text("++", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White)
            }
        }
    }
}

// ==================== 歌词源选择弹窗（已拆分，降低主函数 JIT 编译量） ====================

@Composable
private fun LyricsSourcePickerDialog(
    song: Song,
    showDialog: Boolean,
    currentSource: String,
    sourceOrderManager: SourceOrderManager,
    onSourceSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (!showDialog) return
    val strings = currentAppStrings()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .background(Color(0xDD2A2A2A), shape = RoundedCornerShape(16.dp))
                .clickable { /* 消费点击 */ }
                .padding(20.dp)
                .width(260.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = strings.selectLyricsSource,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = strings.refetchLyricsFor.format(song.title),
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.15f))
            Spacer(modifier = Modifier.height(8.dp))
            SourceOrderManager.DEFAULT_ORDER.forEachIndexed { index, source ->
                val displayName = when (source) {
                    "酷狗音乐" -> "酷狗音乐"
                    "QQ音乐" -> "QQ音乐"
                    "酷我音乐" -> "酷我音乐"
                    "网易云音乐" -> "网易云音乐"
                    "LRCLIB" -> "LRCLIB"
                    else -> source
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (currentSource == source) Color.White.copy(alpha = 0.12f)
                            else Color.Transparent
                        )
                        .clickable {
                            onDismiss()
                            onSourceSelected(source)
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${index + 1}",
                        color = Color.White.copy(alpha = 0.4f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = displayName,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    if (currentSource == source) {
                        Text(
                            text = strings.current,
                            color = Color(0xFF4CAF50),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (index < SourceOrderManager.DEFAULT_ORDER.size - 1) {
                    Spacer(modifier = Modifier.height(2.dp))
                }
            }
        }
    }
}

// ==================== 搜索方式选择弹窗 ====================

@Composable
private fun SearchModePickerDialog(
    song: Song,
    showDialog: Boolean,
    onSearchByTag: () -> Unit,
    onSearchByFilename: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!showDialog) return
    val strings = currentAppStrings()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .background(Color(0xDD2A2A2A), shape = RoundedCornerShape(16.dp))
                .clickable { /* 消费点击 */ }
                .padding(20.dp)
                .width(260.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = strings.selectLyricsSource,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = strings.refetchLyricsFor.format(song.title),
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.15f))
            Spacer(modifier = Modifier.height(8.dp))
            // TAG 搜索
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSearchByTag() }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.searchByTag,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = strings.searchByTagDesc,
                        color = Color.White.copy(alpha = 0.5f),
                        fontSize = 11.sp
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            // 文件名搜索
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSearchByFilename() }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Folder,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.searchByFilename,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = strings.searchByFilenameDesc,
                        color = Color.White.copy(alpha = 0.5f),
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

// ==================== 搜索结果列表弹窗 ====================

@Composable
private fun SearchResultListDialog(
    song: Song,
    showDialog: Boolean,
    results: List<com.example.mumuplayer.data.model.LyricSearchResult>,
    isSearching: Boolean,
    onSelectResult: (com.example.mumuplayer.data.model.LyricSearchResult) -> Unit,
    onDismiss: () -> Unit
) {
    if (!showDialog) return
    val strings = currentAppStrings()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .background(Color(0xDD2A2A2A), shape = RoundedCornerShape(16.dp))
                .clickable { /* 消费点击 */ }
                .padding(20.dp)
                .width(300.dp)
                .heightIn(max = 320.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = strings.lyricSearchResults,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = song.title,
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.15f))
            Spacer(modifier = Modifier.height(8.dp))
            if (isSearching) {
                Text(
                    text = strings.searching,
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else if (results.isEmpty()) {
                Text(
                    text = strings.noLyricResults,
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    items(results.size) { index ->
                        val result = results[index]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSelectResult(result) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${index + 1}",
                                color = Color.White.copy(alpha = 0.4f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = result.title,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (result.artist.isNotEmpty()) {
                                    Text(
                                        text = result.artist,
                                        color = Color.White.copy(alpha = 0.5f),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (index < results.size - 1) {
                            Spacer(modifier = Modifier.height(2.dp))
                        }
                    }
                }
            }
        }
    }
}

// ==================== 覆盖确认弹窗 ====================

@Composable
private fun OverwriteConfirmDialog(
    song: Song,
    showDialog: Boolean,
    newResult: com.example.mumuplayer.data.model.LyricSearchResult?,
    currentSource: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!showDialog || newResult == null) return
    val strings = currentAppStrings()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .background(Color(0xDD2A2A2A), shape = RoundedCornerShape(16.dp))
                .clickable { /* 消费点击 */ }
                .padding(20.dp)
                .width(280.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = strings.confirmOverwrite,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
            Spacer(modifier = Modifier.height(12.dp))
            // 新歌词信息
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .padding(12.dp)
            ) {
                Text(
                    text = newResult.title,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (newResult.artist.isNotEmpty()) {
                    Text(
                        text = newResult.artist,
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = newResult.source,
                    color = Color(0xFF4CAF50),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = strings.confirmOverwriteDesc,
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = Color.White.copy(alpha = 0.7f)
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                ) {
                    Text(strings.cancel, fontSize = 13.sp)
                }
                Button(
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF4CAF50)
                    )
                ) {
                    Text(strings.confirm, fontSize = 13.sp, color = Color.White)
                }
            }
        }
    }
}
