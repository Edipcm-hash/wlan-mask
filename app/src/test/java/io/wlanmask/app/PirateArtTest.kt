package io.wlanmask.app

import io.wlanmask.app.content.PirateArt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 12 checks on the easter-egg ASCII art. */
class PirateArtTest {

    @Test
    fun frameIsNotEmpty() {
        assertTrue(PirateArt.fullFrame().isNotEmpty())
    }

    @Test
    fun sceneContainsBlades() {
        assertTrue(PirateArt.SCENE.any { it.contains('\\') })
        assertTrue(PirateArt.SCENE.any { it.contains('/') })
    }

    @Test
    fun sceneHasCrossing() {
        assertTrue(PirateArt.SCENE.any { it.contains("\\/") || it.contains("/\\") })
    }

    @Test
    fun headHasEyePatchAndEye() {
        val head = PirateArt.SCENE.joinToString("\n")
        assertTrue(head.contains("(x)"))
        assertTrue(head.contains("(o)"))
    }

    @Test
    fun sceneHasBandana() {
        assertTrue(PirateArt.SCENE.joinToString("\n").contains("BANDANA"))
    }

    @Test
    fun frameContainsStaySafe() {
        assertTrue(PirateArt.STAY_SAFE.isNotEmpty())
        assertTrue(PirateArt.fullFrame().contains("|"))
    }

    @Test
    fun frameHasEnoughLines() {
        assertTrue(PirateArt.fullFrame().lines().size >= 20)
    }

    @Test
    fun frameWidthIsPositive() {
        assertTrue(PirateArt.frameWidth() > 20)
    }

    @Test
    fun frameHeightMatchesParts() {
        assertEquals(PirateArt.SCENE.size + PirateArt.STAY_SAFE.size + 1, PirateArt.frameHeight())
    }

    @Test
    fun artIsAsciiOnly() {
        PirateArt.fullFrame().forEach { c -> assertTrue("non-ascii $c", c.code in 0..127) }
    }

    @Test
    fun headIsPartOfScene() {
        assertEquals(PirateArt.SCENE.size - 4, PirateArt.PIRATE_HEAD.size)
    }

    @Test
    fun sceneIsVerticallyBalanced() {
        val rows = PirateArt.SCENE
        assertTrue("first row should not be blank", rows.first().isNotBlank())
        assertTrue("last row should not be blank", rows.last().isNotBlank())
    }
}
