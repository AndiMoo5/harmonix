package de.andimoo5.harmonix.engine

import de.andimoo5.harmonix.music.Inversion
import de.andimoo5.harmonix.music.Key
import de.andimoo5.harmonix.music.Mode
import de.andimoo5.harmonix.music.NoteLetter
import de.andimoo5.harmonix.music.Pitch
import de.andimoo5.harmonix.music.PitchClass
import de.andimoo5.harmonix.music.Triad
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CadenceTest {

    private val cMajor = Key(PitchClass(NoteLetter.C))
    private val aMinor = Key(PitchClass(NoteLetter.A), Mode.HARMONIC_MINOR)
    private val weights = Weights()

    private fun p(letter: NoteLetter, octave: Int, alter: Int = 0) = Pitch(letter, octave, alter)

    /**
     * A voicing built only for its triad.
     *
     * These tests are about cadence classes and their charges, so the voices are
     * deliberately plain and are never checked against the hard rules.
     */
    private fun voicing(degree: Int, inversion: Inversion = Inversion.ROOT): SatbVoicing =
        SatbVoicing(
            p(NoteLetter.G, 4), p(NoteLetter.E, 4), p(NoteLetter.C, 4), p(NoteLetter.C, 3),
            Triad(degree, inversion)
        )

    @Test
    fun `a close from the dominant to the tonic is authentic`() {
        assertEquals(CadenceType.AUTHENTIC, Cadences.classify(Triad(5), Triad(1), cMajor))
        assertEquals(CadenceType.AUTHENTIC, Cadences.classify(Triad(5, Inversion.FIRST), Triad(1), cMajor))
    }

    @Test
    fun `a close from the subdominant to the tonic is plagal`() {
        assertEquals(CadenceType.PLAGAL, Cadences.classify(Triad(4), Triad(1), cMajor))
    }

    @Test
    fun `a phrase that stops on the dominant is a half cadence`() {
        assertEquals(CadenceType.HALF, Cadences.classify(Triad(1), Triad(5), cMajor))
        assertEquals(CadenceType.HALF, Cadences.classify(Triad(2), Triad(5), cMajor))
    }

    @Test
    fun `a dominant that turns away to the sixth degree is deceptive`() {
        assertEquals(CadenceType.DECEPTIVE, Cadences.classify(Triad(5), Triad(6), cMajor))
    }

    @Test
    fun `a close on anything else is no cadence`() {
        assertEquals(CadenceType.NONE, Cadences.classify(Triad(6), Triad(2), cMajor))
        assertEquals(CadenceType.NONE, Cadences.classify(Triad(2), Triad(4), cMajor))
    }

    @Test
    fun `the minor key classifies the same way`() {
        assertEquals(CadenceType.AUTHENTIC, Cadences.classify(Triad(5), Triad(1), aMinor))
        assertEquals(CadenceType.PLAGAL, Cadences.classify(Triad(4), Triad(1), aMinor))
    }

    @Test
    fun `a phrase of one chord has no cadence`() {
        assertEquals(CadenceType.NONE, Cadences.classify(null, Triad(1), cMajor))
        assertEquals(CadenceType.NONE, Cadences.classify(null, Triad(5), cMajor))
    }

    @Test
    fun `closing types are the ones that end on the tonic`() {
        assertTrue(CadenceType.AUTHENTIC.isClosing)
        assertTrue(CadenceType.PLAGAL.isClosing)
        assertTrue(!CadenceType.HALF.isClosing)
        assertTrue(!CadenceType.DECEPTIVE.isClosing)
        assertTrue(!CadenceType.NONE.isClosing)
    }

    @Test
    fun `an authentic close is rewarded most, an aimless stop costs most`() {
        val authentic = HarmonyCost.transition(
            voicing(5), voicing(1), cMajor, weights, StepContext(atPhraseEnd = true)
        )
        val plagal = HarmonyCost.transition(
            voicing(4), voicing(1), cMajor, weights, StepContext(atPhraseEnd = true)
        )
        val half = HarmonyCost.transition(
            voicing(1), voicing(5), cMajor, weights, StepContext(atPhraseEnd = true)
        )
        val none = HarmonyCost.transition(
            voicing(6), voicing(2), cMajor, weights, StepContext(atPhraseEnd = true)
        )

        assertEquals(-weights.cadenceAuthentic, authentic.of(CostTerm.CADENCE))
        assertEquals(-weights.cadencePlagal, plagal.of(CostTerm.CADENCE))
        assertEquals(-weights.cadenceHalf, half.of(CostTerm.CADENCE))
        assertEquals(weights.cadenceNone, none.of(CostTerm.CADENCE))
    }

    @Test
    fun `a cadence charge only applies where a phrase ends`() {
        val midPhrase = HarmonyCost.transition(
            voicing(5), voicing(1), cMajor, weights, StepContext(atPhraseEnd = false)
        )
        assertEquals(0.0, midPhrase.of(CostTerm.CADENCE))
    }

    @Test
    fun `a phrase that stops on the tonic without a cadence still counts as an arrival`() {
        val arrival = HarmonyCost.transition(
            voicing(1), voicing(1), cMajor, weights, StepContext(atPhraseEnd = true)
        )
        assertEquals(weights.cadenceNone - weights.cadenceTonicArrival, arrival.of(CostTerm.CADENCE))

        val elsewhere = HarmonyCost.transition(
            voicing(1), voicing(6), cMajor, weights, StepContext(atPhraseEnd = true)
        )
        assertEquals(weights.cadenceNone, elsewhere.of(CostTerm.CADENCE))
    }

    @Test
    fun `a closing cadence in an inversion is charged`() {
        val inverted = HarmonyCost.transition(
            voicing(5, Inversion.FIRST), voicing(1, Inversion.FIRST), cMajor, weights,
            StepContext(atPhraseEnd = true)
        )
        assertEquals(weights.cadenceInverted, inverted.of(CostTerm.CADENCE_POSITION))
    }

    @Test
    fun `a tonic arrival in an inversion is charged even without a cadence`() {
        val inverted = HarmonyCost.transition(
            voicing(1), voicing(1, Inversion.FIRST), cMajor, weights, StepContext(atPhraseEnd = true)
        )
        assertEquals(weights.cadenceInverted, inverted.of(CostTerm.CADENCE_POSITION))
    }

    @Test
    fun `a half cadence may stand on a sixth chord`() {
        val half = HarmonyCost.transition(
            voicing(1), voicing(5, Inversion.FIRST), cMajor, weights, StepContext(atPhraseEnd = true)
        )
        assertEquals(0.0, half.of(CostTerm.CADENCE_POSITION))
    }

    @Test
    fun `at the very end only a real close earns the cadential bonus`() {
        val authentic = HarmonyCost.transition(
            voicing(5), voicing(1), cMajor, weights, StepContext(atPhraseEnd = true, isFinal = true)
        )
        assertEquals(-weights.cadenceAuthentic, authentic.of(CostTerm.CADENCE))

        val aimless = HarmonyCost.transition(
            voicing(2), voicing(1), cMajor, weights, StepContext(atPhraseEnd = true, isFinal = true)
        )
        // Not a deceptive or half cadence either: no charge, the closing cost judges it.
        assertEquals(0.0, aimless.of(CostTerm.CADENCE))
        assertEquals(0.0, aimless.of(CostTerm.CADENCE_POSITION))
    }

    @Test
    fun `the cadence record names the phrase and its chords`() {
        val cadence = Cadence(Phrase(3, 6), Triad(5), Triad(1), CadenceType.AUTHENTIC)
        val text = cadence.describe(cMajor)
        assertTrue(text.contains("4-7"))
        assertTrue(text.contains("V"))
        assertTrue(text.contains("authentic"))
    }
}
