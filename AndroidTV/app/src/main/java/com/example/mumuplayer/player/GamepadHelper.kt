package com.example.mumuplayer.player

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import com.example.mumuplayer.data.LogManager

/**
 * 游戏手柄 + 线控耳机操作辅助类。
 *
 * 手柄按键方案与 H700 系列统一（见 h700/ui/app.py `_handle`）：
 *   L1 / R1       → 切换页面（音乐库 / 播放 / 设置 循环）
 *   L2 / R2       → 上一首 / 下一首（需连按两次确认，窗口 1 秒，防误触）
 *   START         → 暂停/播放
 *   SELECT        → 全屏切换（进入全屏播放 / 退出全屏）
 *   X             → 音乐库：切换排序；其他页面：红心收藏
 *   Y             → 音乐库：进入搜索；其他页面：切换播放模式
 *   MENU          → 全屏：切换歌词层；其他页面：切换播放模式；长按 0.9 秒：退出程序
 *   L1 + R1 同按  → 暂停/播放
 * 方向键 / A / B 属于页面内操作，由 MainActivity 的全局分发统一处理。
 *
 * 线控耳机:
 *   单击 → 暂停/播放
 *   双击 → 下一首
 *   三击 → 上一首
 */
object GamepadHelper {

    private const val TAG = "GamepadHelper"
    /** L2/R2 双击确认窗口（对齐 H700 TRIG_DBL_WINDOW = 1.0s） */
    private const val TRIG_DOUBLE_WINDOW = 1000L
    /** 长按 MENU 退出阈值（对齐 H700 hold_ms = 900） */
    private const val MENU_HOLD_MS = 900L

    private var lastL2Press = 0L
    private var lastR2Press = 0L
    private var isL1Down = false
    private var isR1Down = false
    private var menuDownAt = 0L

    // 线控耳机连击检测
    private var headsetClickCount = 0
    private val headsetHandler = Handler(Looper.getMainLooper())
    private val headsetClickRunnable = Runnable {
        when (headsetClickCount) {
            1 -> headsetOnPlayPause?.invoke()
            2 -> headsetOnNext?.invoke()
        }
        headsetClickCount = 0
    }
    private var headsetOnPlayPause: (() -> Unit)? = null
    private var headsetOnNext: (() -> Unit)? = null
    private var headsetOnPrevious: (() -> Unit)? = null

    /** 全局手柄按键回调（由界面层按当前页面状态提供具体行为） */
    class Callbacks(
        val onPlayPause: () -> Unit,
        val onPrevious: () -> Unit,
        val onNext: () -> Unit,
        val onPagePrev: () -> Unit,
        val onPageNext: () -> Unit,
        val onToggleFullScreen: () -> Unit,
        val onX: () -> Unit,
        val onY: () -> Unit,
        val onMenu: () -> Unit,
        val onMenuHold: () -> Unit,
        val l2Hint: String,
        val r2Hint: String,
        val toast: (String) -> Unit
    )

