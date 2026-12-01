package com.droiddeck.launcher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import com.droiddeck.launcher.input.SideEdgeKeyboardSwipe

/**
 * 边缘手势的视觉提示（cn72 加，cn75 改成进度条）。
 *
 * 为什么要有它：主人 2026-12-01 反馈「没有反应，我也看不到任何相关的动画，
 * 让我知道我已经划到了」。手势没有任何反馈 = 用户不知道自己在干嘛 = 不可用。
 *
 * cn75：取消「停 2 秒」后不再需要倒计时圆环和秒数，改成**进度条**：
 *  - 手指刚落在边缘：贴边一条半透明的灰白竖条，进度 0
 *  - 往内划的过程中：竖条按 [onProgress] 的 progress(0~1) 由下往上填，颜色由灰白渐变到亮蓝
 *  - 划够 [SideEdgeKeyboardSwipe] 的 slidePx 就直接触发；手指离开/判定失败/触发成功：整层淡出
 *
 * 它自己不吃触摸（`isClickable=false` + 不实现 onTouchEvent），所有事件照常往下走。
 */
class EdgeHintView(context: Context) : View(context) {

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(50, 255, 255, 255)
    }

    private var edge = SideEdgeKeyboardSwipe.Edge.NONE
    private var progress = 0f

    init {
        // 不吃触摸：这一层只是画图
        isClickable = false
        isFocusable = false
        setWillNotDraw(false)
        visibility = GONE
    }

    /** 由 SideEdgeKeyboardSwipe.onProgress 调用（主线程）。 */
    fun onProgress(e: SideEdgeKeyboardSwipe.Edge, p: Float, isArmed: Boolean) {
        // 先掐掉上一轮的淡出动画：否则它的 withEndAction 会在下一帧把 alpha 推回 0、
        // visibility 设回 GONE，导致新手势第一阶段的竖条根本不显示。
        animate().cancel()
        edge = e
        progress = p.coerceIn(0f, 1f)

        if (e == SideEdgeKeyboardSwipe.Edge.NONE || !isArmed) {
            animate().alpha(0f).setDuration(120).withEndAction {
                visibility = GONE
                alpha = 1f
            }.start()
            return
        }

        visibility = VISIBLE
        alpha = 1f
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (edge == SideEdgeKeyboardSwipe.Edge.NONE) return

        val barW = dp(if (progress >= 1f) 7f else 5f)
        val barH = height * 0.42f
        val barTop = (height - barH) / 2f
        val left = if (edge == SideEdgeKeyboardSwipe.Edge.LEFT) 0f else width - barW
        val rect = RectF(left, barTop, left + barW, barTop + barH)

        // 底轨：一直画，让人知道「这里可以划」
        canvas.drawRoundRect(rect, barW / 2f, barW / 2f, trackPaint)

        // 进度：由下往上填，颜色随 progress 从灰白渐变到亮蓝
        val filledH = barH * progress
        if (filledH <= 0f) return
        barPaint.color = blendArgb(
            Color.argb(140, 255, 255, 255),
            Color.parseColor("#5BA7FF"),
            progress,
        )
        canvas.drawRoundRect(
            RectF(left, barTop + barH - filledH, left + barW, barTop + barH),
            barW / 2f, barW / 2f, barPaint,
        )
    }

    private fun blendArgb(from: Int, to: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        fun mix(a: Int, b: Int) = (a + (b - a) * f).toInt()
        return Color.argb(
            mix(Color.alpha(from), Color.alpha(to)),
            mix(Color.red(from), Color.red(to)),
            mix(Color.green(from), Color.green(to)),
            mix(Color.blue(from), Color.blue(to)),
        )
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
}
