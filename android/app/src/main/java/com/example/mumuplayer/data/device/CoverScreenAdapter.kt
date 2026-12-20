package com.example.mumuplayer.data.device

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Resources
import android.graphics.Point
import android.os.Build
import android.util.Log
import android.view.WindowManager

/**
 * 折叠屏外屏（Cover Screen）适配。
 *
 * Galaxy Z Flip5 外屏（Flex Window）为 748×720 异形屏：
 * 主区域近似矩形，右下角为摄像头缺口（无触摸响应）。
 * 系统向应用提供的仍是完整矩形窗口，且不保证通过 DisplayCutout 上报缺口，
 * 因此需要 App 侧按分辨率识别设备并自行避让安全区。
 *
 * 识别策略：窗口像素尺寸等于 748×720（或旋转后 720×748）即判定为 Z Flip5 外屏，
 * 不要求厂商型号匹配，便于其他同尺寸异形外屏复用。
 */
object CoverScreenAdapter {

    private const val TAG = "CoverScreenAdapter"

    /** Z Flip5 外屏逻辑分辨率（宽×高） */
    const val FLIP5_WIDTH = 748
    const val FLIP5_HEIGHT = 720

    /**
     * 外屏安全区。
     *
     * 死区为右下摄像头缺口，第一版按官方 Flex Window 示意图估算：
     * 右侧约 40% 宽、底部约 25% 高不可触摸。
     * 外屏 density 报告不确定（可能沿用主屏），这里统一用窗口比例而非固定 dp，
     * 精确数值待真机开启调试网格后按截图校准。
     */
    object Insets {
        /** 顶部留白（dp）：外屏无状态栏，statusBarsPadding() 返回 0，内容会贴边，固定补一段 */
        const val topPadDp: Float = 14f

        /** 右侧避让占窗口宽度比例：仅底部导航栏使用（真机逐次微调：45% → 46.5% → 47.8%，累计右移 ~21px 避开黑色缺口） */
        const val endAvoidFraction: Float = 0.521f

        /** 底部避让占窗口高度比例 */
        const val bottomAvoidFraction: Float = 0.25f
    }

    /** 调试网格开关（长按"屏幕比例"页分辨率框切换），用于真机校准安全区数值 */
    private const val PREFS = "cover_screen_debug"
    private const val KEY_DEBUG_GRID = "debug_grid"

    /** 当前窗口是否为 Flip5 外屏（748×720） */
    fun isFlipCoverScreen(context: Context): Boolean {
        val (w, h) = currentWindowSizePx(context)
        val hit = (w == FLIP5_WIDTH && h == FLIP5_HEIGHT) || (w == FLIP5_HEIGHT && h == FLIP5_WIDTH)
        if (hit) {
            Log.i(TAG, "检测到 Z Flip5 外屏: ${w}x${h}, device=${Build.MODEL}")
        }
        return hit
    }

    /** 读取当前窗口像素尺寸（优先 WindowMetrics，兼容旧 API） */
    fun currentWindowSizePx(context: Context): Pair<Int, Int> {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            @Suppress("DEPRECATION")
            val d = wm.defaultDisplay
            val size = Point().also { d?.getRealSize(it) }
            size.x to size.y
        }
    }

    /** 调试网格是否开启 */
    fun isDebugGridEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_DEBUG_GRID, false)

    /** 切换调试网格，返回切换后的状态 */
    fun toggleDebugGrid(context: Context): Boolean {
        val enabled = !isDebugGridEnabled(context)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_DEBUG_GRID, enabled).apply()
        Log.i(TAG, "调试网格: $enabled")
        return enabled
    }

    /** 从任意 Context 向外找 Activity（Composable 里拿到的可能是包装过的 Context） */
    fun findActivity(context: Context): Activity? {
        var ctx = context
        while (ctx is ContextWrapper) {
            if (ctx is Activity) return ctx
            ctx = ctx.baseContext
        }
        return null
    }

    /** dp → px（基于当前 Resources，外屏与内屏 density 不同时自动取对应值） */
    fun dpToPx(dp: Float): Float = dp * Resources.getSystem().displayMetrics.density
}
