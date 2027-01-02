package com.example.mumuplayer.data.model

import com.example.mumuplayer.data.LogManager

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.File

/** 判断路径是否为内部共享存储根目录 */
private fun isInternalStorageRoot(path: String): Boolean {
    if (path == "/storage/emulated/0") return true
    if (path == "/sdcard") return true
    try {
        if (path == Environment.getExternalStorageDirectory().absolutePath.trimEnd('/')) return true
    } catch (_: Exception) { }
    return false
}

data class Song(
    val id: Long,
    val title: String,
    val artist: String = "",
    val album: String = "",
    val duration: Long = 0L,
    val filePath: String = "",
    val albumArtUri: Uri? = null,
    val size: Long = 0L,
    val dateAdded: Long = 0L,
    val contentUri: Uri? = null,  // SAF content:// URI（U盘歌曲播放用）
    val isVideo: Boolean = false  // 视频文件（「听视频」）：只放声音，不联网取歌词/封面
) {
    /** 从文件路径提取父文件夹名。存储卷根目录的名称由 LibraryViewModel.groupByFolder 覆盖。 */
    val folderName: String
        get() {
            val parent = File(filePath).parentFile ?: return "ROOT"
            val path = parent.absolutePath.trimEnd('/')
            if (isInternalStorageRoot(path)) return "内部存储"
            if (parent.parentFile?.name == "storage" && !path.startsWith("/storage/emulated/"))
                return "SD卡"
            return parent.name
        }

    /** 从文件路径提取父文件夹路径 */
    val folderPath: String
        get() {
            val parent = File(filePath).parentFile
            return parent?.absolutePath ?: ""
        }

    companion object {
        /** 串行化内嵌封面提取操作，防止多线程并发分配大内存导致 OOM */
        val embeddedPictureLock = Any()

        /** 专辑封面 URI 解析结果缓存，避免进入 library tab 时大量并发解析阻塞 UI */
        private val resolvedArtUriCache = java.util.concurrent.ConcurrentHashMap<String, android.net.Uri>()

        /** 获取缓存的专辑封面 URI */
        internal fun getCachedArtUri(filePath: String): android.net.Uri? = resolvedArtUriCache[filePath]

        /** 缓存专辑封面 URI */
        internal fun cacheArtUri(filePath: String, uri: android.net.Uri) {
            resolvedArtUriCache[filePath] = uri
        }

        /** 清除 URI 解析缓存 */
        fun clearResolvedArtUriCache() = resolvedArtUriCache.clear()
    }
}

