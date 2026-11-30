package de.andimoo5.harmonix.music

/**
 * The seven note letters of Western staff notation.
 *
 * [naturalSemitones] is the pitch class of the natural note measured above C, so
 * that a written note is always a letter plus an accidental and never a bare
 * number. Keeping the letter is what makes key signatures and accidentals
 * correct: F sharp major needs an E sharp, and A flat minor needs a C flat, even
 * though those notes sound like F and B.
 */
enum class NoteLetter(val naturalSemitones: Int) {
    C(0),
    D(2),
    E(4),
    F(5),
    G(7),
    A(9),
    B(11);

    /** The letter [steps] letters above this one, wrapping over the octave. */
    fun shiftedBy(steps: Int): NoteLetter = at(ordinal + steps)

    companion object {
        /** The letter at a (possibly negative) index, wrapping over the octave. */
        fun at(index: Int): NoteLetter = entries[((index % 7) + 7) % 7]
    }
}

/**
 * A spelled pitch class: a letter plus an accidental.
 *
 * The accidental is kept as written, so E sharp and F natural remain two
 * different pitch classes even though they sound the same. [semitone] is the
 * sounding value that voice-leading compares.
 */
data class PitchClass(val letter: NoteLetter, val alter: Int = 0) {

    /** Sounding pitch class, 0 = C. */
    val semitone: Int get() = ((letter.naturalSemitones + alter) % 12 + 12) % 12

    /** Written form, e.g. `C`, `F#`, `Bb`, `Fx` for a double sharp. */
    val name: String get() = letter.name + accidentalText(alter)

    override fun toString(): String = name

    companion object {
        /** Text for an accidental: sharps as `#`, flats as `b`, doubled as `##`/`bb`. */
        fun accidentalText(alter: Int): String = when {
            alter > 0 -> "#".repeat(alter)
            alter < 0 -> "b".repeat(-alter)
            else -> ""
        }

        /** A pitch class from a letter and accidental. */
        fun of(letter: NoteLetter, alter: Int = 0): PitchClass = PitchClass(letter, alter)
    }
}

/**
 * A written note: letter, octave and accidental.
 *
 * The octave number follows scientific pitch notation, so C4 is MIDI 60 and A4
 * is MIDI 69. [midi] is derived from the spelling, never the other way round.
 */
data class Pitch(val letter: NoteLetter, val octave: Int, val alter: Int = 0) {

    /** The spelled pitch class of this note. */
    val pitchClass: PitchClass get() = PitchClass(letter, alter)

    /** MIDI note number of the sounding pitch. */
    val midi: Int get() = (octave + 1) * 12 + letter.naturalSemitones + alter

    /** Written form, e.g. `C4` or `F#3`. */
    val name: String get() = letter.name + PitchClass.accidentalText(alter) + octave

    override fun toString(): String = name

    /**
     * Transposes by a spelled interval.
     *
     * [letters] is the number of staff steps and [semitones] the sounding
     * distance, so `transpose(letters = 1, semitones = 2)` is a major second and
     * `transpose(letters = 1, semitones = 1)` a minor second. The letter is
     * taken from the step count, the accidental follows from the sounding
     * pitch, which is what keeps augmented and diminished intervals spelled
     * correctly.
     */
    fun transpose(letters: Int, semitones: Int): Pitch {
        val newLetterIndex = letter.ordinal + letters
        val newLetter = NoteLetter.at(newLetterIndex)
        val newOctave = octave + floorDiv(newLetterIndex, 7)
        val soundingMidi = midi + semitones
        val naturalMidi = (newOctave + 1) * 12 + newLetter.naturalSemitones
        return Pitch(newLetter, newOctave, soundingMidi - naturalMidi)
    }

    companion object {
        /** The written note for a pitch class in a given octave. */
        fun of(pitchClass: PitchClass, octave: Int): Pitch =
            Pitch(pitchClass.letter, octave, pitchClass.alter)
    }
}

/**
 * Reduces an accidental difference to the smallest written form.
 *
 * Only the difference modulo an octave matters: a difference of 13 semitones is
 * an augmented unison, not an octave plus a second.
 */
internal fun normalizeAlter(semitones: Int): Int {
    var alter = ((semitones % 12) + 12) % 12
    if (alter > 6) alter -= 12
    return alter
}
