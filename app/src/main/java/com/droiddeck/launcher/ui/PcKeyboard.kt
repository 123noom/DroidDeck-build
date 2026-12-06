package com.droiddeck.launcher.ui

import com.droiddeck.launcher.R
import com.droiddeck.launcher.input.PC_KEY_ROWS_ANSI_LEFT
import com.droiddeck.launcher.input.PC_KEY_ROWS_ANSI_LEFT_START
import com.droiddeck.launcher.input.PC_KEY_ROWS_ANSI_RIGHT
import com.droiddeck.launcher.input.PC_KEY_ROWS_ANSI_RIGHT_START
import com.droiddeck.launcher.input.PC_MODIFIERS
import com.droiddeck.launcher.input.PC_SYMBOL_KEYS
import com.droiddeck.launcher.input.PcKey
import com.droiddeck.launcher.input.PcSymbol
import com.droiddeck.launcher.input.TouchTiming
import androidx.compose.ui.res.stringResource
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.withTimeoutOrNull

private const val MOD_OFF = 0
private const val MOD_ONCE = 1
private const val MOD_LOCKED = 2

/** code -1 = 特殊键（不发按键，只触发 App 动作，如切中英文） */
private const val KEY_SPECIAL = -1
private const val KEY_SPACE = 57
private const val KEY_PAGE_SYMBOL = 200
private const val KEY_PAGE_DIGIT = 201
private const val KEY_PAGE_ALPHA = 202
private const val SPACE_LONG_PRESS_MS = 500L

// cn100：滚轮步进从 135f 降到 48f，划一下就有一格（仍远大于 touchSlop，不抢右键判定）
private const val SCROLL_STEP_PX = 48f

/** 固定 120px（约 53dp @ density 2.25），作为明确的三指横向滑动距离。 */
private const val THREE_FINGER_SWIPE_PX = 120f

/**
 * 触摸板抖动死区（单位：触摸屏物理像素）。
 * 单帧位移小于此值视为手指没动，不发位移、也不更新 lastCentroid，
 * 让位移自然累积到下一帧 —— 既滤掉静止抖动，又不吞慢速精细移动。
 * 高密度屏（density≈2.25）上 1.0px ≈ 0.44dp，仅为噪声量级。
 */
private const val TRACKPAD_DEAD_ZONE_PX = 1.0f

/** 单帧位移上限（单位：触摸屏物理像素）；超过此值的异常跳变整帧丢弃。 */
private const val TRACKPAD_MAX_STEP_PX = 60f

private fun performLongPressHaptic(view: View) {
    try {
        if (view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)) return
        val context = view.context
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
        vibrator?.vibrate(VibrationEffect.createOneShot(20L, VibrationEffect.DEFAULT_AMPLITUDE))
    } catch (_: Exception) {
    }
}

