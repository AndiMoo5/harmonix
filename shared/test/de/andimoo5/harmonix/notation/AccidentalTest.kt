package de.andimoo5.harmonix.notation

import de.andimoo5.harmonix.music.Key
import de.andimoo5.harmonix.music.Mode
import de.andimoo5.harmonix.music.NoteLetter
import de.andimoo5.harmonix.music.Pitch
import de.andimoo5.harmonix.music.PitchClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AccidentalTest {

    private fun p(letter: NoteLetter, octave: Int, alter: Int = 0) = Pitch(letter, octave, alter)
    private val cMajor = Key(PitchClass(NoteLetter.C))
    private val gMajor = Key(PitchClass(NoteLetter.G))
    private val aMinor = Key(PitchClass(NoteLetter.A), Mode.HARMONIC_MINOR)

    @Test
    fun `a note that agrees with the key signature needs no sign`() {
        val policy = AccidentalPolicy(cMajor)
        assertNull(policy.decide(p(NoteLetter.C, 5)))
        assertNull(policy.decide(p(NoteLetter.F, 5)))
        assertNull(policy.decide(p(NoteLetter.B, 4)))
    }

    @Test
    fun `a chromatic note gets its sign`() {
        val policy = AccidentalPolicy(cMajor)
        assertEquals(Accidental.SHARP, policy.decide(p(NoteLetter.F, 5, alter = 1)))
        assertEquals(Accidental.FLAT, policy.decide(p(NoteLetter.E, 5, alter = -1)))
    }

    @Test
    fun `a sharped note that returns to natural gets a natural`() {
        val policy = AccidentalPolicy(cMajor)
        assertEquals(Accidental.SHARP, policy.decide(p(NoteLetter.F, 5, alter = 1)))
        assertEquals(Accidental.NATURAL, policy.decide(p(NoteLetter.F, 5)))
    }

    @Test
    fun `a note outside the key signature needs a sign, and a repeat does not`() {
        val policy = AccidentalPolicy(gMajor)
        // F sharp is in the signature: nothing to print, twice.
        assertNull(policy.decide(p(NoteLetter.F, 5, alter = 1)))
        assertNull(policy.decide(p(NoteLetter.F, 5, alter = 1)))
        // F natural contradicts the signature.
        assertEquals(Accidental.NATURAL, policy.decide(p(NoteLetter.F, 5)))
        // And after the natural, F sharp needs a sign again.
        assertEquals(Accidental.SHARP, policy.decide(p(NoteLetter.F, 5, alter = 1)))
    }

    @Test
    fun `harmonic minor writes its raised seventh as an accidental`() {
        val policy = AccidentalPolicy(aMinor)
        // G natural is in the signature of A minor.
        assertNull(policy.decide(p(NoteLetter.G, 4)))
        // G sharp is not.
        assertEquals(Accidental.SHARP, policy.decide(p(NoteLetter.G, 4, alter = 1)))
    }

    @Test
    fun `an accidental does not apply to the same letter in another octave`() {
        val policy = AccidentalPolicy(cMajor)
        assertEquals(Accidental.SHARP, policy.decide(p(NoteLetter.F, 5, alter = 1)))
        assertEquals(Accidental.SHARP, policy.decide(p(NoteLetter.F, 4, alter = 1)))
    }

    @Test
    fun `a new measure forgets every accidental`() {
        val policy = AccidentalPolicy(cMajor)
        assertEquals(Accidental.SHARP, policy.decide(p(NoteLetter.F, 5, alter = 1)))
        policy.nextMeasure()
        // The key signature is back in force, so plain F needs no natural.
        assertNull(policy.decide(p(NoteLetter.F, 5)))
    }

    @Test
    fun `a double sharp and a double flat are printed as such`() {
        val policy = AccidentalPolicy(cMajor)
        assertEquals(Accidental.DOUBLE_SHARP, policy.decide(p(NoteLetter.F, 5, alter = 2)))
        assertEquals(Accidental.DOUBLE_FLAT, policy.decide(p(NoteLetter.B, 4, alter = -2)))
    }

    @Test
    fun `the same alteration is not repeated within a measure`() {
        val policy = AccidentalPolicy(cMajor)
        assertEquals(Accidental.FLAT, policy.decide(p(NoteLetter.B, 4, alter = -1)))
        assertNull(policy.decide(p(NoteLetter.B, 4, alter = -1)))
    }

    @Test
    fun `the effective alteration follows the nearest sign`() {
        val policy = AccidentalPolicy(gMajor)
        assertEquals(1, policy.effectiveAlter(p(NoteLetter.F, 5)))
        policy.decide(p(NoteLetter.F, 5))
        assertEquals(0, policy.effectiveAlter(p(NoteLetter.F, 5)))
        policy.nextMeasure()
        assertEquals(1, policy.effectiveAlter(p(NoteLetter.F, 5)))
    }

    @Test
    fun `a whole bar is decided in one call`() {
        val policy = AccidentalPolicy(cMajor)
        val signs = policy.decideMeasure(
            listOf(
                p(NoteLetter.F, 5, alter = 1),
                p(NoteLetter.F, 5, alter = 1),
                p(NoteLetter.A, 5),
                p(NoteLetter.F, 5)
            )
        )
        assertEquals(
            listOf(Accidental.SHARP, null, null, Accidental.NATURAL),
            signs
        )
    }
}
