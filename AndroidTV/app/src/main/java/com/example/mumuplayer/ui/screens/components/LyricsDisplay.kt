package com.example.mumuplayer.ui.screens.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mumuplayer.data.model.LyricsResult
import kotlinx.coroutines.delay

@Composable
fun LyricsDisplay(
    lyrics: LyricsResult,
    currentPosition: Long,
    isFullScreen: Boolean = false,
    onRequestOffsetDialog: (() -> Unit)? = null,
    onSearchLyrics: (() -> Unit)? = null,
    accentColor: Color? = null,
    fontScale: Float = 1f,
    horizontalPadding: Dp = 16.dp,
    /** 紧凑模式（Z Flip5 外屏）：字号缩小、当前行置顶以露出下一句歌词 */
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (lyrics.isLoading) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = if (lyrics.source.isNotEmpty())
                        "正在查询: ${lyrics.source}..."
                    else
                        "正在获取歌词...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isFullScreen)
                        androidx.compose.ui.graphics.Color.White.copy(alpha = 0.6f)
                    else
                        MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
        return
    }

    if (lyrics.lines.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .clickable(enabled = lyrics.source.isEmpty()) { onSearchLyrics?.invoke() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (lyrics.source.isEmpty())
                    "暂无歌词\n点击搜索"
                else
                    "未找到歌词\n来源: ${lyrics.source}",
                style = MaterialTheme.typography.bodyMedium,
                color = if (isFullScreen)
                    androidx.compose.ui.graphics.Color.White.copy(alpha = 0.6f)
                else
                    MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    val listState = rememberLazyListState()
    val textColor = if (isFullScreen)
        Color.White
    else
        MaterialTheme.colorScheme.onSurface

    // 当前行（不偏移，由外部传入 adjustedPosition 或直接用 currentPosition）
    // 如果没有任何一行时间 <= currentPosition，返回 -1（不高亮任何行，避免异常 LRC 造成显示卡死）
    val currentIndex = lyrics.lines.indexOfLast { it.time <= currentPosition }

    val density = LocalDensity.current
    val itemHeight = if (compact) 28.dp else 36.dp

    // 将当前行滚动到目标位置：紧凑模式（外屏）当前行置顶以露出下一句，普通模式居中
    LaunchedEffect(currentIndex, compact) {
        if (currentIndex < 0) return@LaunchedEffect  // 没有匹配的行，无需滚动
        if (compact) {
            delay(30) // 等待布局完成
            listState.animateScrollToItem(currentIndex)
        } else if (currentIndex > 0) {
            delay(30) // 等待布局完成
            val viewStart = listState.layoutInfo.viewportStartOffset
            val viewEnd = listState.layoutInfo.viewportEndOffset
            val vh = viewEnd - viewStart
            if (vh > 0) {
                val itemHeightPx = with(density) { itemHeight.toPx() }
                val linesInHalfViewport = ((vh / itemHeightPx).toInt() / 2).coerceAtLeast(1)
                val targetIndex = (currentIndex - linesInHalfViewport).coerceAtLeast(0)
                // 使用平滑滚动动画替代直接跳转
                listState.animateScrollToItem(targetIndex)
            }
        }
    }

    Box(modifier = modifier) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = horizontalPadding, vertical = if (compact) 8.dp else 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            itemsIndexed(
            items = lyrics.lines,
            key = { index, line -> "$index|${line.time}" }
        ) { index, line ->
                val isCurrent = index == currentIndex
                        
                // 为每行动画状态添加平滑过渡（紧凑模式字号更小）
                val targetFontSize = when {
                    isCurrent && compact -> 12f
                    isCurrent && isFullScreen -> 18f
                    isCurrent -> 14f
                    compact -> 9f
                    isFullScreen -> 12f
                    else -> 10f
                }
                val animatedFontSize by animateFloatAsState(
                    targetValue = targetFontSize,
                    animationSpec = tween(durationMillis = 250),
                    label = "lyricsFontSize"
                )
                        
                val targetAlpha = when {
                    isCurrent -> 1f
                    isFullScreen -> 0.75f
                    else -> 0.55f
                }
                val animatedAlpha by animateFloatAsState(
                    targetValue = targetAlpha,
                    animationSpec = tween(durationMillis = 200),
                    label = "lyricsAlpha"
                )
                        
                val textColor = when {
                    isCurrent && isFullScreen && accentColor != null -> accentColor
                    isCurrent && isFullScreen -> Color.White
                    isCurrent -> MaterialTheme.colorScheme.primary
                    isFullScreen -> Color.White
                    else -> textColor
                }
                        
                Text(
                    text = line.text,
                    fontSize = animatedFontSize.sp * fontScale,
                    fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.Light,
                    color = textColor.copy(alpha = animatedAlpha),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = itemHeight)
                        .padding(vertical = 2.dp),
                    textAlign = TextAlign.Center,
                    maxLines = 2
                )
            }
        }

        // 歌词偏移调节按钮（右上角，点击弹出设置弹窗）
        if (onRequestOffsetDialog != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(end = 8.dp, top = 8.dp),
                contentAlignment = Alignment.TopEnd
            ) {
                IconButton(
                    onClick = onRequestOffsetDialog,
                    modifier = Modifier
                        .size(40.dp)
                        .background(
                            if (isFullScreen) Color.Black.copy(alpha = 0.30f)
                            else Color.Transparent,
                            shape = CircleShape
                        )
                ) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = "歌词延迟",
                        tint = if (isFullScreen) Color.White.copy(alpha = 0.7f)
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}