@Composable
fun PcKeyboard(
    visible: Boolean,
    sendKey: (Int, Boolean) -> Unit,
    onPointerDelta: (Float, Float) -> Unit = { _, _ -> },
    onPointerClick: () -> Unit = {},
    onPointerHold: (Boolean) -> Unit = {},
    onImeToggle: () -> Unit = {},
    onPointerScroll: (steps: Int, horizontal: Boolean) -> Unit = { _, _ -> },
    onPointerRightClick: () -> Unit = {},
    onSwitchWindow: (forward: Boolean) -> Unit = {},
) {
    val pal = LocalPalette.current
    val mods = remember { mutableStateMapOf<Int, Int>() }
    var capsOn by remember { mutableStateOf(false) }
    var shiftHeld by remember { mutableStateOf(false) }
    var touchpadMode by remember { mutableStateOf(false) }
    var currentPage by remember { mutableStateOf(0) }
    var symbolPanel by remember { mutableStateOf(false) }
    val firstKey = remember { FocusRequester() }
    val shifted = (mods[42] ?: MOD_OFF) != MOD_OFF || (mods[54] ?: MOD_OFF) != MOD_OFF

    fun releaseOnceModifiers() {
        for ((code, state) in mods.toMap()) if (state == MOD_ONCE) { sendKey(code, false); mods[code] = MOD_OFF }
    }
    fun releaseHeldShift() {
        if (shiftHeld) {
            shiftHeld = false
            sendKey(42, false)
        }
    }
    fun beginHeldShift() {
        if (!shiftHeld) {
            shiftHeld = true
            sendKey(42, true)
        }
    }
    fun resetPageAndCaps() {
        releaseHeldShift()
        currentPage = 0
        capsOn = false
    }
    fun press(key: PcKey) {
        if (key.code == 0 && key.label == "符") {
            releaseHeldShift()
            releaseOnceModifiers()
            symbolPanel = true
            return
        }
        when (key.code) {
            KEY_PAGE_SYMBOL -> { releaseOnceModifiers(); return }
            KEY_PAGE_DIGIT -> { releaseOnceModifiers(); currentPage = 2; return }
            KEY_PAGE_ALPHA -> { releaseOnceModifiers(); currentPage = 0; return }
        }
        // cn68：特殊键（code=-1）和空格只在「抬起」时处理，避免滑动切中英文时多打空格
        if (key.code == KEY_SPECIAL || key.code == KEY_SPACE) return
        if (key.code in PC_MODIFIERS) {
            when (mods[key.code] ?: MOD_OFF) {
                MOD_OFF -> { sendKey(key.code, true); mods[key.code] = MOD_ONCE }
                MOD_ONCE -> mods[key.code] = MOD_LOCKED
                else -> { sendKey(key.code, false); mods[key.code] = MOD_OFF }
            }
            return
        }
        sendKey(key.code, true)
    }
    fun release(key: PcKey, emitSpace: Boolean) {
        if (key.code == 0 && key.label == "符") return
        if (key.code == KEY_PAGE_SYMBOL) {
            releaseHeldShift()
            releaseOnceModifiers()
            if (emitSpace) currentPage = 1
            return
        }
        if (key.code == KEY_SPECIAL) return
        if (key.code == KEY_PAGE_DIGIT || key.code == KEY_PAGE_ALPHA) { releaseOnceModifiers(); return }
        if (key.code == KEY_SPACE) { if (emitSpace) { sendKey(KEY_SPACE, true); sendKey(KEY_SPACE, false) }; return }
        if (key.code in PC_MODIFIERS) return
        sendKey(key.code, false)
        if (key.code == 58) capsOn = !capsOn
        releaseOnceModifiers()
    }
    fun sendSymbol(symbol: PcSymbol) {
        if (symbol.shift) beginHeldShift() else releaseHeldShift()
        sendKey(symbol.code, true)
        sendKey(symbol.code, false)
        if (symbol.shift) releaseHeldShift()
        symbolPanel = false
    }
    androidx.compose.runtime.DisposableEffect(visible) {
        onDispose {
            touchpadMode = false
            symbolPanel = false
            resetPageAndCaps()
            for ((code, state) in mods.toMap()) if (state != MOD_OFF) {
                sendKey(code, false)
                mods[code] = MOD_OFF
            }
        }
    }
    LaunchedEffect(visible) { if (visible) runCatching { firstKey.requestFocus() } }
    LaunchedEffect(visible) { if (!visible) { touchpadMode = false; symbolPanel = false; resetPageAndCaps() } }
    LaunchedEffect(touchpadMode) { if (!touchpadMode) resetPageAndCaps() }

    val prefsContext = LocalContext.current
    val hapticView = LocalView.current
    remember { PcKeyboardPrefs.load(prefsContext) }

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        val maxRows = PC_KEY_ROWS_ANSI_LEFT.size
        val rowHeight = ((maxHeight * (PcKeyboardPrefs.size / 100f) - 3.dp * maxRows - 10.dp) / maxRows)
            .coerceIn(22.dp, 64.dp)
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(260, easing = FastOutSlowInEasing)) +
                fadeIn(tween(180)),
            exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(220, easing = FastOutSlowInEasing)) +
                fadeOut(tween(160)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Box(
                Modifier.fillMaxWidth()
                    .graphicsLayer { alpha = PcKeyboardPrefs.opacity / 100f }
                    .background(Color(0xE6101418), RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                    .border(1.dp, pal.line2, RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                    .pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume(); waitForUpOrCancellation()?.consume() } }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val seam = (maxWidth * 0.06f).coerceIn(24.dp, 56.dp)
                        val keyGap = 3.dp
                        // 左右两半最宽行都是 7.50u，各占 5 个间距
                        val unit = ((maxWidth - seam - keyGap * 10) / 15.00f).coerceAtLeast(6.dp)
                        val halfWidth = unit * 7.50f + keyGap * 5
                        // 这一排按「行高 × 行数 + 行间距」钉死高度，防止内容把键盘拉满全屏。
                        val keyboardHeight = rowHeight * maxRows + 3.dp * (maxRows - 1)
                        val keyboardAlpha by animateFloatAsState(
                            targetValue = if (touchpadMode) 0f else 1f,
                            animationSpec = tween(120),
                            label = "kbAlpha",
                        )
                        val leftRows = PC_KEY_ROWS_ANSI_LEFT
                        val rightRows = PC_KEY_ROWS_ANSI_RIGHT
                        Box(Modifier.fillMaxWidth().height(keyboardHeight)) {
                            if (symbolPanel) {
                                SymbolPanel(
                                    symbols = PC_SYMBOL_KEYS,
                                    unit = unit,
                                    rowHeight = rowHeight,
                                    keyGap = keyGap,
                                    onClose = { symbolPanel = false },
                                    onSelect = ::sendSymbol,
                                )
                            } else {
                            Row(Modifier.fillMaxSize().graphicsLayer { alpha = keyboardAlpha }) {
                                KeyColumn(
                                    rows = leftRows, currentPage = currentPage, rowHeight = rowHeight, unit = unit,
                                    keyGap = keyGap,
                                    rowStartU = PC_KEY_ROWS_ANSI_LEFT_START,
                                    modifier = Modifier.width(halfWidth),
                                    mods = mods, shifted = shifted, shiftHeld = shiftHeld, capsOn = capsOn, firstKey = firstKey,
                                    onPress = ::press, onRelease = ::release, onImeToggle = onImeToggle,
                                    onSpaceLongPress = { touchpadMode = true },
                                    onShiftLongPress = { capsOn = !capsOn },
                                    onShiftHold = ::beginHeldShift,
                                    onSpaceDrag = onPointerDelta,
                                )
                                Spacer(Modifier.width(seam))
                                KeyColumn(
                                    rows = rightRows, currentPage = currentPage, rowHeight = rowHeight, unit = unit,
                                    keyGap = keyGap,
                                    rowStartU = PC_KEY_ROWS_ANSI_RIGHT_START,
                                    modifier = Modifier.width(halfWidth),
                                    horizontalAlignment = Alignment.Start,
                                    mods = mods, shifted = shifted, shiftHeld = shiftHeld, capsOn = capsOn, firstKey = null,
                                    onPress = ::press, onRelease = ::release, onImeToggle = onImeToggle,
                                    onSpaceLongPress = { touchpadMode = true },
                                    onShiftLongPress = { capsOn = !capsOn },
                                    onShiftHold = ::beginHeldShift,
                                    onSpaceDrag = onPointerDelta,
                                )
                            }
                            androidx.compose.animation.AnimatedVisibility(
                                visible = touchpadMode,
                                enter = fadeIn(tween(140)),
                                exit = fadeOut(tween(120)),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                Box(Modifier.fillMaxSize()) {
                                    Box(
                                        Modifier.fillMaxSize().pointerInput(Unit) {
                                            awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                down.consume()
                                                var maxPointers = 1
                                                var totalMove = 0f
                                                var lastCentroid = down.position
                                                var lastIds = setOf(down.id)
                                                var accumX = 0f
                                                var accumY = 0f
                                                var accumX3 = 0f
                                                var switched = false
                                                var longPressFired = false
                                                var holdWindowOpen = true
                                                var lastHoldPosition = down.position
                                                var lastEventTime = down.uptimeMillis
                                                try {
                                                    while (true) {
                                                        val event = if (holdWindowOpen) {
                                                            val elapsed = lastEventTime - down.uptimeMillis
                                                            val remaining = (TouchTiming.HOLD_MS - elapsed).coerceAtLeast(1L)
                                                            withTimeoutOrNull(remaining) { awaitPointerEvent() }
                                                        } else {
                                                            awaitPointerEvent()
                                                        }
                                                        if (event == null) {
                                                            if (totalMove <= viewConfiguration.touchSlop) {
                                                                longPressFired = true
                                                                performLongPressHaptic(hapticView)
                                                                onPointerHold(true)
                                                            }
                                                            holdWindowOpen = false
                                                            continue
                                                        }
                                                        lastEventTime = event.changes.firstOrNull()?.uptimeMillis ?: lastEventTime
                                                        val pressed = event.changes.filter { it.pressed }
                                                        maxPointers = maxOf(maxPointers, pressed.size)
                                                        if (holdWindowOpen &&
                                                            lastEventTime - down.uptimeMillis >= TouchTiming.HOLD_MS &&
                                                            totalMove <= viewConfiguration.touchSlop
                                                        ) {
                                                            longPressFired = true
                                                            performLongPressHaptic(hapticView)
                                                            onPointerHold(true)
                                                            holdWindowOpen = false
                                                        }
                                                        if (pressed.isEmpty()) {
                                                            if (totalMove <= viewConfiguration.touchSlop && !longPressFired) {
                                                                when (maxPointers) {
                                                                    1 -> onPointerClick()
                                                                    2 -> onPointerRightClick()
                                                                }
                                                            }
                                                            event.changes.forEach { it.consume() }
                                                            break
                                                        }
                                                        if (longPressFired) {
                                                            val change = event.changes.firstOrNull { it.id == down.id }
                                                            if (change == null || !change.pressed) {
                                                                event.changes.forEach { it.consume() }
                                                                break
                                                            }
                                                            val delta = change.position - lastHoldPosition
                                                            if (delta.getDistance() in TRACKPAD_DEAD_ZONE_PX..TRACKPAD_MAX_STEP_PX) {
                                                                onPointerDelta(delta.x, delta.y)
                                                            }
                                                            if (delta.getDistance() >= TRACKPAD_DEAD_ZONE_PX) {
                                                                lastHoldPosition = change.position
                                                            }
                                                            event.changes.forEach { it.consume() }
                                                            continue
                                                        }
                                                        if (holdWindowOpen && pressed.size > 1) holdWindowOpen = false
                                                        val centroid = Offset(
                                                            pressed.map { it.position.x }.average().toFloat(),
                                                            pressed.map { it.position.y }.average().toFloat(),
                                                        )
                                                        val ids = pressed.map { it.id }.toSet()
                                                        val delta = if (ids == lastIds) {
                                                            centroid - lastCentroid
                                                        } else {
                                                            Offset.Zero
                                                        }
                                                        if (maxPointers <= 2) {
                                                            totalMove += delta.getDistance()
                                                            if (totalMove > viewConfiguration.touchSlop) holdWindowOpen = false
                                                            if (maxPointers == 1) {
                                                                if (delta.getDistance() in TRACKPAD_DEAD_ZONE_PX..TRACKPAD_MAX_STEP_PX) {
                                                                    onPointerDelta(delta.x, delta.y)
                                                                }
                                                            } else if (maxPointers == 2 && pressed.size == 1) {
                                                                // cn100：两指按住后抬起一根、剩一根继续滑动 = 滚轮（与双指滑动同一套步进）
                                                                accumX += delta.x
                                                                accumY += delta.y
                                                                if (kotlin.math.abs(accumY) >= SCROLL_STEP_PX ||
                                                                    kotlin.math.abs(accumX) >= SCROLL_STEP_PX
                                                                ) {
                                                                    if (kotlin.math.abs(accumY) >= kotlin.math.abs(accumX)) {
                                                                        val n = (accumY / SCROLL_STEP_PX).toInt()
                                                                        if (n != 0) {
                                                                            // 手指上滑 dy 为负，-n 为正：内容向下滚。
                                                                            onPointerScroll(-n, false)
                                                                            accumY -= n * SCROLL_STEP_PX
                                                                        }
                                                                    } else {
                                                                        val n = (accumX / SCROLL_STEP_PX).toInt()
                                                                        if (n != 0) {
                                                                            onPointerScroll(-n, true)
                                                                            accumX -= n * SCROLL_STEP_PX
                                                                        }
                                                                    }
                                                                }
                                                            } else if (pressed.size == 2) {
                                                                accumX += delta.x
                                                                accumY += delta.y
                                                                if (kotlin.math.abs(accumY) >= SCROLL_STEP_PX ||
                                                                    kotlin.math.abs(accumX) >= SCROLL_STEP_PX
                                                                ) {
                                                                    if (kotlin.math.abs(accumY) >= kotlin.math.abs(accumX)) {
                                                                        val n = (accumY / SCROLL_STEP_PX).toInt()
                                                                        if (n != 0) {
                                                                            // 手指上滑 dy 为负，-n 为正：内容向下滚。
                                                                            onPointerScroll(-n, false)
                                                                            accumY -= n * SCROLL_STEP_PX
                                                                        }
                                                                    } else {
                                                                        val n = (accumX / SCROLL_STEP_PX).toInt()
                                                                        if (n != 0) {
                                                                            onPointerScroll(-n, true)
                                                                            accumX -= n * SCROLL_STEP_PX
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        } else if (maxPointers >= 3 && !switched) {
                                                            accumX3 += delta.x
                                                            if (kotlin.math.abs(accumX3) > THREE_FINGER_SWIPE_PX) {
                                                                switched = true
                                                                onSwitchWindow(accumX3 > 0f)
                                                            }
                                                        }
                                                        // 单指时只有真正发出了位移才推进基准点，否则保留旧基准让位移累积
                                                        // （多指路径一律推进，双指滚动 / 三指切窗依赖逐帧 delta）
                                                        val advanceCentroid = if (maxPointers == 1) {
                                                            delta.getDistance() >= TRACKPAD_DEAD_ZONE_PX
                                                        } else {
                                                            true
                                                        }
                                                        if (advanceCentroid) lastCentroid = centroid
                                                        lastIds = ids
                                                        event.changes.forEach { it.consume() }
                                                    }
                                                } finally {
                                                    if (longPressFired) onPointerHold(false)
                                                }
                                            }
                                        },
                                    )
                                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.weight(1f).fillMaxWidth()
                                                .background(Color.White.copy(alpha = 0.04f), RoundedCornerShape(8.dp))
                                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(8.dp)),
                                        ) {
                                            Text(
                                                stringResource(R.string.mode_touch_touchpad),
                                                fontSize = 13.sp,
                                                color = Color.White.copy(alpha = 0.22f),
                                            )
                                        }
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.fillMaxWidth().height(rowHeight)
                                                .clickable { touchpadMode = false }
                                                .background(Color(0xFF232A38), RoundedCornerShape(7.dp))
                                                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(7.dp)),
                                        ) {
                                            Text(
                                                "${stringResource(R.string.pckb_key_space)} · ← ${stringResource(R.string.drawer_keyboard)}",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color.White,
                                                textAlign = TextAlign.Center,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SymbolPanel(
    symbols: List<PcSymbol>,
    unit: androidx.compose.ui.unit.Dp,
    rowHeight: androidx.compose.ui.unit.Dp,
    keyGap: androidx.compose.ui.unit.Dp,
    onClose: () -> Unit,
    onSelect: (PcSymbol) -> Unit,
) {
    val rows = symbols.chunked(8)
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.width(unit * 15f).height(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "点符号输入后自动收起",
                fontSize = 10.sp,
                color = Color.White.copy(alpha = 0.55f),
                maxLines = 1,
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.height(20.dp)
                    .clickable(onClick = onClose)
                    .background(Color(0xFF24242B), RoundedCornerShape(6.dp))
                    .border(1.dp, Color(0xFF555560), RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp),
            ) {
                Text("收起", fontSize = 10.sp, color = Color(0xFFE8E8EE), maxLines = 1)
            }
        }
        Spacer(Modifier.height(keyGap))
        rows.forEachIndexed { index, row ->
            Row(
                modifier = Modifier.width(unit * 15f).height(rowHeight),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                row.forEach { symbol ->
                    SymbolKey(
                        label = symbol.label,
                        modifier = Modifier.width(unit * 1.2f).fillMaxHeight(),
                        onClick = { onSelect(symbol) },
                    )
                }
            }
            if (index < rows.lastIndex) Spacer(Modifier.height(keyGap))
        }
    }
}

@Composable
private fun SymbolKey(label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clickable(onClick = onClick)
            .background(Color.White.copy(alpha = 0.07f), RoundedCornerShape(7.dp))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(7.dp)),
    ) {
        Text(
            label,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
private fun KeyColumn(
    rows: List<List<PcKey>>,
    currentPage: Int,
    rowHeight: androidx.compose.ui.unit.Dp,
    unit: androidx.compose.ui.unit.Dp,
    keyGap: androidx.compose.ui.unit.Dp,
    rowStartU: List<Float> = emptyList(),
    modifier: Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    mods: MutableMap<Int, Int>,
    shifted: Boolean,
    shiftHeld: Boolean,
    capsOn: Boolean,
    firstKey: FocusRequester?,
    onPress: (PcKey) -> Unit,
    onRelease: (PcKey, Boolean) -> Unit,
    onImeToggle: () -> Unit,
    onSpaceLongPress: () -> Unit,
    onShiftLongPress: () -> Unit,
    onShiftHold: () -> Unit,
    onSpaceDrag: ((Float, Float) -> Unit)? = null,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp), horizontalAlignment = horizontalAlignment) {
        rows.forEachIndexed { r, row ->
            val startU = rowStartU.getOrElse(r) { 0f }
            Row(horizontalArrangement = Arrangement.spacedBy(keyGap), modifier = Modifier.height(rowHeight)) {
                if (startU > 0f) {
                    Spacer(Modifier.width(unit * startU))
                }
                row.forEachIndexed { i, keyItem ->
                    val isSymbolEntry = keyItem.code == 0 && keyItem.label == "符"
                    if (keyItem.code == 0 && !isSymbolEntry) {
                        Spacer(Modifier.width(unit))
                        return@forEachIndexed
                    }
                    val state = mods[keyItem.code] ?: MOD_OFF
                    val lit = state != MOD_OFF || (keyItem.code == 58 && capsOn) || (keyItem.code == 42 && capsOn)
                    val shiftActive = shifted || shiftHeld || capsOn
                    val displayLabel = when {
                        keyItem.code == KEY_SPECIAL -> keyItem.label
                        keyItem.code == KEY_SPACE -> stringResource(R.string.pckb_key_space)
                        keyItem.labelRes != 0 -> stringResource(keyItem.labelRes)
                        shiftActive && keyItem.shifted != null -> keyItem.shifted!!
                        keyItem.label.length == 1 && keyItem.label[0].isLetter() && shiftActive -> keyItem.label.uppercase()
                        else -> keyItem.label
                    }
                    val icon = when (keyItem.code) {
                        14 -> Icons.Filled.Backspace
                        28 -> Icons.AutoMirrored.Filled.KeyboardReturn
                        else -> null
                    }
                    key("${keyItem.code}_${r}_$i") {
                        KeyCap(
                            label = displayLabel,
                            icon = icon,
                            cornerLabel = if (currentPage != 0 || r in 1..3) keyItem.shifted else null,
                            lit = lit,
                            locked = state == MOD_LOCKED,
                            isSpace = keyItem.code == KEY_SPACE,
                            isBackspace = keyItem.code == 14,
                            isSymbolEntry = isSymbolEntry,
                            modifier = Modifier.width(unit * keyItem.weight).let {
                                if (r == 0 && i == 0 && firstKey != null) it.focusRequester(firstKey) else it
                            },
                            onDown = { onPress(keyItem) },
                            onUp = { emitSpace -> onRelease(keyItem, emitSpace) },
                            onSwipe = if (keyItem.code == KEY_SPACE || keyItem.code == KEY_SPECIAL) onImeToggle else null,
                            onLongPress = when (keyItem.code) {
                                KEY_SPACE -> onSpaceLongPress
                                42 -> onShiftLongPress
                                KEY_PAGE_SYMBOL -> onShiftHold
                                else -> null
                            },
                            onPointerDrag = if (keyItem.code == KEY_SPACE) onSpaceDrag else null,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyCap(
    label: String, icon: ImageVector?, cornerLabel: String?, lit: Boolean, locked: Boolean,
    isSpace: Boolean = false,
    isBackspace: Boolean = false,
    isSymbolEntry: Boolean = false,
    modifier: Modifier, onDown: () -> Unit, onUp: (emitSpace: Boolean) -> Unit,
    onSwipe: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    onPointerDrag: ((Float, Float) -> Unit)? = null,
) {
    val pal = LocalPalette.current
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    var down by remember { mutableStateOf(false) }
    val curOnDown by rememberUpdatedState(onDown)
    val curOnUp by rememberUpdatedState(onUp)
    val curOnSwipe by rememberUpdatedState(onSwipe)
    val curOnLongPress by rememberUpdatedState(onLongPress)
    val curOnPointerDrag by rememberUpdatedState(onPointerDrag)
    val fill by animateColorAsState(
        when {
            isBackspace || isSymbolEntry -> Color(0xFFC8A24A)
            down -> pal.signal.copy(alpha = 0.55f)
            lit -> pal.signal.copy(alpha = if (locked) 0.45f else 0.28f)
            isSpace -> Color(0xFF232A38)
            else -> Color.White.copy(alpha = 0.07f)
        }, Motion.tw(160), label = "keyFill",
    )
    val contentColor = if (isBackspace || isSymbolEntry) Color(0xFF1B1B1F) else Color.White
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.fillMaxHeight()
            .background(fill, RoundedCornerShape(7.dp))
            .glideBorder(focused, RoundedCornerShape(7.dp), pal.signal, if (lit) pal.signal.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.12f))
            .pointerInput(Unit) {
                awaitEachGesture {
                    val downChange = awaitFirstDown()
                    downChange.consume()
                    down = true; curOnDown()
                    var lastPosition = downChange.position
                    var swipeFired = false
                    var longPressFired = false
                    var longPressWindowOpen = curOnLongPress != null
                    var maxDisplacement = 0f
                    var lastEventTime = downChange.uptimeMillis
                    try {
                        while (true) {
                            val event = if (longPressWindowOpen && !swipeFired) {
                                val elapsed = lastEventTime - downChange.uptimeMillis
                                val remaining = (SPACE_LONG_PRESS_MS - elapsed).coerceAtLeast(1L)
                                withTimeoutOrNull(remaining) { awaitPointerEvent() }
                            } else {
                                awaitPointerEvent()
                            }
                            if (event == null) {
                                if (maxDisplacement < viewConfiguration.touchSlop) {
                                    longPressFired = true
                                    longPressWindowOpen = false
                                    downChange.consume()
                                    curOnLongPress?.invoke()
                                    continue
                                }
                                longPressWindowOpen = false
                                continue
                            }
                            val change = event.changes.firstOrNull { it.id == downChange.id } ?: break
                            change.consume()
                            if (!change.pressed) break
                            if (longPressFired) {
                                val d = change.position - lastPosition
                                if (d.getDistance() in TRACKPAD_DEAD_ZONE_PX..TRACKPAD_MAX_STEP_PX) {
                                    curOnPointerDrag?.invoke(d.x, d.y)
                                }
                            }
                            lastPosition = change.position
                            lastEventTime = change.uptimeMillis
                            maxDisplacement = maxOf(maxDisplacement, (lastPosition - downChange.position).getDistance())
                            if (curOnSwipe != null) {
                                val totalDx = change.position.x - downChange.position.x
                                val totalDy = change.position.y - downChange.position.y
                                if (!swipeFired && !longPressFired
                                    && kotlin.math.abs(totalDx) > viewConfiguration.touchSlop * 2
                                    && kotlin.math.abs(totalDx) > kotlin.math.abs(totalDy) * 1.5f) {
                                    swipeFired = true
                                    longPressWindowOpen = false
                                    curOnSwipe?.invoke()
                                }
                            }
                        }
                    } finally {
                        down = false; curOnUp(!swipeFired && !longPressFired)
                    }
                }
            }
            .onPreviewKeyEvent { e ->
                val kc = e.key.nativeKeyCode
                if (kc != KeyEvent.KEYCODE_BUTTON_A && kc != KeyEvent.KEYCODE_DPAD_CENTER && kc != KeyEvent.KEYCODE_ENTER) return@onPreviewKeyEvent false
                when (e.type) {
                    KeyEventType.KeyDown -> if (!down) { down = true; curOnDown() }
                    KeyEventType.KeyUp -> if (down) { down = false; curOnUp(true) }
                }
                true
            }
            .focusable(interactionSource = src),
    ) {
        if (isSpace) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SpaceKeyLabel("‹")
                SpaceKeyLabel("›")
            }
        } else if (icon != null) {
            Icon(icon, contentDescription = label, tint = contentColor, modifier = Modifier.size(18.dp))
        } else {
            Text(
                label, fontSize = if (label.length > 2) 11.sp else 15.sp, fontWeight = FontWeight.SemiBold,
                color = contentColor, textAlign = TextAlign.Center, maxLines = 1,
            )
        }
        if (cornerLabel != null) {
            Text(
                cornerLabel,
                modifier = Modifier.align(Alignment.TopEnd).padding(2.dp),
                fontSize = 9.sp,
                color = Color(0xFF9AA0A6),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SpaceKeyLabel(text: String) {
    Text(
        text,
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        color = Color.White,
        textAlign = TextAlign.Center,
        maxLines = 1,
    )
}
