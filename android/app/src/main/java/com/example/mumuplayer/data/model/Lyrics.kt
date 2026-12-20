package com.example.mumuplayer.data.model

data class LyricsLine(
    val time: Long,    // 毫秒
    val text: String
)

data class LyricsResult(
    val lines: List<LyricsLine>,
    val source: String,  // "netease", "qq", "kugou", ""
    val isLoading: Boolean = false,
    val rawLrc: String = ""  // 原始 LRC 文本（用于缓存）
)

/**
 * 歌词搜索结果条目
 * @param title 搜索到的歌曲名
 * @param artist 搜索到的艺术家
 * @param source 来源（"网易云音乐", "QQ音乐" 等）
 * @param id 源平台歌曲 ID（用于后续获取歌词）
 * @param extraId 附加 ID（如酷狗的 hash、酷我的 musicId）
 * @param duration 歌曲时长（毫秒），可能为 0
 * @param lyricUrl 歌词直链（咪咕等在搜索结果中直接返回 LRC 地址）
 */
data class LyricSearchResult(
    val title: String,
    val artist: String,
    val source: String,
    val id: Long = 0L,
    val extraId: String = "",
    val duration: Long = 0L,
    val lyricUrl: String = ""
)
