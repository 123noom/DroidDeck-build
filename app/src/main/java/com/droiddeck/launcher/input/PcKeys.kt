package com.droiddeck.launcher.input

import android.content.Context
import androidx.annotation.StringRes
import com.droiddeck.launcher.R

data class PcKey(
    val label: String,
    val code: Int,
    val weight: Float = 1f,
    val shifted: String? = null,
    @StringRes val labelRes: Int = 0,
)

internal fun k(label: String, code: Int, weight: Float = 1f, shifted: String? = null) = PcKey(label, code, weight, shifted)

internal fun k(@StringRes labelRes: Int, code: Int, weight: Float = 1f) = PcKey("", code, weight, null, labelRes)

val PC_KEY_ROWS: List<List<PcKey>> = listOf(
    listOf(
        k(R.string.pckb_key_esc, 1), k("F1", 59), k("F2", 60), k("F3", 61), k("F4", 62), k("F5", 63), k("F6", 64),
        k("F7", 65), k("F8", 66), k("F9", 67), k("F10", 68), k("F11", 87), k("F12", 88),
        k(R.string.pckb_key_ins, 110), k(R.string.pckb_key_del, 111), k(R.string.pckb_key_home, 102), k(R.string.pckb_key_end, 107), k(R.string.pckb_key_pgup, 104), k(R.string.pckb_key_pgdn, 109),
    ),
    listOf(
        k("`", 41, shifted = "~"), k("1", 2, shifted = "!"), k("2", 3, shifted = "@"), k("3", 4, shifted = "#"),
        k("4", 5, shifted = "$"), k("5", 6, shifted = "%"), k("6", 7, shifted = "^"), k("7", 8, shifted = "&"),
        k("8", 9, shifted = "*"), k("9", 10, shifted = "("), k("0", 11, shifted = ")"), k("-", 12, shifted = "_"),
        k("=", 13, shifted = "+"), k(R.string.pckb_key_backspace, 14, 2f),
    ),
    listOf(
        k(R.string.pckb_key_tab, 15, 1.5f), k("q", 16), k("w", 17), k("e", 18), k("r", 19), k("t", 20), k("y", 21),
        k("u", 22), k("i", 23), k("o", 24), k("p", 25), k("[", 26, shifted = "{"), k("]", 27, shifted = "}"),
        k("\\", 43, 1.5f, shifted = "|"),
    ),
    listOf(
        k(R.string.pckb_key_caps, 58, 1.75f), k("a", 30), k("s", 31), k("d", 32), k("f", 33), k("g", 34), k("h", 35),
        k("j", 36), k("k", 37), k("l", 38), k(";", 39, shifted = ":"), k("'", 40, shifted = "\""),
        k(R.string.pckb_key_enter, 28, 2.25f),
    ),
    listOf(
        k(R.string.pckb_key_shift, 42, 2.25f), k("z", 44), k("x", 45), k("c", 46), k("v", 47), k("b", 48), k("n", 49),
        k("m", 50), k(",", 51, shifted = "<"), k(".", 52, shifted = ">"), k("/", 53, shifted = "?"),
        k(R.string.pckb_key_shift, 54, 1.75f), k("↑", 103),
    ),
    listOf(
        k(R.string.pckb_key_ctrl, 29, 1.5f), k(R.string.pckb_key_super, 125, 1.25f), k(R.string.pckb_key_alt, 56, 1.25f), k(R.string.pckb_key_space, 57, 6.25f),
        k(R.string.pckb_key_altgr, 100, 1.25f), k(R.string.pckb_key_ctrl, 97, 1.25f), k("←", 105), k("↓", 108), k("→", 106),
    ),
)

val PC_MODIFIERS: Set<Int> = setOf(42, 54, 29, 97, 56, 100, 125)

