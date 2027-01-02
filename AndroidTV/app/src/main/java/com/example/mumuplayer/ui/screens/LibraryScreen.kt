package com.example.mumuplayer.ui.screens

import com.example.mumuplayer.data.LogManager

import android.content.Intent
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.mumuplayer.data.model.FolderGroup
import com.example.mumuplayer.data.model.Song
import com.example.mumuplayer.player.MusicService
import com.example.mumuplayer.ui.screens.components.SongItem
import com.example.mumuplayer.ui.screens.components.SongList
import com.example.mumuplayer.ui.screens.components.SongInfoDialog
import com.example.mumuplayer.ui.viewmodel.LibraryViewModel
import com.example.mumuplayer.data.localization.currentAppStrings
import com.example.mumuplayer.data.localization.AppStrings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith

/** 将文件夹路径映射为本地化的显示名称 */
private fun translatedFolderName(folder: FolderGroup, strings: AppStrings): String =
    when (folder.folderPath) {
        "__favorites__" -> strings.favorites
        "__all_songs__" -> strings.allSongs
        "__nas__" -> strings.nasNetwork
        else -> folder.folderName
    }

/**
 * 手柄按键桥：MainActivity 的全局手柄分发（按键方案对齐 H700）把音乐库页内的
 * 方向键 / A / B / X(排序) / Y(搜索) 转发给当前显示中的 LibraryScreen
 * （游标 / 排序 / 搜索都是它的局部状态）。
 */
object LibraryKeyBridge {
    /** 由 LibraryScreen 组合时注册；返回 true = 该按键已消费 */
    var handler: ((KeyEvent) -> Boolean)? = null

    fun handle(event: KeyEvent): Boolean = handler?.invoke(event) ?: false
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    libraryViewModel: LibraryViewModel,
    currentSongId: Long?,
    isPlaying: Boolean,
    onSongClick: (Song, List<Song>?) -> Unit,
    onBackToNowPlaying: () -> Unit = {},
    onSortChanged: (sortedSongs: List<Song>, currentIndex: Int) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = currentAppStrings()
    val folderGroups by libraryViewModel.folderGroups.collectAsState()
    val isScanning by libraryViewModel.isScanning.collectAsState()
    val lastOpenedFolderPath by libraryViewModel.lastOpenedFolderPath.collectAsState()
    var searchQuery by remember { mutableStateOf("") }
    var selectedFolder by remember { mutableStateOf(
        // 直接在初始化时计算目标文件夹，避免先显示根目录再跳转的闪烁
        lastOpenedFolderPath?.let { path -> folderGroups.find { it.folderPath == path } }
            ?: currentSongId?.let { id -> folderGroups.firstOrNull { group -> group.songs.any { it.id == id } } }
    ) }
    var showSearch by remember { mutableStateOf(false) }
    var folderToHide by remember { mutableStateOf<FolderGroup?>(null) }
    var songToShowInfo by remember { mutableStateOf<Song?>(null) }
    var showSortMenu by remember { mutableStateOf(false) }
    var gamepadIndex by remember { mutableIntStateOf(0) }
    var isGamepadActive by remember { mutableStateOf(false) }

    // 排序持久化存储
    val sortPrefs = remember { context.getSharedPreferences("library_sort", 0) }
    var sortField by remember { mutableStateOf(sortPrefs.getString("sort_field", "title") ?: "title") }
    var sortAscending by remember { mutableStateOf(sortPrefs.getBoolean("sort_asc", true)) }
    LaunchedEffect(sortField, sortAscending) {
        sortPrefs.edit().putString("sort_field", sortField).putBoolean("sort_asc", sortAscending).apply()
    }

