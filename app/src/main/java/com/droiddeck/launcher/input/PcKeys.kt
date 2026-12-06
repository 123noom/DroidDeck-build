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

// cn102：左右两半各 7.50u，标点统一收进右半的「符」键。
val PC_KEY_ROWS_ANSI_LEFT: List<List<PcKey>> = listOf(
    // 行1  7.20u：  1 2 3 4 5 6
    listOf(k("1", 2, 1.2f), k("2", 3, 1.2f), k("3", 4, 1.2f), k("4", 5, 1.2f),
           k("5", 6, 1.2f), k("6", 7, 1.2f)),
    // 行2  7.25u：  Tab(1.25) q w e r t
    listOf(k(R.string.pckb_key_tab, 15, 1.25f), k("q", 16, 1.2f), k("w", 17, 1.2f),
           k("e", 18, 1.2f), k("r", 19, 1.2f), k("t", 20, 1.2f)),
    // 行3  7.50u：  Caps(1.50) a s d f g
    listOf(k(R.string.pckb_key_caps, 58, 1.50f), k("a", 30, 1.2f), k("s", 31, 1.2f),
           k("d", 32, 1.2f), k("f", 33, 1.2f), k("g", 34, 1.2f)),
    // 行4  6.55u：  LShift(1.75) z x c v
    listOf(k(R.string.pckb_key_shift, 42, 1.75f), k("z", 44, 1.2f), k("x", 45, 1.2f),
           k("c", 46, 1.2f), k("v", 47, 1.2f)),
    // 行5  7.50u：  Ctrl(1.25) Super(1.25) Alt(1.25) 空格(3.75)
    listOf(k(R.string.pckb_key_ctrl, 29, 1.25f), k(R.string.pckb_key_super, 125, 1.25f),
           k(R.string.pckb_key_alt, 56, 1.25f), k(R.string.pckb_key_space, 57, 3.75f)),
)

val PC_KEY_ROWS_ANSI_RIGHT: List<List<PcKey>> = listOf(
    // 行1  7.50u：  7 8 9 0 Backspace(2.70)
    listOf(k("7", 8, 1.2f), k("8", 9, 1.2f), k("9", 10, 1.2f), k("0", 11, 1.2f),
           k(R.string.pckb_key_backspace, 14, 2.70f)),
    // 行2  7.20u：  y u i o p 符
    listOf(k("y", 21, 1.2f), k("u", 22, 1.2f), k("i", 23, 1.2f), k("o", 24, 1.2f),
           k("p", 25, 1.2f), k("符", 0, 1.2f)),
    // 行3  7.30u：  h j k l Enter(2.50)
    listOf(k("h", 35, 1.2f), k("j", 36, 1.2f), k("k", 37, 1.2f), k("l", 38, 1.2f),
           k(R.string.pckb_key_enter, 28, 2.50f)),
    // 行4  7.50u：  b n m RShift(3.90)
    listOf(k("b", 48, 1.2f), k("n", 49, 1.2f), k("m", 50, 1.2f),
           k(R.string.pckb_key_shift, 54, 3.90f)),
    // 行5  7.50u：  空格(3.75) AltGr(1.25) Super(1.25) Ctrl(1.25)
    listOf(k(R.string.pckb_key_space, 57, 3.75f), k(R.string.pckb_key_altgr, 100, 1.25f),
           k(R.string.pckb_key_super, 126, 1.25f), k(R.string.pckb_key_ctrl, 97, 1.25f)),
)

// cn102：右半每行首键相对右半面板左边缘的偏移，单位 u。顺序与 PC_KEY_ROWS_ANSI_RIGHT 一致。
val PC_KEY_ROWS_ANSI_RIGHT_START: List<Float> = listOf(0f, 0.30f, 0.20f, 0f, 0f)
// 左半每行都从 0 起。
val PC_KEY_ROWS_ANSI_LEFT_START: List<Float> = List(5) { 0f }

data class PcSymbol(val label: String, val code: Int, val shift: Boolean)

val PC_SYMBOL_KEYS: List<PcSymbol> = listOf(
    PcSymbol("`", 41, false), PcSymbol("~", 41, true), PcSymbol("!", 2, true), PcSymbol("@", 3, true),
    PcSymbol("#", 4, true), PcSymbol("$", 5, true), PcSymbol("%", 6, true), PcSymbol("^", 7, true),
    PcSymbol("&", 8, true), PcSymbol("*", 9, true), PcSymbol("(", 10, true), PcSymbol(")", 11, true),
    PcSymbol("-", 12, false), PcSymbol("_", 12, true), PcSymbol("=", 13, false), PcSymbol("+", 13, true),
    PcSymbol("[", 26, false), PcSymbol("{", 26, true), PcSymbol("]", 27, false), PcSymbol("}", 27, true),
    PcSymbol("\\", 43, false), PcSymbol("|", 43, true), PcSymbol(";", 39, false), PcSymbol(":", 39, true),
    PcSymbol("\"", 40, true), PcSymbol("'", 40, false), PcSymbol(",", 51, false), PcSymbol("<", 51, true),
    PcSymbol(".", 52, false), PcSymbol(">", 52, true), PcSymbol("/", 53, false), PcSymbol("?", 53, true),
)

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
