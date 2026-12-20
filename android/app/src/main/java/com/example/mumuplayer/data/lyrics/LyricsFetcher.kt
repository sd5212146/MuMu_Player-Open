package com.example.mumuplayer.data.lyrics

import com.example.mumuplayer.data.LogManager

import android.media.MediaMetadataRetriever
import com.example.mumuplayer.data.model.LyricsLine
import com.example.mumuplayer.data.model.LyricsResult
import com.example.mumuplayer.data.model.LyricSearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * 歌词获取器
 *
 * 优先级：
 * 1. 伴生 .lrc 文件（歌曲同目录下的同名 .lrc 或 Lyrics/ 子目录）
 * 2. 网络API（按用户配置顺序：LRCLIB → QQ → 网易云 → 酷我 → 酷狗）
 * 3. 音频文件内嵌歌词（ID3 USLT / FLAC 内嵌）
 */
class LyricsFetcher {

    companion object {
        private const val TAG = "LyricsFetcher"
        private const val TIMEOUT_CONNECT = 10000
        private const val TIMEOUT_READ = 15000
        private val BROWSER_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
    }

    /** 所有可用歌词来源映射（名称→函数引用，按默认顺序排列） */
    private val allSources = mapOf(
        "LRCLIB" to ::fetchFromLRCLIB,
        "咪咕音乐" to ::fetchFromMigu,
        "QQ音乐" to ::fetchFromQQ,
        "网易云音乐" to ::fetchFromNetease,
        "酷我音乐" to ::fetchFromKuWo,
        "酷狗音乐" to ::fetchFromKuGou
    )

    /**
     * 获取歌词（按优先级依次尝试）
     * @return LyricsResult，lines 为空表示未找到
     */
    suspend fun fetchLyrics(
        title: String,
        artist: String,
        filePath: String = "",
        sourceOrder: List<String>? = null,
        onSourceProgress: ((String) -> Unit)? = null
    ): LyricsResult = withContext(Dispatchers.IO) {
        // ==================== 第一步：伴生 .lrc 文件 ====================
        if (filePath.isNotEmpty()) {
            val lrcFile = findCompanionLrcFile(filePath, title, artist)
            if (lrcFile != null) {
                try {
                    val rawLrc = lrcFile.readText()
                    val lines = parseLrc(rawLrc)
                    if (lines.isNotEmpty()) {
                        LogManager.d(TAG, "伴生 .lrc 文件: ${lrcFile.absolutePath}")
                        return@withContext LyricsResult(lines, "伴生文件", rawLrc = rawLrc)
                    }
                } catch (_: Exception) { }
            }
        }

        // ==================== 第二步：网络API获取 ====================
        val orderedSources = sourceOrder?.mapNotNull { name ->
            allSources[name]?.let { it to name }
        } ?: allSources.entries.map { it.value to it.key }

        for ((fetcher, sourceName) in orderedSources) {
            onSourceProgress?.let { cb ->
                withContext(Dispatchers.Main) { cb(sourceName) }
            }
            var lastError: Exception? = null
            for (attempt in 1..2) {
                try {
                    val rawLrc = fetcher(title, artist)
                    if (rawLrc != null && rawLrc.isNotBlank()) {
                        val lines = parseLrc(rawLrc)
                        if (lines.isNotEmpty()) {
                            LogManager.d(TAG, "$sourceName 获取成功: ${lines.size} 行")
                            return@withContext LyricsResult(lines, sourceName, rawLrc = rawLrc)
                        }
                    }
                    break
                } catch (e: Exception) {
                    lastError = e
                    if (attempt < 2) {
                        kotlinx.coroutines.delay(500)
                    }
                }
            }
            if (lastError != null) {
                LogManager.w(TAG, "$sourceName 获取失败 (重试2次): ${lastError.message}")
            }
        }

        // ==================== 第三步：音频文件内嵌歌词 ====================
        if (filePath.isNotEmpty()) {
            val embedded = extractEmbeddedLyrics(filePath)
            if (embedded != null) {
                val lines = parseLrc(embedded)
                if (lines.isNotEmpty()) {
                    LogManager.d(TAG, "文件内嵌歌词成功")
                    return@withContext LyricsResult(lines, "文件内置", rawLrc = embedded)
                }
            }
        }

        LyricsResult(emptyList(), "")
    }

    // ==================== 伴生 .lrc 文件查找 ====================

