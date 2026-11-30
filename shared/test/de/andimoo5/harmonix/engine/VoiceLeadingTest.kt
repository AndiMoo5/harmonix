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

class VoiceLeadingTest {

    private val cMajor = Key(PitchClass(NoteLetter.C))
    private val aMinor = Key(PitchClass(NoteLetter.A), Mode.HARMONIC_MINOR)
    private val ranges = VoiceRanges()
    private val spacing = Spacing.choral

    private fun p(letter: NoteLetter, octave: Int, alter: Int = 0) = Pitch(letter, octave, alter)

    private fun voicing(degree: Int, s: Pitch, a: Pitch, t: Pitch, b: Pitch, seventh: Boolean = false) =
        SatbVoicing(s, a, t, b, Triad(degree, seventh = seventh))

    // G B D F over an organ-pedal G: complete, no doubling, everything inside the ranges.
    private val dominantSeventh = voicing(
        5, p(NoteLetter.D, 5), p(NoteLetter.B, 4), p(NoteLetter.F, 4), p(NoteLetter.G, 3), seventh = true
    )

    // The tonic that follows it: F4 falls to E4, which is the required resolution.
    private val tonicAfterSeventh =
        voicing(1, p(NoteLetter.C, 5), p(NoteLetter.G, 4), p(NoteLetter.E, 4), p(NoteLetter.C, 4))

    private fun rules(violations: List<RuleViolation>) = violations.map { it.rule }

    @Test
    fun `a correctly doubled root-position triad passes`() {
        val chord = voicing(1, p(NoteLetter.C, 5), p(NoteLetter.G, 4), p(NoteLetter.E, 4), p(NoteLetter.C, 4))
        assertEquals(emptyList(), VoiceLeading.checkChord(chord, cMajor, ranges, spacing))
    }

    @Test
    fun `a voice outside its compass is rejected`() {
        val chord = voicing(1, p(NoteLetter.C, 5), p(NoteLetter.G, 4), p(NoteLetter.E, 4), p(NoteLetter.C, 2))
        assertTrue(VoiceLeading.checkChord(chord, cMajor, ranges, spacing).any { it is OutOfRange })
    }

    @Test
    fun `a voice above the voice above it is rejected`() {
        val chord = voicing(1, p(NoteLetter.C, 4), p(NoteLetter.G, 4), p(NoteLetter.E, 3), p(NoteLetter.C, 3))
        assertTrue(VoiceLeading.checkChord(chord, cMajor, ranges, spacing).any { it is VoiceCrossing })
    }

    @Test
    fun `too wide a gap between neighbouring voices is rejected`() {
        val chord = voicing(1, p(NoteLetter.G, 5), p(NoteLetter.C, 5), p(NoteLetter.G, 3), p(NoteLetter.C, 3))
        assertTrue(VoiceLeading.checkChord(chord, cMajor, ranges, spacing).any { it is SpacingTooWide })
    }

    @Test
    fun `a note that is not part of the triad is rejected`() {
        val chord = voicing(1, p(NoteLetter.C, 5), p(NoteLetter.D, 4), p(NoteLetter.G, 3), p(NoteLetter.C, 3))
        assertTrue(VoiceLeading.checkChord(chord, cMajor, ranges, spacing).any { it is NotAChordTone })
    }

    @Test
    fun `doubling the fifth instead of the root is rejected`() {
        val chord = voicing(1, p(NoteLetter.E, 5), p(NoteLetter.G, 4), p(NoteLetter.G, 3), p(NoteLetter.C, 3))
        val violation = VoiceLeading.checkChord(chord, cMajor, ranges, spacing).filterIsInstance<WrongDoubling>()
        assertEquals(1, violation.size)
        assertEquals("C", violation.first().expected.name)
    }

    @Test
    fun `doubling the leading tone is rejected`() {
        val chord = voicing(5, p(NoteLetter.B, 4), p(NoteLetter.B, 3), p(NoteLetter.D, 3), p(NoteLetter.G, 2))
        assertTrue(VoiceLeading.checkChord(chord, cMajor, ranges, spacing).any { it is DoubledLeadingTone })
    }

