package com.droiddeck.launcher.input

import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import kotlin.math.abs
import kotlin.math.max

/**
 * 屏幕**左/右边缘往屏幕内侧划够一段距离**，呼出/收起 PC 键盘的手势状态机。
 *
 * 为什么是侧边（2026-12-01 主人纠正）：
 * 「呼出方式在确定方案的时候就已经说过，是左右两边出来，像 apk 自带的侧边工具箱一样呼出方式」。
 * 之前那版 `BottomEdgeKeyboardSwipe` 做的是「底边左右滑」，是废弃方案，已删除。
 *
 * 为什么不直接改那版：那版整个类名、KDoc、参数名（`verticalTolerancePx`/`edgeBottom`）
 * 全部绑定「底边」语义，改参数会得到一个「既像底边又像侧边」的缝合体，后来人必然误读。
 *
 * cn75 改动（主人原话「2 秒太久了，呼出过程容易失败」）：
 * **取消「划到位后还要停住 2 秒」** —— 划够 [slidePx] 立刻触发，抬手前手指怎么抖都不影响。
 *
 * 判定流程：
 * 1. 按下点落在屏幕**左边缘**或**右边缘** [stripPx] 宽的条带内、且只有一根手指 → 开始扣留事件。
 *    条带外、多指的按下直接返回 [Result.NONE]，一个事件都不扣，Linux 侧不会卡顿。
 * 2. 扣留期间出现第二根手指、**纵向主导**的位移超过 [verticalFloorPx]
 *    （且大于横向位移的 1.6 倍）或超过绝对上限 [crossTolerancePx]、
 *    或从按下算起超过 [maxHoldMs] 仍未滑够 → 判定不是本手势，扣留的事件按原顺序原样交还（[replay]）。
 *    纵向主导要**尽早**判失败：手指在贴边位置往下滚列表时，事件扣得越久越涩。
 * 3. 往屏幕**内侧**的位移超过 [slidePx] → **立即触发**，不需要停住。
 *    方向是带符号的：左边缘要求 x 变大，右边缘要求 x 变小，反向划（划出屏幕）不算。
 * 4. 还没滑够就抬手 → 整段事件原样重放。
 * 5. 触发之后到抬手之间的事件全部吞掉，避免同一次触摸二次触发。
 *
 * 典型接线（SessionActivity.dispatchTouchEvent 里）：
 * ```
 * if (swipe.onTouch(ev, sessionRoot.width.toFloat()) == HANDLED) return true
 * ```
 * [replay] 应直接交给下游（`super.dispatchTouchEvent(it)`），不要绕回 [onTouch]；
 * 万一接了回来，内部的 `replaying` 标志也会让重放期间全部返回 [Result.NONE]，不会套娃。
 *
 * **必须配合手势排除区**：安卓手势导航机型的「从左/右边缘内划」就是系统返回手势，
 * 不给 `systemGestureExclusionRects` 加左右两条，事件根本到不了 App。
 * 见 SessionActivity 里 sessionRoot 的排除区设置（cn75 起只排除中带，上下各 15% 留给系统返回）。
 *
 * 事件所有权：内部缓冲一律是 [MotionEvent.obtain] 出来的副本，重放/丢弃/取消时都会
 * [MotionEvent.recycle]。交给 [replay] 的副本在回调返回后立刻被回收，实现方不得保存引用。
 *
 * @param stripPx 左/右边缘条带宽度（像素）。仅当按下点满足 `x <= stripPx`（左）
 *   或 `x >= viewWidth - stripPx`（右）时才可能进入手势。调用方按 dp 换算成像素传入。
 * @param slidePx 判定「确实往内划了」所需的最小位移（像素）。划够就**立即**触发。
 * @param maxHoldMs 从按下算起事件最多被扣留多久（毫秒），默认 800。
 *   它同时是「Linux 收不到事件」的上限，必须明显小于人类感知的卡顿阈值。
 * @param crossTolerancePx 纵向位移的**绝对上限**（像素）：超过它一定判失败。
 * @param verticalFloorPx 判「纵向主导」的下限（像素）：纵向位移超过它、
 *   且大于横向位移的 [VERTICAL_DOMINANCE] 倍，才认定用户是在顺边滚动而不是往内划。
 * @param replay 判定不是本手势时，按原顺序把扣留的事件交还下游；回调返回后事件即被回收。
 * @param onTriggered 手势成立时回调（在主线程 Handler 上）。调用方在这里 toggle 键盘。
 * @param onProgress 进度回调（cn72 加，cn75 改签名）：让界面能显示「划到哪了」。
 *   主人 2026-12-01 反馈「看不到任何动画，不知道划到没划到」—— 没有反馈等于不可用。
 *   @param edge 当前是从哪条边起手的；[Edge.NONE] 表示手势已结束，界面该收起提示。
 *   @param progress 往内划的进度 0~1（= 往内位移 / [slidePx]），跟着手指变亮。
 *   @param armed 是否还扣着事件（false 表示这一轮已结束）。
 */
