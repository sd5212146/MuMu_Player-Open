package com.example.mumuplayer.player

import android.content.Context
import com.example.mumuplayer.data.LogManager
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.RenderersFactory
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory

private const val TAG = "PlayerController"

@UnstableApi
object PlayerController {

    private var player: ExoPlayer? = null

    fun getInstance(context: Context): ExoPlayer {
        if (player == null) {
            LogManager.d(TAG, "创建 ExoPlayer 实例")
            
            // 使用 NextRenderersFactory + EXTENSION_RENDERER_MODE_ON 强制使用 FFmpeg 解码
            val renderersFactory: RenderersFactory = NextRenderersFactory(context).apply {
                setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
                LogManager.d(TAG, "NextRenderersFactory 已配置: EXTENSION_RENDERER_MODE_ON")
            }
            
            // 加大缓冲阈值，减少低性能设备上 BUFFERING↔READY 循环
            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    100_000,  // minBufferMs: 100s（默认 50s）
                    150_000,  // maxBufferMs: 150s（默认 50s）
                    10_000,   // bufferForPlaybackMs: 10s（默认 2.5s）
                    15_000    // bufferForPlaybackAfterRebufferMs: 15s（默认 5s）
                )
                .build()
            LogManager.d(TAG, "LoadControl: minBuffer=100s, maxBuffer=150s, playbackBuffer=10s, rebufferBuffer=15s")
            
            player = ExoPlayer.Builder(context, renderersFactory)
                .setLoadControl(loadControl)
                .setWakeMode(C.WAKE_MODE_NETWORK)
                .setHandleAudioBecomingNoisy(true)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                    true
                )
                .build()
            player!!.setSkipSilenceEnabled(false)
            LogManager.d(TAG, "ExoPlayer 创建完成, rendererCount=${player!!.rendererCount}")
            
            // 打印所有渲染器信息
            for (i in 0 until player!!.rendererCount) {
                val renderer = player!!.getRenderer(i)
                LogManager.d(TAG, "Renderer[$i]: trackType=${renderer.trackType}, name=${renderer.javaClass.simpleName}")
            }
        }
        return player!!
    }

    fun release() {
        player?.release()
        player = null
    }

    /** 检查播放器实例是否已创建（不触发创建） */
    fun hasPlayer(): Boolean = player != null
}
