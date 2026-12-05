package com.droiddeck.launcher.input

import android.view.ViewConfiguration
import kotlin.math.abs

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
            return !drop && abs(dx) <= viewW / 2f && abs(dy) <= viewH / 2f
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
