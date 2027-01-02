package com.example.mumuplayer

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.example.mumuplayer.data.LogManager

class MuMuPlayerApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        LogManager.init(this)
        LogManager.i("Startup_Timing", "\u250c\u2500\u2500 Application.onCreate START, timeFromBoot=" + android.os.SystemClock.elapsedRealtime())
        val t0 = System.currentTimeMillis()
        createNotificationChannel()
        val elapsed = System.currentTimeMillis() - t0
        LogManager.i("Startup_Timing", "\u2514\u2500\u2500 Application.onCreate END, \u8017\u65f6=${elapsed}ms")
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "音乐播放",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "音乐播放控制通知"
            setShowBadge(false)
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "music_playback"
    }
}
