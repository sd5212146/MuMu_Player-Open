package com.example.mumuplayer.player

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.RemoteViews
import com.example.mumuplayer.MainActivity
import com.example.mumuplayer.R
import com.example.mumuplayer.data.model.PlayMode
import com.example.mumuplayer.data.repository.FavoritesManager
import com.example.mumuplayer.data.repository.PlayerStateManager
import com.example.mumuplayer.ui.screens.components.formatDuration

/**
 * 小插件通用更新逻辑
 */
object WidgetUpdater {

    private const val ACTION_PLAY_PAUSE = "com.example.mumuplayer.action.PLAY_PAUSE"
    private const val ACTION_SKIP_NEXT = "com.example.mumuplayer.action.SKIP_NEXT"
    private const val ACTION_SKIP_PREV = "com.example.mumuplayer.action.SKIP_PREV"
    private const val ACTION_TOGGLE_FAVORITE = "com.example.mumuplayer.action.TOGGLE_FAVORITE"
    private const val ACTION_TOGGLE_PLAY_MODE = "com.example.mumuplayer.action.TOGGLE_PLAY_MODE"
    private const val ACTION_CLOSE_APP = "com.example.mumuplayer.action.CLOSE_APP"

    /** 更新指定 provider 的所有小插件实例（单个失败不影响其他实例） */
    fun updateAll(context: Context, providerClass: Class<*>) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, providerClass))
        for (id in ids) {
            try {
                updateWidget(context, manager, id, providerClass)
            } catch (e: Exception) {
                android.util.Log.e("WidgetUpdater", "updateWidget failed for $id", e)
            }
        }
    }

    private fun updateWidget(context: Context, manager: AppWidgetManager, appWidgetId: Int, providerClass: Class<*>) {
        // 判断是哪种尺寸：通过 providerClass 判断
        val isFullWidget = providerClass == MusicWidgetFullProvider::class.java
        val isFlexWidget = providerClass == MusicWidgetFlexProvider::class.java
        val isFlex2Widget = providerClass == MusicWidgetFlex2Provider::class.java
        val isFlexFamily = isFlexWidget || isFlex2Widget
        val layoutResId = when {
            isFullWidget -> R.layout.widget_full
            isFlexWidget -> R.layout.widget_flex
            isFlex2Widget -> R.layout.widget_flex2
            else -> R.layout.widget_compact
        }
        val remoteViews = RemoteViews(context.packageName, layoutResId)

        val stateManager = PlayerStateManager(context)

        // 填充歌曲信息
        val title = stateManager.getWidgetTitle()
        val artist = stateManager.getWidgetArtist()
        val isPlaying = stateManager.isWidgetPlaying()
        val songId = stateManager.getWidgetSongId()
        val lyrics = stateManager.getWidgetLyrics()

        remoteViews.setTextViewText(R.id.widget_title, title.ifEmpty { "未在播放" })
        remoteViews.setTextViewText(R.id.widget_artist, artist)

        // 播放/暂停图标（外屏小组件用自绘居中图标，系统 ic_media_play 自带左内边距会偏心）
        remoteViews.setImageViewResource(
            R.id.widget_btn_play,
            when {
                isFlexFamily && isPlaying -> R.drawable.ic_widget_pause
                isFlexFamily -> R.drawable.ic_widget_play
                isPlaying -> android.R.drawable.ic_media_pause
                else -> android.R.drawable.ic_media_play
            }
        )

        // 收藏图标（锁屏风小组件无收藏按钮，跳过）
        if (!isFlex2Widget) {
            val isFav = if (songId >= 0) FavoritesManager(context).isFavorite(songId) else false
            remoteViews.setImageViewResource(
                R.id.widget_btn_fav,
                if (isFav) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline
            )
        }

        // 外屏小组件：播放模式图标（白系 tint 下直接用彩色图标会发脏，用单色版本）
        if (isFlexWidget) {
            try {
                val mode = stateManager.getPlayMode()
                remoteViews.setImageViewResource(
                    R.id.widget_btn_mode,
                    when (mode) {
                        PlayMode.SHUFFLE -> R.drawable.ic_play_mode_shuffle
                        PlayMode.REPEAT_ONE -> R.drawable.ic_play_mode_repeat_one
                        PlayMode.REPEAT_FOLDER -> R.drawable.ic_play_mode_repeat
                        PlayMode.NORMAL -> R.drawable.ic_play_mode_order
                    }
                )
            } catch (_: Exception) {}
        }

        // 完整型/外屏型：设置歌词、进度条和计数器
        if (isFullWidget || isFlexFamily) {
            // 完整型：单行歌词直接替换
            if (isFullWidget) {
                remoteViews.setTextViewText(R.id.widget_lyrics, lyrics)
            }

            // 外屏小组件：当前句走 ViewFlipper 交叉淡入，换行不再硬切
            // （widget_flex 与 widget_flex2 同时存在时各用一份状态，互不干扰）
            if (isFlexFamily) {
                try {
                    applyLyricsFlip(
                        remoteViews,
                        R.id.widget_lyrics_flipper,
                        intArrayOf(R.id.widget_lyrics_a, R.id.widget_lyrics_b),
                        lyrics,
                        stateManager,
                        if (isFlexWidget) PlayerStateManager.WIDGET_LYRICS_CURRENT
                        else PlayerStateManager.WIDGET_LYRICS_LOCK
                    )
                } catch (_: Exception) {}
            }

            // 外屏小组件：时间行显示当前位置/总时长，歌词行显示当前句+下一句
            // 防御：若宿主未加载新布局（缺 ID）不阻断整体更新
            if (isFlexFamily) {
                try {
                    remoteViews.setTextViewText(R.id.widget_position, formatDuration(stateManager.getWidgetPosition()))
                    remoteViews.setTextViewText(R.id.widget_duration, formatDuration(stateManager.getWidgetDuration()))
                } catch (_: Exception) {}
            }

            // 双行歌词仅控件 A（widget_flex）：第二行显示下一句，同样走交叉淡入
            if (isFlexWidget) {
                try {
                    applyLyricsFlip(
                        remoteViews,
                        R.id.widget_lyrics_next_flipper,
                        intArrayOf(R.id.widget_lyrics_next_a, R.id.widget_lyrics_next_b),
                        stateManager.getWidgetLyricsNext(),
                        stateManager,
                        PlayerStateManager.WIDGET_LYRICS_NEXT
                    )
                } catch (_: Exception) {}
            }

            // 锁屏风小组件：顶栏时钟 + 电量（锁屏控件同款）
            if (isFlex2Widget) {
                try {
                    remoteViews.setTextViewText(
                        R.id.widget_clock,
                        java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
                    )
                    val bi = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                    val level = bi?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
                    val scale = bi?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1) ?: -1
                    if (level >= 0 && scale > 0) {
                        remoteViews.setTextViewText(R.id.widget_battery, "${level * 100 / scale}%")
                    }
                } catch (_: Exception) {}
            }

            // 进度条
            val position = stateManager.getWidgetPosition()
            val duration = stateManager.getWidgetDuration()
            if (duration > 0) {
                val progress = ((position * 1000) / duration).toInt().coerceIn(0, 1000)
                remoteViews.setViewVisibility(R.id.widget_progress, android.view.View.VISIBLE)
                remoteViews.setProgressBar(R.id.widget_progress, 1000, progress, false)
            } else {
                remoteViews.setViewVisibility(R.id.widget_progress, android.view.View.INVISIBLE)
            }

            // 计数器：显示当前歌曲序号/总曲数（与播放页一致）
            val currentIndex = stateManager.getWidgetCurrentIndex()
            val playlistSize = stateManager.getWidgetPlaylistSize()
            if (playlistSize > 0) {
                remoteViews.setTextViewText(R.id.widget_counter, "${currentIndex + 1}/$playlistSize")
            } else {
                remoteViews.setTextViewText(R.id.widget_counter, "")
            }

            // 尝试加载封面（圆角矩形）
            try {
                val artworkPath = stateManager.getWidgetArtworkUri()
                val artFile = artworkPath?.let { java.io.File(it) }
                val bitmap = if (artFile != null && artFile.exists()) {
                    android.graphics.BitmapFactory.decodeFile(artworkPath)
                } else null
                when {
                    bitmap == null -> {
                        remoteViews.setImageViewResource(R.id.widget_album_art, R.drawable.disk)
                        if (isFlex2Widget) remoteViews.setImageViewResource(R.id.widget_cover, R.drawable.disk)
                    }
                    isFlex2Widget -> {
                        // 锁屏风：背景半透明铺满 + 中央原图圆角（锁屏控件同款层次）
                        // 一次更新携带两张位图，分别降采样，总大小控制在 binder 事务上限内，
                        // 否则 updateAppWidget 抛 TransactionTooLarge 被吞，整个小组件不刷新
                        if (artworkPath != null) {
                            decodeScaledBitmap(artworkPath, 320)?.let { bg ->
                                remoteViews.setImageViewBitmap(
                                    R.id.widget_album_art,
                                    getRoundedBitmap(bg, minOf(bg.width, bg.height) * 0.06f, alpha = 0.6f)
                                )
                            }
                            decodeScaledBitmap(artworkPath, 384)?.let { cover ->
                                remoteViews.setImageViewBitmap(
                                    R.id.widget_cover,
                                    getRoundedBitmap(cover, minOf(cover.width, cover.height) * 0.08f)
                                )
                            }
                        }
                    }
                    else -> {
                        // 外屏封面铺满背景：圆角按 bitmap 尺寸比例裁切；完整型固定 24px
                        val radius = if (isFlexWidget) minOf(bitmap.width, bitmap.height) * 0.06f else 24f
                        remoteViews.setImageViewBitmap(R.id.widget_album_art, getRoundedBitmap(bitmap, radius))
                    }
                }
            } catch (_: Exception) {
                remoteViews.setImageViewResource(R.id.widget_album_art, R.drawable.disk)
                if (isFlex2Widget) remoteViews.setImageViewResource(R.id.widget_cover, R.drawable.disk)
            }
        }

        // 控制按钮点击 → 发送 Intent 到 MusicService
        remoteViews.setOnClickPendingIntent(R.id.widget_btn_prev, buildServicePI(context, 100, ACTION_SKIP_PREV))
        remoteViews.setOnClickPendingIntent(R.id.widget_btn_play, buildServicePI(context, 101, ACTION_PLAY_PAUSE))
        remoteViews.setOnClickPendingIntent(R.id.widget_btn_next, buildServicePI(context, 102, ACTION_SKIP_NEXT))
        remoteViews.setOnClickPendingIntent(R.id.widget_btn_fav, buildServicePI(context, 103, ACTION_TOGGLE_FAVORITE))
        if (isFlexWidget) {
            remoteViews.setOnClickPendingIntent(R.id.widget_btn_mode, buildServicePI(context, 105, ACTION_TOGGLE_PLAY_MODE))
        }

        // 关闭按钮：停止服务 + 结束 Activity（外屏小组件无关闭按钮，跳过）
        if (!isFlexFamily) {
            val closeIntent = Intent(context, MusicService::class.java).apply {
                action = ACTION_CLOSE_APP
            }
            val closePI = PendingIntent.getService(
                context, 104, closeIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            remoteViews.setOnClickPendingIntent(R.id.widget_btn_close, closePI)
        }

        // 点击小插件空白区域 → 打开 MainActivity
        // Flex Window 小组件：用 launchDisplayId=1（三星约定外屏 display id）让 Activity 在外屏启动
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val launchPI = if (isFlexFamily) {
            try {
                val options = android.app.ActivityOptions.makeBasic().apply { launchDisplayId = 1 }.toBundle()
                PendingIntent.getActivity(
                    context, 0, launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    options
                )
            } catch (_: Exception) {
                PendingIntent.getActivity(
                    context, 0, launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            }
        } else {
            PendingIntent.getActivity(
                context, 0, launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        remoteViews.setOnClickPendingIntent(R.id.widget_root, launchPI)

        manager.updateAppWidget(appWidgetId, remoteViews)
    }

    /**
     * 外屏小组件歌词换行：把新句写进当前隐藏的子 TextView，
     * 再用 setDisplayedChild 切换触发布局里的 in/out 动画（交叉淡入），避免整句文字硬切。
     * 文本未变化时只回写两个子视图（不切换），保证宿主重建后仍显示正确内容且不重播动画。
     */
    private fun applyLyricsFlip(
        remoteViews: RemoteViews,
        flipperId: Int,
        childIds: IntArray,
        text: String,
        stateManager: PlayerStateManager,
        key: String
    ) {
        val shown = stateManager.getWidgetLyricsShown(key)
        if (text == shown) {
            remoteViews.setTextViewText(childIds[0], text)
            remoteViews.setTextViewText(childIds[1], text)
            return
        }
        val current = if (stateManager.getWidgetLyricsFlip(key) == 0) 0 else 1
        val target = 1 - current
        remoteViews.setTextViewText(childIds[target], text)
        remoteViews.setTextViewText(childIds[current], shown)
        remoteViews.setInt(flipperId, "setDisplayedChild", target)
        stateManager.saveWidgetLyricsFlip(key, target)
        stateManager.saveWidgetLyricsShown(key, text)
    }

    private fun buildServicePI(context: Context, requestCode: Int, action: String): PendingIntent {
        val intent = Intent(context, MusicService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            context, requestCode, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    /** 按最大边降采样解码（用于锁屏风小组件双位图，控制单次更新体积） */
    private fun decodeScaledBitmap(path: String, maxSide: Int): android.graphics.Bitmap? {
        return try {
            val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(path, opts)
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
            opts.inSampleSize = 1
            while (opts.outWidth / opts.inSampleSize > maxSide || opts.outHeight / opts.inSampleSize > maxSide) {
                opts.inSampleSize *= 2
            }
            opts.inJustDecodeBounds = false
            android.graphics.BitmapFactory.decodeFile(path, opts)
        } catch (_: Exception) { null }
    }

    /** 将 Bitmap 裁剪为圆角正方形（可选整体透明度，用于锁屏风半透明背景封面） */
    private fun getRoundedBitmap(bitmap: android.graphics.Bitmap, radius: Float, alpha: Float = 1f): android.graphics.Bitmap {
        val size = minOf(bitmap.width, bitmap.height)
        val x = (bitmap.width - size) / 2
        val y = (bitmap.height - size) / 2
        val squared = android.graphics.Bitmap.createBitmap(bitmap, x, y, size, size)
        val output = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(output)
        val paint = android.graphics.Paint().apply {
            isAntiAlias = true
            this.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt()
        }
        val rect = android.graphics.RectF(0f, 0f, size.toFloat(), size.toFloat())
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(squared, 0f, 0f, paint)
        squared.recycle()
        return output
    }
}

/** 紧凑型小插件（4x1） */
class MusicWidgetCompactProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            WidgetUpdater.updateAll(context, MusicWidgetCompactProvider::class.java)
        }
    }

    companion object {
        fun updateAllWidgets(context: Context) {
            WidgetUpdater.updateAll(context, MusicWidgetCompactProvider::class.java)
        }
    }
}

/** 完整型小插件（4x2） */
class MusicWidgetFullProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            WidgetUpdater.updateAll(context, MusicWidgetFullProvider::class.java)
        }
    }

    companion object {
        fun updateAllWidgets(context: Context) {
            WidgetUpdater.updateAll(context, MusicWidgetFullProvider::class.java)
        }
    }
}

/** Flex Window 外屏小插件（Galaxy Z Flip5，widgetCategory=keyguard + samsung display=sub_screen） */
class MusicWidgetFlexProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            WidgetUpdater.updateAll(context, MusicWidgetFlexProvider::class.java)
        }
    }

    companion object {
        fun updateAllWidgets(context: Context) {
            WidgetUpdater.updateAll(context, MusicWidgetFlexProvider::class.java)
        }
    }
}

/** Flex Window 外屏小插件 2：锁屏控件风格（复刻 LockScreenControlActivity 布局） */
class MusicWidgetFlex2Provider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            WidgetUpdater.updateAll(context, MusicWidgetFlex2Provider::class.java)
        }
    }

    companion object {
        fun updateAllWidgets(context: Context) {
            WidgetUpdater.updateAll(context, MusicWidgetFlex2Provider::class.java)
        }
    }
}
