package io.github.hespius.onsite.ui.settings.appearance

private const val HEX_DIGITS = 6
private const val OPAQUE = 0xFF000000.toInt()
private const val RGB_MASK = 0xFFFFFF
private const val HEX_RADIX = 16

/** Parses and formats the "#RRGGBB" text of the company colour field. */
object HexColorParser {
    /** Opaque ARGB for "#RRGGBB" or "RRGGBB" (any case, surrounding spaces ignored), or null for anything else. */
    fun parse(text: String): Int? {
        val digits = text.trim().removePrefix("#")
        if (digits.length != HEX_DIGITS || !digits.all(::isHexDigit)) return null
        return OPAQUE or digits.toInt(HEX_RADIX)
    }

    /** "#RRGGBB" in upper case; the alpha channel is dropped. */
    fun format(argb: Int): String = "#%06X".format(argb and RGB_MASK)
}

private fun isHexDigit(c: Char): Boolean = c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'
