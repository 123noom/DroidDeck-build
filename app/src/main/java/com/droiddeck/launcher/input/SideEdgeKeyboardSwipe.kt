package com.droiddeck.launcher.input

import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import kotlin.math.abs

/**
 * 屏幕**左/右边缘往屏幕内侧划、然后停住约 2 秒**，呼出/收起 PC 键盘的手势状态机。
 *
 * 为什么是侧边（2026-12-01 主人纠正）：
 * 「呼出方式在确定方案的时候就已经说过，是左右两边出来，像 apk 自带的侧边工具箱一样呼出方式」。
 * 之前那版 `BottomEdgeKeyboardSwipe` 做的是「底边左右滑」，是废弃方案，已删除。
 *
 * 为什么不直接改那版：那版整个类名、KDoc、参数名（`verticalTolerancePx`/`edgeBottom`）
 * 全部绑定「底边」语义，改参数会得到一个「既像底边又像侧边」的缝合体，后来人必然误读。
 * 状态机有效逻辑只有 130 行，重新写一份更干净。
 *
 * 判定流程：
 * 1. 按下点落在屏幕**左边缘**或**右边缘** [stripPx] 宽的条带内、且只有一根手指 → 开始扣留事件。
 *    条带外、多指的按下直接返回 [Result.NONE]，一个事件都不扣，Linux 侧不会卡顿。
 * 2. 扣留期间出现第二根手指、**垂直于滑动方向**的漂移超过 [crossTolerancePx]、
 *    或从按下算起超过 [maxHoldMs] 仍未滑够 → 判定不是本手势，扣留的事件按原顺序原样交还。
 * 3. 往屏幕**内侧**的位移超过 [slidePx] 视为「确实往内划了」，此后手指停住 [holdMs] 不动 → 触发。
 *    方向是带符号的：左边缘要求 x 变大，右边缘要求 x 变小，反向划（划出屏幕）不算。
 * 4. 滑够之前、或停住不到 [holdMs] 就抬手 → 整段事件原样重放。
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
 * 见 SessionActivity 里 sessionRoot 的排除区设置。
 *
 * 事件所有权：内部缓冲一律是 [MotionEvent.obtain] 出来的副本，重放/丢弃/取消时都会
 * [MotionEvent.recycle]。交给 [replay] 的副本在回调返回后立刻被回收，实现方不得保存引用。
 *
 * @param stripPx 左/右边缘条带宽度（像素）。仅当按下点满足 `x <= stripPx`（左）
 *   或 `x >= viewWidth - stripPx`（右）时才可能进入手势。调用方按 dp 换算成像素传入。
 *   建议 20~28dp：太宽会吃掉窗口边缘起手的拖动，太窄手指按不中。
 * @param slidePx 判定「确实往内划了」所需的最小位移（像素）。建议 24~32dp。
 * @param holdMs 滑完之后要停住多久（毫秒）才触发，默认 2000（主人 2026-12-01 选「停 2 秒，最不容易误触」）。
 * @param maxHoldMs 从按下算起事件最多被扣留多久（毫秒），默认 `holdMs + 1200`。
 *   必须明显大于 `holdMs`，否则还没等到停住就把缓冲重放了；它同时也是 Linux 收不到事件的上限。
 * @param holdSlopPx 手指「停住」的抖动容差（像素）。位移小于它视为没动，不重置停留计时。
 * @param crossTolerancePx 允许的**垂直于滑动方向**的漂移（像素）。侧边手势里这个方向是纵向，
 *   手指在同一位置停 2 秒必然有纵向抖动，所以不能像底边版本那样取 `= slidePx`（太小会永远判失败）。
 * @param replay 判定不是本手势时，按原顺序把扣留的事件交还下游；回调返回后事件即被回收。
 * @param onTriggered 手势成立时回调（在主线程 Handler 上）。调用方在这里 toggle 键盘。
 */
