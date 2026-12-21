package com.example.mumuplayer.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.mumuplayer.R
import com.example.mumuplayer.data.model.PlayerTheme
import com.example.mumuplayer.ui.theme.LocalWalkmanTheme
import com.example.mumuplayer.data.localization.currentAppStrings
import kotlinx.coroutines.delay

/** 开屏加载动画 */
@Composable
fun SplashScreen() {
    val strings = currentAppStrings()
    val infiniteTransition = rememberInfiniteTransition(label = "splash")

    // 音符图标呼吸脉动动画（scale 0.9 ↔ 1.1 循环）
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    // 轻微旋转摆动（-5° ↔ 5°）
    val rotation by infiniteTransition.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rotate"
    )

    // 扫描文字状态（加载中...、加载中..、加载中.）
    val dotsCount by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dots"
    )
    val dotsText = remember(dotsCount) {
        val count = dotsCount.toInt().coerceIn(1, 3)
        ".".repeat(count)
    }

    val walkmanTheme = LocalWalkmanTheme.current
    // 版本号从 PackageManager 取(项目没启用 buildConfig,与 SettingsScreen 一致)
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val appVersion = remember {
        try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "1.0"
        } catch (_: Exception) {
            "1.0"
        }
    }

    // 与 H700/MIYOO 的启动页对齐:蓝色垂直渐变 + LOGO + 标题 + 副标题 + 底部版本号
    // (h700/ui/app.py: render_splash 用 #2196f3→#0d47a1 + logo.png + APP_NAME + 副标题)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(androidx.compose.ui.graphics.Color(0xFF2196F3),
                           androidx.compose.ui.graphics.Color(0xFF0D47A1))
                )
            )
            .drawBehind {
                if (walkmanTheme.isWalkmanTheme) {
                    val size = this.size
                    walkmanTheme.metallicHighlightBrush(size)?.let { brush ->
                        drawRect(brush = brush, size = size)
                    }
                    walkmanTheme.metallicSheenBrush()?.let { brush ->
                        drawRect(brush = brush, size = size)
                    }
                    walkmanTheme.metallicVignetteBrush(size)?.let { brush ->
                        drawRect(brush = brush, size = size)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // LOGO(与掌机用的同一张 mumu.png),轻微呼吸缩放
            Image(
                painter = painterResource(id = R.drawable.mumu),
                contentDescription = null,
                modifier = Modifier
                    .size(96.dp)
                    .scale(pulseScale)
            )

            Spacer(modifier = Modifier.height(20.dp))

            // 应用名称
            Text(
                text = "MuMu Player",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = androidx.compose.ui.graphics.Color.White
            )

            Spacer(modifier = Modifier.height(6.dp))

            // 副标题(掌机是「MuMu 音乐 · Linux 掌机版」)
            Text(
                text = "MuMu 音乐 · Android 版",
                style = MaterialTheme.typography.bodyMedium,
                color = androidx.compose.ui.graphics.Color(0xFFE3F2FD)
            )

            Spacer(modifier = Modifier.height(28.dp))

            // 加载指示器
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                strokeWidth = 2.5.dp,
                color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f)
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 状态文字
            Text(
                text = String.format(strings.loadingPageFmt, dotsText),
                style = MaterialTheme.typography.bodyMedium,
                color = androidx.compose.ui.graphics.Color(0xFFBBDEFB)
            )
        }

        // 底部版本号(与掌机一样放在底边)
        Text(
            text = appVersion,
            style = MaterialTheme.typography.bodySmall,
            color = androidx.compose.ui.graphics.Color(0xFFBBDEFB),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 20.dp)
        )
    }
}
