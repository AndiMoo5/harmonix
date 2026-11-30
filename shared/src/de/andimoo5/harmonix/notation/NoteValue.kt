package de.andimoo5.harmonix.notation

import de.andimoo5.harmonix.music.Rational

/** A note value as MusicXML names it: a type plus the number of dots. */
enum class NoteValue(val type: String, val divisions: Int, val dots: Int) {
    DOUBLE_DOTTED_WHOLE("whole", 56, 2),
    DOTTED_WHOLE("whole", 48, 1),
    WHOLE("whole", 32, 0),
    DOUBLE_DOTTED_HALF("half", 28, 2),
    DOTTED_HALF("half", 24, 1),
    HALF("half", 16, 0),
    DOUBLE_DOTTED_QUARTER("quarter", 14, 2),
    DOTTED_QUARTER("quarter", 12, 1),
    QUARTER("quarter", 8, 0),
    DOUBLE_DOTTED_EIGHTH("eighth", 7, 2),
    DOTTED_EIGHTH("eighth", 6, 1),
    EIGHTH("eighth", 4, 0),
    DOTTED_16TH("16th", 3, 1),
    SIXTEENTH("16th", 2, 0),
    THIRTY_SECOND("32nd", 1, 0);

    companion object {
        /** Divisions per quarter note used by this notation. */
        const val DIVISIONS_PER_QUARTER = 8

        /** Divisions per whole note. */
        const val DIVISIONS_PER_WHOLE = DIVISIONS_PER_QUARTER * 4

        /** All values, longest first, so a greedy decomposition starts with the biggest. */
        private val LONGEST_FIRST = entries.sortedByDescending { it.divisions }

        /**
         * Splits a duration into printable note values, longest first.
         *
         * A duration that needs more than one value becomes a sequence of tied notes,
         * which is how a held note across a beat is written. Throws when the duration
         * is not representable, rather than rounding it into something the score does
         * not say.
         */
        fun decompose(divisions: Int): List<NoteValue> {
            require(divisions > 0) { "A note needs a positive duration, was $divisions." }
            val out = ArrayList<NoteValue>(2)
            var remaining = divisions
            while (remaining > 0) {
                val value = LONGEST_FIRST.firstOrNull { it.divisions <= remaining }
                check(value != null) { "Duration $divisions divisions cannot be written with note values." }
                out += value
                remaining -= value.divisions
            }
            return out
        }

        /** The divisions of a rational duration in whole notes. */
        fun divisionsOf(duration: Rational): Int {
            val scaled = duration * Rational.of(DIVISIONS_PER_WHOLE.toLong())
            require(scaled.denominator == 1L) {
                "Duration $duration is finer than a 32nd note and cannot be written."
            }
            return scaled.numerator.toInt()
        }
    }
}
