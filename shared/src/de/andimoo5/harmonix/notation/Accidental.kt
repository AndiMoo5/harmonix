package de.andimoo5.harmonix.notation

import de.andimoo5.harmonix.music.Key
import de.andimoo5.harmonix.music.NoteLetter
import de.andimoo5.harmonix.music.Pitch

/** An accidental as it is printed on the page. */
enum class Accidental(val label: String, val alter: Int) {
    DOUBLE_FLAT("double flat", -2),
    FLAT("flat", -1),
    NATURAL("natural", 0),
    SHARP("sharp", 1),
    DOUBLE_SHARP("double sharp", 2);

    /** MusicXML's spelling of the sign. */
    val musicXml: String
        get() = when (this) {
            DOUBLE_FLAT -> "flat-flat"
            FLAT -> "flat"
            NATURAL -> "natural"
            SHARP -> "sharp"
            DOUBLE_SHARP -> "double-sharp"
        }

    companion object {
        /** The sign for an alteration, or `null` when it is outside double sharps and flats. */
        fun forAlter(alter: Int): Accidental? = entries.firstOrNull { it.alter == alter }
    }
}

/**
 * The note an accidental applies to, distinguished by letter and octave.
 *
 * A sharp on F5 says nothing about F4, so the octave belongs to the key even though
 * the letter alone decides which line the sign sits on.
 */
private data class AccidentalSlot(val letter: NoteLetter, val octave: Int) {
    companion object {
        fun of(pitch: Pitch): AccidentalSlot = AccidentalSlot(pitch.letter, pitch.octave)
    }
}

/**
 * Decides which accidentals a score actually prints.
 *
 * Two things determine whether a note needs a sign: the key signature, which alters
 * every note of a letter by default, and any accidental already printed earlier in
 * the same bar, which stays in force for the rest of that bar. A note that agrees
 * with what is in force is printed plain; anything else gets the sign that makes it
 * correct, including a natural that cancels the key signature or an earlier sharp.
 *
 * The state is per measure. Call [nextMeasure] at every bar line, and the same
 * policy applies afresh after it.
 */
class AccidentalPolicy(private val key: Key) {

    private val signature: Map<NoteLetter, Int> = key.signatureAlterations()
    private val inForce = HashMap<AccidentalSlot, Int>()

    /** The alteration currently in force for a written note. */
    fun effectiveAlter(pitch: Pitch): Int =
        inForce[AccidentalSlot.of(pitch)] ?: (signature[pitch.letter] ?: 0)

    /**
     * Records [pitch] and reports the sign to print, or `null` when it is already
     * correct without one.
     */
    fun decide(pitch: Pitch): Accidental? {
        val slot = AccidentalSlot.of(pitch)
        val current = effectiveAlter(pitch)
        if (pitch.alter == current) return null
        inForce[slot] = pitch.alter
        return Accidental.forAlter(pitch.alter)
    }

    /** Starts a new measure: every accidental printed so far stops applying. */
    fun nextMeasure() {
        inForce.clear()
    }

    /** Decides a whole bar at once, in sounding order. */
    fun decideMeasure(pitches: List<Pitch>): List<Accidental?> = pitches.map { decide(it) }
}
