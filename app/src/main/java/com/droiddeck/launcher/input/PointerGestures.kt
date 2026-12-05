package com.droiddeck.launcher.input

import android.view.ViewConfiguration
import kotlin.math.abs

/** 单次相对位移上限（单位：物理像素）；真手指单帧远达不到此量级。 */
private const val MAX_POINTER_DELTA_PX = 80f

class PointerGestures {
    class PointerDeltaAnchor {
        private var dropNext = false

        @Synchronized
        fun reanchor() {
            dropNext = true
        }

        @Synchronized
        fun accept(dx: Float, dy: Float, viewW: Int, viewH: Int): Boolean {
            if (!dx.isFinite() || !dy.isFinite() || viewW <= 0 || viewH <= 0) return false
            val drop = dropNext
            dropNext = false
            return !drop && abs(dx) <= MAX_POINTER_DELTA_PX && abs(dy) <= MAX_POINTER_DELTA_PX
        }
    }

    interface Listener {
        fun onMove(x: Float, y: Float)
        fun onMoveBy(dx: Float, dy: Float) {}
        fun onButton(button: Int, pressed: Boolean, x: Float, y: Float)
        fun onWheel(steps: Int)
        fun onLongPress()
        fun onScroll(dx: Float, dy: Float) {}
        fun onScrollEnd() {}
        fun onZoom(steps: Int) {}
        fun onThreeFingerTap(): Boolean = false
    }

    companion object {
        const val BTN_LEFT = 0x110
        const val BTN_RIGHT = 0x111
        const val BTN_MIDDLE = 0x112

        fun slop(context: android.content.Context) = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    }
}
