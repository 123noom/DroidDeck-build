package com.droiddeck.launcher.ui

import com.droiddeck.launcher.R
import com.droiddeck.launcher.input.PC_KEY_ROWS_LEFT
import com.droiddeck.launcher.input.PC_KEY_ROWS_RIGHT
import com.droiddeck.launcher.input.PC_MODIFIERS
import com.droiddeck.launcher.input.PcKey
import androidx.compose.ui.res.stringResource
import android.view.KeyEvent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.LocalIndication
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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val MOD_OFF = 0
private const val MOD_ONCE = 1
private const val MOD_LOCKED = 2

/** code -1 = 特殊键（不发按键，只触发 App 动作，如切中英文） */
private const val KEY_SPECIAL = -1
private const val KEY_SPACE = 57

@Composable
fun PcKeyboard(
    sendKey: (Int, Boolean) -> Unit,
    onAndroidKeyboard: () -> Unit,
    onClose: () -> Unit,
    onPointerDelta: (Float, Float) -> Unit = { _, _ -> },
    onPointerClick: () -> Unit = {},
    onImeToggle: () -> Unit = {},
) {
    val pal = LocalPalette.current
    val colors = MaterialTheme.colorScheme
    val mods = remember { mutableStateMapOf<Int, Int>() }
    var capsOn by remember { mutableStateOf(false) }
    val firstKey = remember { FocusRequester() }
    val shifted = (mods[42] ?: MOD_OFF) != MOD_OFF || (mods[54] ?: MOD_OFF) != MOD_OFF

    fun releaseOnceModifiers() {
        for ((code, state) in mods.toMap()) if (state == MOD_ONCE) { sendKey(code, false); mods[code] = MOD_OFF }
    }
    fun press(key: PcKey) {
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
        if (key.code == KEY_SPECIAL) return
        if (key.code == KEY_SPACE) { if (emitSpace) { sendKey(KEY_SPACE, true); sendKey(KEY_SPACE, false) }; return }
        if (key.code in PC_MODIFIERS) return
        sendKey(key.code, false)
        if (key.code == 58) capsOn = !capsOn
        releaseOnceModifiers()
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { for ((code, state) in mods.toMap()) if (state != MOD_OFF) sendKey(code, false) }
    }
    LaunchedEffect(Unit) { runCatching { firstKey.requestFocus() } }

    val prefsContext = LocalContext.current
    remember { PcKeyboardPrefs.load(prefsContext) }

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        val maxRows = maxOf(PC_KEY_ROWS_LEFT.size, PC_KEY_ROWS_RIGHT.size)
        val rowHeight = ((maxHeight * (PcKeyboardPrefs.size / 100f) - 24.dp - 3.dp * maxRows - 10.dp) / maxRows)
            .coerceIn(22.dp, 64.dp)
        Box(
            Modifier.fillMaxWidth()
                .graphicsLayer { alpha = PcKeyboardPrefs.opacity / 100f }
                .background(Color(0xE6101418), RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                .border(1.dp, pal.line2, RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                .pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume(); waitForUpOrCancellation()?.consume() } }
                .padding(horizontal = 8.dp, vertical = 5.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(24.dp)) {
                    Text(stringResource(R.string.drawer_pc_keyboard), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    HeaderButton(stringResource(R.string.pckb_android), onAndroidKeyboard)
                    Spacer(Modifier.width(8.dp))
                    HeaderButton(stringResource(R.string.pckb_hide), onClose)
                }
                // cn68：左半键盘 / 中间触摸板 / 右半键盘
                // cn69 修正：这一排必须钉死高度。
                // 原来只给触摸板写了 fillMaxHeight()，而这一排的高度没有任何上限，
                // 于是触摸板顶到全屏那么高，把整排按键一起拉满 —— 键盘一弹就盖住整个屏幕
                // （主人 2026-12-01：「键盘还是覆盖全屏」）。现在按「行高 × 行数 + 行间距」钉死。
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(rowHeight * maxRows + 3.dp * (maxRows - 1)),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    KeyColumn(
                        rows = PC_KEY_ROWS_LEFT, rowHeight = rowHeight, modifier = Modifier.weight(1f),
                        mods = mods, shifted = shifted, capsOn = capsOn, firstKey = firstKey,
                        onPress = ::press, onRelease = ::release, onImeToggle = onImeToggle,
                    )
                    PcKeyboardTouchpad(
                        modifier = Modifier.weight(0.55f).fillMaxHeight(),
                        onDelta = onPointerDelta,
                        onClick = onPointerClick,
                    )
                    KeyColumn(
                        rows = PC_KEY_ROWS_RIGHT, rowHeight = rowHeight, modifier = Modifier.weight(1f),
                        mods = mods, shifted = shifted, capsOn = capsOn, firstKey = null,
                        onPress = ::press, onRelease = ::release, onImeToggle = onImeToggle,
                    )
                }
            }
        }
    }
}

