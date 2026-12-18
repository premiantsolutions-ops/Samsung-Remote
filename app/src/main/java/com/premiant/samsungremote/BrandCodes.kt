package com.premiant.samsungremote

sealed interface IrCode
data class Samsung32(val addr: Int, val cmd: Int) : IrCode
data class Nec(val addr: Int, val cmd: Int) : IrCode
data class Sony12(val cmd: Int, val addr: Int = 1) : IrCode
data class Rc5(val addr: Int, val cmd: Int) : IrCode

/** A TV brand: IR code for each remote button, keyed by the same names as [Keys] (KEY_POWER ...). */
class Brand(val id: String, val name: String, val codes: Map<String, IrCode>)

object Brands {
    private fun brand(
        id: String,
        name: String,
        make: (Int) -> IrCode,
        digit: (Int) -> Int,
        vararg keys: Pair<String, Int>,
    ): Brand {
        val m = LinkedHashMap<String, IrCode>()
        for ((k, v) in keys) m[k] = make(v)
        for (n in 0..9) m["KEY_$n"] = make(digit(n))
        return Brand(id, name, m)
    }

    private val samsung = Brand("samsung", "Samsung", Keys.all.associate { it.wifi to Samsung32(7, it.ir) })

    // Codes below come from the open probonopd/irdb database (device numbers: LG 4, Sony 1, Philips 0, Toshiba 64).
    private val lg = brand(
        "lg", "LG", { Nec(4, it) }, { 16 + it },
        "KEY_POWER" to 8, "KEY_MUTE" to 9, "KEY_VOLUP" to 2, "KEY_VOLDOWN" to 3,
        "KEY_CHUP" to 0, "KEY_CHDOWN" to 1, "KEY_UP" to 64, "KEY_DOWN" to 65,
        "KEY_LEFT" to 7, "KEY_RIGHT" to 6, "KEY_ENTER" to 68, "KEY_RETURN" to 40,
        "KEY_MENU" to 67, "KEY_HOME" to 124, "KEY_INFO" to 170, "KEY_SOURCE" to 11,
        "KEY_EXIT" to 91,
    )

    private val sony = brand(
        "sony", "Sony", { Sony12(it) }, { if (it == 0) 9 else it - 1 },
        "KEY_POWER" to 21, "KEY_MUTE" to 20, "KEY_VOLUP" to 18, "KEY_VOLDOWN" to 19,
        "KEY_CHUP" to 16, "KEY_CHDOWN" to 17, "KEY_UP" to 116, "KEY_DOWN" to 117,
        "KEY_LEFT" to 52, "KEY_RIGHT" to 51, "KEY_ENTER" to 101, "KEY_MENU" to 96,
        "KEY_INFO" to 58, "KEY_SOURCE" to 37, "KEY_EXIT" to 99,
    )

    private val philips = brand(
        "philips", "Philips", { Rc5(0, it) }, { it },
        "KEY_POWER" to 12, "KEY_MUTE" to 13, "KEY_VOLUP" to 16, "KEY_VOLDOWN" to 17,
        "KEY_CHUP" to 32, "KEY_CHDOWN" to 33, "KEY_UP" to 28, "KEY_DOWN" to 29,
        "KEY_LEFT" to 44, "KEY_RIGHT" to 43, "KEY_MENU" to 46, "KEY_SOURCE" to 56,
    )

    private val toshiba = brand(
        "toshiba", "Toshiba", { Nec(0x40, it) }, { it },
        "KEY_POWER" to 18, "KEY_MUTE" to 16, "KEY_VOLUP" to 26, "KEY_VOLDOWN" to 30,
        "KEY_CHUP" to 27, "KEY_CHDOWN" to 31, "KEY_UP" to 27, "KEY_DOWN" to 31,
        "KEY_LEFT" to 30, "KEY_RIGHT" to 26, "KEY_ENTER" to 128, "KEY_MENU" to 128,
        "KEY_EXIT" to 88, "KEY_SOURCE" to 15,
    )

    val all: List<Brand> = listOf(samsung, lg, sony, philips, toshiba)
}

object IrEncoder {
    /** Returns (carrier Hz, mark/space pattern in µs). */
    fun encode(c: IrCode, toggle: Int): Pair<Int, IntArray> = when (c) {
        is Samsung32 -> 38000 to necLike(intArrayOf(c.addr, c.addr, c.cmd, c.cmd.inv() and 0xFF), 4500, 4500)
        is Nec -> 38000 to necLike(intArrayOf(c.addr, c.addr.inv() and 0xFF, c.cmd, c.cmd.inv() and 0xFF), 9000, 4500)
        is Sony12 -> 40000 to sony(c.cmd, c.addr)
        is Rc5 -> 36000 to rc5(c.addr, c.cmd, toggle)
    }

    private fun necLike(bytes: IntArray, hdrMark: Int, hdrSpace: Int): IntArray {
        val p = ArrayList<Int>(70)
        p.add(hdrMark)
        p.add(hdrSpace)
        for (b in bytes) {
            for (i in 0 until 8) {
                p.add(560)
                p.add(if ((b shr i) and 1 == 1) 1690 else 560)
            }
        }
        p.add(560)
        return p.toIntArray()
    }

    // Sony SIRC 12-bit: 7 command bits then 5 address bits, LSB first; sent 3 times, 45 ms apart.
    private fun sony(cmd: Int, addr: Int): IntArray {
        val out = ArrayList<Int>()
        repeat(3) {
            val frame = ArrayList<Int>()
            frame.add(2400)
            frame.add(600)
            for (i in 0 until 7) {
                frame.add(if ((cmd shr i) and 1 == 1) 1200 else 600)
                frame.add(600)
            }
            for (i in 0 until 5) {
                frame.add(if ((addr shr i) and 1 == 1) 1200 else 600)
                frame.add(600)
            }
            frame.removeAt(frame.size - 1) // end on a mark, then pad the gap
            frame.add(45000 - frame.sum())
            out.addAll(frame)
        }
        return out.toIntArray()
    }

    private fun rc5(addr: Int, cmd: Int, toggle: Int): IntArray {
        val u = 889
        val bits = ArrayList<Int>()
        bits.add(1)
        bits.add(if (cmd >= 64) 0 else 1) // field bit: inverted 7th command bit
        bits.add(toggle and 1)
        for (i in 4 downTo 0) bits.add((addr shr i) and 1)
        for (i in 5 downTo 0) bits.add((cmd shr i) and 1)
        val halves = ArrayList<Pair<Boolean, Int>>()
        for (b in bits) {
            if (b == 1) {
                halves.add(false to u)
                halves.add(true to u)
            } else {
                halves.add(true to u)
                halves.add(false to u)
            }
        }
        val out = ArrayList<Int>()
        var level: Boolean? = null
        var dur = 0
        for ((lvl, d) in halves) {
            if (level == null) {
                if (!lvl) continue
                level = lvl
                dur = d
            } else if (lvl == level) {
                dur += d
            } else {
                out.add(dur)
                level = lvl
                dur = d
            }
        }
        if (level == true) out.add(dur)
        return out.toIntArray()
    }
}
