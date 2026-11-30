package de.andimoo5.harmonix.music

/**
 * A tonal scale type.
 *
 * [degreeSemitones] holds the seven scale steps above the tonic that the
 * harmonizer actually sounds: harmonic minor raises the seventh so that the
 * dominant is major and a real leading tone exists. [signatureSemitones] holds
 * the steps the key signature is drawn from; for harmonic minor that is the
 * natural minor scale, because the raised seventh is written as an accidental
 * rather than in the signature.
 */
enum class Mode(
    val label: String,
    val degreeSemitones: IntArray,
    val signatureSemitones: IntArray
) {
    MAJOR("major", intArrayOf(0, 2, 4, 5, 7, 9, 11), intArrayOf(0, 2, 4, 5, 7, 9, 11)),
    HARMONIC_MINOR("harmonic minor", intArrayOf(0, 2, 3, 5, 7, 8, 11), intArrayOf(0, 2, 3, 5, 7, 8, 10));

    init {
        require(degreeSemitones.size == 7) { "A mode needs seven scale degrees." }
        require(signatureSemitones.size == 7) { "A mode needs seven signature degrees." }
    }

    /** True when the seventh degree lies a semitone below the tonic. */
    val hasLeadingTone: Boolean get() = degreeSemitones[6] == 11
}

/**
 * A key: a spelled tonic plus a mode.
 *
 * All seven degrees are spelled, not just sounded, so the third of A flat minor
 * is a C flat and the seventh of G sharp minor is an F double sharp. That is
 * what lets the notation layer print the right accidentals without guessing.
 */
data class Key(val tonic: PitchClass, val mode: Mode = Mode.MAJOR) {

    /** The spelled pitch class of a scale degree, 1-based. */
    fun degree(degree: Int): PitchClass = spelledDegree(degree, mode.degreeSemitones)

    /** The written note of a scale degree in a given octave. */
    fun pitch(degree: Int, octave: Int): Pitch = Pitch.of(degree(degree), octave)

    /**
     * The leading tone, if the mode has one.
     *
     * Only a seventh a semitone below the tonic acts as a leading tone; modal
     * scales with a whole-step seventh have none.
     */
    val leadingTone: PitchClass? get() = if (mode.hasLeadingTone) degree(7) else null

    /**
     * Position on the circle of fifths as a key-signature count: positive is
     * sharps, negative flats.
     *
     * Summing the accidentals of the signature scale gives exactly that count,
     * because every altered degree of a major scale is altered by one step in
     * the same direction.
     */
    val keySignature: Int
        get() = (1..7).sumOf { spelledDegree(it, mode.signatureSemitones).alter }

    /** True when [pitchClass] is one of the seven degrees, compared by sound. */
    fun contains(pitchClass: PitchClass): Boolean = scaleSemitones().contains(pitchClass.semitone)

    /**
     * The alteration the key signature gives each letter.
     *
     * A note written with exactly this alteration needs no accidental of its own.
     * In harmonic minor the raised seventh is absent here by design: it is written
     * with an accidental, not in the signature.
     */
    fun signatureAlterations(): Map<NoteLetter, Int> = buildMap {
        for (degree in 1..7) {
            val pitchClass = spelledDegree(degree, mode.signatureSemitones)
            put(pitchClass.letter, pitchClass.alter)
        }
    }

    /** True when [pitchClass] is a degree with exactly this spelling. */
    fun containsSpelling(pitchClass: PitchClass): Boolean = (1..7).any { degree(it) == pitchClass }

    /** The seven sounding pitch classes of the mode. */
    fun scaleSemitones(): List<Int> = (1..7).map { degree(it).semitone }

    /** Readable name, e.g. `C major` or `A harmonic minor`. */
    val name: String get() = "${tonic.name} ${mode.label}"

    override fun toString(): String = name

    private fun spelledDegree(degree: Int, offsets: IntArray): PitchClass {
        val steps = degree - 1
        val letter = NoteLetter.at(tonic.letter.ordinal + steps)
        val step = ((steps % 7) + 7) % 7
        val target = tonic.semitone + offsets[step]
        return PitchClass(letter, normalizeAlter(target - letter.naturalSemitones))
    }
}
