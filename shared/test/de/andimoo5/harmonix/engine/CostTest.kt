package de.andimoo5.harmonix.engine

import de.andimoo5.harmonix.music.Inversion
import de.andimoo5.harmonix.music.Key
import de.andimoo5.harmonix.music.NoteLetter
import de.andimoo5.harmonix.music.Pitch
import de.andimoo5.harmonix.music.PitchClass
import de.andimoo5.harmonix.music.Triad
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CostTest {

    private val cMajor = Key(PitchClass(NoteLetter.C))
    private val weights = Weights()
    private val ranges = VoiceRanges()
    private val spacing = Spacing.choral

    private fun p(letter: NoteLetter, octave: Int, alter: Int = 0) = Pitch(letter, octave, alter)

    private fun voicing(degree: Int, s: Pitch, a: Pitch, t: Pitch, b: Pitch, seventh: Boolean = false) =
        SatbVoicing(s, a, t, b, Triad(degree, seventh = seventh))

    // G7 with F in the tenor, resolving to the tonic below.
    private val dominantSeventh = voicing(
        5, p(NoteLetter.D, 5), p(NoteLetter.B, 4), p(NoteLetter.F, 4), p(NoteLetter.G, 3), seventh = true
    )

    // I: C E G, root doubled
    private val tonic = voicing(1, p(NoteLetter.C, 5), p(NoteLetter.G, 4), p(NoteLetter.E, 4), p(NoteLetter.C, 4))
    // vi: A C E, root doubled
    private val submediant = voicing(6, p(NoteLetter.C, 5), p(NoteLetter.E, 4), p(NoteLetter.A, 3), p(NoteLetter.A, 2))
    // IV: F A C, root doubled
    private val subdominant = voicing(4, p(NoteLetter.C, 5), p(NoteLetter.A, 4), p(NoteLetter.F, 4), p(NoteLetter.F, 3))
    // V: G B D, root doubled
    private val dominant = voicing(5, p(NoteLetter.D, 5), p(NoteLetter.B, 4), p(NoteLetter.G, 4), p(NoteLetter.G, 3))

    @Test
    fun `a retained note earns a bonus per voice`() {
        val cost = HarmonyCost.transition(tonic, submediant, cMajor, weights, StepContext())
        val held = Voice.entries.count { tonic.midi(it) == submediant.midi(it) }
        assertTrue(held > 0)
        assertEquals(-held * weights.commonTone, cost.of(CostTerm.COMMON_TONES))
    }

    @Test
    fun `keeping the chord when the melody strikes again is charged`() {
        val repeated = HarmonyCost.transition(
            tonic, tonic, cMajor, weights, StepContext(melodyRepeats = true)
        )
        assertTrue(repeated.of(CostTerm.MELODY_REATTACK) > 0.0)

        val held = HarmonyCost.transition(
            tonic, tonic, cMajor, weights, StepContext(melodyRepeats = false)
        )
        assertEquals(0.0, held.of(CostTerm.MELODY_REATTACK))
    }

    @Test
    fun `two leaps of a fifth in the same direction are charged extra`() {
        val first = HarmonyCost.transition(tonic, dominant, cMajor, weights, StepContext())
        assertEquals(0.0, first.of(CostTerm.BASS_LEAP))
        assertEquals(0.0, first.of(CostTerm.BASS_LEAP_SEQUENCE))

        val second = HarmonyCost.transition(
            tonic, dominant, cMajor, weights, StepContext(previousBassLeap = BassLeap.DOWN)
        )
        assertEquals(weights.bassLeapSequence, second.of(CostTerm.BASS_LEAP_SEQUENCE))
    }

    @Test
    fun `a bass leap wider than a seventh is charged`() {
        // I to iii: the bass falls a minor sixth plus a step, wider than a seventh.
        val mediant = voicing(3, p(NoteLetter.G, 5), p(NoteLetter.B, 4), p(NoteLetter.E, 4), p(NoteLetter.E, 3))
        val cost = HarmonyCost.transition(tonic, mediant, cMajor, weights, StepContext())
        assertEquals(weights.bassWideLeap, cost.of(CostTerm.BASS_LEAP))
    }

    @Test
    fun `a bass leap in the other direction starts a new sequence`() {
        val cost = HarmonyCost.transition(
            tonic, dominant, cMajor, weights, StepContext(previousBassLeap = BassLeap.UP)
        )
        assertEquals(0.0, cost.of(CostTerm.BASS_LEAP_SEQUENCE))
    }

    @Test
    fun `contrary outer voices are rewarded and similar ones are charged`() {
        val contrary = HarmonyCost.transition(tonic, dominant, cMajor, weights, StepContext())
        assertTrue(contrary.of(CostTerm.CONTRARY_MOTION) < 0.0)
        assertEquals(0.0, contrary.of(CostTerm.SIMILAR_MOTION))

        val similar = HarmonyCost.transition(
            dominant, subdominant, cMajor, weights, StepContext()
        )
        assertTrue(similar.of(CostTerm.SIMILAR_MOTION) > 0.0)
    }

    @Test
    fun `a retrogression from dominant to subdominant is charged`() {
        val retrograde = HarmonyCost.transition(dominant, subdominant, cMajor, weights, StepContext())
        val forward = HarmonyCost.transition(dominant, tonic, cMajor, weights, StepContext())
        assertEquals(weights.functionOrder, retrograde.of(CostTerm.FUNCTION))
        assertEquals(0.0, forward.of(CostTerm.FUNCTION))
    }

    @Test
    fun `the seventh degree in root position is charged`() {
        val seventh = voicing(7, p(NoteLetter.D, 5), p(NoteLetter.B, 4), p(NoteLetter.F, 4), p(NoteLetter.D, 4))
        val cost = HarmonyCost.chord(seventh, cMajor, weights)
        assertEquals(weights.seventhDegreeRoot, cost.of(CostTerm.SEVENTH_DEGREE_ROOT))
    }

    @Test
    fun `the seventh degree in first inversion is not charged`() {
        val seventh = SatbVoicing(
            p(NoteLetter.B, 4), p(NoteLetter.F, 4), p(NoteLetter.D, 4), p(NoteLetter.D, 3),
            Triad(7, Inversion.FIRST)
        )
        assertEquals(0.0, HarmonyCost.chord(seventh, cMajor, weights).of(CostTerm.SEVENTH_DEGREE_ROOT))
    }

    @Test
    fun `the leading-tone seventh chord stands in root position without a charge`() {
        // vii°7 = B D F A; root position is the normal position for a seventh chord.
        val leadingToneSeventh = SatbVoicing(
            p(NoteLetter.A, 4), p(NoteLetter.F, 4), p(NoteLetter.D, 4), p(NoteLetter.B, 3),
            Triad(7, seventh = true)
        )
        assertEquals(emptyList(), VoiceLeading.checkChord(leadingToneSeventh, cMajor, ranges, spacing))
        assertEquals(0.0, HarmonyCost.chord(leadingToneSeventh, cMajor, weights).of(CostTerm.SEVENTH_DEGREE_ROOT))
    }

    @Test
    fun `doubling a chord note other than the idiomatic one is charged`() {
        // I6 with the fifth doubled instead of the root is legal but not the first choice.
        val doubledFifth = SatbVoicing(
            p(NoteLetter.G, 4), p(NoteLetter.C, 4), p(NoteLetter.G, 3), p(NoteLetter.E, 3),
            Triad(1, Inversion.FIRST)
        )
        val cost = HarmonyCost.chord(doubledFifth, cMajor, weights)
        assertEquals(weights.unidiomaticDoubling, cost.of(CostTerm.DOUBLING))

        val doubledRoot = SatbVoicing(
            p(NoteLetter.G, 5), p(NoteLetter.C, 5), p(NoteLetter.C, 4), p(NoteLetter.E, 3),
            Triad(1, Inversion.FIRST)
        )
        assertEquals("C", HarmonyCost.doubledPitchClass(doubledRoot)?.name)
        assertEquals(0.0, HarmonyCost.chord(doubledRoot, cMajor, weights).of(CostTerm.DOUBLING))
    }

    @Test
    fun `a sixth chord entered or left by a wide leap is charged`() {
        // I6 with E in the bass, then IV with the bass a fifth below.
        val sixth = SatbVoicing(
            p(NoteLetter.G, 4), p(NoteLetter.C, 4), p(NoteLetter.G, 3), p(NoteLetter.E, 3),
            Triad(1, Inversion.FIRST)
        )
        val jumped = SatbVoicing(
            p(NoteLetter.C, 5), p(NoteLetter.A, 4), p(NoteLetter.F, 4), p(NoteLetter.A, 2),
            Triad(4)
        )
        val cost = HarmonyCost.transition(sixth, jumped, cMajor, weights, StepContext())
        assertEquals(weights.sixthChordLeap, cost.of(CostTerm.SIXTH_CHORD_LEAP))
    }

    @Test
    fun `a static bass under a changing harmony is charged`() {
        // I -> IV64 over a held C in the bass.
        val tonicLow = SatbVoicing(
            p(NoteLetter.C, 5), p(NoteLetter.G, 4), p(NoteLetter.C, 4), p(NoteLetter.C, 3),
            Triad(1)
        )
        val held = SatbVoicing(
            p(NoteLetter.A, 4), p(NoteLetter.F, 4), p(NoteLetter.C, 4), p(NoteLetter.C, 3),
            Triad(4, Inversion.SECOND)
        )
        val cost = HarmonyCost.transition(tonicLow, held, cMajor, weights, StepContext())
        assertEquals(weights.staticBass, cost.of(CostTerm.STATIC_BASS))
    }

    @Test
    fun `a repeated melody note wants a new harmony, not just a new position`() {
        val sixth = SatbVoicing(
            p(NoteLetter.G, 4), p(NoteLetter.C, 4), p(NoteLetter.G, 3), p(NoteLetter.E, 3),
            Triad(1, Inversion.FIRST)
        )
        val cost = HarmonyCost.transition(tonic, sixth, cMajor, weights, StepContext(melodyRepeats = true))
        // The degree is unchanged, so the melody still gets no fresh harmony.
        assertEquals(weights.melodyReattack, cost.of(CostTerm.MELODY_REATTACK))
    }

    @Test
    fun `the opening prefers the tonic and the close insists on it`() {
        assertEquals(weights.openingNonTonic, HarmonyCost.opening(dominant, weights).of(CostTerm.OPENING))
        assertEquals(0.0, HarmonyCost.opening(tonic, weights).of(CostTerm.OPENING))
        assertEquals(weights.finalNonTonic, HarmonyCost.final(dominant, weights).of(CostTerm.FINAL))
        assertEquals(0.0, HarmonyCost.final(tonic, weights).of(CostTerm.FINAL))
    }

    @Test
    fun `the opening and the close prefer root position`() {
        val sixth = SatbVoicing(
            p(NoteLetter.G, 4), p(NoteLetter.C, 4), p(NoteLetter.G, 3), p(NoteLetter.E, 3),
            Triad(1, Inversion.FIRST)
        )
        assertEquals(weights.openingNotRootPosition, HarmonyCost.opening(sixth, weights).of(CostTerm.OPENING))
        assertEquals(weights.finalNotRootPosition, HarmonyCost.final(sixth, weights).of(CostTerm.FINAL))
    }

    @Test
    fun `a seventh chord resolving a fifth down earns a bonus`() {
        val resolved = HarmonyCost.transition(dominantSeventh, tonic, cMajor, weights, StepContext())
        assertEquals(-weights.seventhResolution, resolved.of(CostTerm.SEVENTH_RESOLUTION))
    }

    @Test
    fun `a seventh chord that goes elsewhere is charged a little`() {
        val deferred = HarmonyCost.transition(dominantSeventh, submediant, cMajor, weights, StepContext())
        assertEquals(weights.seventhElsewhere, deferred.of(CostTerm.SEVENTH_RESOLUTION))
    }

    @Test
    fun `a plain triad carries no seventh charge`() {
        val plain = HarmonyCost.transition(dominant, tonic, cMajor, weights, StepContext())
        assertEquals(0.0, plain.of(CostTerm.SEVENTH_RESOLUTION))
    }

    @Test
    fun `an authentic close over the dominant seventh counts for more`() {
        val withSeventh = HarmonyCost.transition(
            dominantSeventh, tonic, cMajor, weights, StepContext(atPhraseEnd = true)
        )
        val withTriad = HarmonyCost.transition(
            dominant, tonic, cMajor, weights, StepContext(atPhraseEnd = true)
        )
        assertEquals(-weights.cadenceAuthenticSeventh, withSeventh.of(CostTerm.CADENCE))
        assertEquals(-weights.cadenceAuthentic, withTriad.of(CostTerm.CADENCE))
        assertTrue(withSeventh.of(CostTerm.CADENCE) < withTriad.of(CostTerm.CADENCE))
    }

    @Test
    fun `the breakdown totals its parts and explains the largest first`() {
        val breakdown = CostBreakdown()
        breakdown.add(CostTerm.BASS_LEAP, 5.0)
        breakdown.add(CostTerm.COMMON_TONES, -12.0)
        breakdown.add(CostTerm.VOICE_MOTION, 2.5)
        assertEquals(-4.5, breakdown.total())
        assertEquals(CostTerm.COMMON_TONES, breakdown.explain().first().first)
        assertEquals(3, breakdown.explain().size)
    }

    @Test
    fun `zero charges are not recorded`() {
        val breakdown = CostBreakdown()
        breakdown.add(CostTerm.BASS_LEAP, 0.0)
        assertEquals(emptyList(), breakdown.explain())
    }
}
