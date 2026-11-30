package de.andimoo5.harmonix.music

import kotlin.test.Test
import kotlin.test.assertEquals

class KeyTest {

    private fun key(letter: NoteLetter, alter: Int = 0, mode: Mode = Mode.MAJOR) =
        Key(PitchClass(letter, alter), mode)

    private fun degrees(key: Key): List<String> = (1..7).map { key.degree(it).name }

    @Test
    fun `major scales are spelled with the right letters and accidentals`() {
        assertEquals(listOf("C", "D", "E", "F", "G", "A", "B"), degrees(key(NoteLetter.C)))
        assertEquals(listOf("G", "A", "B", "C", "D", "E", "F#"), degrees(key(NoteLetter.G)))
        assertEquals(listOf("F", "G", "A", "Bb", "C", "D", "E"), degrees(key(NoteLetter.F)))
        assertEquals(listOf("Eb", "F", "G", "Ab", "Bb", "C", "D"), degrees(key(NoteLetter.E, -1)))
        assertEquals(listOf("C#", "D#", "E#", "F#", "G#", "A#", "B#"), degrees(key(NoteLetter.C, 1)))
    }

    @Test
    fun `harmonic minor raises the seventh and keeps the signature of natural minor`() {
        val aMinor = key(NoteLetter.A, mode = Mode.HARMONIC_MINOR)
        assertEquals(listOf("A", "B", "C", "D", "E", "F", "G#"), degrees(aMinor))
        assertEquals(0, aMinor.keySignature)
        assertEquals("G#", aMinor.leadingTone?.name)

        val dMinor = key(NoteLetter.D, mode = Mode.HARMONIC_MINOR)
        assertEquals(listOf("D", "E", "F", "G", "A", "Bb", "C#"), degrees(dMinor))
        assertEquals(-1, dMinor.keySignature)
    }

    @Test
    fun `a far key spells double sharps rather than inventing a wrong letter`() {
        val gSharpMinor = key(NoteLetter.G, 1, Mode.HARMONIC_MINOR)
        assertEquals("F##", gSharpMinor.degree(7).name)
        assertEquals(5, gSharpMinor.keySignature)
        assertEquals("G#", gSharpMinor.tonic.name)
    }

    @Test
    fun `key signatures count sharps positively and flats negatively`() {
        val majors = mapOf(
            Pair(NoteLetter.C, 0) to 0,
            Pair(NoteLetter.G, 0) to 1,
            Pair(NoteLetter.D, 0) to 2,
            Pair(NoteLetter.A, 0) to 3,
            Pair(NoteLetter.E, 0) to 4,
            Pair(NoteLetter.B, 0) to 5,
            Pair(NoteLetter.F, 1) to 6,
            Pair(NoteLetter.C, 1) to 7,
            Pair(NoteLetter.F, 0) to -1,
            Pair(NoteLetter.B, -1) to -2,
            Pair(NoteLetter.E, -1) to -3,
            Pair(NoteLetter.A, -1) to -4,
            Pair(NoteLetter.D, -1) to -5,
            Pair(NoteLetter.G, -1) to -6,
            Pair(NoteLetter.C, -1) to -7
        )
        for ((tonic, expected) in majors) {
            val label = "${tonic.first.name}${PitchClass.accidentalText(tonic.second)} major"
            assertEquals(expected, key(tonic.first, tonic.second).keySignature, label)
        }
    }

    @Test
    fun `minor key signatures match their relative major`() {
        val minors = mapOf(
            Pair(NoteLetter.A, 0) to 0,
            Pair(NoteLetter.E, 0) to 1,
            Pair(NoteLetter.B, 0) to 2,
            Pair(NoteLetter.F, 1) to 3,
            Pair(NoteLetter.C, 1) to 4,
            Pair(NoteLetter.G, 1) to 5,
            Pair(NoteLetter.D, 0) to -1,
            Pair(NoteLetter.G, 0) to -2,
            Pair(NoteLetter.C, 0) to -3,
            Pair(NoteLetter.F, 0) to -4,
            Pair(NoteLetter.B, -1) to -5
        )
        for ((tonic, expected) in minors) {
            val k = key(tonic.first, tonic.second, Mode.HARMONIC_MINOR)
            assertEquals(expected, k.keySignature, "${k.name} signature")
        }
    }

    @Test
    fun `the leading tone always lies a semitone below the tonic`() {
        assertEquals("B", key(NoteLetter.C).leadingTone?.name)
        assertEquals("G#", key(NoteLetter.A, mode = Mode.HARMONIC_MINOR).leadingTone?.name)
        for (letter in NoteLetter.entries) {
            for (mode in Mode.entries) {
                val k = key(letter, mode = mode)
                val leadingTone = k.leadingTone
                assertEquals(
                    (k.tonic.semitone + 11) % 12,
                    leadingTone?.semitone,
                    "${k.name} leading tone"
                )
            }
        }
    }

    @Test
    fun `scale membership compares by sound and spelling separately`() {
        val gMajor = key(NoteLetter.G)
        assertEquals(true, gMajor.contains(PitchClass(NoteLetter.F, 1)))
        assertEquals(false, gMajor.contains(PitchClass(NoteLetter.F)))
        assertEquals(true, gMajor.containsSpelling(PitchClass(NoteLetter.F, 1)))
        assertEquals(false, gMajor.containsSpelling(PitchClass(NoteLetter.F)))
        assertEquals(listOf(7, 9, 11, 0, 2, 4, 6), gMajor.scaleSemitones())
    }

    @Test
    fun `a degree can be written at any octave`() {
        val cMajor = key(NoteLetter.C)
        assertEquals("C4", cMajor.pitch(1, 4).name)
        assertEquals("B4", cMajor.pitch(7, 4).name)
        assertEquals(60, cMajor.pitch(1, 4).midi)
    }
}
