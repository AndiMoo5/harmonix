package de.andimoo5.harmonix.music

import kotlin.test.Test
import kotlin.test.assertEquals

class PitchTest {

    @Test
    fun `midi numbers follow scientific pitch notation`() {
        assertEquals(60, Pitch(NoteLetter.C, 4).midi)
        assertEquals(69, Pitch(NoteLetter.A, 4).midi)
        assertEquals(62, Pitch(NoteLetter.D, 4).midi)
        assertEquals(61, Pitch(NoteLetter.C, 4, alter = 1).midi)
        assertEquals(59, Pitch(NoteLetter.B, 3).midi)
    }

    @Test
    fun `an altered letter keeps its written name`() {
        assertEquals("C4", Pitch(NoteLetter.C, 4).name)
        assertEquals("F#3", Pitch(NoteLetter.F, 3, alter = 1).name)
        assertEquals("Bb5", Pitch(NoteLetter.B, 5, alter = -1).name)
        assertEquals("F##4", Pitch(NoteLetter.F, 4, alter = 2).name)
    }

    @Test
    fun `different spellings of the same sound stay distinguishable`() {
        val eSharp = Pitch(NoteLetter.E, 4, alter = 1)
        val fNatural = Pitch(NoteLetter.F, 4)
        assertEquals(eSharp.midi, fNatural.midi)
        assertEquals("E#4", eSharp.name)
        assertEquals("F4", fNatural.name)
    }

    @Test
    fun `transposition spells major and minor seconds correctly`() {
        val c5 = Pitch(NoteLetter.C, 5)
        assertEquals("D5", c5.transpose(letters = 1, semitones = 2).name)
        assertEquals("Db5", c5.transpose(letters = 1, semitones = 1).name)
        assertEquals("C#5", c5.transpose(letters = 0, semitones = 1).name)
    }

    @Test
    fun `transposition over an octave keeps the letter and the octave number`() {
        val b4 = Pitch(NoteLetter.B, 4)
        assertEquals("C5", b4.transpose(letters = 1, semitones = 1).name)
        assertEquals("B5", b4.transpose(letters = 7, semitones = 12).name)
        assertEquals("Bb5", b4.transpose(letters = 7, semitones = 11).name)
    }

    @Test
    fun `augmented and diminished steps are spelled from the interval`() {
        val f4 = Pitch(NoteLetter.F, 4)
        assertEquals("F#4", f4.transpose(letters = 0, semitones = 1).name)
        assertEquals("G#4", f4.transpose(letters = 1, semitones = 3).name)
        assertEquals("Fb4", f4.transpose(letters = 0, semitones = -1).name)
    }

    @Test
    fun `pitch class names carry the accidental`() {
        assertEquals("C", PitchClass(NoteLetter.C).name)
        assertEquals("G#", PitchClass(NoteLetter.G, 1).name)
        assertEquals("Ebb", PitchClass(NoteLetter.E, -2).name)
        assertEquals(7, PitchClass(NoteLetter.G).semitone)
        assertEquals(8, PitchClass(NoteLetter.G, 1).semitone)
    }
}
