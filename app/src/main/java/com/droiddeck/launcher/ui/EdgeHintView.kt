package com.droiddeck.launcher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.View
import com.droiddeck.launcher.input.SideEdgeKeyboardSwipe

/**
 * 边缘手势的视觉提示（cn72 加）。
 *
 * 为什么要有它：主人 2026-12-01 反馈「没有反应，我也看不到任何相关的动画，
 * 让我知道我已经划到了」。手势没有任何反馈 = 用户不知道自己在干嘛 = 不可用。
 *
 * 画什么：
 *  - 手指刚落在边缘（还没划够）：贴边一条**半透明的灰白竖条**，提示「我看到了」
 *  - 划够距离、进入等 2 秒阶段：竖条变**亮蓝**，右边浮一个**倒计时圆环**一圈圈缩
 *  - 手指离开/判定失败/触发成功：整层淡出消失
 *
 * 它自己不吃触摸（`isClickable=false` + 不实现 onTouchEvent），所有事件照常往下走。
 */
class EdgeHintView(context: Context) : View(context) {

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(3f)
        strokeCap = Paint.Cap.ROUND
    }
    private val ringBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(3f)
        color = Color.argb(70, 255, 255, 255)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(12f)
        textAlign = Paint.Align.CENTER
    }

    private val handler = Handler(Looper.getMainLooper())
    private var edge = SideEdgeKeyboardSwipe.Edge.NONE
    private var ready = false
    private var armed = false

    /** 等 2 秒阶段的起点（毫秒），用来画倒计时圆环。 */
    private var holdStartAt = 0L
    private var holdMsTotal = 2000L

    /** 圆环每帧重画。只在 armed && ready 时跑，别的时候不耗电。 */
    private val tick = object : Runnable {
        override fun run() {
            invalidate()
            if (armed && ready) handler.postDelayed(this, 33)
        }
    }

    init {
        // 不吃触摸：这一层只是画图
        isClickable = false
        isFocusable = false
        setWillNotDraw(false)
        visibility = GONE
    }

    fun setHoldMsTotal(ms: Long) {
        holdMsTotal = ms.coerceAtLeast(1L)
    }

    /** 由 SideEdgeKeyboardSwipe.onProgress 调用（主线程）。 */
    fun onProgress(e: SideEdgeKeyboardSwipe.Edge, isReady: Boolean, isArmed: Boolean) {
        // 先掐掉上一轮的淡出动画：否则它的 withEndAction 会在下一帧把 alpha 推回 0、
        // visibility 设回 GONE，导致新手势第一阶段的竖条根本不显示。
        animate().cancel()
        handler.removeCallbacks(tick)
        edge = e
        ready = isReady
        armed = isArmed

        if (e == SideEdgeKeyboardSwipe.Edge.NONE || !isArmed) {
            animate().alpha(0f).setDuration(120).withEndAction {
                visibility = GONE
                alpha = 1f
            }.start()
            return
        }

        if (isReady) holdStartAt = System.currentTimeMillis()
        visibility = VISIBLE
        alpha = 1f
        invalidate()
        if (isReady) handler.post(tick)
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (edge == SideEdgeKeyboardSwipe.Edge.NONE) return

        val barW = dp(if (ready) 7f else 5f)
        val barH = height * 0.42f
        val barTop = (height - barH) / 2f

        // 竖条：划够了是亮蓝，还没划够是半透明白
        barPaint.color = if (ready) Color.parseColor("#5BA7FF") else Color.argb(120, 255, 255, 255)
        val left = if (edge == SideEdgeKeyboardSwipe.Edge.LEFT) 0f else width - barW
        canvas.drawRoundRect(
            RectF(left, barTop, left + barW, barTop + barH),
            barW / 2f, barW / 2f, barPaint,
        )

        // 倒计时圆环：只在「划够了、正在等 2 秒」时画
        if (!ready) return
        val elapsed = (System.currentTimeMillis() - holdStartAt).coerceAtLeast(0L)
        val pct = (elapsed.toFloat() / holdMsTotal).coerceIn(0f, 1f)

        val r = dp(17f)
        val cx = if (edge == SideEdgeKeyboardSwipe.Edge.LEFT) dp(34f) else width - dp(34f)
        val cy = height / 2f
        canvas.drawCircle(cx, cy, r, ringBgPaint)
        ringPaint.color = Color.parseColor("#5BA7FF")
        canvas.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), -90f, 360f * pct, false, ringPaint)

        // 中间写还剩几秒（向上取整，让人感觉「快好了」）
        val remainMs = (holdMsTotal - elapsed).coerceAtLeast(0L)
        val label = if (remainMs > 0L) "${(remainMs + 999L) / 1000L}" else "松"
        textPaint.color = Color.WHITE
        val fm = textPaint.fontMetrics
        canvas.drawText(label, cx, cy - (fm.ascent + fm.descent) / 2f, textPaint)
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
}
