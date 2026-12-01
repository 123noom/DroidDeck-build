package com.droiddeck.launcher.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.droiddeck.launcher.input.PC_KEY_HIDDEN_GROUPS
import com.droiddeck.launcher.session.SessionPrefs

internal object PcKeyboardPrefs {
    var size by mutableStateOf(SessionPrefs.PC_KEYBOARD_SIZE_DEFAULT)
        private set
    var opacity by mutableStateOf(SessionPrefs.PC_KEYBOARD_OPACITY_DEFAULT)
        private set
    var hiddenKeys by mutableStateOf(emptySet<String>())
        private set

    fun load(context: Context) {
        // cn76：内屏键盘常驻且只占 42%（桌面让出的高度），不跟随用户历史设置，
        // 否则默认 47% 会压到桌面上 5~7%。外屏仍用用户设置。
        // cn80：只有「桌面模式 + 展开态」才强制 42%，与 SessionActivity.desktopInner() 判定一致；
        // 内屏玩 Steam/游戏时不让出 42% padding，键盘应保持用户设置的尺寸。
        size = if (com.droiddeck.launcher.session.SessionState.mode == com.droiddeck.launcher.session.SessionService.MODE_DESKTOP &&
            context.resources.configuration.smallestScreenWidthDp >=
            com.droiddeck.launcher.session.SessionDisplay.UNFOLDED_MIN_DP)
            42 else SessionPrefs.pcKeyboardSize(context)
        opacity = SessionPrefs.pcKeyboardOpacity(context)
        hiddenKeys = SessionPrefs.pcKeyboardHiddenKeys(context).filter { it in PC_KEY_HIDDEN_GROUPS }.toSet()
    }

    fun setSize(context: Context, percent: Int) {
        size = percent
        SessionPrefs.setPcKeyboardSize(context, percent)
    }

    fun setOpacity(context: Context, percent: Int) {
        opacity = percent
        SessionPrefs.setPcKeyboardOpacity(context, percent)
    }

    fun toggleHiddenKey(context: Context, group: String, on: Boolean) {
        hiddenKeys = if (on) hiddenKeys + group else hiddenKeys - group
        SessionPrefs.setPcKeyboardHiddenKeys(context, hiddenKeys)
    }
}
