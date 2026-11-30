package de.andimoo5.harmonix.engine

import de.andimoo5.harmonix.music.Pitch
import de.andimoo5.harmonix.music.Triad

/**
 * One four-part chord: the written note each voice sings over one triad.
 *
 * Pitches are kept spelled rather than as bare MIDI numbers, so the notation
 * layer receives exactly the notes the rule check saw.
 */
data class SatbVoicing(
    val soprano: Pitch,
    val alto: Pitch,
    val tenor: Pitch,
    val bass: Pitch,
    val triad: Triad
) {
    /** The written note of one voice. */
    fun pitch(voice: Voice): Pitch = when (voice) {
        Voice.SOPRANO -> soprano
        Voice.ALTO -> alto
        Voice.TENOR -> tenor
        Voice.BASS -> bass
    }

    /** The sounding MIDI number of one voice. */
    fun midi(voice: Voice): Int = pitch(voice).midi

    /** All four voices, from soprano down to bass. */
    fun midis(): IntArray = intArrayOf(soprano.midi, alto.midi, tenor.midi, bass.midi)

    /** Compact text form, e.g. `I  C5 G4 E4 C4`. */
    fun describe(): String =
        "${triad}  ${soprano.name} ${alto.name} ${tenor.name} ${bass.name}"

    override fun toString(): String = describe()
}
