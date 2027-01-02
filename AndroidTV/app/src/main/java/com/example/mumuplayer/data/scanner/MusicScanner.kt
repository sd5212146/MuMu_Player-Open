package com.example.mumuplayer.data.scanner

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.example.mumuplayer.data.LogManager
import com.example.mumuplayer.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicLong

/**
 * 音乐文件扫描器
 *
 * 策略（参考 Phonograph/RetroMusic 等主流开源播放器）：
 * 1. 主方案：EXTERNAL_CONTENT_URI 一次查询覆盖所有外部存储卷（API 29+ 均适用）
 * 2. 降级：逐卷发现 + 逐卷扫描（仅当主方案返回空时启用）
 * 3. 过滤条件：MIME_TYPE LIKE 'audio/%'
 * 4. 详细日志
 */
class MusicScanner(val context: Context) {

    companion object {
        private const val TAG = "MusicScanner"
        private val AUDIO_EXTENSIONS = setOf(
            "mp3", "flac", "ape", "wav", "ogg", "aac", "wma", "m4a", "m4b", "opus"
        )
        // 视频扩展名（「听视频」：只放声音），与 H700/MIYOO 的 config.VIDEO_EXTS 对齐
        private val VIDEO_EXTENSIONS = setOf(
            "mp4", "m4v", "mkv", "avi", "wmv", "flv", "mov", "webm",
            "ts", "m2ts", "mpg", "mpeg", "3gp", "vob", "rm", "rmvb", "ogv"
        )
    }

    private val projection = arrayOf(
        MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE,
        MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM,
        MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.DATA,
        MediaStore.Audio.Media.SIZE, MediaStore.Audio.Media.DATE_ADDED,
        MediaStore.Audio.Media.ALBUM_ID
    )

