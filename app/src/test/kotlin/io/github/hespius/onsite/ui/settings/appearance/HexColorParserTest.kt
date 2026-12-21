package io.github.hespius.onsite.ui.settings.appearance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Target API (implementer creates), package io.github.hespius.onsite.ui.settings.appearance:
 *  - `object HexColorParser { fun parse(text: String): Int?; fun format(argb: Int): String }`.
 *    `parse` returns the opaque ARGB (alpha 0xFF) for "#RRGGBB" or "RRGGBB" (case-insensitive, surrounding
 *    whitespace ignored) and null for anything else. `format` returns "#RRGGBB" in upper case.
 */
class HexColorParserTest {
    @Test
    fun acceptsHashPrefixedSixDigits() {
        assertEquals(0xFFE30613.toInt(), HexColorParser.parse("#E30613"))
    }

    @Test
    fun acceptsSixDigitsWithoutHash() {
        assertEquals(0xFF0B2A5B.toInt(), HexColorParser.parse("0B2A5B"))
    }

    @Test
    fun isCaseInsensitive() {
        assertEquals(0xFFB8F28B.toInt(), HexColorParser.parse("#b8f28b"))
        assertEquals(0xFFB8F28B.toInt(), HexColorParser.parse("b8F28b"))
    }

    @Test
    fun ignoresSurroundingWhitespace() {
        assertEquals(0xFF7CC7FF.toInt(), HexColorParser.parse("  #7CC7FF "))
    }

    @Test
    fun rejectsWrongLengths() {
        assertNull(HexColorParser.parse("#FFF"))
        assertNull(HexColorParser.parse("#E3061"))
        assertNull(HexColorParser.parse("#E306133"))
        assertNull(HexColorParser.parse("#80E30613"))
    }

    @Test
    fun rejectsNonHexCharacters() {
        assertNull(HexColorParser.parse("#GGGGGG"))
        assertNull(HexColorParser.parse("#E3061Z"))
    }

    @Test
    fun rejectsEmptyAndHashOnlyAndDoubleHash() {
        assertNull(HexColorParser.parse(""))
        assertNull(HexColorParser.parse("#"))
        assertNull(HexColorParser.parse("##E30613"))
    }

    @Test
    fun parsedColorIsAlwaysOpaque() {
        assertEquals(0xFF, HexColorParser.parse("000000")!! ushr 24 and 0xFF)
    }

    @Test
    fun formatsAsUpperCaseHashSixDigits() {
        assertEquals("#B8F28B", HexColorParser.format(0xFFB8F28B.toInt()))
        assertEquals("#000001", HexColorParser.format(0xFF000001.toInt()))
    }
}
