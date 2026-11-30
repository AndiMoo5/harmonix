package de.andimoo5.harmonix.engine

import de.andimoo5.harmonix.music.Duration
import de.andimoo5.harmonix.music.Melody
import de.andimoo5.harmonix.music.Rational
import de.andimoo5.harmonix.music.TimeSignature

/**
 * A span of the melody that belongs together: one phrase.
 *
 * The indices refer to [Melody.soundingNotes], so a phrase is described by the
 * first and the last note of its span and needs no separate time arithmetic.
 */
data class Phrase(
    val start: Int,
    val end: Int
) {
    init {
        require(start <= end) { "A phrase needs start <= end, was $start..$end." }
    }

    /** Number of notes in the phrase. */
    val length: Int get() = end - start + 1
}

/**
 * Finds the phrase boundaries of a melody.
 *
 * A phrase ends where the music breathes, and the melody itself says where that
 * is: after a rest, at a bar line that closes a sufficiently long note, and always
 * at the very end. A setting needs those boundaries, because a cadence belongs at
 * a phrase end and nowhere else.
 *
 * The rules are deliberately conservative. A phrase that is only a suspicion is
 * not used: a wrong phrase boundary puts a cadence charge in the middle of a
 * flowing line and makes the setting worse.
 */
object Phrases {

    /** Shortest note that may end a phrase at a bar line. */
    val defaultMinimumEndLength: Rational = Duration.HALF

    /** Fewest notes a phrase may have, so that a cadence lands on a real phrase. */
    const val defaultMinimumNotes: Int = 2

    /**
     * Splits [melody] into phrases.
     *
     * A phrase ends after note `i` when
     * - `i` is the last note, or
     * - a rest follows it, or
     * - the note stops on a bar line and lasts at least [minimumEndLength].
     *
     * A boundary is dropped again when it would leave a phrase of fewer than
     * [minimumNotes] notes on either side. Otherwise a long note that happens to
     * end on a bar line splinters the closing note off into a phrase of its own,
     * and that single note would then be given a cadence.
     */
    fun detect(
        melody: Melody,
        minimumEndLength: Rational = defaultMinimumEndLength,
        minimumNotes: Int = defaultMinimumNotes
    ): List<Phrase> {
        val notes = melody.soundingNotes
        if (notes.isEmpty()) return emptyList()
        val metre = melody.timeSignature

        val candidates = sortedSetOf(notes.lastIndex)
        for (index in notes.indices) {
            val note = notes[index]
            val next = notes.getOrNull(index + 1)
            if (next != null && next.start > note.end) candidates.add(index)
            if (endsAtBarLine(note.end, metre) && note.duration >= minimumEndLength) candidates.add(index)
        }

        val ordered = candidates.toList()
        val phrases = ArrayList<Phrase>(ordered.size)
        var start = 0
        for ((position, end) in ordered.withIndex()) {
            val length = end - start + 1
            val nextEnd = ordered.getOrNull(position + 1)
            val isLast = nextEnd == null
            val roomForNextPhrase = isLast || nextEnd - end >= minimumNotes
            if (!isLast && (length < minimumNotes || !roomForNextPhrase)) continue
            phrases += Phrase(start, end)
            start = end + 1
        }
        return phrases
    }

    /**
     * True when a melody note is the last of its phrase.
     *
     * This is the predicate the harmonizer needs: the index set of phrase ends,
     * not the phrase spans.
     */
    fun endIndices(
        melody: Melody,
        minimumEndLength: Rational = defaultMinimumEndLength,
        minimumNotes: Int = defaultMinimumNotes
    ): Set<Int> = detect(melody, minimumEndLength, minimumNotes).map { it.end }.toSet()

    private fun endsAtBarLine(position: Rational, metre: TimeSignature): Boolean = metre.isBarStart(position)
}