    /** 从游标中提取一首 Song */
    private fun cursorToSong(
        c: android.database.Cursor
    ): Song? {
        val filePath = c.getString(c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)) ?: ""
        if (filePath.isBlank()) return null
        // 不检查 File.exists(): Android 10+ 的 scoped storage 限制下，
        // U盘等可移除存储的路径 File.exists() 会返回 false（即使文件确实存在）
        // 直接信任 MediaStore 返回的结果
        val albumId = c.getLong(c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID))
        return Song(
            id = c.getLong(c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)),
            title = c.getString(c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)) ?: "未知",
            artist = c.getString(c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)) ?: "未知艺术家",
            album = c.getString(c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)) ?: "未知专辑",
            duration = c.getLong(c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)),
            filePath = filePath,
            // 使用正确的 album art URI：content://media/external/audio/albumart/{albumId}
            albumArtUri = ContentUris.withAppendedId(
                MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI,
                albumId
            ),
            size = c.getLong(c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)),
            dateAdded = c.getLong(c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED))
        )
    }

    /** 从指定 URI 扫描音频文件 */
    private fun scanFromUri(uri: Uri, tag: String): List<Song> {
        val selection = "${MediaStore.Audio.Media.MIME_TYPE} LIKE ?"
        val args = arrayOf("audio/%")
        return querySongs(uri, selection, args, tag)
    }

    /**
     * 扫描视频文件（「听视频」：只放声音，所以和音频一样进曲库）。
     * 返回的 Song isVideo=true，id 走负数区间（与音频/SAF 都不冲突）。
     */
    private fun scanVideosFromUri(uri: Uri, tag: String): List<Song> {
        val songs = mutableListOf<Song>()
        val proj = arrayOf(
            MediaStore.Video.Media._ID, MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DURATION, MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.SIZE, MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME
        )
        try {
            val cursor = context.contentResolver.query(uri, proj, null, null, null)
            cursor?.use { c ->
                while (c.moveToNext()) {
                    val path = c.getString(3) ?: ""
                    if (path.isBlank()) continue
                    val vid = c.getLong(0)
                    val bucket = c.getString(6)?.takeIf { it.isNotBlank() } ?: "视频"
                    songs.add(
                        Song(
                            id = -1_000_000_000L - vid,
                            title = c.getString(1)?.takeIf { it.isNotBlank() }
                                ?: path.substringAfterLast('/').substringBeforeLast('.'),
                            artist = "视频",
                            album = bucket,
                            duration = c.getLong(2),
                            filePath = path,
                            albumArtUri = null,
                            size = c.getLong(4),
                            dateAdded = c.getLong(5),
                            isVideo = true
                        )
                    )
                }
            }
            LogManager.i(TAG, "$tag: ${songs.size} 个视频")
        } catch (e: Exception) {
            LogManager.e(TAG, "$tag 视频扫描异常: ${e.message}")
        }
        return songs
    }

    /** 按路径前缀扫描音频文件（用于卷名查询失败时的兜底） */
    private fun scanByPathPrefix(volumeName: String, dirPath: String): List<Song> {
        val selection = "${MediaStore.Audio.Media.MIME_TYPE} LIKE ? AND ${MediaStore.Audio.Media.DATA} LIKE ?"
        val args = arrayOf("audio/%", "$dirPath/%")
        return querySongs(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            selection, args,
            "[$volumeName 路径兜底: $dirPath]"
        )
    }

    /** 通用查询执行 */
    private fun querySongs(uri: Uri, selection: String, args: Array<String>, tag: String): List<Song> {
        val songs = mutableListOf<Song>()
        try {
            val cursor = context.contentResolver.query(uri, projection, selection, args, null)
            cursor?.use { c ->
                while (c.moveToNext()) {
                    cursorToSong(c)?.let { songs.add(it) }
                }
            }
            LogManager.i(TAG, "$tag: ${songs.size} 首")
        } catch (e: Exception) {
            LogManager.e(TAG, "$tag 扫描异常: ${e.message}")
        }
        return songs
    }

    /**
     * SAF DocumentsProvider 扫描 USB OTG 卷
     *
     * 构建 external storage documents provider 的 tree URI，
     * 通过 ContentResolver + DocumentsContract 递归遍历目录树。
     * 这是 Android 10+ 上绕过 MediaStore 访问 USB OTG 文件的推荐方式。
     */
    private fun scanViaSafVolume(volumeName: String, dirPath: String): List<Song> {
        val songs = mutableListOf<Song>()
        val idCounter = AtomicLong(-2_000_000L) // 另一段负数 ID 区间
        try {
            // 构建 tree URI: content://com.android.externalstorage.documents/tree/{volumeId}%3A
            val encodedVolume = Uri.encode("$volumeName:")
            val treeUri = Uri.parse("content://com.android.externalstorage.documents/tree/$encodedVolume")
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            LogManager.i(TAG, "[$volumeName SAF] treeUri=$treeUri, docId=$treeDocId")

            // 递归遍历
            traverseSafTree(treeUri, treeDocId, dirPath, volumeName, songs, idCounter, 0)
        } catch (e: Exception) {
            LogManager.e(TAG, "[$volumeName SAF] 异常: ${e.message}")
        }
        LogManager.i(TAG, "[$volumeName SAF] 扫描结果: ${songs.size} 首")
        return songs
    }

    /**
     * 使用用户已授权的 SAF tree URI 扫描（ScannerScreen 中通过 ACTION_OPEN_DOCUMENT_TREE 授权）
     *
     * 与 scanViaSafVolume 不同：此方法直接使用已授权的 tree URI，不自行构造。
     * SAF 的 DocumentsContract 要求使用用户授权过的 URI，自行构造会抛 SecurityException。
     */
    fun scanWithSafUris(safUris: Map<String, Uri>): List<Song> {
        val songs = mutableListOf<Song>()
        val idCounter = AtomicLong(-3_000_000L)
        for ((selectedPath, treeUri) in safUris) {
            try {
                val docId = DocumentsContract.getTreeDocumentId(treeUri)
                val volumeName = docId.substringBefore(":")
                val subpath = docId.substringAfter(":", "")
                // 卷基目录 = selectedPath 去掉末尾的子路径部分
                val volumeBaseDir = if (subpath.isNotEmpty()) {
                    selectedPath.removeSuffix("/$subpath".trimEnd('/')).trimEnd('/')
                } else {
                    selectedPath
                }
                LogManager.i(TAG, "SAF URI 扫描: volume=$volumeName, baseDir=$volumeBaseDir, subpath=$subpath")
                traverseSafTree(treeUri, docId, volumeBaseDir, volumeName, songs, idCounter, 0)
            } catch (e: Exception) {
                LogManager.e(TAG, "SAF URI 扫描异常: ${e.message}")
            }
        }
        return songs
    }

    /** SAF 递归遍历目录树 */
    private fun traverseSafTree(
        parentUri: Uri,
        parentDocId: String,
        dirPath: String,
        volumeName: String,
        songs: MutableList<Song>,
        idCounter: AtomicLong,
        depth: Int
    ) {
        if (depth > 10) return // 限制深度
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(parentUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_SIZE
        )
        try {
            val cursor = context.contentResolver.query(childrenUri, projection, null, null, null)
            cursor?.use { c ->
                while (c.moveToNext()) {
                    val docId = c.getString(0) ?: continue
                    val mimeType = c.getString(1) ?: ""
                    val displayName = c.getString(2) ?: ""
                    val size = c.getLong(3)
                    try {
                        if (DocumentsContract.Document.MIME_TYPE_DIR == mimeType) {
                            traverseSafTree(parentUri, docId, dirPath, volumeName, songs, idCounter, depth + 1)
                        } else if (mimeType.startsWith("audio/") || mimeType.startsWith("video/")) {
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(parentUri, docId)
                            extractSongFromSaf(
                                docUri, docId, displayName, size,
                                dirPath, volumeName, idCounter
                            )?.let { songs.add(it) }
                        }
                    } catch (_: Exception) { }
                }
            }
        } catch (e: Exception) {
            LogManager.d(TAG, "[$volumeName SAF 遍历] 异常: ${e.message}")
        }
    }

    /** 从 SAF 文档提取歌曲元数据 */
    private fun extractSongFromSaf(
        docUri: Uri,
        docId: String,
        displayName: String,
        size: Long,
        dirPath: String,
        volumeName: String,
        idCounter: AtomicLong
    ): Song? {
        try {
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(context, docUri)

                val title = mmr.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_TITLE
                )?.takeIf { it.isNotBlank() } ?: displayName.substringBeforeLast(".")
                val artist = mmr.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_ARTIST
                )?.takeIf { it.isNotBlank() } ?: "未知艺术家"
                val album = mmr.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_ALBUM
                )?.takeIf { it.isNotBlank() } ?: "未知专辑"
                val durationStr = mmr.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_DURATION
                )
                val duration = durationStr?.toLongOrNull() ?: 0L

                // 从 docId 中提取相对路径（格式: volumeName:path/to/file.mp3）
                val volumePrefix = "$volumeName:"
                val relativePath = if (docId.startsWith(volumePrefix)) {
                    docId.substring(volumePrefix.length)
                } else {
                    docId
                }
                val filePath = "$dirPath/$relativePath"

                return Song(
                    id = idCounter.getAndDecrement(),
                    title = title,
                    artist = artist,
                    album = album,
                    duration = duration,
                    filePath = filePath,
                    albumArtUri = null, // 由 AlbumArtFetcher 后续通过内嵌/网络获取
                    size = size,
                    dateAdded = System.currentTimeMillis() / 1000,
                    contentUri = docUri, // SAF content URI 用于播放
                    isVideo = displayName.substringAfterLast('.', "").lowercase() in VIDEO_EXTENSIONS
                )
            } catch (e: Exception) {
                LogManager.d(TAG, "SAF 元数据提取失败: $displayName: ${e.message}")
                return null
            } finally {
                try {
                    mmr.release()
                } catch (_: Exception) { }
            }
        } catch (_: Exception) {
            return null
        }
    }


    suspend fun scanAllMusic(includeVideo: Boolean = true): List<Song> = withContext(Dispatchers.IO) {
        // ==== 主方案：EXTERNAL_CONTENT_URI 一次覆盖所有外部存储（最可靠，业界标准做法）====
        LogManager.i(TAG, "主方案: EXTERNAL_CONTENT_URI 扫描...")
        val primarySongs = scanFromUri(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            "EXTERNAL_CONTENT_URI"
        )
        LogManager.i(TAG, "主方案完成: ${primarySongs.size} 首")

        // ==== 兜底方案：始终再逐卷扫描一次，合并结果去重（覆盖 TF 卡等独立卷，不影响大多数正常用户）====
        LogManager.i(TAG, "兜底: 逐卷扫描...")
        val volumes = mutableSetOf<String>()

        // A: getExternalVolumeNames (API 30+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            volumes.addAll(MediaStore.getExternalVolumeNames(context))
        }

        // B: StorageManager (API 24+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                val sm = context.getSystemService(Context.STORAGE_SERVICE) as StorageManager
                for (sv in sm.storageVolumes) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        sv.mediaStoreVolumeName?.let { volumes.add(it) }
                    }
                }
            } catch (_: Exception) { }
        }

        // C: 硬编码兜底卷名
        if (volumes.isEmpty()) {
            volumes.add(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            volumes.add(MediaStore.VOLUME_EXTERNAL)
        }
        LogManager.i(TAG, "兜底卷列表: ${volumes.joinToString(", " )}")

        // 构建卷名 → 目录路径映射（供卷名查询失败时兜底使用）
        // 同时用目录名作为后备 key，因为 USB OTG 的 mediaStoreVolumeName 可能为 null
        val volumePathMap = mutableMapOf<String, String>()
        val dirNamePathMap = mutableMapOf<String, String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val sm = context.getSystemService(Context.STORAGE_SERVICE) as StorageManager
                for (sv in sm.storageVolumes) {
                    val mediaName = sv.mediaStoreVolumeName
                    val dir = sv.directory?.absolutePath
                    if (dir != null) {
                        // 按 mediaStoreVolumeName 索引
                        if (mediaName != null) {
                            volumePathMap[mediaName] = dir
                        }
                        // 按目录名索引（目录名通常是卷 UUID，如 9696-0317）
                        val dirName = File(dir).name
                        if (dirName.isNotEmpty()) {
                            dirNamePathMap[dirName] = dir
                        }
                        LogManager.d(TAG, "卷路径映射: mediaName=$mediaName, dir=$dir, dirName=$dirName")
                    }
                }
                LogManager.i(TAG, "volumePathMap: $volumePathMap")
                LogManager.i(TAG, "dirNamePathMap: $dirNamePathMap")
            } catch (_: Exception) { }
        }

        val fallbackSongs = mutableListOf<Song>()
        for (volName in volumes) {
            try {
                val lowerName = volName.lowercase()
                val volUri = MediaStore.Audio.Media.getContentUri(lowerName)
                fallbackSongs.addAll(scanFromUri(volUri, "[$lowerName]"))
            } catch (e: Exception) {
                LogManager.e(TAG, "[$volName] 异常: ${e.message}")
                // === 兜底 Step 1: 用卷目录路径过滤 EXTERNAL_CONTENT_URI ===
                val dirPath = volumePathMap[volName] ?: dirNamePathMap[volName]
                if (dirPath != null) {
                    LogManager.i(TAG, "[$volName] 尝试路径兜底: $dirPath")
                    val pathSongs = scanByPathPrefix(volName, dirPath)
                    fallbackSongs.addAll(pathSongs)
                    if (pathSongs.isNotEmpty()) continue
                }
                // === 兜底 Step 2: SAF DocumentsProvider 扫描 ===
                val safVol = volumePathMap[volName] ?: dirNamePathMap[volName]
                if (safVol != null) {
                    LogManager.i(TAG, "[$volName] 尝试 SAF 兜底: $safVol")
                    val safSongs = scanViaSafVolume(volName, safVol)
                    LogManager.i(TAG, "[$volName] SAF 扫描结果: ${safSongs.size} 首")
                    fallbackSongs.addAll(safSongs)
                }
            }
        }
        LogManager.i(TAG, "兜底逐卷扫描完成: ${fallbackSongs.size} 首")

        // ==== 合并去重：按 filePath 去重，主方案优先 ====
        val seen = mutableSetOf<String>()
        val merged = (primarySongs + fallbackSongs).filter { song ->
            seen.add(song.filePath)
        }
        LogManager.i(TAG, "合并去重后: ${merged.size} 首音频")

        // ==== 视频（「听视频」）：只在开了扫描视频时查；扩展名与音频不重叠 ====
        val videos = if (includeVideo) {
            val vids = mutableListOf<Song>()
            vids.addAll(scanVideosFromUri(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "视频主方案"))
            for (volName in volumes) {
                try {
                    vids.addAll(scanVideosFromUri(
                        MediaStore.Video.Media.getContentUri(volName.lowercase()), "视频[$volName]"))
                } catch (_: Exception) { }
            }
            val picked = vids.filter { seen.add(it.filePath) }
            LogManager.i(TAG, "视频: ${picked.size} 个 (includeVideo=true)")
            picked
        } else emptyList()
        merged + videos
    }
}
