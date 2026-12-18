package com.premiant.samsungremote

/** One remote button: the Wi-Fi key name and the Samsung IR command byte (address 0x07). */
data class Key(val wifi: String, val ir: Int)

object Keys {
    val Power = Key("KEY_POWER", 0x02)
    val Source = Key("KEY_SOURCE", 0x01)
    val Mute = Key("KEY_MUTE", 0x0F)
    val VolUp = Key("KEY_VOLUP", 0x07)
    val VolDown = Key("KEY_VOLDOWN", 0x0B)
    val ChUp = Key("KEY_CHUP", 0x12)
    val ChDown = Key("KEY_CHDOWN", 0x10)
    val Up = Key("KEY_UP", 0x60)
    val Down = Key("KEY_DOWN", 0x61)
    val Left = Key("KEY_LEFT", 0x65)
    val Right = Key("KEY_RIGHT", 0x62)
    val Ok = Key("KEY_ENTER", 0x68)
    val Back = Key("KEY_RETURN", 0x58)
    val Home = Key("KEY_HOME", 0x79)
    val Menu = Key("KEY_MENU", 0x1A)
    val Info = Key("KEY_INFO", 0x1F)
    val Exit = Key("KEY_EXIT", 0x2D)
    val Guide = Key("KEY_GUIDE", 0x4F)

    val all: List<Key> get() = listOf(
        Power, Source, Mute, VolUp, VolDown, ChUp, ChDown, Up, Down, Left, Right, Ok,
        Back, Home, Menu, Info, Exit, Guide,
    ) + Digits

    val Digits = listOf(
        Key("KEY_0", 0x11), Key("KEY_1", 0x04), Key("KEY_2", 0x05), Key("KEY_3", 0x06),
        Key("KEY_4", 0x08), Key("KEY_5", 0x09), Key("KEY_6", 0x0A), Key("KEY_7", 0x0C),
        Key("KEY_8", 0x0D), Key("KEY_9", 0x0E),
    )

    /** App IDs for the Tizen "ed.apps.launch" deep link. */
    val Apps = listOf(
        "YouTube" to "111299001912",
        "Netflix" to "11101200001",
        "Prime" to "3201512006785",
    )
}