    @Test
    fun `an augmented triad is rejected`() {
        val chord = voicing(3, p(NoteLetter.G, 4, alter = 1), p(NoteLetter.E, 4), p(NoteLetter.C, 4), p(NoteLetter.C, 3))
        assertTrue(VoiceLeading.checkChord(chord, aMinor, ranges, spacing).any { it is AugmentedTriad })
    }

    @Test
    fun `a bass that contradicts the declared position is rejected`() {
        // Declared as root position, but the third is in the bass.
        val mismatched = voicing(1, p(NoteLetter.G, 4), p(NoteLetter.E, 4), p(NoteLetter.C, 4), p(NoteLetter.E, 3))
        assertTrue(VoiceLeading.checkChord(mismatched, cMajor, ranges, spacing).any { it is WrongBassPosition })
    }

    @Test
    fun `a sixth chord with the third in the bass is accepted`() {
        // I6 = C E G with E in the bass, the fifth doubled.
        val sixth = SatbVoicing(
            p(NoteLetter.G, 4), p(NoteLetter.C, 4), p(NoteLetter.G, 3), p(NoteLetter.E, 3),
            Triad(1, Inversion.FIRST)
        )
        assertEquals(emptyList(), VoiceLeading.checkChord(sixth, cMajor, ranges, spacing))
    }

    @Test
    fun `a sixth chord must not double its third`() {
        // I6 = E G C with the bass E; doubling E would treble the bass note.
        val doubledThird = SatbVoicing(
            p(NoteLetter.C, 5), p(NoteLetter.G, 4), p(NoteLetter.E, 4), p(NoteLetter.E, 3),
            Triad(1, Inversion.FIRST)
        )
        val violation = VoiceLeading.checkChord(doubledThird, cMajor, ranges, spacing)
            .filterIsInstance<WrongDoubling>()
        assertEquals(1, violation.size)
    }

    @Test
    fun `a sixth chord may double its fifth`() {
        // I6 with G doubled instead of the root is allowed, only the third is barred.
        val doubledFifth = SatbVoicing(
            p(NoteLetter.C, 5), p(NoteLetter.G, 4), p(NoteLetter.G, 3), p(NoteLetter.E, 3),
            Triad(1, Inversion.FIRST)
        )
        assertEquals(emptyList(), VoiceLeading.checkChord(doubledFifth, cMajor, ranges, spacing))
    }

    @Test
    fun `the diminished sixth chord doubles its third`() {
        // vii°6 in C major = B D F with D in the bass; the third above B is D.
        val seventh = SatbVoicing(
            p(NoteLetter.B, 4), p(NoteLetter.F, 4), p(NoteLetter.D, 4), p(NoteLetter.D, 3),
            Triad(7, Inversion.FIRST)
        )
        assertEquals(emptyList(), VoiceLeading.checkChord(seventh, cMajor, ranges, spacing))
    }

    @Test
    fun `two voices moving from one fifth to the next are rejected`() {
        val previous = voicing(1, p(NoteLetter.C, 5), p(NoteLetter.E, 4), p(NoteLetter.G, 3), p(NoteLetter.C, 3))
        val next = voicing(2, p(NoteLetter.F, 4), p(NoteLetter.D, 4), p(NoteLetter.A, 3), p(NoteLetter.D, 3))
        assertEquals(emptyList(), VoiceLeading.checkChord(previous, cMajor, ranges, spacing))
        assertEquals(emptyList(), VoiceLeading.checkChord(next, cMajor, ranges, spacing))
        val parallel = VoiceLeading.checkTransition(previous, next, cMajor).filterIsInstance<ParallelPerfect>()
        assertEquals(1, parallel.size)
        assertEquals(PerfectKind.FIFTH, parallel.first().kind)
        assertEquals(Voice.BASS, parallel.first().lower)
    }