class SideEdgeKeyboardSwipe(
    private val stripPx: Float = 72f,
    private val slidePx: Float = 120f,
    private val maxHoldMs: Long = 800L,
    private val crossTolerancePx: Float = 96f,
    private val verticalFloorPx: Float = 96f,
    private val replay: (MotionEvent) -> Unit,
    private val onTriggered: () -> Unit,
    private val onProgress: (Edge, progress: Float, armed: Boolean) -> Unit = { _, _, _ -> },
) {
    /** [onTouch] 的处理结果。 */
    enum class Result {
        /** 事件与本手势无关，调用方照常分发。 */
        NONE,

        /** 事件已被本状态机接管（扣留中 / 已原样重放 / 已触发），调用方不要再分发。 */
        HANDLED,
    }

    private enum class State { IDLE, PENDING, TRIGGERED }

    /** 起手边。cn72 起对界面可见（进度提示要用）。方向判定必须带符号，否则「往屏幕外划」也会算数。 */
    enum class Edge { NONE, LEFT, RIGHT }

    private val handler = Handler(Looper.getMainLooper())
    private val held = ArrayList<MotionEvent>()
    private var state = State.IDLE
    private var edge = Edge.NONE
    private var replaying = false
    private var pointerId = -1
    private var downX = 0f
    private var downY = 0f

    /** 兜底：扣留太久还没判定，按「不是手势」处理，别让 Linux 一直收不到事件。 */
    private val cap = Runnable {
        if (state == State.PENDING) fail()
    }

    /**
     * 丢弃尚未判定的缓冲（重放/触发都会顺带清空）。
     *
     * **务必在会话切后台/停止时调用**（SessionActivity.departureCleanup 里），
     * 否则手里正扣着事件时缓冲会一直留着，下次进来重放出一个「幽灵手势」。
     */
    fun cancel() {
        handler.removeCallbacks(cap)
        drop()
        val hadEdge = edge != Edge.NONE
        state = State.IDLE
        edge = Edge.NONE
        if (hadEdge) onProgress(Edge.NONE, 0f, false)
    }

    /**
     * 喂一个触摸事件。
     *
     * @param event 会话视图收到的原始事件，本方法只读它，内部需要扣留时自己 [MotionEvent.obtain]。
     * @param viewWidth 触摸区域宽度（通常就是视图宽度），用来算左右边缘条带的位置。
     * @return [Result.HANDLED] 表示这个事件已被接管，调用方不应再分发；
     *   [Result.NONE] 表示与本手势无关，调用方照常分发。
     */
    fun onTouch(event: MotionEvent, viewWidth: Float): Result {
        if (replaying) return Result.NONE

        if (state == State.TRIGGERED) {
            when (event.actionMasked) {
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> cancel()
                else -> Unit
            }
            return Result.HANDLED
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (state != State.IDLE) fail() else cancel()
                if (event.pointerCount != 1) return Result.NONE
                // 落在哪条边？两条都不在就与本手势无关
                val atLeft = event.x <= stripPx
                val atRight = event.x >= viewWidth - stripPx
                if (!atLeft && !atRight) return Result.NONE
                edge = if (atLeft) Edge.LEFT else Edge.RIGHT
                pointerId = event.getPointerId(0)
                downX = event.x
                downY = event.y
                state = State.PENDING
                keep(event)
                handler.postDelayed(cap, maxHoldMs)
                onProgress(edge, 0f, true)   // 刚按下，进度 0
                return Result.HANDLED
            }

            MotionEvent.ACTION_MOVE -> {
                if (state == State.IDLE) return Result.NONE
                if (event.pointerCount != 1 || event.getPointerId(0) != pointerId) {
                    keep(event)
                    fail()
                    return Result.HANDLED
                }
                keep(event)
                val x = event.x
                val y = event.y
                val dx = x - downX
                val dy = y - downY
                // 带符号的「往内」位移：左边缘 x 变大算往内，右边缘 x 变小算往内
                val inward = if (edge == Edge.LEFT) dx else -dx
                // 先判成功：只要往内划够了就是成功，纵向偏多少都不算失败。
                // （cn75 修正：原来先判失败后判成功，导致 dx=50dp/dy=70dp 这种「明明划够了」
                //  的手势被纵向绝对上限判死 —— 正是主人抱怨的「容易失败」。纵向滚动时 dx 极小，
                //  inward 到不了 slidePx，所以先判成功不会吃掉滚动。）
                if (inward >= slidePx) {
                    fire()
                    return Result.HANDLED
                }
                // 再判失败：没划够的情况下，纵向主导（顺着边滚列表之类）= 用户其实想滚动，
                // 早失败早重放，别把事件扣着让列表发涩。
                // 用「与横向位移成正比」的门槛，手指往内划得越深，允许的纵向抖动越大；
                // 再加一条绝对上限兜住「几乎没动就一直往下滑」的情况。
                val verticalDominant = abs(dy) > max(verticalFloorPx, VERTICAL_DOMINANCE * abs(dx))
                if (verticalDominant || abs(dy) > crossTolerancePx) {
                    fail()
                    return Result.HANDLED
                }
                onProgress(edge, (inward / slidePx).coerceIn(0f, 1f), true)
                return Result.HANDLED
            }

            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP -> {
                if (state == State.IDLE) return Result.NONE
                keep(event)
                fail()
                return Result.HANDLED
            }

            MotionEvent.ACTION_UP -> {
                if (state == State.IDLE) return Result.NONE
                keep(event)
                // 还没划够 slidePx 就抬手：不算手势，整段原样重放（当普通滑动）
                fail()
                return Result.HANDLED
            }

            MotionEvent.ACTION_CANCEL -> {
                if (state == State.IDLE) return Result.NONE
                // 上游已取消，重放会凭空造出一个新手势，直接丢弃
                cancel()
                return Result.HANDLED
            }
        }
        return Result.NONE
    }

    /** 手势成立：丢掉扣留的事件（它们就是这段手势本身），再回调。 */
    private fun fire() {
        if (state != State.PENDING) return
        handler.removeCallbacks(cap)
        state = State.TRIGGERED
        drop()
        onProgress(Edge.NONE, 0f, false)
        onTriggered()
    }

    /** 判定不是手势：按原顺序把扣留的事件原样交还下游。 */
    private fun fail() {
        if (state == State.IDLE) return
        handler.removeCallbacks(cap)
        val wasEdge = edge
        state = State.IDLE
        edge = Edge.NONE
        if (wasEdge != Edge.NONE) onProgress(Edge.NONE, 0f, false)
        val events = held.toList()
        held.clear()
        if (events.isEmpty()) return
        replaying = true
        try {
            events.forEach { e ->
                try {
                    replay(e)
                } finally {
                    e.recycle()
                }
            }
        } finally {
            replaying = false
        }
    }

    private fun keep(event: MotionEvent) {
        held.add(MotionEvent.obtain(event))
    }

    private fun drop() {
        held.forEach { it.recycle() }
        held.clear()
    }

    private companion object {
        /** 纵向位移超过横向位移的这个倍数才算「纵向主导」。 */
        const val VERTICAL_DOMINANCE = 1.6f
    }
}