class SideEdgeKeyboardSwipe(
    private val stripPx: Float = 72f,
    private val slidePx: Float = 120f,
    private val holdMs: Long = 2_000L,
    private val maxHoldMs: Long = holdMs + 1_200L,
    private val holdSlopPx: Float = 12f,
    private val crossTolerancePx: Float = 96f,
    private val replay: (MotionEvent) -> Unit,
    private val onTriggered: () -> Unit,
    /**
     * 进度回调（cn72 加）：让界面能显示「划到了 / 还差多少 / 正在等 2 秒」。
     * 主人 2026-12-01 反馈「看不到任何动画，不知道划到没划到」—— 没有反馈等于不可用。
     *
     * @param edge 当前是从哪条边起手的；[Edge.NONE] 表示手势已结束，界面该收起提示。
     * @param ready 是否已经划够距离（true = 现在开始等 2 秒，松手会作废）。
     * @param armed 是否还扣着事件（false 表示这一轮已结束）。
     */
    private val onProgress: (Edge, ready: Boolean, armed: Boolean) -> Unit = { _, _, _ -> },
) {
    /** [onTouch] 的处理结果。 */
    enum class Result {
        /** 事件与本手势无关，调用方照常分发。 */
        NONE,

        /** 事件已被本状态机接管（扣留中 / 已原样重放 / 已触发），调用方不要再分发。 */
        HANDLED,
    }

    private enum class State { IDLE, PENDING, SLID, TRIGGERED }

    /** 这次按下是从哪条边开始的。方向判定必须带符号，否则「往屏幕外划」也会算数。 */
    /** 起手边。cn72 起对界面可见（进度提示要用）。 */
    enum class Edge { NONE, LEFT, RIGHT }

    private val handler = Handler(Looper.getMainLooper())
    private val held = ArrayList<MotionEvent>()
    private var state = State.IDLE
    private var edge = Edge.NONE
    private var replaying = false
    private var pointerId = -1
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f

    /** 手指停住足够久：成立。 */
    private val hold = Runnable {
        if (state == State.SLID) fire()
    }

    /** 兜底：扣留太久还没判定，按「不是手势」处理，别让 Linux 一直收不到事件。 */
    private val cap = Runnable {
        if (state == State.PENDING || state == State.SLID) fail()
    }

    /**
     * 丢弃尚未判定的缓冲（重放/触发都会顺带清空）。
     *
     * **务必在会话切后台/停止时调用**（SessionActivity.departureCleanup 里），
     * 否则手里正扣着事件时缓冲会一直留着，下次进来重放出一个「幽灵手势」。
     */
    fun cancel() {
        handler.removeCallbacks(hold)
        handler.removeCallbacks(cap)
        drop()
        val hadEdge = edge != Edge.NONE
        state = State.IDLE
        edge = Edge.NONE
        if (hadEdge) onProgress(Edge.NONE, false, false)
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
                lastX = downX
                lastY = downY
                state = State.PENDING
                keep(event)
                handler.postDelayed(cap, maxHoldMs)
                onProgress(edge, false, true)   // 划到了，但距离还不够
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
                // 带符号的「往内」位移：左边缘 x 变大算往内，右边缘 x 变小算往内
                val inward = if (edge == Edge.LEFT) x - downX else downX - x
                when (state) {
                    State.PENDING -> {
                        // 纵向漂太远：判定为「顺着边滚列表」之类，放弃手势，整段原样还回去
                        if (abs(y - downY) > crossTolerancePx) {
                            fail()
                            return Result.HANDLED
                        }
                        if (inward > slidePx) {
                            state = State.SLID
                            lastX = x
                            lastY = y
                            handler.postDelayed(hold, holdMs)
                            onProgress(edge, true, true)   // 距离够了，开始等 2 秒
                        }
                    }
                    State.SLID -> {
                        if (abs(y - downY) > crossTolerancePx) {
                            fail()
                            return Result.HANDLED
                        }
                        // 还在动：重新开始计「停住」的时间
                        if (abs(x - lastX) > holdSlopPx || abs(y - lastY) > holdSlopPx) {
                            lastX = x
                            lastY = y
                            handler.removeCallbacks(hold)
                            handler.postDelayed(hold, holdMs)
                            onProgress(edge, true, true)   // 又动了，2 秒重新数
                        }
                    }
                    else -> Unit
                }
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
                // 没停够 holdMs 就抬手：不算，整段原样重放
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
        if (state != State.SLID) return
        handler.removeCallbacks(hold)
        handler.removeCallbacks(cap)
        state = State.TRIGGERED
        drop()
        onProgress(Edge.NONE, false, false)
        onTriggered()
    }

    /** 判定不是手势：按原顺序把扣留的事件原样交还下游。 */
    private fun fail() {
        if (state == State.IDLE) return
        handler.removeCallbacks(hold)
        handler.removeCallbacks(cap)
        val wasEdge = edge
        state = State.IDLE
        edge = Edge.NONE
        if (wasEdge != Edge.NONE) onProgress(Edge.NONE, false, false)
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
}
