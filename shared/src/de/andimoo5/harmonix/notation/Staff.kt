package de.andimoo5.harmonix.notation

import de.andimoo5.harmonix.music.NoteLetter
import de.andimoo5.harmonix.music.Pitch

/**
 * The clef a staff is drawn in.
 *
 * [bottomLine] is the note written on the lowest line. Everything else follows from
 * counting staff steps from there, which is why the geometry needs no per-clef
 * special cases.
 */
enum class Clef(val label: String, val bottomLine: Pitch) {
    TREBLE("treble", Pitch(NoteLetter.E, 4)),
    BASS("bass", Pitch(NoteLetter.G, 2))
}

/**
 * A position on a staff, counted in diatonic steps.
 *
 * Step 0 is the lowest line, step 1 the space above it, step 2 the second line,
 * and so on up to step 8 on the top line. Negative steps are below the staff,
 * larger ones above. The step depends only on the letter and the octave, never on
 * the accidental, which is what makes it usable for drawing.
 */
data class StaffStep(val step: Int, val pitch: Pitch) {

    /** True when the note sits on a line rather than in a space. */
    val isOnLine: Boolean get() = step % 2 == 0

    /**
     * How many ledger lines the note needs.
     *
     * A note just outside the staff (step -1 or 9) needs none: it sits in the space
     * above the top line or below the bottom one. Each further step in pairs adds a
     * ledger line.
     */
    val ledgerLines: Int
        get() = when {
            step < 0 -> (-step) / 2
            step > 8 -> (step - 8) / 2
            else -> 0
        }

    /**
     * The staff steps that carry a ledger line for this note, nearest the staff
     * first. Empty for a note inside the staff.
     */
    fun ledgerLineSteps(): List<Int> {
        val count = ledgerLines
        if (count == 0) return emptyList()
        return if (step < 0) {
            (1..count).map { -2 * it }
        } else {
            (1..count).map { 8 + 2 * it }
        }
    }
}

/** Places notes on a staff. */
object Staff {

    private const val LINES = 5
    private const val LAST_LINE_STEP = (LINES - 1) * 2

    /**
     * The diatonic index of a note, ignoring its accidental.
     *
     * Counting C0 as 0 and continuing by letter gives a number that grows by one
     * per staff step, which is exactly what a staff needs.
     */
    fun diatonicIndex(pitch: Pitch): Int = pitch.octave * 7 + pitch.letter.ordinal

    /** The staff step of a note in a clef. */
    fun stepOf(pitch: Pitch, clef: Clef): StaffStep =
        StaffStep(diatonicIndex(pitch) - diatonicIndex(clef.bottomLine), pitch)

    /** True when the note fits between the bottom and top line without a ledger line. */
    fun isInsideStaff(pitch: Pitch, clef: Clef): Boolean {
        val step = stepOf(pitch, clef).step
        return step in 0..LAST_LINE_STEP
    }

    /**
     * The clef that needs the fewest ledger lines for [pitches].
     *
     * Used for a staff whose material may sit either side of middle C, so that the
     * choice is made by the music rather than by assumption.
     */
    fun bestClef(pitches: List<Pitch>): Clef {
        if (pitches.isEmpty()) return Clef.TREBLE
        return Clef.entries.minByOrNull { clef ->
            pitches.sumOf { stepOf(it, clef).ledgerLines }
        } ?: Clef.TREBLE
    }
}