    @Test
    fun `two voices an octave apart moving in parallel are rejected`() {
        // Organ spacing: the tenor sits a twelfth above the bass, which choral spacing forbids.
        val wide = Spacing.organ
        val previous = voicing(1, p(NoteLetter.C, 5), p(NoteLetter.G, 4), p(NoteLetter.E, 4), p(NoteLetter.C, 3))
        val next = voicing(5, p(NoteLetter.G, 5), p(NoteLetter.B, 4), p(NoteLetter.D, 4), p(NoteLetter.G, 3))
        assertEquals(emptyList(), VoiceLeading.checkChord(previous, cMajor, ranges, wide))
        assertEquals(emptyList(), VoiceLeading.checkChord(next, cMajor, ranges, wide))
        val parallel = VoiceLeading.checkTransition(previous, next, cMajor).filterIsInstance<ParallelPerfect>()
        assertEquals(1, parallel.size)
        assertEquals(PerfectKind.OCTAVE, parallel.first().kind)
        assertEquals(Voice.BASS, parallel.first().lower)
    }

    @Test
    fun `the outer voices may not reach an octave by similar motion after a leap`() {
        val wide = Spacing.organ
        val previous = voicing(1, p(NoteLetter.E, 5), p(NoteLetter.C, 5), p(NoteLetter.G, 4), p(NoteLetter.C, 3))
        val next = voicing(5, p(NoteLetter.G, 5), p(NoteLetter.B, 4), p(NoteLetter.D, 4), p(NoteLetter.G, 3))
        assertEquals(emptyList(), VoiceLeading.checkChord(previous, cMajor, ranges, wide))
        assertEquals(emptyList(), VoiceLeading.checkChord(next, cMajor, ranges, wide))
        val hidden = VoiceLeading.checkTransition(previous, next, cMajor).filterIsInstance<HiddenPerfect>()
        assertEquals(1, hidden.size)
        assertEquals(PerfectKind.OCTAVE, hidden.first().kind)
    }

    @Test
    fun `a complete dominant seventh is accepted`() {
        assertEquals(emptyList(), VoiceLeading.checkChord(dominantSeventh, cMajor, ranges, spacing))
    }

    @Test
    fun `a seventh chord with a doubled note is rejected`() {
        // G doubled and the seventh F missing: a triad would be fine, a seventh chord is not.
        val incomplete = voicing(5, p(NoteLetter.D, 5), p(NoteLetter.B, 4), p(NoteLetter.G, 4), p(NoteLetter.G, 3),
            seventh = true)
        val violation = VoiceLeading.checkChord(incomplete, cMajor, ranges, spacing)
            .filterIsInstance<IncompleteSeventh>()
        assertEquals(1, violation.size)
        assertEquals(listOf("F"), violation.first().missing.map { it.name })
        assertEquals(listOf("G"), violation.first().doubled.map { it.name })
    }

    @Test
    fun `a seventh chord with a missing note is rejected`() {
        val incomplete = voicing(5, p(NoteLetter.D, 5), p(NoteLetter.B, 4), p(NoteLetter.F, 4), p(NoteLetter.B, 3),
            seventh = true)
        val violation = VoiceLeading.checkChord(incomplete, cMajor, ranges, spacing)
            .filterIsInstance<IncompleteSeventh>()
            assertEquals(1, violation.size)
        assertEquals(listOf("G"), violation.first().missing.map { it.name })
    }

    @Test
    fun `a seventh that falls by step is resolved`() {
        assertEquals(emptyList(), VoiceLeading.checkChord(tonicAfterSeventh, cMajor, ranges, spacing))
        assertEquals(emptyList(), VoiceLeading.checkTransition(dominantSeventh, tonicAfterSeventh, cMajor))
    }

