package de.andimoo5.harmonix.engine

/**
 * The four parts of a choral setting, from top to bottom.
 *
 * The melody is always the soprano. The enumeration order is the vertical
 * order, so iterating the entries walks from the highest voice to the lowest.
 */
enum class Voice(val code: String, val label: String) {
    SOPRANO("S", "soprano"),
    ALTO("A", "alto"),
    TENOR("T", "tenor"),
    BASS("B", "bass");

    /** True for the two outer voices, which carry the strongest rules. */
    val isOuter: Boolean get() = this == SOPRANO || this == BASS
}

/**
 * The playable compass of each voice, in MIDI note numbers.
 *
 * The defaults are the usual choral ranges: soprano C4 to A5, alto G3 to D5,
 * tenor C3 to G4, bass E2 to D4. Notes outside these limits are rejected
 * outright, because no choral setting may ask a voice to sing them.
 */
data class VoiceRanges(
    val soprano: IntRange = 60..81,
    val alto: IntRange = 55..74,
    val tenor: IntRange = 48..67,
    val bass: IntRange = 40..62
) {
    /** The compass of one voice. */
    fun of(voice: Voice): IntRange = when (voice) {
        Voice.SOPRANO -> soprano
        Voice.ALTO -> alto
        Voice.TENOR -> tenor
        Voice.BASS -> bass
    }
}

/**
 * How far apart neighbouring voices may stand.
 *
 * Choral writing keeps the upper voices within an octave of each other and the
 * bass within an octave of the tenor. Organ writing is allowed to spread
 * further; the [organ] preset opens the upper gap to a tenth and the bass gap
 * to a twelfth.
 */
data class Spacing(
    val maxUpperInterval: Int = 12,
    val maxBassInterval: Int = 12
) {
    companion object {
        /** Tight, textbook choral spacing. */
        val choral: Spacing = Spacing(maxUpperInterval = 12, maxBassInterval = 12)

        /** Wider spacing suitable for the organ. */
        val organ: Spacing = Spacing(maxUpperInterval = 16, maxBassInterval = 19)
    }
}
