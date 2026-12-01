package com.droiddeck.launcher.input

import android.app.Activity
import android.content.Context
import android.os.Build
import android.text.InputType
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager

class KeyboardHost(
    context: Context,
    private val sendKeyEvent: (KeyEvent) -> Boolean,
) : View(context) {
    constructor(activity: Activity) : this(activity, { activity.dispatchKeyEvent(it) })

    private val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    private val map: KeyCharacterMap = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD)
    var shown = false
        private set(value) {
            field = value
            shownSnapshot = value
        }
    var imeShowing = false
        private set(value) {
            field = value
            imeShowingSnapshot = value
        }
    var onImeChanged: ((Boolean) -> Unit)? = null
    val hideMeansDismissal: Boolean
        get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.R || (shown && imeShowing)

    companion object {
        /**
         * cn71: 给 8911 /state 读的「全局镜像」。
         * shown / imeShowing 原来只是这个 View 实例的字段，App 进程里别的地方拿不到，
         * 远程就答不出「键盘到底弹没弹」。这两个值随实例 setter 同步更新。
         */
        @Volatile
        var shownSnapshot = false
            internal set

        @Volatile
        var imeShowingSnapshot = false
            internal set
    }

    init {
        isFocusable = false
        isFocusableInTouchMode = false
        visibility = VISIBLE
        layoutParams = android.widget.FrameLayout.LayoutParams(1, 1)
    }

    override fun onCheckIsTextEditor(): Boolean = shown

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
        if (!shown) return null
        // cn53: 原来带 TYPE_TEXT_VARIATION_VISIBLE_PASSWORD（可见密码框），输入法看到"密码框"会
        // 自动关掉中文输入和候选词 —— 三星键盘/Gboard 都这样，表现就是「键能按、只有英文、打不出汉字」。
        // 这是虚拟键盘打不出中文的第一原因（上游 PR #1529 同修法：Use a normal text input type）。
        // 保留 NO_SUGGESTIONS 只关英文自动纠错，不影响中文候选。
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        outAttrs.imeOptions = EditorInfo.IME_ACTION_NONE or EditorInfo.IME_FLAG_NO_FULLSCREEN or
            EditorInfo.IME_FLAG_NO_EXTRACT_UI
        return KeyConnection()
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val visible = insets.isVisible(WindowInsets.Type.ime())
            if (visible != imeShowing) {
                imeShowing = visible
                onImeChanged?.invoke(visible)
            }
        }
        return super.onApplyWindowInsets(insets)
    }

    override fun onKeyPreIme(keyCode: Int, event: KeyEvent): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R || keyCode != KeyEvent.KEYCODE_BACK || !shown) {
            return super.onKeyPreIme(keyCode, event)
        }
        if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
            hide()
            onImeChanged?.invoke(false)
        }
        return true
    }

    fun toggle() = if (shown && imeVisible()) hide() else show()

    private fun imeVisible() = Build.VERSION.SDK_INT < Build.VERSION_CODES.R ||
        rootWindowInsets?.isVisible(WindowInsets.Type.ime()) != false

    fun show() {
        shown = true
        isFocusable = true
        isFocusableInTouchMode = true
        requestFocus()
        imm.restartInput(this)
        // cn50：原来用 SHOW_IMPLICIT，连着蓝牙/物理键盘时系统认为「已经有键盘输入，不需要软键盘」
        // → 直接忽略，表现就是「点了键盘按钮什么都不弹」。
        // 改用 SHOW_FORCED 强制弹出，失败再延迟补一次，最后退回 toggleSoftInput 兜底。
        if (!imm.showSoftInput(this, InputMethodManager.SHOW_FORCED)) {
            postDelayed({
                if (shown && !imeVisible()) {
                    imm.toggleSoftInput(InputMethodManager.SHOW_FORCED, 0)
                }
            }, 150)
        }
    }

    fun hide() {
        shown = false
        imm.hideSoftInputFromWindow(windowToken, 0)
        isFocusable = false
        isFocusableInTouchMode = false
        clearFocus()
    }

    fun type(text: CharSequence?) {
        if (text.isNullOrEmpty()) return
        val s = text.toString()
        // cn52: 汉字/emoji 在 evdev 键码表里没有对应项，GuestKeys.send 会因 evdev<=0 直接 return false
        // 把字丢掉 —— Gboard 明明出了中文，到 Linux 侧就没了（虚拟键盘打不出中文的真正原因）。
        // 这类字符改走 Wayland 文本通道直送焦点窗口：Gboard 已经完成组词，不需要 fcitx 再解析，
        // 送过去的直接就是汉字。纯 ASCII 仍走原键码路径，交给 fcitx 处理（英文/符号行为不变）。
        if (s.any { it.code > 0x7f }) {
            com.droiddeck.launcher.session.BottomDesktop.sendText(s)
            return
        }
        val events = map.getEvents(s.toCharArray())
        if (events != null) {
            for (event in events) sendKeyEvent(event)
        } else {
            for (ch in text) {
                val t = System.currentTimeMillis()
                val down = KeyEvent(t, t, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_UNKNOWN, 0, 0,
                    KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, 0)
                sendKeyEvent(CharKeyEvent(down, ch))
                sendKeyEvent(CharKeyEvent(KeyEvent.changeAction(down, KeyEvent.ACTION_UP), ch))
            }
        }
    }

    fun tap(keyCode: Int) {
        val t = System.currentTimeMillis()
        sendKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, keyCode, 0))
        sendKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, keyCode, 0))
    }

    private inner class KeyConnection : BaseInputConnection(this, false) {
        override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
            type(text)
            return true
        }

        override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean = true
        override fun finishComposingText(): Boolean = true

        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
            repeat(beforeLength) { tap(KeyEvent.KEYCODE_DEL) }
            repeat(afterLength) { tap(KeyEvent.KEYCODE_FORWARD_DEL) }
            return true
        }

        override fun sendKeyEvent(event: KeyEvent): Boolean = this@KeyboardHost.sendKeyEvent(event)

        override fun performEditorAction(actionCode: Int): Boolean {
            tap(KeyEvent.KEYCODE_ENTER)
            return true
        }

        override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence = ""
        override fun getTextAfterCursor(n: Int, flags: Int): CharSequence = ""
        override fun getSelectedText(flags: Int): CharSequence? = null
    }

    private class CharKeyEvent(origin: KeyEvent, private val ch: Char) : KeyEvent(origin) {
        override fun getUnicodeChar(): Int = ch.code
        override fun getUnicodeChar(metaState: Int): Int = ch.code
    }
}
