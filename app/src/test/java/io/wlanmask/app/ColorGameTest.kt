package io.wlanmask.app

import io.wlanmask.app.content.ColorGame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 16 checks over the "play with me" colour game state machine. */
class ColorGameTest {

    private fun fresh() = ColorGame(seed = 42L).start()

    @Test
    fun startBuildsABoard() {
        val s = fresh()
        assertEquals(1, s.round)
        assertEquals(0, s.score)
        assertTrue(s.balls.isNotEmpty())
        assertFalse(s.gameOver)
    }

    @Test
    fun targetExistsAmongBalls() {
        val s = fresh()
        assertTrue(s.balls.any { it.color.name == s.target.name })
    }

    @Test
    fun initialBoardHasFourBalls() {
        assertEquals(4, fresh().balls.size)
    }

    @Test
    fun correctTapScores() {
        val game = ColorGame(seed = 7)
        val s = game.start()
        val targetBall = s.balls.first { it.color.name == s.target.name }
        val next = game.tap(s, targetBall.id)
        assertTrue(next.score > 0)
        assertEquals(2, next.round)
    }

    @Test
    fun correctTapAdvancesRound() {
        val game = ColorGame(seed = 7)
        var s = game.start()
        repeat(3) {
            val ball = s.balls.first { it.color.name == s.target.name }
            s = game.tap(s, ball.id)
        }
        assertEquals(4, s.round)
    }

    @Test
    fun wrongTapEndsGame() {
        val game = ColorGame(seed = 9)
        val s = game.start()
        val wrong = s.balls.first { it.color.name != s.target.name }
        val next = game.tap(s, wrong.id)
        assertTrue(next.gameOver)
        assertEquals(false, next.lastTapCorrect)
    }

    @Test
    fun timeoutEndsGame() {
        val game = ColorGame(seed = 3)
        val s = game.start()
        val next = game.tick(s, now = System.currentTimeMillis() + 10_000)
        assertTrue(next.gameOver)
        assertTrue(next.message.contains("TIMEOUT"))
    }

    @Test
    fun durationDecreasesWithRounds() {
        val game = ColorGame()
        assertTrue(game.durationFor(1) > game.durationFor(5))
        assertTrue(game.durationFor(5) > game.durationFor(10))
    }

    @Test
    fun durationHasFloor() {
        val game = ColorGame()
        assertEquals(1200L, game.durationFor(50))
    }

    @Test
    fun ballCountGrows() {
        val game = ColorGame()
        assertTrue(game.ballCountFor(1) <= game.ballCountFor(5))
        assertTrue(game.ballCountFor(5) <= 25)
    }

    @Test
    fun ballCountCappedAt25() {
        assertEquals(25, ColorGame().ballCountFor(20))
    }

    @Test
    fun bestScoreSurvivesGameOver() {
        val game = ColorGame(seed = 11)
        var s = game.start()
        val ball = s.balls.first { it.color.name == s.target.name }
        s = game.tap(s, ball.id)
        val scored = s.score
        val wrong = s.balls.first { it.color.name != s.target.name }
        s = game.tap(s, wrong.id)
        assertEquals(scored, s.best)
    }

    @Test
    fun tapAfterGameOverIsIgnored() {
        val game = ColorGame(seed = 13)
        var s = game.start()
        val wrong = s.balls.first { it.color.name != s.target.name }
        s = game.tap(s, wrong.id)
        val again = game.tap(s, wrong.id)
        assertEquals(s, again)
    }

    @Test
    fun remainingTimeNeverNegative() {
        val game = ColorGame(seed = 17)
        val s = game.start()
        assertEquals(0L, game.remainingMs(s, now = System.currentTimeMillis() + 60_000))
    }

    @Test
    fun everyRoundHasExactlyOneTarget() {
        val game = ColorGame(seed = 21)
        var s = game.start()
        repeat(5) {
            assertEquals(1, s.balls.count { it.color.name == s.target.name })
            s = game.tap(s, s.balls.first { it.color.name == s.target.name }.id)
        }
    }

    @Test
    fun paletteHasEightColours() {
        assertEquals(8, ColorGame.DEFAULT.size)
        assertNotNull(ColorGame.DEFAULT.firstOrNull { it.name == "BLUE" })
    }
}