@Composable
private fun KeyColumn(
    rows: List<List<PcKey>>,
    rowHeight: androidx.compose.ui.unit.Dp,
    modifier: Modifier,
    mods: MutableMap<Int, Int>,
    shifted: Boolean,
    capsOn: Boolean,
    firstKey: FocusRequester?,
    onPress: (PcKey) -> Unit,
    onRelease: (PcKey, Boolean) -> Unit,
    onImeToggle: () -> Unit,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        rows.forEachIndexed { r, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth().height(rowHeight)) {
                row.forEachIndexed { i, keyItem ->
                    val state = mods[keyItem.code] ?: MOD_OFF
                    val lit = state != MOD_OFF || (keyItem.code == 58 && capsOn)
                    val displayLabel = when {
                        keyItem.code == KEY_SPECIAL -> keyItem.label
                        keyItem.code == KEY_SPACE -> stringResource(R.string.pckb_key_space)
                        keyItem.labelRes != 0 -> stringResource(keyItem.labelRes)
                        shifted && keyItem.shifted != null -> keyItem.shifted!!
                        keyItem.label.length == 1 && keyItem.label[0].isLetter() && (shifted xor capsOn) -> keyItem.label.uppercase()
                        else -> keyItem.label
                    }
                    key("${keyItem.code}_${r}_$i") {
                        KeyCap(
                            label = displayLabel,
                            weight = keyItem.weight,
                            lit = lit,
                            locked = state == MOD_LOCKED,
                            isSpace = keyItem.code == KEY_SPACE,
                            modifier = if (r == 0 && i == 0 && firstKey != null) Modifier.focusRequester(firstKey) else Modifier,
                            onDown = { onPress(keyItem) },
                            onUp = { emitSpace -> onRelease(keyItem, emitSpace) },
                            onSwipe = if (keyItem.code == KEY_SPACE || keyItem.code == KEY_SPECIAL) onImeToggle else null,
                        )
                    }
                }
            }
        }
    }
}

/** cn68：中间触摸板 —— 滑动移鼠标、点击=左键 */
@Composable
private fun PcKeyboardTouchpad(
    modifier: Modifier = Modifier,
    onDelta: (Float, Float) -> Unit,
    onClick: () -> Unit,
) {
    val pal = LocalPalette.current
    var active by remember { mutableStateOf(false) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .background(Color.White.copy(alpha = if (active) 0.14f else 0.06f), RoundedCornerShape(9.dp))
            .border(1.dp, if (active) pal.signal.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.12f), RoundedCornerShape(9.dp))
            .pointerInput(Unit) {
                awaitEachGesture {
                    val downChange = awaitFirstDown(requireUnconsumed = false)
                    downChange.consume()
                    active = true
                    var last = downChange.position
                    var travel = 0f
                    var dragging = false
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == downChange.id } ?: break
                            change.consume()
                            if (!change.pressed) break
                            val step = change.position - last
                            last = change.position
                            travel += step.getDistance()
                            if (!dragging && travel > viewConfiguration.touchSlop) dragging = true
                            if (dragging && (step.x != 0f || step.y != 0f)) onDelta(step.x, step.y)
                        }
                    } finally {
                        active = false
                        if (!dragging && travel <= viewConfiguration.touchSlop) onClick()
                    }
                }
            },
    ) {
        Text(
            stringResource(R.string.deck_surface_trackpad),
            fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
            color = Color.White.copy(alpha = 0.35f),
        )
    }
}

@Composable
private fun RowScope.KeyCap(
    label: String, weight: Float, lit: Boolean, locked: Boolean,
    isSpace: Boolean = false,
    modifier: Modifier, onDown: () -> Unit, onUp: (emitSpace: Boolean) -> Unit,
    onSwipe: (() -> Unit)? = null,
) {
    val pal = LocalPalette.current
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    var down by remember { mutableStateOf(false) }
    val fill by animateColorAsState(
        when {
            down -> pal.signal.copy(alpha = 0.55f)
            lit -> pal.signal.copy(alpha = if (locked) 0.45f else 0.28f)
            isSpace -> Color(0xFF232A38)
            else -> Color.White.copy(alpha = 0.07f)
        }, Motion.tw(160), label = "keyFill",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.weight(weight).fillMaxHeight()
            .background(fill, RoundedCornerShape(7.dp))
            .glideBorder(focused, RoundedCornerShape(7.dp), pal.signal, if (lit) pal.signal.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.12f))
            .pointerInput(onSwipe) {
                awaitEachGesture {
                    val downChange = awaitFirstDown()
                    downChange.consume()
                    down = true; onDown()
                    var lastX = downChange.position.x
                    var swipeFired = false
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == downChange.id } ?: break
                            change.consume()
                            if (!change.pressed) break
                            if (onSwipe != null) {
                                val dx = change.position.x - lastX
                                lastX = change.position.x
                                // cn68：横向滑超过 2 倍触摸阈值 → 切中英文（纵向不动，避免误触）
                                if (!swipeFired && kotlin.math.abs(dx) > viewConfiguration.touchSlop * 2) {
                                    swipeFired = true
                                    onSwipe.invoke()
                                }
                            }
                        }
                    } finally {
                        down = false; onUp(!swipeFired)
                    }
                }
            }
            .onPreviewKeyEvent { e ->
                val kc = e.key.nativeKeyCode
                if (kc != KeyEvent.KEYCODE_BUTTON_A && kc != KeyEvent.KEYCODE_DPAD_CENTER && kc != KeyEvent.KEYCODE_ENTER) return@onPreviewKeyEvent false
                when (e.type) {
                    KeyEventType.KeyDown -> if (!down) { down = true; onDown() }
                    KeyEventType.KeyUp -> if (down) { down = false; onUp(true) }
                }
                true
            }
            .focusable(interactionSource = src),
    ) {
        Text(
            label, fontSize = if (label.length > 2) 11.sp else 15.sp, fontWeight = FontWeight.SemiBold,
            color = Color.White, textAlign = TextAlign.Center, maxLines = 1,
        )
    }
}

@Composable
private fun HeaderButton(text: String, onClick: () -> Unit) {
    val pal = LocalPalette.current
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxHeight()
            .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(7.dp))
            .glideBorder(focused, RoundedCornerShape(7.dp), pal.signal, Color.White.copy(alpha = 0.14f))
            .clickable(role = androidx.compose.ui.semantics.Role.Button, interactionSource = src, indication = LocalIndication.current, onClick = onClick)
            .padding(horizontal = 12.dp),
    ) { Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
}
