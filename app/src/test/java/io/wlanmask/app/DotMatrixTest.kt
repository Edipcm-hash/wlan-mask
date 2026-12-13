package io.wlanmask.app

import io.wlanmask.app.ui.glyph.DotMatrix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 20 checks over the dot-matrix renderer that powers the entire UI. */
class DotMatrixTest {

    @Test
    fun rasterizeHasSevenRows() {
        assertEquals(7, DotMatrix.rasterize("A").size)
    }

    @Test
    fun glyphWidthIsFiveColumns() {
        assertEquals(5, DotMatrix.rasterize("A")[0].size)
    }

    @Test
    fun spacingWidensTheFrame() {
        val tight = DotMatrix.rasterize("AB", 0)[0].size
        val spaced = DotMatrix.rasterize("AB", 2)[0].size
        assertEquals(tight + 2, spaced)
    }

    @Test
    fun widthMatchesRasterizedFrame() {
        val text = "W-LAN//MASK"
        assertEquals(DotMatrix.rasterize(text, 1)[0].size, DotMatrix.width(text, 1))
    }

    @Test
    fun emptyStringHasNoRows() {
        assertTrue(DotMatrix.rasterize("")[0].isEmpty())
    }

    @Test
    fun spaceGlyphIsBlank() {
        DotMatrix.rasterize(" ").forEach { row -> row.forEach { assertFalse(it) } }
    }

    @Test
    fun lowercaseIsUppercased() {
        val lower = DotMatrix.rasterize("abc")
        val upper = DotMatrix.rasterize("ABC")
        assertEquals(upper.map { it.toList() }, lower.map { it.toList() })
    }

    @Test
    fun unknownCharacterFallsBackToBlank() {
        val rows = DotMatrix.rasterize("~")
        assertEquals(7, rows.size)
        rows.forEach { row -> row.forEach { assertFalse(it) } }
    }

    @Test
    fun everyLetterGlyphHasPixels() {
        ('A'..'Z').forEach { c ->
            assertTrue("glyph $c is blank", DotMatrix.rasterize(c.toString()).any { row -> row.any { it } })
        }
    }

    @Test
    fun everyDigitGlyphHasPixels() {
        ('0'..'9').forEach { c ->
            assertTrue("digit $c is blank", DotMatrix.rasterize(c.toString()).any { row -> row.any { it } })
        }
    }

    @Test
    fun slashGlyphIsRecognized() {
        assertTrue(DotMatrix.hasGlyph('/'))
    }

    @Test
    fun allBrandingCharsAreSupported() {
        "W-LAN//MASK".forEach { assertTrue("missing $it", DotMatrix.hasGlyph(it)) }
    }

    @Test
    fun asciiRendererUsesOnOffChars() {
        val ascii = DotMatrix.toAscii("A", on = '#', off = '.')
        assertTrue(ascii.contains('#'))
        assertTrue(ascii.contains('.'))
        assertEquals(7, ascii.split('\n').size)
    }

    @Test
    fun asciiRowsHaveEqualLength() {
        val rows = DotMatrix.toAscii("WLM").split('\n')
        assertEquals(1, rows.map { it.length }.distinct().size)
    }

    @Test
    fun glyphHeightConstantIsSeven() {
        assertEquals(7, DotMatrix.GLYPH_H)
        assertEquals(5, DotMatrix.GLYPH_W)
    }

    @Test
    fun multiCharFrameWidthGrowsLinearly() {
        assertEquals(DotMatrix.width("A") * 2 + 1, DotMatrix.width("AA"))
    }

    @Test
    fun onMatrixHasNoEmptyRowsForSolidGlyph() {
        val rows = DotMatrix.toAscii("I").split('\n')
        rows.forEach { assertTrue(it.isNotBlank()) }
    }

    @Test
    fun hashGlyphIsSupported() {
        assertTrue(DotMatrix.hasGlyph('#'))
    }

    @Test
    fun percentGlyphIsSupported() {
        assertTrue(DotMatrix.hasGlyph('%'))
    }
}
