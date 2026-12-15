package `in`.kaksha.app.data

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * SM-2 spaced repetition (the SuperMemo-2 algorithm behind Anki).
 * grade: 0 = forgot, 3 = hard, 4 = good, 5 = easy.
 */
object Srs {
    const val DAY_MS = 24L * 60 * 60 * 1000

    data class Next(val ease: Double, val intervalDays: Int, val reps: Int, val dueAt: Long)

    fun review(card: Card, grade: Int, now: Long = System.currentTimeMillis()): Next {
        if (grade < 3) {
            // Lapse: see it again in 10 minutes, restart the ladder.
            return Next(max(1.3, card.ease - 0.2), 0, 0, now + 10 * 60 * 1000)
        }
        val reps = card.reps + 1
        val interval = when (reps) {
            1 -> 1
            2 -> 3
            else -> (card.intervalDays * card.ease).roundToInt().coerceAtLeast(card.intervalDays + 1)
        }
        val ease = max(1.3, card.ease + (0.1 - (5 - grade) * (0.08 + (5 - grade) * 0.02)))
        return Next(ease, interval, reps, now + interval * DAY_MS)
    }

    /** Quiz mistakes make a topic's cards due again now, so weak topics come back in "Today's revision". */
    fun weakenForQuiz(scorePct: Int): Boolean = scorePct < 60
}
