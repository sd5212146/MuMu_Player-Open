package com.example.mumuplayer.ui.screens.components

import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.mumuplayer.R
import com.example.mumuplayer.data.model.Song
import com.example.mumuplayer.data.model.Song.Companion.getCachedArtUri
import com.example.mumuplayer.data.model.Song.Companion.cacheArtUri
import com.example.mumuplayer.data.model.resolveAlbumArtUri
import com.example.mumuplayer.data.localization.currentAppStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongItem(
    song: Song,
    index: Int = 0,
    isPlaying: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = currentAppStrings()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                when {
                    isPlaying -> Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                    isSelected -> Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
                    else -> Modifier
                }
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 排序序号
        Text(
            text = "${index + 1}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.width(24.dp)
        )

        // 专辑封面（异步解析 URI，避免阻塞主线程）
        val context = LocalContext.current
        val artUri = remember { mutableStateOf<Uri?>(null) }
        LaunchedEffect(song.id, song.albumArtUri) {
            // 先检查内存缓存，避免重复解析
            val cached = if (song.filePath.isNotEmpty()) getCachedArtUri(song.filePath) else null
            if (cached != null) {
                artUri.value = cached
            } else {
                // 交错延迟加载：根据序号错开启动时间，避免进入 library 时大量并发
                if (index > 0) {
                    delay((index % 12) * 30L)
                }
                val uri = withContext(Dispatchers.IO) {
                    song.resolveAlbumArtUri(context)
                }
                // 将结果写入内存缓存，下次直接跳过 LaunchedEffect 逻辑
                if (uri != null && song.filePath.isNotEmpty()) {
                    cacheArtUri(song.filePath, uri)
                }
                artUri.value = uri
            }
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            if (artUri.value != null) {
                AsyncImage(
                    model = artUri.value,
                    contentDescription = strings.albumCover,
                    modifier = Modifier.fillMaxWidth(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Icon(
                    painter = painterResource(id = R.drawable.ic_launcher_foreground),
                    contentDescription = null,
                    modifier = Modifier
                        .padding(12.dp)
                        .size(24.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        // 歌曲信息
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (isPlaying)
                    MaterialTheme.colorScheme.primary
                else
                    MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = "${song.artist} · ${song.album}",
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // 时长 + 正在播放标记
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = formatDuration(song.duration),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (isPlaying) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = strings.nowPlaying,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun SongList(
    songs: List<Song>,
    currentSongId: Long? = null,
    onSongClick: (Song, Int) -> Unit,
    onSongLongClick: ((Song) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    LazyColumn(modifier = modifier) {
        itemsIndexed(songs, key = { _, song -> song.id }) { index, song ->
            SongItem(
                index = index,
                song = song,
                isPlaying = song.id == currentSongId,
                onClick = {
                    val index = songs.indexOf(song)
                    if (index >= 0) onSongClick(song, index)
                },
                onLongClick = if (onSongLongClick != null) {
                    { onSongLongClick(song) }
                } else null
            )
        }
    }
}

fun formatDuration(durationMs: Long): String {
    val totalSec = durationMs / 1000
    val min = totalSec / 60
    val sec = totalSec % 60
    return "%d:%02d".format(min, sec)
}

@Composable
fun SongInfoDialog(
    song: Song,
    onDismiss: () -> Unit,
    onDelete: () -> Unit = {}
) {
    val strings = currentAppStrings()
    var showConfirmDelete by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.97f)
                )
                .clickable { }
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(20.dp)
        ) {
                // 标题行
                Text(
                    text = strings.songProperties,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(16.dp))

                // ---- 文件信息 ----
                val fileName = File(song.filePath).name
                val folderPath = File(song.filePath).parentFile?.absolutePath ?: ""

                InfoRow(label = strings.filename, value = fileName)
                Spacer(Modifier.height(8.dp))
                InfoRow(label = strings.storageLocation, value = folderPath)
                Spacer(Modifier.height(16.dp))

                // ---- Tag 信息 ----
                Text(
                    text = strings.tagInfo,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(10.dp))

                InfoRow(label = strings.title, value = song.title.ifEmpty { strings.unknown })
                Spacer(Modifier.height(6.dp))
                InfoRow(label = strings.artist, value = song.artist.ifEmpty { strings.unknown })
                Spacer(Modifier.height(6.dp))
                InfoRow(label = strings.album, value = song.album.ifEmpty { strings.unknown })
                Spacer(Modifier.height(6.dp))
                InfoRow(label = strings.duration, value = formatDuration(song.duration))
                Spacer(Modifier.height(6.dp))
                InfoRow(label = strings.fileSize, value = formatFileSize(song.size))

                Spacer(Modifier.height(20.dp))

                // 操作按钮
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 删除按钮
                    TextButton(onClick = { showConfirmDelete = true }) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = strings.delete,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(strings.delete, color = MaterialTheme.colorScheme.error)
                    }
                    // 关闭按钮
                    TextButton(onClick = onDismiss) {
                        Text(strings.close, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

    // 删除确认弹窗
    if (showConfirmDelete) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showConfirmDelete = false },
            title = { Text(strings.confirmDelete) },
            text = { Text(String.format(strings.deleteConfirmFmt, song.title)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmDelete = false
                        onDelete()
                        onDismiss()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(strings.delete)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDelete = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.3f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.7f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatFileSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        bytes < 1024 * 1024 * 1024 -> "${bytes / (1024 * 1024)} MB"
        else -> "${bytes / (1024 * 1024 * 1024)} GB"
    }
}
