package com.premiant.samsungremote

import android.content.Context
import android.hardware.ConsumerIrManager

/** Samsung32 IR protocol (38 kHz, LSB first, address sent twice, command + inverted command). */
class SamsungIr(ctx: Context) {
    private val mgr = ctx.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager

    val available: Boolean get() = mgr?.hasIrEmitter() == true

    private var toggle = 0

    fun send(code: IrCode) {
        val m = mgr ?: return
        if (!m.hasIrEmitter()) return
        toggle = toggle xor 1
        val (freq, pattern) = IrEncoder.encode(code, toggle)
        try {
            m.transmit(freq, pattern)
        } catch (_: Exception) {
        }
    }

    fun send(cmd: Int, addr: Int = 0x07) {
        val m = mgr ?: return
        if (!m.hasIrEmitter()) return
        val frame = intArrayOf(addr, addr, cmd, cmd.inv() and 0xFF)
        val pattern = ArrayList<Int>(70)
        pattern += 4500; pattern += 4500
        for (byte in frame) {
            for (bit in 0 until 8) {
                pattern += 560
                pattern += if ((byte shr bit) and 1 == 1) 1690 else 560
            }
        }
        pattern += 560 // stop bit
        try {
            m.transmit(38000, pattern.toIntArray())
        } catch (_: Exception) {
        }
    }
}
