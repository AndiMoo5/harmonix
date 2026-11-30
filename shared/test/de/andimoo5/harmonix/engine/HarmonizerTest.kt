package de.andimoo5.harmonix.engine

import de.andimoo5.harmonix.music.Duration
import de.andimoo5.harmonix.music.Key
import de.andimoo5.harmonix.music.Melody
import de.andimoo5.harmonix.music.MelodyEvent
import de.andimoo5.harmonix.music.Mode
import de.andimoo5.harmonix.music.NoteLetter
import de.andimoo5.harmonix.music.Pitch
import de.andimoo5.harmonix.music.PitchClass
import de.andimoo5.harmonix.music.TimeSignature
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HarmonizerTest {

    private val cMajor = Key(PitchClass(NoteLetter.C))
    private val aMinor = Key(PitchClass(NoteLetter.A), Mode.HARMONIC_MINOR)
    private val ranges = VoiceRanges()
    private val harmonizer = Harmonizer()

    private fun p(letter: NoteLetter, octave: Int, alter: Int = 0) = Pitch(letter, octave, alter)

    private fun quarters(key: Key, timeSignature: TimeSignature, vararg pitches: Pitch) = Melody(
        key = key,
        timeSignature = timeSignature,
        events = pitches.map { MelodyEvent(it, Duration.QUARTER) }
    )

    @Test
    fun `a major melody is set without breaking a hard rule`() {
        val melody = quarters(
            cMajor, TimeSignature.COMMON,
            p(NoteLetter.C, 5), p(NoteLetter.E, 5), p(NoteLetter.G, 5),
            p(NoteLetter.E, 5), p(NoteLetter.D, 5), p(NoteLetter.C, 5)
        )
        val setting = harmonizer.harmonize(melody)

        assertEquals(emptyList(), setting.violations)
        assertEquals(melody.soundingNotes.size, setting.voicings.size)
        assertEquals(1, setting.voicings.last().triad.degree)
        for (index in setting.voicings.indices) {
            assertEquals(melody.soundingNotes[index].pitch, setting.voicings[index].soprano)
            for (voice in Voice.entries) {
                assertTrue(
                    setting.voicings[index].midi(voice) in ranges.of(voice),
                    "voice $voice out of range at ${index + 1}"
                )
            }
        }
    }

    @Test
    fun `the search is deterministic`() {
        val melody = quarters(
            cMajor, TimeSignature.COMMON,
            p(NoteLetter.G, 4), p(NoteLetter.A, 4), p(NoteLetter.B, 4),
            p(NoteLetter.C, 5), p(NoteLetter.D, 5), p(NoteLetter.C, 5)
        )
        val first = harmonizer.harmonize(melody)
        val second = Harmonizer().harmonize(melody)
        assertEquals(first.voicings, second.voicings)
        assertEquals(first.cost, second.cost, 1e-9)
    }

    @Test
    fun `a minor melody uses the major dominant`() {
        val melody = quarters(
            aMinor, TimeSignature.COMMON,
            p(NoteLetter.A, 4), p(NoteLetter.B, 4), p(NoteLetter.C, 5),
            p(NoteLetter.B, 4), p(NoteLetter.A, 4)
        )
        val setting = harmonizer.harmonize(melody)

        assertEquals(emptyList(), setting.violations)
        assertEquals(1, setting.voicings.last().triad.degree)
        val dominants = setting.voicings.filter { it.triad.degree == 5 }
        assertTrue(
            dominants.all { it.triad.quality(aMinor) == de.andimoo5.harmonix.music.TriadQuality.MAJOR },
            "every dominant must be major in harmonic minor"
        )
    }

    @Test
    fun `a repeated melody note is still a legal setting`() {
        val melody = quarters(
            cMajor, TimeSignature.COMMON,
            p(NoteLetter.E, 5), p(NoteLetter.E, 5), p(NoteLetter.F, 5),
            p(NoteLetter.E, 5), p(NoteLetter.D, 5), p(NoteLetter.C, 5)
        )
        val setting = harmonizer.harmonize(melody)
        assertEquals(emptyList(), setting.violations)
        assertEquals(melody.soundingNotes.size, setting.voicings.size)
    }

    @Test
    fun `a melody with rests keeps its gaps`() {
        val melody = Melody(
            key = cMajor,
            timeSignature = TimeSignature.COMMON,
            events = listOf(
                MelodyEvent(p(NoteLetter.C, 5), Duration.QUARTER),
                MelodyEvent(null, Duration.QUARTER),
                MelodyEvent(p(NoteLetter.E, 5), Duration.HALF),
                MelodyEvent(p(NoteLetter.C, 5), Duration.HALF)
            )
        )
        val setting = harmonizer.harmonize(melody)
        assertEquals(emptyList(), setting.violations)
        assertEquals(3, setting.voicings.size)
        assertEquals(Duration.HALF, setting.notes[1].start)
    }

    @Test
    fun `a melody below the soprano range is moved up and reported`() {
        val melody = quarters(
            cMajor, TimeSignature.COMMON,
            p(NoteLetter.C, 3), p(NoteLetter.D, 3), p(NoteLetter.E, 3),
            p(NoteLetter.D, 3), p(NoteLetter.C, 3)
        )
        val setting = harmonizer.harmonize(melody)
        assertEquals(emptyList(), setting.violations)
        assertEquals("C4", setting.notes.first().pitch.name)
        assertTrue(setting.warnings.any { it.contains("soprano range") })
    }

    @Test
    fun `a melody that cannot close on the tonic says so`() {
        val melody = quarters(
            cMajor, TimeSignature.COMMON,
            p(NoteLetter.C, 5), p(NoteLetter.D, 5), p(NoteLetter.E, 5), p(NoteLetter.D, 5)
        )
        val setting = harmonizer.harmonize(melody)
        assertEquals(emptyList(), setting.violations)
        assertTrue(setting.warnings.any { it.contains("tonic") })
    }

    @Test
    fun `a compound-metre melody is set as well`() {
        val melody = Melody(
            key = cMajor,
            timeSignature = TimeSignature.SIX_EIGHT,
            events = listOf(
                MelodyEvent(p(NoteLetter.C, 5), Duration.EIGHTH),
                MelodyEvent(p(NoteLetter.D, 5), Duration.EIGHTH),
                MelodyEvent(p(NoteLetter.E, 5), Duration.EIGHTH),
                MelodyEvent(p(NoteLetter.F, 5), Duration.EIGHTH),
                MelodyEvent(p(NoteLetter.G, 5), Duration.EIGHTH),
                MelodyEvent(p(NoteLetter.C, 5), Duration.EIGHTH)
            )
        )
        val setting = harmonizer.harmonize(melody)
        assertEquals(emptyList(), setting.violations)
        assertEquals(6, setting.voicings.size)
    }

    @Test
    fun `the report names the chords and the key`() {
        val melody = quarters(
            cMajor, TimeSignature.COMMON,
            p(NoteLetter.C, 5), p(NoteLetter.G, 4), p(NoteLetter.C, 5)
        )
        val text = harmonizer.harmonize(melody).report()
        assertTrue(text.contains("C major"))
        assertTrue(text.contains("I"))
        assertTrue(text.contains("S"))
    }

    @Test
    fun `a far key is set with correct spelling`() {
        val fisMajor = Key(PitchClass(NoteLetter.F, 1), Mode.MAJOR)
        val melody = quarters(
            fisMajor, TimeSignature.COMMON,
            p(NoteLetter.F, 4, alter = 1), p(NoteLetter.G, 4, alter = 1), p(NoteLetter.A, 4, alter = 1),
            p(NoteLetter.G, 4, alter = 1), p(NoteLetter.F, 4, alter = 1)
        )
        val setting = harmonizer.harmonize(melody)
        assertEquals(emptyList(), setting.violations)
        // The seventh degree of F sharp major is an E sharp, not an F.
        val leadingTone = fisMajor.leadingTone
        assertEquals("E#", leadingTone?.name)
    }
}
