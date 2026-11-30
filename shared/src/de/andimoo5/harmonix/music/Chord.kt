package de.andimoo5.harmonix.music

/** The four diatonic triad qualities. */
enum class TriadQuality(val label: String) {
    MAJOR("major"),
    MINOR("minor"),
    DIMINISHED("diminished"),
    AUGMENTED("augmented")
}

/**
 * The position of a triad: which of its notes the bass sings.
 *
 * The inverse of the figure-bass notation: 0 is the root position, 1 the first
 * inversion with the third in the bass (the sixth chord), 2 the second inversion
 * with the fifth in the bass (the six-four chord).
 */
enum class Inversion(val index: Int, val figure: String) {
    ROOT(0, ""),
    FIRST(1, "6"),
    SECOND(2, "64");

    /** True for the six-four chord, which elementary writing reserves for special uses. */
    val isSecond: Boolean get() = this == SECOND

    companion object {
        /** The inversion at an index, rejecting anything outside 0..2. */
        fun at(index: Int): Inversion =
            entries.firstOrNull { it.index == index }
                ?: throw IllegalArgumentException("A triad has no inversion $index.")
    }
}

/**
 * A diatonic chord in a given position.
 *
 * The three-note core is a triad stacked from the key itself, so the qualities are
 * correct in every key and mode without a table of chords: in major the seventh
 * degree is diminished and in harmonic minor the third degree is augmented. With
 * [seventh] set, a diatonic seventh is added on top, which makes it a seventh
 * chord.
 *
 * @property inversion Which chord note the bass sings. Root position by default,
 *   because that is the normal position of a triad; the sixth chord is the
 *   ordinary exception, the six-four chord a special case.
 * @property seventh True for a seventh chord. Seventh chords are offered in root
 *   position only: the inversions of a seventh chord have their own figures (6/5,
 *   4/3, 4/2) and their own resolution rules, which this vocabulary does not model.
 */
data class Triad(
    val degree: Int,
    val inversion: Inversion = Inversion.ROOT,
    val seventh: Boolean = false
) {

    init {
        require(degree in 1..7) { "A chord needs a degree between 1 and 7, was $degree." }
        require(!seventh || inversion == Inversion.ROOT) {
            "Seventh chords are only offered in root position, was $inversion."
        }
    }

    /** Convenience constructor for an inversion given as its figure, 0, 1 or 2. */
    constructor(degree: Int, inversion: Int) : this(degree, Inversion.at(inversion))

    /** True when the bass sings the root. */
    val isRootPosition: Boolean get() = inversion == Inversion.ROOT

    /** True for a seventh chord. */
    val isSeventh: Boolean get() = seventh

    /** Root, third and fifth, spelled as written in [key]. */
    fun pitchClasses(key: Key): List<PitchClass> = buildList {
        add(key.degree(degree))
        add(key.degree(degree + 2))
        add(key.degree(degree + 4))
        if (seventh) add(key.degree(degree + 6))
    }

    /** The root as a spelled pitch class. */
    fun root(key: Key): PitchClass = pitchClasses(key)[0]

    /** The seventh as a spelled pitch class, or `null` for a plain triad. */
    fun seventhPitchClass(key: Key): PitchClass? = if (seventh) pitchClasses(key)[3] else null

    /** The pitch class the bass has to sing in this position. */
    fun bassPitchClass(key: Key): PitchClass = pitchClasses(key)[inversion.index]

    /** The quality of the three-note core, derived from the intervals above the root. */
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
     * The pitch classes four voices may double, most idiomatic first.
     *
     * In root position the root is doubled, except in a diminished triad, where
     * the fifth is the unstable interval and the third is doubled instead.
     *
     * In the sixth chord the root or the fifth may be doubled and the third may
     * not: the third is the bass, and doubling the bass would make the position
     * ambiguous. A diminished sixth chord is again doubled on its third, which is
     * the only note that is neither the leading tone nor a tritone.
     *
     * A seventh chord is never doubled at all: its four chord tones fill the four
     * voices exactly, which is why it answers the empty review below with an empty
     * list.
     *
     * The leading tone is never doubled, in any position.
     */
    fun doublingOptions(key: Key): List<PitchClass> {
        if (seventh) return emptyList()
        val tones = pitchClasses(key)
        val options = when {
            quality(key) == TriadQuality.DIMINISHED -> listOf(tones[1])
            isRootPosition -> listOf(tones[0])
            else -> listOf(tones[0], tones[2])
        }
        val leadingTone = key.leadingTone
        val allowed = if (leadingTone == null) {
            options
        } else {
            options.filter { it.semitone != leadingTone.semitone }
        }
        return allowed.ifEmpty { options }
    }

    /**
     * The idiomatic doubling for this chord and position, or `null` when the chord
     * must not be doubled at all, which is the case for every seventh chord.
     */
    fun doubledPitchClass(key: Key): PitchClass? = doublingOptions(key).firstOrNull()

    /** The chord of the same degree in root position. */
    fun asRootPosition(): Triad = if (isRootPosition) this else copy(inversion = Inversion.ROOT)

    /** Roman-numeral label with the figure, e.g. `I`, `V6`, `vii°6`, `V7`. */
    fun roman(key: Key): String {
        val numeral = ROMAN_NUMERALS[degree - 1]
        val body = when (quality(key)) {
            TriadQuality.MAJOR -> numeral
            TriadQuality.MINOR -> numeral.lowercase()
            TriadQuality.DIMINISHED -> numeral.lowercase() + "\u00b0"
            TriadQuality.AUGMENTED -> numeral + "+"
        }
        return body + inversion.figure + if (seventh) "7" else ""
    }

    /** Roman numeral plus sounding root, e.g. `V6 (G)`. */
    fun symbol(key: Key): String = "${roman(key)} (${root(key).name})"

    override fun toString(): String = "$degree" + inversion.figure + if (seventh) "7" else ""

    private companion object {
        val ROMAN_NUMERALS = listOf("I", "II", "III", "IV", "V", "VI", "VII")
    }
}
