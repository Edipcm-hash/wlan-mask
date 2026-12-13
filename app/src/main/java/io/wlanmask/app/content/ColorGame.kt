package io.wlanmask.app.content

import kotlin.math.max
import kotlin.math.min

/**
 * "PLAY WITH ME" color game: a target colour name is shown, the grid contains one
 * matching ball among distractors. Correct taps advance and speed the round up.
 * Pure state machine — the Compose layer only renders [State] and forwards taps.
 */
class ColorGame(seed: Long = System.currentTimeMillis(), private val palette: List<GameColor> = DEFAULT) {

    data class GameColor(val name: String, val argb: Int)

    data class Ball(val id: Int, val color: GameColor)

    data class State(
        val round: Int = 1,
        val score: Int = 0,
        val best: Int = 0,
        val target: GameColor = DEFAULT[0],
        val balls: List<Ball> = emptyList(),
        val roundDurationMs: Long = 3000,
        val revealed: Boolean = false,
        val gameOver: Boolean = false,
        val message: String = "",
        val lastTapCorrect: Boolean? = null,
    )

    private val rnd = java.util.Random(seed)
    private var targetIndex = 0
    private var roundStart = 0L

    fun start(): State {
        targetIndex = rnd.nextInt(palette.size)
        val balls = makeBalls(round = 1, target = targetIndex)
        roundStart = System.currentTimeMillis()
        return State(
            round = 1,
            target = palette[targetIndex],
            balls = balls,
            roundDurationMs = durationFor(1),
            message = "TAP THE COLOR",
        )
    }

    /** Difficulty curve: 3.0s → 1.2s, grid 4 → 25 balls. */
    fun durationFor(round: Int): Long = (3000L - (round - 1) * 120L).coerceAtLeast(1200L)

    fun ballCountFor(round: Int): Int {
        val side = min(5, 2 + (round / 2))
        return side * side
    }

    private fun makeBalls(round: Int, target: Int): List<Ball> {
        val count = ballCountFor(round)
        val targetAt = rnd.nextInt(count)
        val out = ArrayList<Ball>(count)
        repeat(count) { i ->
            val color = if (i == targetAt) {
                palette[target]
            } else {
                var pick = rnd.nextInt(palette.size)
                var guard = 0
                while (pick == target && guard++ < 12) pick = rnd.nextInt(palette.size)
                palette[pick]
            }
            out.add(Ball(i, color))
        }
        return out
    }

    /** Handles a tap on [ballId]; returns the new state. */
    fun tap(state: State, ballId: Int): State {
        if (state.gameOver || state.revealed) return state
        val ball = state.balls.firstOrNull { it.id == ballId } ?: return state
        return if (ball.color.name == state.target.name) {
            val nextRound = state.round + 1
            targetIndex = rnd.nextInt(palette.size)
            State(
                round = nextRound,
                score = state.score + 10 * nextRound,
                best = max(state.best, state.score + 10 * nextRound),
                target = palette[targetIndex],
                balls = makeBalls(nextRound, targetIndex),
                roundDurationMs = durationFor(nextRound),
                message = "NICE",
                lastTapCorrect = true,
            ).also { roundStart = System.currentTimeMillis() }
        } else {
            State(
                round = state.round,
                score = state.score,
                best = max(state.best, state.score),
                target = state.target,
                balls = state.balls,
                roundDurationMs = state.roundDurationMs,
                revealed = true,
                gameOver = true,
                message = "WRONG · ${state.target.name}",
                lastTapCorrect = false,
            )
        }
    }

    /** Called by the UI timer; ends the round when time runs out. */
    fun tick(state: State, now: Long = System.currentTimeMillis()): State {
        if (state.gameOver || state.revealed) return state
        if (roundStart == 0L) return state
        return if (now - roundStart >= state.roundDurationMs) {
            state.copy(
                revealed = true,
                gameOver = true,
                message = "TIMEOUT · ${state.target.name}",
                best = max(state.best, state.score),
            )
        } else {
            state
        }
    }

    fun remainingMs(state: State, now: Long = System.currentTimeMillis()): Long =
        (state.roundDurationMs - (now - roundStart)).coerceIn(0, state.roundDurationMs)

    companion object {
        val DEFAULT = listOf(
            GameColor("BLUE", 0xFF2F6BFF.toInt()),
            GameColor("RED", 0xFFFF3B5C.toInt()),
            GameColor("GREEN", 0xFF2ECC71.toInt()),
            GameColor("YELLOW", 0xFFF5C518.toInt()),
            GameColor("PURPLE", 0xFF9B59B6.toInt()),
            GameColor("ORANGE", 0xFFFF8A2B.toInt()),
            GameColor("CYAN", 0xFF29D3E0.toInt()),
            GameColor("PINK", 0xFFFF69B4.toInt()),
        )
    }
}
