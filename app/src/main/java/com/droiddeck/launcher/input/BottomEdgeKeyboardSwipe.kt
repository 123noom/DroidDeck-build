package com.droiddeck.launcher.input

import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import kotlin.math.abs

/**
 * 底边「左右滑一下、然后停住约 2 秒」呼出/收起屏幕键盘的手势状态机。
 *
 * 只做识别，不碰视图：每个 [MotionEvent] 交给 [onTouch]，返回值告诉调用方这个事件
 * 是被接管了（[Result.HANDLED]，不要再往下分发给 Linux）还是跟本手势无关
 * （[Result.NONE]，照常处理）。
 *
 * 判定流程（主人 2026-12-01 定的方案 C）：
 * 1. 按下点落在屏幕最底边 [stripPx] 高的条带内、且只有一根手指 → 开始扣留事件；
 *    条带外、多指的按下直接返回 [Result.NONE]，一个事件都不扣，Linux 不会卡顿。
 * 2. 扣留期间出现第二根手指、纵向漂移超过 [verticalTolerancePx]、或从按下算起超过
 *    [maxHoldMs] 仍未滑够 → 判定不是本手势，把扣留的事件按原顺序通过 [replay] 原样交还。
 * 3. 横向位移超过 [slidePx] 视为「确实左右滑了」，此后手指停住 [holdMs] 不动 → 触发 [onTriggered]。
 * 4. 滑够之前、或停住不到 [holdMs] 就抬手 → 判定不是本手势，整段事件原样重放。
 * 5. 触发之后到抬手之间的事件全部吞掉，避免同一次触摸二次触发。
 *
 * 典型接线（在 SessionActivity.dispatchTouchEvent 里）：
 * ```
 * if (swipe.onTouch(ev, height.toFloat()) == HANDLED) return true
 * // ...原有逻辑
 * ```
 * [replay] 应直接交给下游（例如 `super.dispatchTouchEvent(it)`），不要绕回 [onTouch]；
 * 万一接了回来，内部的 `replaying` 标志也会让重放期间全部返回 [Result.NONE]，不会套娃。
 *
 * 事件所有权：内部缓冲一律是 [MotionEvent.obtain] 出来的副本，重放/丢弃/取消时都会
 * [MotionEvent.recycle]。交给 [replay] 的副本在回调返回后立刻被回收，实现方不得保存引用。
 *
 * @param stripPx 底边条带高度（像素）。仅当按下点满足 `y >= edgeBottom - stripPx` 时才可能
 *   进入手势；调用方应按 dp 换算成像素后传入。太小容易误伤人手指的自然下垂，太大会吃掉窗口底边
 *   的点击。
 * @param slidePx 判定「确实左右滑了」所需的最小横向位移（像素）。默认 120。
 * @param holdMs 滑完之后要停住多久（毫秒）才触发，默认 2000（主人的「约 2 秒」）。
 * @param maxHoldMs 从按下算起事件最多被扣留多久（毫秒），默认 `holdMs + 1200`。
 *   必须明显大于 `holdMs`，否则还没等到停住就把缓冲重放了；它同时也是 Linux 收不到事件的上限。
 * @param holdSlopPx 手指「停住」的抖动容差（像素）。位移小于它视为没动，不重置停留计时，
 *   否则真手指的细微抖动会让 2 秒永远等不到。
 * @param verticalTolerancePx 允许的纵向漂移（像素），超过即判定为「向下/纵向拖」并放弃手势，
 *   默认与 [slidePx] 相同。
 * @param replay 判定不是本手势时，按原顺序把扣留的事件交还下游；回调返回后事件即被回收。
 * @param onTriggered 手势成立时回调（在主线程 Handler 上）。调用方在这里 toggle 键盘。
 */
class BottomEdgeKeyboardSwipe(
    private val stripPx: Float = 96f,
    private val slidePx: Float = 120f,
    private val holdMs: Long = 2_000L,
    private val maxHoldMs: Long = holdMs + 1_200L,
    private val holdSlopPx: Float = 12f,
    private val verticalTolerancePx: Float = slidePx,
    private val replay: (MotionEvent) -> Unit,
    private val onTriggered: () -> Unit,
) {
    /** [onTouch] 的处理结果。 */
    enum class Result {
        /** 事件与本手势无关，调用方照常分发。 */
        NONE,

        /** 事件已被本状态机接管（扣留中 / 已原样重放 / 已触发），调用方不要再分发。 */
        HANDLED,
    }

    private enum class State { IDLE, PENDING, SLID, TRIGGERED }

    private val handler = Handler(Looper.getMainLooper())
    private val held = ArrayList<MotionEvent>()
    private var state = State.IDLE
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

    /** 丢弃尚未判定的缓冲（重放/触发都会顺带清空），会话切走或暂停时也可直接调用。 */
    fun cancel() {
        handler.removeCallbacks(hold)
        handler.removeCallbacks(cap)
        drop()
        state = State.IDLE
    }

    /**
     * 喂一个触摸事件。
     *
     * @param event 会话视图收到的原始事件，本方法只读它，内部需要扣留时自己 [MotionEvent.obtain]。
     * @param edgeBottom 触摸区域底边的 y 坐标（通常就是视图高度），用来算底边条带的位置。
     * @return [Result.HANDLED] 表示这个事件已被接管，调用方不应再分发；
     *   [Result.NONE] 表示与本手势无关，调用方照常分发。
     */
    fun onTouch(event: MotionEvent, edgeBottom: Float): Result {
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
                if (event.y < edgeBottom - stripPx) return Result.NONE
                pointerId = event.getPointerId(0)
                downX = event.x
                downY = event.y
                lastX = downX
                lastY = downY
                state = State.PENDING
                keep(event)
                handler.postDelayed(cap, maxHoldMs)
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
                when (state) {
                    State.PENDING -> {
                        // 纵向拖：放弃手势，整段原样还回去
                        if (abs(y - downY) > verticalTolerancePx) {
                            fail()
                            return Result.HANDLED
                        }
                        if (abs(x - downX) > slidePx) {
                            state = State.SLID
                            lastX = x
                            lastY = y
                            handler.postDelayed(hold, holdMs)
                        }
                    }
                    State.SLID -> {
                        if (abs(y - downY) > verticalTolerancePx) {
                            fail()
                            return Result.HANDLED
                        }
                        // 还在动：重新开始计「停住」的时间
                        if (abs(x - lastX) > holdSlopPx || abs(y - lastY) > holdSlopPx) {
                            lastX = x
                            lastY = y
                            handler.removeCallbacks(hold)
                            handler.postDelayed(hold, holdMs)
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
        onTriggered()
    }

    /** 判定不是手势：按原顺序把扣留的事件原样交还下游。 */
    private fun fail() {
        if (state == State.IDLE) return
        handler.removeCallbacks(hold)
        handler.removeCallbacks(cap)
        state = State.IDLE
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