    /**
     * 查找与歌曲同目录的 .lrc 文件
     * 搜索路径依次为：
     * 1. {songFilePath}.lrc（如 song.mp3.lrc）
     * 2. {folder}/{title}.lrc
     * 3. {folder}/Lyrics/{title}.lrc
     * 4. {folder}/lyrics/{title}.lrc
     */
    fun findCompanionLrcFile(filePath: String, title: String, artist: String): File? {
        val audioFile = File(filePath)
        val parent = audioFile.parentFile ?: return null
        val baseName = audioFile.nameWithoutExtension

        val candidates = listOfNotNull(
            // 同名 .lrc
            File(parent, "$baseName.lrc").takeIf { it.exists() },
            // 歌名.lrc
            File(parent, "$title.lrc").takeIf { it.exists() },
            // 歌名 - 歌手.lrc
            File(parent, "$title - $artist.lrc").takeIf { it.exists() },
            // Lyrics/ 子目录
            File(parent, "Lyrics/$title.lrc").takeIf { it.exists() },
            File(parent, "lyrics/$title.lrc").takeIf { it.exists() }
        )
        return candidates.firstOrNull()
    }

    // ==================== 文件内嵌歌词提取 ====================

    /** 读取音频文件中嵌入的歌词标签 (ID3 USLT / FLAC 内嵌) */
    private fun extractEmbeddedLyrics(filePath: String): String? {
        // 方法1：MediaMetadataRetriever（多数Android版本支持 ID3 USLT）
        try {
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(filePath)
                // METADATA_KEY_LYRICS = 23
                @Suppress("DEPRECATION")
                val lyrics = mmr.extractMetadata(23)
                if (!lyrics.isNullOrBlank()) return lyrics
            } finally {
                mmr.release()
            }
        } catch (_: Throwable) { }

        // 方法2：部分 FLAC 文件歌词存为 VorbisComment，尝试直接读取文件开头查找歌词标签
        // 注意：只读前 100KB，防止大文件（如 58MB FLAC）OOM
        try {
            val file = File(filePath)
            if (!file.exists() || file.length() == 0L) return null
            // 对于 FLAC，歌词有时以 "lyrics=" 标签形式存在
            if (filePath.lowercase().endsWith(".flac")) {
                // 只读取文件前 100KB（Vorbis 注释块通常在文件开头）
                val maxRead = minOf(file.length(), 100L * 1024L).toInt()
                val raw = ByteArray(maxRead)
                FileInputStream(file).use { it.read(raw) }
                val text = raw.toString(Charsets.UTF_8)
                // 搜索 "lyrics=" 标签
                val idx = text.indexOf("lyrics=")
                if (idx >= 0) {
                    val start = idx + 7
                    val end = text.indexOf('\u0000', start).takeIf { it >= 0 } ?: text.indexOf('=', start).takeIf { it >= 0 } ?: text.length
                    val lyricText = text.substring(start, end.coerceAtMost(start + 5000)).trim()
                    if (lyricText.isNotBlank() && (lyricText.contains("[") || lyricText.length > 20)) {
                        return lyricText
                    }
                }
            }
        } catch (_: Throwable) { }