    /**
     * 处理全局手柄按键（L1/R1/L2/R2/START/SELECT/X/Y/MENU）。
     * 不认识的键返回 false，交回调用方。
     */
    fun handleGlobalKey(event: KeyEvent, cb: Callbacks): Boolean {
        return when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_L1 -> handleShoulder(event, left = true, cb)
            KeyEvent.KEYCODE_BUTTON_R1 -> handleShoulder(event, left = false, cb)
            KeyEvent.KEYCODE_BUTTON_L2 -> handleTrigger(event, left = true, cb)
            KeyEvent.KEYCODE_BUTTON_R2 -> handleTrigger(event, left = false, cb)
            KeyEvent.KEYCODE_BUTTON_START -> {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    LogManager.d(TAG, "START → 暂停/播放")
                    cb.onPlayPause()
                }
                true
            }
            KeyEvent.KEYCODE_BUTTON_SELECT -> {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    LogManager.d(TAG, "SELECT → 全屏切换")
                    cb.onToggleFullScreen()
                }
                true
            }
            KeyEvent.KEYCODE_BUTTON_X -> {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) cb.onX()
                true
            }
            KeyEvent.KEYCODE_BUTTON_Y -> {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) cb.onY()
                true
            }
            KeyEvent.KEYCODE_BUTTON_MODE, KeyEvent.KEYCODE_MENU -> handleMenu(event, cb)
            else -> false
        }
    }

    /** L1/R1：单击切页；另一侧已按住时 = L1+R1 同按 = 暂停/播放（对齐 H700） */
    private fun handleShoulder(event: KeyEvent, left: Boolean, cb: Callbacks): Boolean {
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount > 0) return true   // 按住产生的重复 DOWN 忽略
                val otherDown = if (left) isR1Down else isL1Down
                if (left) isL1Down = true else isR1Down = true
                if (otherDown) {
                    LogManager.d(TAG, "L1+R1 同按 → 暂停/播放")
                    cb.onPlayPause()
                } else if (left) {
                    LogManager.d(TAG, "L1 → 上一页")
                    cb.onPagePrev()
                } else {
                    LogManager.d(TAG, "R1 → 下一页")
                    cb.onPageNext()
                }
                return true
            }
            KeyEvent.ACTION_UP -> {
                if (left) isL1Down = false else isR1Down = false
                return true
            }
        }
        return false
    }

    /** L2/R2：首次按下只提示，1 秒内再按一次才切歌（对齐 H700 的“扳机双击切歌”） */
    private fun handleTrigger(event: KeyEvent, left: Boolean, cb: Callbacks): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            val now = SystemClock.uptimeMillis()
            val last = if (left) lastL2Press else lastR2Press
            if (last != 0L && now - last <= TRIG_DOUBLE_WINDOW) {
                if (left) lastL2Press = 0L else lastR2Press = 0L
                if (left) {
                    LogManager.d(TAG, "双击 L2 → 上一首")
                    cb.onPrevious()
                } else {
                    LogManager.d(TAG, "双击 R2 → 下一首")
                    cb.onNext()
                }
            } else {
                if (left) lastL2Press = now else lastR2Press = now
                LogManager.d(TAG, if (left) "L2 单击 → 提示再按一次切上一首" else "R2 单击 → 提示再按一次切下一首")
                cb.toast(if (left) cb.l2Hint else cb.r2Hint)
            }
        }
        return true
    }

    /** MENU：按下 = 切换播放模式 / 全屏歌词层；按住 0.9 秒以上松手 = 退出程序（对齐 H700） */
    private fun handleMenu(event: KeyEvent, cb: Callbacks): Boolean {
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) {
                    menuDownAt = SystemClock.uptimeMillis()
                    LogManager.d(TAG, "MENU → 播放模式/歌词层")
                    cb.onMenu()
                }
            }
            KeyEvent.ACTION_UP -> {
                val held = menuDownAt != 0L && SystemClock.uptimeMillis() - menuDownAt >= MENU_HOLD_MS
                menuDownAt = 0L
                if (held) {
                    LogManager.d(TAG, "长按 MENU → 退出程序")
                    cb.onMenuHold()
                }
            }
        }
        return true
    }

    /** 处理线控耳机按钮（KEYCODE_HEADSETHOOK / KEYCODE_MEDIA_PLAY_PAUSE）
     *  单击→暂停/播放, 双击→下一首, 三击→上一首 */
    fun handleHeadsetButton(
        event: KeyEvent,
        onPlayPause: () -> Unit,
        onNext: () -> Unit,
        onPrevious: () -> Unit
    ): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return false
        val isHeadsetKey = event.keyCode == KeyEvent.KEYCODE_HEADSETHOOK ||
                           event.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        if (!isHeadsetKey) return false

        headsetOnPlayPause = onPlayPause
        headsetOnNext = onNext
        headsetOnPrevious = onPrevious

        headsetClickCount++
        headsetHandler.removeCallbacks(headsetClickRunnable)

        if (headsetClickCount == 3) {
            // 三击立即响应，不等待延迟
            LogManager.d(TAG, "线控三击 → 上一首")
            headsetClickCount = 0
            onPrevious()
            return true
        }

        // 单击/双击等待 500ms 确认无后续点击
        headsetHandler.postDelayed(headsetClickRunnable, 500)
        return true
    }

    /** 重置状态 */
    fun reset() {
        lastL2Press = 0L
        lastR2Press = 0L
        isL1Down = false
        isR1Down = false
        menuDownAt = 0L
        headsetClickCount = 0
        headsetHandler.removeCallbacks(headsetClickRunnable)
    }
}
