package com.droiddeck.launcher.input

class HeldInput(private val emit: (Int, Boolean) -> Unit) {
    private val owners = IntArray(768)

    @Synchronized
    fun set(source: Int, code: Int, down: Boolean) {
        if (code !in owners.indices) return
        val before = owners[code]
        val after = if (down) before or source else before and source.inv()
        owners[code] = after
        android.util.Log.i("DDPTR2", "t=${android.os.SystemClock.uptimeMillis()} " +
            "heldSet source=$source code=0x${code.toString(16)} down=$down " +
            "before=0x${before.toString(16)} after=0x${after.toString(16)} " +
            "emit=${(before == 0) != (after == 0)} " +
            "btnLeft=0x${(after and 0x110).toString(16)}")
        if ((before == 0) != (after == 0)) emit(code, after != 0)
    }

    @Synchronized
    fun release(source: Int) {
        for (code in owners.indices) if (owners[code] and source != 0) set(source, code, false)
    }

    @Synchronized
    fun clear() {
        for (code in owners.indices) if (owners[code] != 0) {
            owners[code] = 0
            emit(code, false)
        }
    }
}