        return null
    }

    // ==================== 网易云音乐 ====================

    /** 自动获取：网易搜索相关度较好，但仍统一排序后尝试前 3 条，避免首条是翻唱/伴奏 */
    private fun fetchFromNetease(title: String, artist: String): String? {
        val results = searchFromNetease("$title $artist")
        if (results.isEmpty()) return null
        for (candidate in rankCandidates(results, title, artist).take(3)) {
            val lrc = fetchLyricFromNetease(candidate.id)
            if (!lrc.isNullOrBlank()) return lrc
        }
        return null
    }

    // ==================== QQ音乐 ====================

    /**
     * 自动获取：搜索后按标题/歌手相似度排序，依次尝试前 3 条候选。
     * 注意：QQ 搜索响应中的歌曲标识字段是 songmid（不是 mid），旧代码取错字段导致永远失败。
     */
    private fun fetchFromQQ(title: String, artist: String): String? {
        val results = searchFromQQ("$title $artist")
        if (results.isEmpty()) return null
        for (candidate in rankCandidates(results, title, artist).take(3)) {
            val lrc = fetchLyricFromQQ(candidate.extraId)
            if (!lrc.isNullOrBlank()) return lrc
        }
        return null
    }

    // ==================== 酷狗音乐 ====================

    /**
     * 自动获取：酷狗歌词需要两步 —— 先用 FileHash 调 krcs 拿到 id/accesskey，
     * 再用 id/accesskey 调 download。旧实现把 FileHash 直接当 id 且 accesskey 为空，必然失败。
     */
    private fun fetchFromKuGou(title: String, artist: String): String? {
        val results = searchFromKuGou("$title $artist")
        if (results.isEmpty()) return null
        for (candidate in rankCandidates(results, title, artist).take(3)) {
            val lrc = fetchLyricFromKuGou(candidate.extraId, candidate.duration)
            if (!lrc.isNullOrBlank()) return lrc
        }
        return null
    }

    // ==================== 酷我音乐 ====================

    private fun fetchFromKuWo(title: String, artist: String): String? {
        val results = searchFromKuWo("$title $artist")
        if (results.isEmpty()) return null
        for (candidate in rankCandidates(results, title, artist).take(3)) {
            val lrc = fetchLyricFromKuWo(candidate.extraId)
            if (!lrc.isNullOrBlank()) return lrc
        }
        return null
    }

    // ==================== LRCLIB（国际带时间轴歌词） ====================

    /**
     * LRCLIB 提供了带时间轴的 LRC 格式歌词，对国际和中文歌曲都有不错的覆盖。
     * API:
     *   GET https://lrclib.net/api/get?artist_name=X&track_name=Y   （精确匹配）
     *   GET https://lrclib.net/api/search?q=X                         （模糊搜索）
     * 旧实现只用了精确匹配，中文歌/别名/合作歌手场景命中率很低。
     */
    private fun fetchFromLRCLIB(title: String, artist: String): String? {
        val artistEnc = URLEncoder.encode(artist, "UTF-8")
        val titleEnc = URLEncoder.encode(title, "UTF-8")

        // 1) 精确匹配
        val exact = httpGet(
            "https://lrclib.net/api/get?artist_name=$artistEnc&track_name=$titleEnc"
        )
        if (exact != null) {
            try {
                extractLrclibLrc(JSONObject(exact))?.let { return it }
            } catch (_: Exception) { }
        }

        // 2) 模糊搜索：按标题/歌手相似度排序后尝试
        val q = URLEncoder.encode("$title $artist", "UTF-8")
        val listJson = httpGet("https://lrclib.net/api/search?q=$q") ?: return null
        return try {
            val arr = org.json.JSONArray(listJson)
            val matched = mutableListOf<Pair<LyricSearchResult, String>>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val lrc = extractLrclibLrc(obj) ?: continue
                matched.add(
                    LyricSearchResult(
                        title = obj.optString("trackName", ""),
                        artist = obj.optString("artistName", ""),
                        source = "LRCLIB"
                    ) to lrc
                )
            }
            if (matched.isEmpty()) return null
            val byResult = matched.associate { it.first to it.second }
            rankCandidates(matched.map { it.first }, title, artist)
                .take(3)
                .firstNotNullOfOrNull { byResult[it] }
        } catch (_: Exception) { null }
    }

    /** 从 LRCLIB 响应对象中提取 LRC（synced 优先，plain 转伪时间轴） */
    private fun extractLrclibLrc(obj: JSONObject): String? {
        val synced = obj.optString("syncedLyrics", "")
        if (synced.isNotBlank()) return synced
        val plain = obj.optString("plainLyrics", "")
        if (plain.isNotBlank()) {
            val sb = StringBuilder()
            for (line in plain.lines()) {
                if (line.isNotBlank()) sb.append("[00:00.00]$line\n")
            }
            return sb.toString().ifEmpty { null }
        }
        return null
    }

    // ==================== 咪咕音乐 ====================

    /**
     * 咪咕音乐：搜索结果里的 lyricUrl 是可直接下载的标准 LRC 直链（https）。
     * 旧实现依赖的 music.migu.cn/v3/api/music/audioPlayer/getLyric 已下线（返回 HTML）。
     */
    private fun fetchFromMigu(title: String, artist: String): String? {
        val results = searchFromMigu("$title $artist")
        if (results.isEmpty()) return null
        for (candidate in rankCandidates(results, title, artist).take(3)) {
            val lrc = fetchLyricFromMigu(candidate.extraId, candidate.lyricUrl)
            if (!lrc.isNullOrBlank()) return lrc
        }
        return null
    }

    // ==================== 通用 HTTP 工具 ====================

    /** GET 请求，返回响应文本，失败返回 null */
    private fun httpGet(urlStr: String, headers: Map<String, String> = emptyMap()): String? {
        try {
            val url = URL(urlStr)
            val conn = url.openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "GET"
                conn.setRequestProperty("User-Agent", BROWSER_UA)
                conn.setRequestProperty("Accept", "application/json, text/plain, */*")
                conn.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
                for ((key, value) in headers) {
                    conn.setRequestProperty(key, value)
                }
                conn.connectTimeout = TIMEOUT_CONNECT
                conn.readTimeout = TIMEOUT_READ
                conn.instanceFollowRedirects = true

                val code = conn.responseCode
                if (code != HttpURLConnection.HTTP_OK) return null

                val reader = BufferedReader(InputStreamReader(conn.inputStream, "UTF-8"))
                val sb = StringBuilder()
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    sb.append(line).append('\n')
                }
                reader.close()
                return sb.toString()
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            LogManager.w(TAG, "HTTP 请求失败: ${e::class.simpleName}: ${e.message}")
            return null
        }
    }

    // ==================== 歌词搜索（返回多个结果供用户选择） ====================

    /** 所有可搜索歌词源（名称→搜索函数） */
    private val searchSources = mapOf(
        "网易云音乐" to ::searchFromNetease,
        "QQ音乐" to ::searchFromQQ,
        "酷狗音乐" to ::searchFromKuGou,
        "酷我音乐" to ::searchFromKuWo,
        "咪咕音乐" to ::searchFromMigu,
        "LRCLIB" to ::searchFromLRCLIB
    )

    /**
     * 搜索指定歌词源，返回匹配的歌曲列表
     * @param source 歌词源名称
     * @param title 歌曲标题（TAG 搜索用）
     * @param artist 艺术家（TAG 搜索用）
     * @param filename 文件名（文件名搜索用）
     * @param useFilename true=用文件名搜索，false=用 TAG 搜索
     */
    suspend fun searchLyrics(
        source: String,
        title: String,
        artist: String,
        filename: String = "",
        useFilename: Boolean = false
    ): List<LyricSearchResult> = withContext(Dispatchers.IO) {
        val searcher = searchSources[source] ?: return@withContext emptyList()
        val keyword = if (useFilename && filename.isNotEmpty()) {
            // 文件名搜索：去掉扩展名
            java.io.File(filename).nameWithoutExtension
        } else {
            "$title $artist"
        }
        try {
            LogManager.i(TAG, "搜索歌词[$source]: keyword=$keyword, useFilename=$useFilename")
            val results = searcher(keyword)
            LogManager.i(TAG, "搜索歌词[$source] 返回 ${results.size} 条结果")
            results
        } catch (e: Exception) {
            LogManager.w(TAG, "搜索歌词[$source] 失败: ${e.message}")
            emptyList()
        }
    }

    /**
     * 根据搜索结果获取歌词
     * @param result 用户选择的搜索结果
     * @return LyricsResult
     */
    suspend fun fetchLyricsForSearchResult(
        result: LyricSearchResult
    ): LyricsResult = withContext(Dispatchers.IO) {
        LogManager.i(TAG, "根据搜索结果获取歌词: ${result.title} - ${result.artist} [${result.source}]")
        try {
            val rawLrc = when (result.source) {
                "网易云音乐" -> fetchLyricFromNetease(result.id)
                "QQ音乐" -> fetchLyricFromQQ(result.extraId)
                "酷狗音乐" -> fetchLyricFromKuGou(result.extraId, result.duration)
                "酷我音乐" -> fetchLyricFromKuWo(result.extraId)
                "咪咕音乐" -> fetchLyricFromMigu(result.extraId, result.lyricUrl)
                "LRCLIB" -> fetchLyricFromLRCLIB(result.title, result.artist)
                else -> null
            }
            if (rawLrc != null && rawLrc.isNotBlank()) {
                val lines = parseLrc(rawLrc)
                if (lines.isNotEmpty()) {
                    LogManager.i(TAG, "搜索结果歌词获取成功: ${lines.size} 行")
                    return@withContext LyricsResult(lines, result.source, rawLrc = rawLrc)
                }
            }
            LogManager.w(TAG, "搜索结果歌词获取失败或解析为空")
            LyricsResult(emptyList(), result.source)
        } catch (e: Exception) {
            LogManager.w(TAG, "搜索结果歌词获取异常: ${e.message}")
            LyricsResult(emptyList(), result.source)
        }
    }

    // ==================== 网易云音乐搜索 ====================

    private fun searchFromNetease(keyword: String): List<LyricSearchResult> {
        val encoded = URLEncoder.encode(keyword, "UTF-8")
        val searchJson = httpGet(
            "https://music.163.com/api/search/get/web?s=$encoded&type=1&limit=10&offset=0",
            headers = mapOf("Referer" to "https://music.163.com")
        ) ?: return emptyList()
        try {
            val obj = JSONObject(searchJson)
            if (obj.optInt("code", -1) != 200) return emptyList()
            val songs = obj.optJSONObject("result")?.optJSONArray("songs") ?: return emptyList()
            val results = mutableListOf<LyricSearchResult>()
            for (i in 0 until songs.length()) {
                val song = songs.getJSONObject(i)
                val artists = song.optJSONArray("artists")
                val artistName = if (artists != null && artists.length() > 0) {
                    (0 until artists.length()).joinToString("/") { artists.getJSONObject(it).optString("name", "") }
                } else ""
                results.add(LyricSearchResult(
                    title = song.optString("name", ""),
                    artist = artistName,
                    source = "网易云音乐",
                    id = song.optLong("id", 0),
                    duration = song.optLong("duration", 0)
                ))
            }
            return results
        } catch (e: Exception) {
            LogManager.w(TAG, "网易云搜索解析失败: ${e.message}")
            return emptyList()
        }
    }

    private fun fetchLyricFromNetease(songId: Long): String? {
        if (songId == 0L) return null
        val lyricJson = httpGet(
            "https://music.163.com/api/song/lyric?id=$songId&lv=1&kv=0&tv=0",
            headers = mapOf("Referer" to "https://music.163.com")
        ) ?: return null
        try {
            val lyricObj = JSONObject(lyricJson)
            return lyricObj.optJSONObject("lrc")?.optString("lyric", "")?.ifBlank { null }
        } catch (_: Exception) { return null }
    }

    // ==================== QQ音乐搜索 ====================

    private fun searchFromQQ(keyword: String): List<LyricSearchResult> {
        val encoded = URLEncoder.encode(keyword, "UTF-8")
        val searchJson = httpGet(
            "https://c.y.qq.com/soso/fcgi-bin/client_search_cp?w=$encoded&t=0&n=10&format=json",
            headers = mapOf("Referer" to "https://y.qq.com")
        ) ?: return emptyList()
        try {
            val obj = JSONObject(searchJson)
            val songs = obj.optJSONObject("data")
                ?.optJSONObject("song")
                ?.optJSONArray("list") ?: return emptyList()
            val results = mutableListOf<LyricSearchResult>()
            for (i in 0 until songs.length()) {
                val song = songs.getJSONObject(i)
                val singerArr = song.optJSONArray("singer")
                val artistName = if (singerArr != null && singerArr.length() > 0) {
                    (0 until singerArr.length()).joinToString("/") { singerArr.getJSONObject(it).optString("name", "") }
                } else ""
                results.add(LyricSearchResult(
                    title = song.optString("songname", ""),
                    artist = artistName,
                    source = "QQ音乐",
                    id = song.optLong("songid", 0),
                    extraId = song.optString("songmid", ""),
                    duration = song.optLong("interval", 0) * 1000
                ))
            }
            return results
        } catch (e: Exception) {
            LogManager.w(TAG, "QQ音乐搜索解析失败: ${e.message}")
            return emptyList()
        }
    }

    private fun fetchLyricFromQQ(songMid: String): String? {
        if (songMid.isEmpty()) return null
        val lyricJson = httpGet(
            "https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg?songmid=$songMid&format=json&g_tk=0&uin=0",
            headers = mapOf("Referer" to "https://y.qq.com")
        ) ?: run {
            httpGet(
                "https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg?songmid=$songMid&format=json",
                headers = mapOf("Referer" to "https://y.qq.com")
            ) ?: return null
        }
        try {
            val lyricObj = JSONObject(lyricJson)
            val base64Lyric = lyricObj.optString("lyric", "")
            if (base64Lyric.isBlank()) return null
            val decodedBytes = android.util.Base64.decode(base64Lyric, android.util.Base64.DEFAULT)
            return String(decodedBytes, Charsets.UTF_8)
        } catch (_: Exception) { return null }
    }

    // ==================== 酷狗音乐搜索 ====================

    private fun searchFromKuGou(keyword: String): List<LyricSearchResult> {
        val encoded = URLEncoder.encode(keyword, "UTF-8")
        val searchJson = httpGet(
            "https://songsearch.kugou.com/song_search_v2?keyword=$encoded&page=1&pagesize=10"
        ) ?: return emptyList()
        try {
            val obj = JSONObject(searchJson)
            val songs = obj.optJSONObject("data")
                ?.optJSONArray("lists") ?: return emptyList()
            val results = mutableListOf<LyricSearchResult>()
            for (i in 0 until songs.length()) {
                val song = songs.getJSONObject(i)
                val fileHash = song.optString("FileHash", "")
                val hash = if (fileHash.isNotEmpty()) fileHash else song.optString("hash", "")
                val fileName = song.optString("FileName", "")
                // 酷狗的 FileName 格式通常是 "歌手 - 歌名"
                val parts = fileName.split(" - ", limit = 2)
                val (artistName, songTitle) = if (parts.size == 2) parts[0].trim() to parts[1].trim()
                else "" to fileName
                results.add(LyricSearchResult(
                    title = songTitle,
                    artist = artistName,
                    source = "酷狗音乐",
                    extraId = hash,
                    duration = song.optLong("Duration", 0) * 1000
                ))
            }
            return results
        } catch (e: Exception) {
            LogManager.w(TAG, "酷狗搜索解析失败: ${e.message}")
            return emptyList()
        }
    }

    /**
     * 酷狗歌词两步获取：krcs 拿 id/accesskey → download 拿 base64 LRC
     */
    private fun fetchLyricFromKuGou(hash: String, durationMs: Long = 0L): String? {
        if (hash.isEmpty()) return null
        // 第一步：用 FileHash（+时长）换取歌词资源 id 与 accesskey
        val durationParam = if (durationMs > 0) durationMs.toString() else ""
        val krcsJson = httpGet(
            "https://krcs.kugou.com/search?ver=1&man=yes&client=mobi&keyword=&duration=$durationParam&hash=$hash",
            headers = mapOf("Referer" to "https://www.kugou.com")
        )
        var lyricId = ""
        var accessKey = ""
        if (krcsJson != null) {
            try {
                val obj = JSONObject(krcsJson)
                val candidates = obj.optJSONArray("candidates")
                val best = candidates?.optJSONObject(0)
                if (best != null) {
                    lyricId = best.optString("id", "")
                    accessKey = best.optString("accesskey", "")
                }
            } catch (_: Exception) { }
        }
        // 兼容降级：krcs 无候选时按旧方式直接用 hash
        if (lyricId.isEmpty()) lyricId = hash

        val lyricJson = httpGet(
            "https://lyrics.kugou.com/download?ver=1&client=pc&id=$lyricId&accesskey=$accessKey&fmt=lrc&charset=utf8",
            headers = mapOf("Referer" to "https://www.kugou.com")
        ) ?: return null
        return try {
            val lyricObj = JSONObject(lyricJson)
            val status = lyricObj.optInt("status", -1)
            if (status != 200 && status != 1) return null
            val base64Lyric = lyricObj.optString("content", "")
            if (base64Lyric.isBlank()) return null
            val decodedBytes = android.util.Base64.decode(base64Lyric, android.util.Base64.DEFAULT)
            // 去掉 BOM，避免首行时间标签解析失败
            String(decodedBytes, Charsets.UTF_8).removePrefix("\uFEFF").ifBlank { null }
        } catch (_: Exception) { null }
    }

    // ==================== 酷我音乐搜索 ====================

    private fun searchFromKuWo(keyword: String): List<LyricSearchResult> {
        val encoded = URLEncoder.encode(keyword, "UTF-8")
        val searchJson = httpGet(
            "http://search.kuwo.cn/r.s?all=$encoded&ft=music&itemset=web_2013&client=kt&encoding=utf8&pn=0&rn=10&rformat=json",
            headers = mapOf("Referer" to "http://www.kuwo.cn")
        ) ?: return emptyList()
        try {
            val obj = JSONObject(searchJson)
            val abslist = obj.optJSONArray("abslist") ?: return emptyList()
            val results = mutableListOf<LyricSearchResult>()
            for (i in 0 until abslist.length()) {
                val item = abslist.getJSONObject(i)
                val musicRid = item.optString("MUSICRID", "")
                val musicId = musicRid.removePrefix("MUSIC_")
                // 酷我搜索结果里的歌名可能带 HTML 实体（如 &nbsp;）
                val name = unescapeHtml(item.optString("NAME", ""))
                val artist = unescapeHtml(item.optString("ARTIST", ""))
                val duration = item.optString("DURATION", "0").toLongOrNull() ?: 0L
                results.add(LyricSearchResult(
                    title = name,
                    artist = artist,
                    source = "酷我音乐",
                    extraId = musicId,
                    duration = duration * 1000
                ))
            }
            return results
        } catch (e: Exception) {
            LogManager.w(TAG, "酷我搜索解析失败: ${e.message}")
            return emptyList()
        }
    }

    private fun fetchLyricFromKuWo(musicId: String): String? {
        if (musicId.isEmpty()) return null
        // 注意：酷我该接口 https 会返回 status=301（要求 http），network_security_config 已放行 kuwo.cn 明文
        val lyricJson = httpGet(
            "http://m.kuwo.cn/newh5/singles/songinfoandlrc?musicId=$musicId",
            headers = mapOf("Referer" to "http://www.kuwo.cn")
        ) ?: return null
        return try {
            val lyricObj = JSONObject(lyricJson)
            // 实际响应结构为 { "data": { "lrclist": [...] } }，旧代码读顶层导致永远解析为空
            val lrcList = lyricObj.optJSONArray("lrclist")
                ?: lyricObj.optJSONObject("data")?.optJSONArray("lrclist")
                ?: return null
            val sb = StringBuilder()
            for (i in 0 until lrcList.length()) {
                val item = lrcList.getJSONObject(i)
                val time = item.optString("time", "")
                val lineLyric = item.optString("lineLyric", "")
                if (time.isNotEmpty() && lineLyric.isNotEmpty()) {
                    // 酷我 time 是秒（如 "32.74"），必须转成 [mm:ss.xxx] 标准 LRC 时间
                    val timeTag = formatLrcSeconds(time)
                    if (timeTag.isNotEmpty()) sb.append(timeTag).append(lineLyric).append('\n')
                }
            }
            sb.toString().ifEmpty { null }
        } catch (_: Exception) { null }
    }

    // ==================== 咪咕音乐搜索 ====================

    private fun searchFromMigu(keyword: String): List<LyricSearchResult> {
        val encoded = URLEncoder.encode(keyword, "UTF-8")
        val searchSwitch = URLEncoder.encode(
            "{\"song\":1,\"album\":0,\"singer\":0,\"tagSong\":0,\"mvSong\":0,\"songlist\":0,\"bestShow\":1}",
            "UTF-8"
        )
        val searchUrl = "https://pd.musicapp.migu.cn/MIGUM2.0/v1.0/content/search_all.do?" +
                "ua=Android_migu&version=5.0.1&text=$encoded&pageNo=1&pageSize=10" +
                "&searchSwitch=$searchSwitch"
        val searchJson = httpGet(searchUrl) ?: return emptyList()
        try {
            val obj = JSONObject(searchJson)
            val songResult = obj.optJSONObject("songResultData") ?: return emptyList()
            val songs = songResult.optJSONArray("result") ?: return emptyList()
            val results = mutableListOf<LyricSearchResult>()
            for (i in 0 until songs.length()) {
                val song = songs.getJSONObject(i)
                val name = song.optString("name", "")
                val artists = song.optJSONArray("singers")
                val artistName = if (artists != null && artists.length() > 0) {
                    (0 until artists.length()).joinToString("/") { artists.getJSONObject(it).optString("name", "") }
                } else ""
                val copyrightId = song.optString("copyrightId", "")
                results.add(LyricSearchResult(
                    title = name,
                    artist = artistName,
                    source = "咪咕音乐",
                    extraId = copyrightId,
                    duration = song.optLong("duration", 0),
                    lyricUrl = song.optString("lyricUrl", "")
                ))
            }
            return results
        } catch (e: Exception) {
            LogManager.w(TAG, "咪咕搜索解析失败: ${e.message}")
            return emptyList()
        }
    }

    /**
     * 咪咕歌词：优先使用搜索结果里的 lyricUrl 直链（标准 LRC 文本）；
     * 旧的 getLyric 接口已下线（返回 HTML），仅作兜底。
     */
    private fun fetchLyricFromMigu(copyrightId: String, lyricUrl: String = ""): String? {
        // 1) lyricUrl 直链
        if (lyricUrl.isNotBlank()) {
            val url = if (lyricUrl.startsWith("http://")) {
                "https://" + lyricUrl.removePrefix("http://")
            } else lyricUrl
            val lrc = httpGet(url)
            if (!lrc.isNullOrBlank() && Regex("""\[\d{2}:\d{2}[\.:]\d{2,3}]""").containsMatchIn(lrc)) {
                return lrc
            }
        }
        // 2) 旧接口兜底
        if (copyrightId.isEmpty()) return null
        val lyricJson = httpGet(
            "https://music.migu.cn/v3/api/music/audioPlayer/getLyric?copyrightId=$copyrightId",
            headers = mapOf("Referer" to "https://music.migu.cn")
        ) ?: return null
        return try {
            val lyricObj = JSONObject(lyricJson)
            lyricObj.optString("lyric", "").ifBlank { null }
        } catch (_: Exception) { null }
    }

    // ==================== LRCLIB 搜索（模糊搜索，返回多条） ====================

    private fun searchFromLRCLIB(keyword: String): List<LyricSearchResult> {
        val encoded = URLEncoder.encode(keyword, "UTF-8")
        val json = httpGet("https://lrclib.net/api/search?q=$encoded") ?: return emptyList()
        return try {
            val arr = org.json.JSONArray(json)
            val results = mutableListOf<LyricSearchResult>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                // 只展示带歌词内容的记录
                if (obj.optString("syncedLyrics", "").isBlank() &&
                    obj.optString("plainLyrics", "").isBlank()
                ) continue
                results.add(LyricSearchResult(
                    title = obj.optString("trackName", ""),
                    artist = obj.optString("artistName", ""),
                    source = "LRCLIB",
                    id = obj.optLong("id", 0L)
                ))
            }
            results
        } catch (_: Exception) { emptyList() }
    }

    private fun fetchLyricFromLRCLIB(title: String, artist: String): String? {
        // 复用自动获取逻辑（精确匹配 + 模糊搜索）
        return fetchFromLRCLIB(title, artist)
    }

    // ==================== 匹配与文本工具 ====================

    /**
     * 按标题/歌手相似度对搜索结果排序（越高越靠前）。
     * 各源搜索接口对「歌名 歌手」关键字的排序质量参差不齐，只取第一条很容易拿到翻唱/DJ 版，
     * 因此统一排序后依次尝试前几条候选。
     */
    private fun rankCandidates(
        results: List<LyricSearchResult>,
        title: String,
        artist: String
    ): List<LyricSearchResult> {
        if (results.size <= 1) return results
        val targetTitle = normalizeForMatch(title)
        val targetArtist = normalizeForMatch(artist)
        return results.sortedByDescending { candidate ->
            var score = 0
            val cTitle = normalizeForMatch(candidate.title)
            if (targetTitle.isNotEmpty() && cTitle == targetTitle) {
                score += 100
            } else if (targetTitle.isNotEmpty() && cTitle.isNotEmpty() &&
                (cTitle.contains(targetTitle) || targetTitle.contains(cTitle))
            ) {
                score += 60
            }
            val cArtist = normalizeForMatch(candidate.artist)
            if (targetArtist.isNotEmpty() && cArtist.isNotEmpty() &&
                (cArtist.contains(targetArtist) || targetArtist.contains(cArtist))
            ) {
                score += 40
            }
            score
        }
    }

    /** 归一化：小写、去括号内容（Live/DJ版 等）、去空白与常见标点，便于宽松比较 */
    private fun normalizeForMatch(text: String): String {
        var t = text.lowercase()
        t = t.replace(Regex("""[\(（\[【].*?[\)）\]】]"""), "")
        t = t.replace(Regex("""[\s\-_/·.,，、'\"“”]"""), "")
        return t
    }

    /** 秒数字符串（如 "32.74"）→ 标准 LRC 时间标签 "[00:32.740]" */
    private fun formatLrcSeconds(secondsText: String): String {
        val seconds = secondsText.toDoubleOrNull() ?: return ""
        if (seconds < 0) return ""
        val totalMs = (seconds * 1000).toLong()
        val minutes = totalMs / 60000
        val secs = (totalMs % 60000) / 1000
        val millis = totalMs % 1000
        return "[%02d:%02d.%03d]".format(minutes, secs, millis)
    }

    /** 解 HTML 实体（酷我搜索结果里歌名可能带 &nbsp; 等） */
    private fun unescapeHtml(text: String): String {
        if (text.isEmpty() || !text.contains('&')) return text
        return text.replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
    }

    // ==================== LRC 解析 ====================

    /** 解析 LRC 格式歌词为行列表 */
    fun parseLrc(lrcText: String): List<LyricsLine> {
        val lines = mutableListOf<LyricsLine>()
        val lineRegex = Regex("""\[(\d{2}):(\d{2})[\.:](\d{2,3})](.*)""")
        for (line in lrcText.lines()) {
            val match = lineRegex.find(line.trim())
            if (match != null) {
                val minutes = match.groupValues[1].toIntOrNull() ?: 0
                val seconds = match.groupValues[2].toIntOrNull() ?: 0
                val millis = when (match.groupValues[3].length) {
                    3 -> match.groupValues[3].toIntOrNull() ?: 0
                    else -> (match.groupValues[3].toIntOrNull() ?: 0) * 10
                }
                val text = match.groupValues[4].trim()
                if (text.isNotEmpty()) {
                    lines.add(LyricsLine(
                        time = minutes * 60_000L + seconds * 1000L + millis,
                        text = text
                    ))
                }
            }
        }
        lines.sortBy { it.time }
        // 校验：如果所有时间戳都远大于正常歌曲长度，丢弃（避免异常 LRC 导致显示卡死）
        if (lines.size >= 3) {
            val maxTime = lines.last().time
            val minTime = lines.first().time
            val durationRange = maxTime - minTime
            // 条件：最大时间 > 30分钟 && 时间跨度 < 60秒 → 所有时间戳集中在高段，明显异常
            if (maxTime > 1_800_000L && durationRange < 60_000L) {
                LogManager.w(TAG, "parseLrc: 时间戳异常，全部集中在 ${minTime/1000}~${maxTime/1000}s, " +
                        "跨度仅 ${durationRange/1000}s，丢弃此 LRC")
                return emptyList()
            }
            // 条件：最小时间 > 10分钟 → 起始时间可疑
            if (minTime > 600_000L) {
                LogManager.w(TAG, "parseLrc: 起始时间异常 ${minTime/1000}s，第一行时间戳过大，丢弃此 LRC")
                return emptyList()
            }
        }
        return lines
    }
}
