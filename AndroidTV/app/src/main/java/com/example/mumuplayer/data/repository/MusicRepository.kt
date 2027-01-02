package com.example.mumuplayer.data.repository

import android.content.Context
import android.net.Uri
import com.example.mumuplayer.data.LogManager
import com.example.mumuplayer.data.model.Song
import com.example.mumuplayer.data.scanner.MusicScanner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class MusicRepository(
    private val scanner: MusicScanner
) {

    companion object {
        private const val TAG = "MusicRepository"
        private const val PREFS_SCAN = "manual_scan_settings"
        private const val KEY_SAF_URI_MAP = "saf_uri_map"
    }

    private val songCache = SongCache(scanner.context)
    private val stateManager = PlayerStateManager(scanner.context)

    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    val songs: StateFlow<List<Song>> = _songs.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    /** 是否已加载过，避免重复扫描 */
    private var hasLoaded = false

    /** 全量扫描缓存（未按路径过滤），避免多次全量扫描 */
    private var fullScanCache: List<Song>? = null

    /** 上一次设置的手动扫描路径（供 refreshMusic 恢复路径过滤使用） */
    private var lastManualPaths: List<String> = emptyList()

    init {
        // 启动时从缓存加载，秒开；缓存有效则不再触发全量扫描
        val t0 = System.currentTimeMillis()
        val cached = songCache.load()
        if (cached.isNotEmpty()) {
            _songs.value = cached
            hasLoaded = true
            LogManager.i(TAG, "init: 从缓存加载 " + cached.size + " 首歌曲, 耗时=" + (System.currentTimeMillis() - t0) + "ms")
        } else {
            LogManager.d(TAG, "init: 缓存为空, 耗时=" + (System.currentTimeMillis() - t0) + "ms")
        }
    }

    suspend fun refreshMusic(force: Boolean = false) {
        if (!force && hasLoaded) {
            LogManager.d(TAG, "refreshMusic: 已加载过，跳过 (hasLoaded=true)")
            return
        }
        _isScanning.value = true
        LogManager.i(TAG, "refreshMusic: 开始扫描 (force=$force)...")
        val t0 = System.currentTimeMillis()
        try {
            // 所有扫描操作均在 IO 线程执行，避免阻塞主线程导致 ANR / 卡顿
            val songs = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val safUris = loadSafUris()
                val safSongs = scanner.scanWithSafUris(safUris)
                if (safUris.isNotEmpty()) {
                    LogManager.i(TAG, "refreshMusic: SAF 扫描 ${safSongs.size} 首")
                }
                val result = scanner.scanAllMusic(includeVideo = stateManager.isScanVideo())
                (safSongs + result).distinctBy { it.filePath }
            }
            fullScanCache = songs
            val elapsed = System.currentTimeMillis() - t0
            // 如果设置了手动扫描路径，只保留这些路径的歌曲
            val filtered = if (lastManualPaths.isNotEmpty()) {
                fullScanCache!!.filter { song ->
                    lastManualPaths.any { path -> song.filePath.startsWith(path) }
                }
            } else {
                fullScanCache!!
            }
            // 「跳过异常时长歌曲」开启时：异常时长的文件不入库(<15s 或 >12min,与 H700/MIYOO 同一判据)
            val kept = if (stateManager.isSkipShortLongSongs()) {
                filtered.filter { s ->
                    if (s.isVideo) return@filter false
                    val d = s.duration
                    !(d > 0 && (d < 15_000L || d > 720_000L))
                }
            } else filtered
            _songs.value = kept
            hasLoaded = true
            LogManager.i(TAG, "refreshMusic: 扫描完成, ${fullScanCache!!.size}→${filtered.size}→${kept.size} 首 (路径: ${lastManualPaths.size}), 耗时 ${elapsed}ms")
            songCache.save(kept)
            LogManager.d(TAG, "refreshMusic: 缓存已保存")
        } catch (e: Exception) {
            LogManager.e(TAG, "refreshMusic: 扫描异常: ${e::class.simpleName}: ${e.message}")
        } finally {
            _isScanning.value = false
        }
    }

    fun getSongById(id: Long): Song? {
        return _songs.value.find { it.id == id }
    }

    /** 全量扫描后按手动路径过滤，更新 _songs 和缓存 */
    suspend fun scanAndFilterByPaths(
        paths: List<String>,
        safUris: Map<String, Uri> = emptyMap()
    ) {
        LogManager.i(TAG, "scanAndFilterByPaths: paths=$paths, safUris=${safUris.size}个")
        _isScanning.value = true
        try {
            // SAF 扫描和全量扫描均在 IO 线程执行，避免阻塞主线程导致 ANR
            val songs = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val safSongs = scanner.scanWithSafUris(safUris)
                val allSongs = scanner.scanAllMusic(includeVideo = stateManager.isScanVideo())
                (safSongs + allSongs).distinctBy { it.filePath }
            }
            fullScanCache = songs
            applyPathFilter(paths)
        } catch (e: Exception) {
            LogManager.e(TAG, "scanAndFilterByPaths 异常: ${e::class.simpleName}: ${e.message}")
        } finally {
            _isScanning.value = false
        }
    }

    /** 用已有全量缓存重新按路径过滤（不重新扫描） */
    fun filterExistingByPaths(paths: List<String>) {
        LogManager.i(TAG, "filterExistingByPaths: paths=$paths")
        applyPathFilter(paths)
    }

    /** 是否有全量扫描缓存 */
    fun hasFullScanCache(): Boolean = fullScanCache != null

    /** 从外部注入手动扫描路径（供 LibraryViewModel 启动时设置） */
    fun setManualPaths(paths: List<String>) {
        lastManualPaths = paths.toList()
        LogManager.i(TAG, "setManualPaths: ${paths.size} 个路径")
    }

    /** 清空手动扫描：清除缓存、清空歌曲列表 */
    fun clearManualScan() {
        LogManager.d(TAG, "clearManualScan: 清空手动扫描")
        lastManualPaths = emptyList()
        fullScanCache = null
        _songs.value = emptyList()
        hasLoaded = false
        songCache.clear()
    }

    private fun applyPathFilter(paths: List<String>) {
        lastManualPaths = paths
        val allSongs = fullScanCache
        if (allSongs == null) {
            _songs.value = emptyList()
            return
        }
        val filtered = if (paths.isNotEmpty()) {
            allSongs.filter { song ->
                paths.any { path -> song.filePath.startsWith(path) }
            }
        } else {
            emptyList()
        }
        // 与 refreshMusic 同口径：开了“跳过异常时长”就把它们挡在库外
        val kept = if (stateManager.isSkipShortLongSongs()) {
            filtered.filter { s ->
                if (s.isVideo) return@filter false
                val d = s.duration
                !(d > 0 && (d < 15_000L || d > 720_000L))
            }
        } else filtered
        _songs.value = kept
        hasLoaded = true
        songCache.save(kept)
        LogManager.i(TAG, "applyPathFilter: ${allSongs.size} → ${filtered.size} → ${kept.size} 首 (路径: ${paths.size})")
    }

    fun forceRefresh() {
        LogManager.d(TAG, "forceRefresh: 重置扫描状态")
        hasLoaded = false
    }

    /** 从列表中移除指定歌曲（不删除文件），并更新缓存 */
    fun removeSong(song: Song) {
        val filtered = _songs.value.filter { it.id != song.id }
        _songs.value = filtered
        songCache.save(filtered)
        LogManager.i(TAG, "removeSong: 已移除 ${song.title}，剩余 ${filtered.size} 首")
    }

    /** 从 SharedPreferences 加载已授权的 SAF tree URI 映射 */
    private fun loadSafUris(): Map<String, Uri> {
        val json = scanner.context.getSharedPreferences(PREFS_SCAN, Context.MODE_PRIVATE)
            .getString(KEY_SAF_URI_MAP, "{}") ?: "{}"
        return try {
            val obj = org.json.JSONObject(json)
            obj.keys().asSequence().associateWith { Uri.parse(obj.getString(it)) }
        } catch (e: Exception) {
            emptyMap()
        }
    }
}