// cn82：标准美国 ANSI 键盘（15u × 5 行），照抄电脑键盘，不再左右分体。
// 只有一处按手机习惯调整：空格支持左右滑切中英文。
val PC_KEY_ROWS_FULL: List<List<PcKey>> = listOf(
    // 行1：` 1 2 3 4 5 6 7 8 9 0 - = ⌫(2u)
    listOf(
        k("`", 41, 1f, "~"),
        k("1", 2, 1f, "!"), k("2", 3, 1f, "@"), k("3", 4, 1f, "#"), k("4", 5, 1f, "$"),
        k("5", 6, 1f, "%"), k("6", 7, 1f, "^"), k("7", 8, 1f, "&"), k("8", 9, 1f, "*"),
        k("9", 10, 1f, "("), k("0", 11, 1f, ")"), k("-", 12, 1f, "_"), k("=", 13, 1f, "+"),
        k(R.string.pckb_key_backspace, 14, 2f),
    ),
    // 行2：Tab(1.5u) q w e r t y u i o p [ ] \(1.5u)
    listOf(
        k(R.string.pckb_key_tab, 15, 1.5f),
        k("q", 16), k("w", 17), k("e", 18), k("r", 19), k("t", 20),
        k("y", 21), k("u", 22), k("i", 23), k("o", 24), k("p", 25),
        k("[", 26, 1f, "{"), k("]", 27, 1f, "}"), k("\\", 43, 1.5f, "|"),
    ),
    // 行3：Caps(1.75u) a s d f g h j k l ; ' Enter(2.25u)
    listOf(
        k(R.string.pckb_key_caps, 58, 1.75f),
        k("a", 30), k("s", 31), k("d", 32), k("f", 33), k("g", 34),
        k("h", 35), k("j", 36), k("k", 37), k("l", 38),
        k(";", 39, 1f, ":"), k("'", 40, 1f, "\""),
        k(R.string.pckb_key_enter, 28, 2.25f),
    ),
    // 行4：Shift(2.25u) z x c v b n m , . / Shift(2.75u)
    listOf(
        k(R.string.pckb_key_shift, 42, 2.25f),
        k("z", 44), k("x", 45), k("c", 46), k("v", 47), k("b", 48),
        k("n", 49), k("m", 50), k(",", 51, 1f, "<"), k(".", 52, 1f, ">"), k("/", 53, 1f, "?"),
        k(R.string.pckb_key_shift, 54, 2.75f),
    ),
    // 行5：Ctrl(1.25) Win(1.25) Alt(1.25) 空格(6.25) Alt(1.25) Win(1.25) Ctrl(1.25)
    listOf(
        k(R.string.pckb_key_ctrl, 29, 1.25f),
        k(R.string.pckb_key_super, 125, 1.25f),
        k(R.string.pckb_key_alt, 56, 1.25f),
        k(R.string.pckb_key_space, 57, 6.25f),
        k(R.string.pckb_key_altgr, 100, 1.25f),
        k(R.string.pckb_key_super, 126, 1.25f),
        k(R.string.pckb_key_ctrl, 97, 1.25f),
    ),
)

// cn101：真 ANSI 15u 键盘按 t|y、g|h、v|b 分界切成左右两半，空格两段都留。
// 面板宽：左半 7.00u、右半 8.75u，合计 15.75u。
// 行1  7.00 + 8.00 = 15.00
// 行2  6.50 + 8.50 = 15.00
// 行3  6.75 + 8.25 = 15.00
// 行4  6.25 + 8.75 = 15.00
// 行5  6.25 + 8.75 = 15.00
val PC_KEY_ROWS_ANSI_LEFT: List<List<PcKey>> = listOf(
    // 行1  7.00u：  ` 1 2 3 4 5 6            （7 归右半）
    listOf(k("`", 41, 1f, "~"), k("1", 2, 1f, "!"), k("2", 3, 1f, "@"), k("3", 4, 1f, "#"),
           k("4", 5, 1f, "$"), k("5", 6, 1f, "%"), k("6", 7, 1f, "^")),
    // 行2  6.50u：  Tab(1.5) q w e r t     （y 归右半）
    listOf(k(R.string.pckb_key_tab, 15, 1.5f), k("q", 16), k("w", 17), k("e", 18),
           k("r", 19), k("t", 20)),
    // 行3  6.75u：  Caps(1.75) a s d f g    （h 归右半）
    listOf(k(R.string.pckb_key_caps, 58, 1.75f), k("a", 30), k("s", 31), k("d", 32),
           k("f", 33), k("g", 34)),
    // 行4  6.25u：  Shift(2.25) z x c v     （b 归右半）
    listOf(k(R.string.pckb_key_shift, 42, 2.25f), k("z", 44), k("x", 45), k("c", 46),
           k("v", 47)),
    // 行5  6.25u：  Ctrl(1.25) Super(1.25) Alt(1.25) 空格(2.5)
    listOf(k(R.string.pckb_key_ctrl, 29, 1.25f), k(R.string.pckb_key_super, 125, 1.25f),
           k(R.string.pckb_key_alt, 56, 1.25f), k(R.string.pckb_key_space, 57, 2.5f)),
)

