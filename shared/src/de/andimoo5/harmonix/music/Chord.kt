package de.andimoo5.harmonix.music

/** The four diatonic triad qualities. */
enum class TriadQuality(val label: String) {
    MAJOR("major"),
    MINOR("minor"),
    DIMINISHED("diminished"),
    AUGMENTED("augmented")
}

/**
 * A diatonic triad, identified by its scale degree.
 *
 * The chord notes are stacked from the key itself, so the qualities are correct
 * in every key and mode without a table of chords: in major the seventh degree
 * is diminished and in harmonic minor the third degree is augmented.
 */
data class Triad(val degree: Int) {

    init {
        require(degree in 1..7) { "A triad needs a degree between 1 and 7, was $degree." }
    }

    /** Root, third and fifth, spelled as written in [key]. */
    fun pitchClasses(key: Key): List<PitchClass> =
        listOf(key.degree(degree), key.degree(degree + 2), key.degree(degree + 4))

    /** The root as a spelled pitch class. */
    fun root(key: Key): PitchClass = pitchClasses(key)[0]

    /** The quality, derived from the intervals above the root. */
    fun quality(key: Key): TriadQuality {
        val tones = pitchClasses(key)
        val third = (tones[1].semitone - tones[0].semitone + 12) % 12
        val fifth = (tones[2].semitone - tones[0].semitone + 12) % 12
        return when {
            third == 4 && fifth == 7 -> TriadQuality.MAJOR
            third == 3 && fifth == 7 -> TriadQuality.MINOR
            third == 3 && fifth == 6 -> TriadQuality.DIMINISHED
            third == 4 && fifth == 8 -> TriadQuality.AUGMENTED
            else -> throw IllegalStateException(
                "Stacked thirds of degree $degree in ${key.name} form no triad."
            )
        }
    }

    /**
     * The pitch class that four voices must double.
     *
     * The root is doubled, except in a diminished triad: there the fifth is the
     * unstable interval, so the third is doubled and the diminished fifth is not.
     */
    fun doubledPitchClass(key: Key): PitchClass =
        if (quality(key) == TriadQuality.DIMINISHED) pitchClasses(key)[1] else pitchClasses(key)[0]

    /** Roman-numeral label, e.g. `I`, `ii`, `V`, `vii` with a degree sign. */
    fun roman(key: Key): String {
        val numeral = ROMAN_NUMERALS[degree - 1]
        return when (quality(key)) {
            TriadQuality.MAJOR -> numeral
            TriadQuality.MINOR -> numeral.lowercase()
            TriadQuality.DIMINISHED -> numeral.lowercase() + "\u00b0"
            TriadQuality.AUGMENTED -> numeral + "+"
        }
    }

    /** Roman numeral plus sounding root, e.g. `V (G)`. */
    fun symbol(key: Key): String = "${roman(key)} (${root(key).name})"

    override fun toString(): String = degree.toString()

    private companion object {
        val ROMAN_NUMERALS = listOf("I", "II", "III", "IV", "V", "VI", "VII")
    }
}