/** 解析专辑封面 URI。优先级：侧边 .jpg > 内嵌封面 > MediaStore */
@Suppress("DEPRECATION")
fun Song.resolveAlbumArtUri(context: Context): Uri? {
    // 视频不解析专辑封面（没有内嵌图，解析还会拖慢列表）
    if (isVideo) return null
    // 0. 检查内存缓存（避免进入 library tab 时大量并发解析）
    if (filePath.isNotEmpty()) {
        Song.getCachedArtUri(filePath)?.let { return it }
    }

    if (filePath.isNotEmpty()) {
        // 1. 侧边 .jpg（最快，已有则直接返回）
        val sidecarFile = File(filePath + ".jpg")
        if (sidecarFile.exists()) {
            // 异常大的侧边文件（如旧版本写入的 50M+ 内嵌封面），删除并跳过
            if (sidecarFile.length() > 3 * 1024 * 1024) {
                LogManager.w("AlbumArt", "侧边文件过大(${sidecarFile.length() / 1024 / 1024}MB)，删除: ${sidecarFile.name}")
                sidecarFile.delete()
            } else {
                // 侧边文件存在但不可读（EACCES），检查内部缓存是否已有
                // 若无则由后续步骤（内嵌封面/网络下载）填充缓存
                val cacheFile = java.io.File(
                    context.cacheDir,
                    "album_art/${java.io.File(filePath).name}.jpg"
                )
                if (cacheFile.exists()) {
                    LogManager.i("AlbumArt", "内部缓存命中: ${cacheFile.absolutePath}")
                    return Uri.fromFile(cacheFile)
                }
            }
        }

        // 2. 内嵌封面（ID3 标签），提取后写入侧边文件供下次快速命中
        synchronized(Song.embeddedPictureLock) {
            // 双重检查：进入锁后再看缓存是否已被其他线程写入
            val lockCacheFile = java.io.File(
                context.cacheDir,
                "album_art/${java.io.File(filePath).name}.jpg"
            )
            if (lockCacheFile.exists()) {
                LogManager.i("AlbumArt", "内部缓存命中(并发去重): ${lockCacheFile.absolutePath}")
                return Uri.fromFile(lockCacheFile)
            }
            LogManager.i("AlbumArt", "synchronized 进入 embeddedPicture: $filePath")
            val mmr = MediaMetadataRetriever()
            try {
                // 优先使用 MediaStore URI（负数为 U盘歌曲，跳过 MediaStore）
                if (id >= 0) {
                    try {
                        val mediaStoreUri = ContentUris.withAppendedId(
                            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id
                        )
                        mmr.setDataSource(context, mediaStoreUri)
                    } catch (_: Exception) {
                        // 降级：直接路径（旧设备或特殊权限时可用）
                        mmr.setDataSource(filePath)
                    }
                } else if (contentUri != null) {
                    // U盘歌曲：直接用 contentUri 提取内嵌封面
                    try {
                        mmr.setDataSource(context, contentUri)
                    } catch (_: Exception) {
                        // 再降级到文件路径
                        mmr.setDataSource(filePath)
                    }
                } else {
                    mmr.setDataSource(filePath)
                }
                val bytes = mmr.embeddedPicture
                if (bytes != null) {
                    LogManager.i("AlbumArt", "内嵌封面提取成功: ${bytes.size / 1024}KB, file=$filePath")
                    // 优先写入内部缓存（Android 10+ Scoped Storage 下 file:// URI 可靠）
                    var cacheOk = false
                    try {
                        val cacheFile = java.io.File(
                            context.cacheDir,
                            "album_art/${java.io.File(filePath).name}.jpg"
                        )
                        cacheFile.parentFile?.mkdirs()
                        cacheFile.outputStream().use { it.write(bytes) }
                        LogManager.i("AlbumArt", "内部缓存写入成功: ${cacheFile.absolutePath}")
                        cacheOk = true
                        return Uri.fromFile(cacheFile)
                    } catch (e: Exception) {
                        LogManager.w("AlbumArt", "内部缓存写入失败(${e.message})")
                    }
                    // 同时尝试写入侧边文件（供 PC 导出用，但不依赖其读取）
                    if (!cacheOk) {
                        try {
                            sidecarFile.outputStream().use { it.write(bytes) }
                            LogManager.i("AlbumArt", "侧边文件写入成功(仅备份): ${sidecarFile.absolutePath}")
                        } catch (_: Exception) { }
                    } else {
                        // 缓存写入成功，侧边写入为异步备份，不阻塞返回
                        try {
                            sidecarFile.outputStream().use { it.write(bytes) }
                        } catch (_: Exception) { }
                    }
                } else {
                    LogManager.i("AlbumArt", "内嵌封面为空: file=$filePath")
                }
            } catch (_: Throwable) {
                LogManager.w("AlbumArt", "内嵌封面提取异常(OOM/Error)，已兜住: $filePath")
                System.gc()
            } finally {
                mmr.release()
            }
        }
    }

    // 3. MediaStore Albums 表直接查询封面路径（跨版本最可靠，不受 Scoped Storage 影响）
    try {
        val albumProjection = arrayOf(MediaStore.Audio.Albums.ALBUM_ART)
        val albumCursor = context.contentResolver.query(
            MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI,
            albumProjection,
            "${MediaStore.Audio.Albums._ID}=?",
            arrayOf(getAlbumIdFromSong(context, id).toString()),
            null
        )
        albumCursor?.use { cursor ->
            if (cursor.moveToFirst()) {
                val artPath = cursor.getString(cursor.getColumnIndexOrThrow(MediaStore.Audio.Albums.ALBUM_ART))
                if (artPath != null) {
                    val fileUri = Uri.parse("file://$artPath")
                    if (File(artPath).exists()) return fileUri
                }
            }
        }
    } catch (_: Exception) { }

    // 4. 备用：直接用 Song.albumArtUri（已缓存的 MediaStore album URI）
    val mediaUri = albumArtUri
    if (mediaUri != null) {
        try {
            context.contentResolver.openInputStream(mediaUri)?.use { return mediaUri }
        } catch (_: Exception) { }
    }

    // 5. 回退：检查内部缓存（AlbumArtWriter 在侧边文件写入失败时的回退路径）
    if (filePath.isNotEmpty()) {
        try {
            val cacheFile = java.io.File(
                context.cacheDir,
                "album_art/${java.io.File(filePath).name}.jpg"
            )
            if (cacheFile.exists()) {
                LogManager.i("AlbumArt", "内部缓存命中: ${cacheFile.absolutePath}")
                return Uri.fromFile(cacheFile)
            }
        } catch (_: Exception) { }
    }

    return null
}

/** 从 MediaStore 查询歌曲对应的 ALBUM_ID */
private fun getAlbumIdFromSong(context: Context, songId: Long): Long {
    try {
        val projection = arrayOf(MediaStore.Audio.Media.ALBUM_ID)
        val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, songId)
        val cursor = context.contentResolver.query(uri, projection, null, null, null)
        cursor?.use {
            if (it.moveToFirst()) {
                return it.getLong(it.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID))
            }
        }
    } catch (_: Exception) { }
    return 0L
}

data class FolderGroup(
    val folderName: String,
    val folderPath: String,
    val songs: List<Song>
)