val PC_KEY_ROWS_ANSI_RIGHT: List<List<PcKey>> = listOf(
    // 行1  8.00u：  7 8 9 0 - = ⌫(2u)
    listOf(k("7", 8, 1f, "&"), k("8", 9, 1f, "*"), k("9", 10, 1f, "("), k("0", 11, 1f, ")"),
           k("-", 12, 1f, "_"), k("=", 13, 1f, "+"), k(R.string.pckb_key_backspace, 14, 2f)),
    // 行2  8.50u：  y u i o p [ ] \(1.5)
    listOf(k("y", 21), k("u", 22), k("i", 23), k("o", 24), k("p", 25), k("[", 26, 1f, "{"),
           k("]", 27, 1f, "}"), k("\\", 43, 1.5f, "|")),
    // 行3  8.25u：  h j k l ; ' Enter(2.25)
    listOf(k("h", 35), k("j", 36), k("k", 37), k("l", 38), k(";", 39, 1f, ":"),
           k("'", 40, 1f, "\""), k(R.string.pckb_key_enter, 28, 2.25f)),
    // 行4  8.75u：  b n m , . / Shift(2.75)
    listOf(k("b", 48), k("n", 49), k("m", 50), k(",", 51, 1f, "<"), k(".", 52, 1f, ">"),
           k("/", 53, 1f, "?"), k(R.string.pckb_key_shift, 54, 2.75f)),
    // 行5  8.75u：  空格(5) AltGr(1.25) Super(1.25) Ctrl(1.25)
    listOf(k(R.string.pckb_key_space, 57, 5f), k(R.string.pckb_key_altgr, 100, 1.25f),
           k(R.string.pckb_key_super, 126, 1.25f), k(R.string.pckb_key_ctrl, 97, 1.25f)),
)

// cn101：右半每行首键相对右半面板左边缘（= 整键盘 6.25u 处）的偏移，单位 u。顺序与 PC_KEY_ROWS_ANSI_RIGHT 一致。
val PC_KEY_ROWS_ANSI_RIGHT_START: List<Float> = listOf(0.75f, 0.25f, 0.5f, 0f, 0f)
// 左半每行都从 0 起。
val PC_KEY_ROWS_ANSI_LEFT_START: List<Float> = List(5) { 0f }

// cn85：左右各 5 列、每格 1u；右半短行末格用 code 0 作不可点击的空白占位。
val PC_KEY_ROWS_SPLIT_LEFT: List<List<PcKey>> = listOf(
    listOf(
        k("1", 2, shifted = "!"), k("2", 3, shifted = "@"), k("3", 4, shifted = "#"),
        k("4", 5, shifted = "$"), k("5", 6, shifted = "%"),
    ),
    listOf(
        k("q", 16, shifted = "?"), k("w", 17, shifted = "!"), k("e", 18, shifted = "`"),
        k("r", 19, shifted = "····"), k("t", 20, shifted = "@"),
    ),
    listOf(
        k("a", 30, shifted = "\""), k("s", 31, shifted = "\""), k("d", 32, shifted = "("),
        k("f", 33, shifted = ")"), k("g", 34, shifted = "*"),
    ),
    listOf(
        k("'", 40), k("z", 44, shifted = "_"), k("x", 45, shifted = "="),
        k("c", 46, shifted = "/"), k("v", 47, shifted = "."),
    ),
    listOf(
        k("!@#", 200), k("123", 201), k(",", 51), k(R.string.pckb_key_space, 57, 2f),
    ),
)

val PC_KEY_ROWS_SPLIT_RIGHT: List<List<PcKey>> = listOf(
    listOf(
        k("6", 7, shifted = "^"), k("7", 8, shifted = "&"), k("8", 9, shifted = "*"),
        k("9", 10, shifted = "("), k("0", 11, shifted = ")"),
    ),
    listOf(
        k("y", 21, shifted = ":"), k("u", 22, shifted = ";"), k("i", 23, shifted = "&"),
        k("o", 24, shifted = "^"), k("p", 25, shifted = "~"),
    ),
    listOf(
        k("h", 35, shifted = "#"), k("j", 36, shifted = "%"), k("k", 37, shifted = "+"),
        k("l", 38, shifted = "-"), k("", 0),
    ),
    listOf(
        k("b", 48, shifted = "¥"), k("n", 49, shifted = "$"), k("m", 50, shifted = "₩"),
        k(R.string.pckb_key_backspace, 14), k("", 0),
    ),
    listOf(
        k(R.string.pckb_key_space, 57, 2f), k("。", 52), k(R.string.pckb_key_enter, 28, 2f),
    ),
)