    // 按当前排序方式排列文件夹歌曲（用于顶栏序号和列表展示）
    val folderSortedSongs = remember(selectedFolder?.folderPath, sortField, sortAscending, folderGroups) {
        val folder = selectedFolder?.folderPath?.let { path ->
            folderGroups.find { it.folderPath == path }
        }
        if (folder != null) {
            val folderSongs = folder.songs
            val comparator: Comparator<Song> = when (sortField) {
                "artist" -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.artist }
                "filename" -> compareBy(String.CASE_INSENSITIVE_ORDER) { java.io.File(it.filePath).name }
                else -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            }
            if (sortAscending) folderSongs.sortedWith(comparator)
            else folderSongs.sortedWith(comparator.reversed())
        } else {
            emptyList()
        }
    }

    // 计算当前歌曲在排序后列表中的位置，LazyColumn 直接用初始滚动位置，避免 scrollToItem 触发中间项创建
    val initialSongIndex = remember(selectedFolder?.folderPath, folderSortedSongs, currentSongId) {
        if (selectedFolder != null && currentSongId != null && folderSortedSongs.isNotEmpty()) {
            val idx = folderSortedSongs.indexOfFirst { it.id == currentSongId }
            if (idx >= 0) idx else 0
        } else 0
    }
    val folderListState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialSongIndex
    )

    // 选中文件夹变化时滚动到当前歌曲位置（解决先创建 state 后自动导航导致的 initialIndex 不准确问题）
    LaunchedEffect(selectedFolder?.folderPath, currentSongId, folderSortedSongs) {
        if (selectedFolder != null && currentSongId != null && folderSortedSongs.isNotEmpty()) {
            val idx = folderSortedSongs.indexOfFirst { it.id == currentSongId }
            if (idx >= 0 && folderListState.firstVisibleItemIndex != idx) {
                folderListState.scrollToItem(idx)
            }
        }
    }

    // ===== 手柄按键（对齐 H700 音乐库页）=====
    // ↑↓ 逐项移动 · ←→ 整页翻页 · A 确认 · B 返回（根目录连按两次退出程序）
    // X 切换排序 · Y 进入搜索
    var lastExitAt by remember { mutableLongStateOf(0L) }
    val folderGroupsListState = rememberLazyListState()
    val keyScope = rememberCoroutineScope()

    fun listStateForSelection() = if (selectedFolder == null) folderGroupsListState else folderListState

    fun keepSelectionVisible(index: Int) {
        val st = listStateForSelection()
        if (st.layoutInfo.visibleItemsInfo.none { it.index == index }) {
            keyScope.launch { st.animateScrollToItem(index.coerceAtLeast(0)) }
        }
    }

    fun moveSelection(delta: Int) {
        val max = if (selectedFolder == null) (folderGroups.size - 1).coerceAtLeast(0)
                  else (folderSortedSongs.size - 1).coerceAtLeast(0)
        isGamepadActive = true
        gamepadIndex = (gamepadIndex + delta).coerceIn(0, max)
        keepSelectionVisible(gamepadIndex)
    }

    fun confirmSelection() {
        isGamepadActive = true
        if (selectedFolder != null) {
            if (gamepadIndex in folderSortedSongs.indices) {
                onSongClick(folderSortedSongs[gamepadIndex], folderSortedSongs)
            }
        } else {
            val group = folderGroups.getOrNull(gamepadIndex) ?: return
            selectedFolder = group
            libraryViewModel.setLastOpenedFolder(group.folderPath)
            gamepadIndex = 0
        }
    }

    fun backFromLibrary() {
        if (showSearch) {
            // 搜索栏打开时 B 先关搜索（对齐 H700 搜索态按 B 退出）
            showSearch = false
            searchQuery = ""
            libraryViewModel.search("")
            return
        }
        if (selectedFolder != null) {
            selectedFolder = null; showSearch = false; gamepadIndex = 0
            return
        }
        // 根目录：连按两次 B 退出程序（对齐 H700 的“再按一次 B 退出程序”）
        val now = System.currentTimeMillis()
        if (lastExitAt != 0L && now - lastExitAt <= 2000L) {
            lastExitAt = 0L
            LogManager.i("LibraryKey", "B×2 → 退出程序")
            try {
                context.stopService(Intent(context, MusicService::class.java))
            } catch (_: Exception) { }
            (context as? android.app.Activity)?.finishAffinity()
        } else {
            lastExitAt = now
            Toast.makeText(context, strings.pressBAgainExit, Toast.LENGTH_SHORT).show()
        }
    }

    fun cycleSortByKey() {
        // X 键：循环切换排序（曲名↑ → 曲名↓ → 艺术家↑ → 艺术家↓ → 文件名↑ → 文件名↓）
        when {
            sortField == "title" && sortAscending -> sortAscending = false
            sortField == "title" -> { sortField = "artist"; sortAscending = true }
            sortField == "artist" && sortAscending -> sortAscending = false
            sortField == "artist" -> { sortField = "filename"; sortAscending = true }
            sortField == "filename" && sortAscending -> sortAscending = false
            else -> { sortField = "title"; sortAscending = true }
        }
        val fieldName = when (sortField) {
            "artist" -> strings.sortByArtist
            "filename" -> strings.sortByFilename
            else -> strings.sortBySongName
        }
        val arrow = if (sortAscending) "↑" else "↓"
        LogManager.i("LibraryKey", "X → 排序: $sortField $arrow")
        Toast.makeText(context, strings.sort + ": " + fieldName + " " + arrow, Toast.LENGTH_SHORT).show()
    }

    fun openSearchByKey() {
        if (showSearch) { showSearch = false; return }
        isGamepadActive = false
        showSearch = true
    }

    // ===== TV 遥控器 / 手柄按键（AndroidTV 专用方案）=====
    // ↑↓ 逐项移动 · → 进入(下钻文件夹) · ← 返回上级 · OK(A) 确认/播放
    // MENU 与 BACK 不在此处理（交给 MainActivity 做切页/退出）

    /** → 键：进入。根层进入当前选中文件夹；歌曲层则等同确认播放 */
    fun enterByKey() {
        confirmSelection()
    }

    /** ← 键：返回上级。歌曲层→根层；根层→交给 MainActivity（切页/双击退出） */
    fun exitFolderByKey(): Boolean {
        if (showSearch) {
            showSearch = false
            searchQuery = ""
            libraryViewModel.search("")
            return true
        }
        if (selectedFolder != null) {
            selectedFolder = null; gamepadIndex = 0
            return true
        }
        return false   // 根层：不消费，让上层处理
    }

    val libraryKeyHandler: (KeyEvent) -> Boolean = { event ->
        val kc = event.keyCode
        val isConfirm = kc == KeyEvent.KEYCODE_BUTTON_A ||
                kc == KeyEvent.KEYCODE_DPAD_CENTER ||
                kc == KeyEvent.KEYCODE_ENTER ||
                kc == KeyEvent.KEYCODE_NUMPAD_ENTER
        val isEnter = kc == KeyEvent.KEYCODE_DPAD_RIGHT
        val isExitFolder = kc == KeyEvent.KEYCODE_DPAD_LEFT
        val isNav = kc == KeyEvent.KEYCODE_DPAD_UP || kc == KeyEvent.KEYCODE_DPAD_DOWN
        val isExtra = kc == KeyEvent.KEYCODE_BUTTON_X || kc == KeyEvent.KEYCODE_BUTTON_Y
        if (event.action == KeyEvent.ACTION_DOWN && (isConfirm || isEnter || isExitFolder || isNav || isExtra)) {
            val firstDown = event.repeatCount == 0
            when {
                isConfirm -> if (firstDown) confirmSelection()
                isEnter -> if (firstDown) enterByKey()
                isExitFolder -> if (firstDown) {
                    // 根层不消费 → 让 MainActivity 处理切页/双击 BACK 退出
                    exitFolderByKey()
                }
                kc == KeyEvent.KEYCODE_DPAD_UP -> moveSelection(-1)
                kc == KeyEvent.KEYCODE_DPAD_DOWN -> moveSelection(1)
                kc == KeyEvent.KEYCODE_BUTTON_X -> if (firstDown) cycleSortByKey()
                kc == KeyEvent.KEYCODE_BUTTON_Y -> if (firstDown) openSearchByKey()
            }
            true
        } else false
    }
    SideEffect { LibraryKeyBridge.handler = libraryKeyHandler }
    DisposableEffect(Unit) {
        onDispose { LibraryKeyBridge.handler = null }
    }

    // 排序变化时同步更新 ExoPlayer 的歌单顺序（仅当用户主动切换排序时触发，不因文件夹导航/歌曲切换触发，避免启动时冗余重排 100+ 首歌阻塞主线程）
    var isFirstSortSync by remember { mutableStateOf(true) }
    LaunchedEffect(sortField, sortAscending) {
        if (isFirstSortSync) {
            isFirstSortSync = false
        } else if (selectedFolder != null && currentSongId != null && folderSortedSongs.isNotEmpty()) {
            val idx = folderSortedSongs.indexOfFirst { it.id == currentSongId }
            if (idx >= 0) {
                onSortChanged(folderSortedSongs, idx)
            }
        }
    }

    // 当 folderGroups 变化时：同步已有 selection（文件夹内容更新后保持选中状态）
    // 初始值已在 remember 中计算，此处仅处理 folderGroups 变化后的同步
    val autoNavTime = remember { System.currentTimeMillis() }
    LaunchedEffect(folderGroups, currentSongId) {
        LogManager.i("Startup_Timing", "auto-navigate检查: folderGroups=" + folderGroups.size + ", songId=" + currentSongId + ", 距composition=" + (System.currentTimeMillis() - autoNavTime) + "ms")
        // 同步已有 selection（文件夹内容更新后保持选中状态）
        selectedFolder?.let { old ->
            selectedFolder = folderGroups.find { it.folderPath == old.folderPath }
        }
    }

    // 歌曲列表首次渲染后已自动停在当前歌曲位置（通过 initialSongIndex），无需额外滚动

    // 搜索时用 filteredSongs，否则看 selectedFolder

    // 系统返回手势：在文件夹内时返回上级目录，在家目录时跳转播放页
    // 返回时不清空 lastOpenedFolderPath，下次进入音乐库时自动恢复到该目录
    BackHandler(enabled = selectedFolder != null) {
        selectedFolder = null
        showSearch = false
        gamepadIndex = 0
    }
    BackHandler(enabled = selectedFolder == null) {
        onBackToNowPlaying()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (selectedFolder != null) {
                // 文件夹内部：显示文件夹名 + 返回按钮 + 搜索
                Column(modifier = Modifier.statusBarsPadding().padding(top = 1.dp)) {
                TopAppBar(
                    title = { Text(translatedFolderName(selectedFolder!!, strings)) },
                    navigationIcon = {
                        IconButton(onClick = { selectedFolder = null; showSearch = false }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = strings.back
                            )
                        }
                    },
                    actions = {
                        val total = if (selectedFolder != null) folderSortedSongs.size else 0
                        val currentIdx = if (currentSongId != null && total > 0) {
                            val idx = folderSortedSongs.indexOfFirst { it.id == currentSongId }
                            if (idx >= 0) idx + 1 else 1
                        } else 1
                        Text(
                            text = "$currentIdx/$total",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = 4.dp)
                        )
                        IconButton(onClick = { showSearch = !showSearch }) {
                            Icon(
                                imageVector = if (showSearch) Icons.Default.Close else Icons.Default.Search,
                                contentDescription = strings.searchSongs
                            )
                        }
                        // 排序按钮
                        Box {
                            IconButton(onClick = { showSortMenu = true }) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = strings.sort,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .rotate(if (sortAscending) 0f else 180f)
                                )
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                listOf(
                                    "title" to strings.sortBySongName,
                                    "artist" to strings.sortByArtist,
                                    "filename" to strings.sortByFilename
                                ).forEach { (field, label) ->
                                    DropdownMenuItem(
                                        text = {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(label, modifier = Modifier.weight(1f))
                                                if (field == sortField) {
                                                    Text(
                                                        text = if (sortAscending) " ↑" else " ↓",
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                        },
                                        onClick = {
                                            if (field == sortField) {
                                                sortAscending = !sortAscending
                                            } else {
                                                sortField = field
                                                sortAscending = true
                                            }
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    windowInsets = WindowInsets(0, 0, 0, 0)
                )
                }
            } else {
                Column(modifier = Modifier.statusBarsPadding().padding(top = 1.dp)) {
                    TopAppBar(
                        title = { Text(strings.musicLibrary) },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        actions = {
                            IconButton(onClick = { showSearch = !showSearch }) {
                                Icon(
                                    imageVector = if (showSearch) Icons.Default.Close else Icons.Default.Search,
                                    contentDescription = strings.searchSongs
                                )
                            }
                            IconButton(onClick = { libraryViewModel.refreshMusic() }) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = strings.refresh,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        },
                        windowInsets = WindowInsets(0, 0, 0, 0)
                    )
                }
            }
        },
        modifier = modifier
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // ===== 文件夹进入/退出动画 =====
            AnimatedContent(
                targetState = selectedFolder?.folderName ?: "__root__",
                transitionSpec = {
                    val entering = initialState == "__root__" && targetState != "__root__"
                    if (entering) {
                        // 进入文件夹：纯淡入淡出
                        fadeIn(animationSpec = tween(150)).togetherWith(fadeOut(animationSpec = tween(100)))
                    } else {
                        // 退出文件夹：纯淡入淡出
                        fadeIn(animationSpec = tween(150)).togetherWith(fadeOut(animationSpec = tween(100)))
                    }
                },
                label = "folder_transition"
            ) { _ ->
                if (selectedFolder == null) {
                    Column(Modifier.fillMaxSize()) {
                        if (showSearch) {
                            TextField(
                                value = searchQuery,
                                onValueChange = {
                                    searchQuery = it
                                    libraryViewModel.search(it)
                                },
                                placeholder = { Text(strings.searchSongs) },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = {
                                            searchQuery = ""
                                            libraryViewModel.search("")
                                        }) {
                                            Icon(Icons.Default.Close, contentDescription = strings.clearSearch)
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    focusedIndicatorColor = MaterialTheme.colorScheme.surfaceVariant,
                                    unfocusedIndicatorColor = MaterialTheme.colorScheme.surfaceVariant
                                ),
                                textStyle = MaterialTheme.typography.bodySmall,
                                singleLine = true
                            )
                        }

                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            if (isScanning) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        CircularProgressIndicator()
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = strings.scanningMusic,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            } else if (searchQuery.isNotBlank()) {
                                val searchResults by libraryViewModel.filteredSongs.collectAsState()
                                if (searchResults.isEmpty()) {
                                    EmptyLibraryHint()
                                } else {
                                    SongList(
                                        songs = searchResults,
                                        currentSongId = currentSongId,
                                        onSongClick = { song, _ ->
                                            onSongClick(song, null)
                                        },
                                        onSongLongClick = { song ->
                                            songToShowInfo = song
                                        }
                                    )
                                }
                            } else if (folderGroups.isEmpty()) {
                                EmptyLibraryHint()
                            } else {
                                LazyColumn(modifier = Modifier.fillMaxSize(), state = folderGroupsListState) {
                                    itemsIndexed(folderGroups, key = { _, it -> it.folderPath }) { index, group ->
                                        FolderRow(
                                            folderGroup = group,
                                            currentSongId = currentSongId,
                                            isSelected = isGamepadActive && index == gamepadIndex,
                                            onClick = { selectedFolder = group; libraryViewModel.setLastOpenedFolder(group.folderPath); gamepadIndex = 0 },
                                            onLongClick = {
                                                folderToHide = group
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        // 文件夹内搜索栏
                        if (showSearch) {
                            TextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text(String.format(strings.searchInFolderFmt, translatedFolderName(selectedFolder!!, strings))) },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(Icons.Default.Close, contentDescription = strings.clearSearch)
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    focusedIndicatorColor = MaterialTheme.colorScheme.surfaceVariant,
                                    unfocusedIndicatorColor = MaterialTheme.colorScheme.surfaceVariant
                                ),
                                textStyle = MaterialTheme.typography.bodySmall,
                                singleLine = true
                            )
                        }

                        // 过滤并排序后的歌曲（基于 folderSortedSongs 做搜索过滤）
                        val displayedSongs = remember(folderSortedSongs, searchQuery) {
                            if (searchQuery.isNotBlank()) {
                                folderSortedSongs.filter {
                                    it.title.contains(searchQuery, ignoreCase = true) ||
                                        it.artist.contains(searchQuery, ignoreCase = true)
                                }
                            } else {
                                folderSortedSongs
                            }
                        }

                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            if (displayedSongs.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (searchQuery.isNotBlank()) strings.noMatchFound
                                               else if (selectedFolder?.folderPath == "__nas__") strings.nasScanHint
                                               else strings.folderNoSongs,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            } else {
                                LazyColumn(modifier = Modifier.fillMaxSize(), state = folderListState) {
                                    itemsIndexed(displayedSongs, key = { _, it -> it.id }) { index, song ->
                                        SongItem(
                                            song = song,
                                            index = index,
                                            isPlaying = song.id == currentSongId,
                                            isSelected = isGamepadActive && index == gamepadIndex,
                                            onClick = {
                                                onSongClick(song, displayedSongs)
                                            },
                                            onLongClick = {
                                                songToShowInfo = song
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 长按隐藏确认弹窗
    if (folderToHide != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { folderToHide = null },
            title = { Text(strings.hideFolder, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) },
            text = {
                Text(String.format(strings.hideFolderConfirmFmt, translatedFolderName(folderToHide!!, strings)))
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    val name = folderToHide!!.folderName
                    libraryViewModel.toggleHiddenFolder(folderToHide!!.folderPath)
                    folderToHide = null
                    // 隐藏后清空跳转目标，保持在音乐库主页
                    libraryViewModel.setLastOpenedFolder(null)
                    android.widget.Toast.makeText(context, String.format(strings.folderHiddenFmt, name), android.widget.Toast.LENGTH_SHORT).show()
                }) {
                    Text(strings.folderHidden, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { folderToHide = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    // 长按歌曲属性弹窗
    if (songToShowInfo != null) {
        SongInfoDialog(
            song = songToShowInfo!!,
            onDismiss = { songToShowInfo = null },
            onDelete = {
                val song = songToShowInfo ?: return@SongInfoDialog
                try {
                    val file = java.io.File(song.filePath)
                    if (file.exists()) file.delete()
                    val parent = file.parentFile
                    if (parent != null) {
                        java.io.File(parent, "${file.name}.jpg").delete()
                        java.io.File(parent, "${file.nameWithoutExtension}.lrc").delete()
                    }
                } catch (_: Exception) {}
                libraryViewModel.getRepository().removeSong(song)
                android.widget.Toast.makeText(context, String.format(strings.songDeletedFmt, song.title), android.widget.Toast.LENGTH_SHORT).show()
                songToShowInfo = null
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderRow(
    folderGroup: FolderGroup,
    currentSongId: Long? = null,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    val strings = currentAppStrings()
    val isFavorites = folderGroup.folderPath == "__favorites__"
    val isAllSongs = folderGroup.folderPath == "__all_songs__"
    val isNas = folderGroup.folderPath == "__nas__"
    val hasCurrentSong = currentSongId != null && folderGroup.songs.any { it.id == currentSongId }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isSelected) Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                else Modifier
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = if (isFavorites || isAllSongs || isNas) {{}} else onLongClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 文件夹图标（红心收藏=红心，NAS网络=云，普通=文件夹）
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        when {
                            isFavorites -> MaterialTheme.colorScheme.errorContainer
                            isAllSongs -> MaterialTheme.colorScheme.secondaryContainer
                            isNas -> MaterialTheme.colorScheme.tertiaryContainer
                            else -> MaterialTheme.colorScheme.primaryContainer
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when {
                        isFavorites -> Icons.Default.Favorite
                        isAllSongs -> Icons.AutoMirrored.Filled.QueueMusic
                        isNas -> Icons.Default.Cloud
                        else -> Icons.Default.Folder
                    },
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = when {
                        isFavorites -> Color.Red
                        isAllSongs -> MaterialTheme.colorScheme.onSecondaryContainer
                        isNas -> MaterialTheme.colorScheme.onTertiaryContainer
                        else -> MaterialTheme.colorScheme.onPrimaryContainer
                    }
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            // 文件夹信息
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = translatedFolderName(folderGroup, strings),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = String.format(strings.songCount, folderGroup.songs.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 右箭头/正在播放标记
            if (hasCurrentSong) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = strings.nowPlaying,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = strings.view,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
            }
        }

        // 分隔线
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
        )
    }
}

@Composable
private fun EmptyLibraryHint() {
    val strings = currentAppStrings()
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Default.MusicNote,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = strings.noMusicFiles,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = strings.noMusicFilesHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }
    }
}