    @Test
    fun `a seventh that does not fall by step is rejected`() {
        // F rises to G instead of falling to E.
        val wrong = voicing(1, p(NoteLetter.C, 5), p(NoteLetter.G, 4), p(NoteLetter.G, 3), p(NoteLetter.E, 3))
        val violation = VoiceLeading.checkTransition(dominantSeventh, wrong, cMajor)
            .filterIsInstance<SeventhUnresolved>()
        assertEquals(1, violation.size)
        assertEquals(Voice.TENOR, violation.first().voice)
    }

    @Test
    fun `a seventh that is held is rejected`() {
        val held = voicing(5, p(NoteLetter.D, 5), p(NoteLetter.B, 4), p(NoteLetter.F, 4), p(NoteLetter.G, 3))
        val violation = VoiceLeading.checkTransition(dominantSeventh, held, cMajor)
            .filterIsInstance<SeventhUnresolved>()
        assertEquals(1, violation.size)
    }

    @Test
    fun `a seventh in the melody must fall by step as well`() {
        // The melody sings F5, the seventh of G7, and rises to G5 instead of falling.
        val seventhInSoprano = voicing(
            5, p(NoteLetter.F, 5), p(NoteLetter.B, 4), p(NoteLetter.D, 4), p(NoteLetter.G, 3),
            seventh = true
        )
        val rising = voicing(1, p(NoteLetter.G, 5), p(NoteLetter.G, 4), p(NoteLetter.C, 4), p(NoteLetter.C, 3))
        assertEquals(emptyList(), VoiceLeading.checkChord(seventhInSoprano, cMajor, ranges, spacing))
        val violation = VoiceLeading.checkTransition(seventhInSoprano, rising, cMajor)
            .filterIsInstance<SeventhUnresolved>()
        assertTrue(violation.any { it.voice == Voice.SOPRANO })
    }

    @Test
    fun `an inner leading tone that falls anywhere but the fifth is rejected`() {
        val previous = voicing(5, p(NoteLetter.D, 5), p(NoteLetter.B, 4), p(NoteLetter.G, 4), p(NoteLetter.G, 3))
        val next = voicing(1, p(NoteLetter.C, 5), p(NoteLetter.E, 4), p(NoteLetter.G, 3), p(NoteLetter.C, 3))
        val unresolved = VoiceLeading.checkTransition(previous, next, cMajor).filterIsInstance<LeadingToneUnresolved>()
        assertEquals(1, unresolved.size)
        assertEquals(Voice.ALTO, unresolved.first().voice)
    }

    @Test
    fun `a leading tone rising to the tonic resolves correctly`() {
        val previous = voicing(5, p(NoteLetter.B, 4), p(NoteLetter.G, 4), p(NoteLetter.D, 4), p(NoteLetter.G, 3))
        val next = voicing(1, p(NoteLetter.C, 5), p(NoteLetter.G, 4), p(NoteLetter.E, 4), p(NoteLetter.C, 3))
        assertEquals(emptyList(), VoiceLeading.checkTransition(previous, next, cMajor))
    }

    @Test
    fun `a whole setting is checked chord by chord`() {
        val good = listOf(
            voicing(1, p(NoteLetter.C, 5), p(NoteLetter.G, 4), p(NoteLetter.E, 4), p(NoteLetter.C, 4)),
            voicing(5, p(NoteLetter.B, 4), p(NoteLetter.G, 4), p(NoteLetter.D, 4), p(NoteLetter.G, 3)),
            voicing(1, p(NoteLetter.C, 5), p(NoteLetter.G, 4), p(NoteLetter.E, 4), p(NoteLetter.C, 4))
        )
        assertEquals(emptyList(), VoiceLeading.check(good, cMajor, ranges, spacing))

        val tooLow = good.toMutableList()
        tooLow[1] = voicing(5, p(NoteLetter.B, 4), p(NoteLetter.G, 4), p(NoteLetter.D, 4), p(NoteLetter.D, 2))
        assertTrue(rules(VoiceLeading.check(tooLow, cMajor, ranges, spacing)).contains(Rule.RANGE))
    }
}