val PC_KEY_ROWS_SYMBOL_LEFT: List<List<PcKey>> = listOf(
    listOf(
        k("1", 2, shifted = "!"), k("2", 3, shifted = "@"), k("3", 4, shifted = "#"),
        k("4", 5, shifted = "$"), k("5", 6, shifted = "%"),
    ),
    listOf(
        k("6", 7, shifted = "^"), k("7", 8, shifted = "&"), k("8", 9, shifted = "*"),
        k("9", 10, shifted = "("), k("0", 11, shifted = ")"),
    ),
    listOf(
        k("-", 12, shifted = "_"), k("=", 13, shifted = "+"), k("[", 26, shifted = "{"),
        k("]", 27, shifted = "}"), k("\\", 43, shifted = "|"),
    ),
    listOf(
        k(";", 39, shifted = ":"), k("'", 40, shifted = "\""), k(",", 51, shifted = "<"),
        k(".", 52, shifted = ">"), k("/", 53, shifted = "?"),
    ),
    listOf(
        k("ABC", 202), k("123", 201), k("", 0), k(R.string.pckb_key_space, 57, 2f),
    ),
)

val PC_KEY_ROWS_SYMBOL_RIGHT: List<List<PcKey>> = listOf(
    listOf(
        k("`", 41, shifted = "~"), k("", 0), k("", 0), k("", 0), k("", 0),
    ),
    listOf(
        k("", 0), k("", 0), k("", 0), k("", 0), k("", 0),
    ),
    listOf(
        k(R.string.pckb_key_esc, 1), k(R.string.pckb_key_tab, 15), k(R.string.pckb_key_ctrl, 29),
        k(R.string.pckb_key_shift, 42), k(R.string.pckb_key_backspace, 14),
    ),
    listOf(
        k(R.string.pckb_key_alt, 56), k(R.string.pckb_key_super, 125), k("↑", 103), k("↓", 108), k("←", 105),
    ),
    listOf(
        k(R.string.pckb_key_space, 57, 2f), k("→", 106), k(R.string.pckb_key_enter, 28, 2f),
    ),
)

val PC_KEY_ROWS_DIGIT_LEFT: List<List<PcKey>> = listOf(
    listOf(
        k("1", 2, shifted = "!"), k("2", 3, shifted = "@"), k("3", 4, shifted = "#"),
        k("4", 5, shifted = "$"), k("5", 6, shifted = "%"),
    ),
    listOf(
        k("6", 7, shifted = "^"), k("7", 8, shifted = "&"), k("8", 9, shifted = "*"),
        k("9", 10, shifted = "("), k("0", 11, shifted = ")"),
    ),
    listOf(k("F1", 59), k("F2", 60), k("F3", 61), k("F4", 62), k("F5", 63)),
    listOf(k("F6", 64), k("F7", 65), k("F8", 66), k("F9", 67), k("F10", 68)),
    listOf(k("ABC", 202), k("!@#", 200), k("-", 12), k(R.string.pckb_key_space, 57, 2f)),
)

val PC_KEY_ROWS_DIGIT_RIGHT: List<List<PcKey>> = listOf(
    listOf(
        k("F11", 87), k("F12", 88), k(R.string.pckb_key_ins, 110), k(R.string.pckb_key_del, 111),
        k(R.string.pckb_key_home, 102),
    ),
    listOf(
        k(R.string.pckb_key_end, 107), k(R.string.pckb_key_pgup, 104), k(R.string.pckb_key_pgdn, 109),
        k(R.string.pckb_key_caps, 58), k(R.string.pckb_key_backspace, 14),
    ),
    listOf(
        k("=", 13, shifted = "+"), k("[", 26, shifted = "{"), k("]", 27, shifted = "}"),
        k("\\", 43, shifted = "|"), k(";", 39, shifted = ":"),
    ),
    listOf(
        k("'", 40, shifted = "\""), k(",", 51, shifted = "<"), k("/", 53, shifted = "?"),
        k("`", 41, shifted = "~"), k("", 0),
    ),
    listOf(k(R.string.pckb_key_space, 57, 2f), k("。", 52), k(R.string.pckb_key_enter, 28, 2f)),
)

// Sticky modifiers are excluded: hiding a locked modifier would leave it pressed forever.
val PC_KEY_HIDDEN_GROUPS: Map<String, Set<Int>> = mapOf(
    "function" to ((59..68).toSet() + setOf(1, 87, 88)),
    "nav" to setOf(110, 111, 102, 107, 104, 109),
    "arrows" to setOf(103, 105, 108, 106),
)

val PC_KEY_GROUP_IDS: Map<Int, String> = mapOf(0 to "function", 1 to "nav", 2 to "arrows")

val PC_KEYS: Map<Int, PcKey> = PC_KEY_ROWS.flatten().associateBy { it.code }

fun pcKeyLabel(context: Context, code: Int): String {
    val key = PC_KEYS[code] ?: return code.toString()
    val text = if (key.labelRes != 0) context.getString(key.labelRes) else key.label
    return if (text.length == 1 && text[0].isLetter()) text.uppercase() else text
}
