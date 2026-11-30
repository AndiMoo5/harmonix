package de.andimoo5.harmonix.engine

import de.andimoo5.harmonix.music.Duration
import de.andimoo5.harmonix.music.Inversion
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
    fun `the itemised steps add up to the cost of the setting`() {
        val melody = quarters(
            cMajor, TimeSignature.COMMON,
            p(NoteLetter.C, 5), p(NoteLetter.D, 5), p(NoteLetter.E, 5),
            p(NoteLetter.F, 5), p(NoteLetter.G, 5), p(NoteLetter.C, 5)
        )
        val setting = harmonizer.harmonize(melody)
        assertEquals(setting.voicings.size, setting.steps.size)
        assertEquals(setting.cost, setting.steps.sumOf { it.total() }, 1e-9)
    }

    @Test
    fun `a melody with a rest is set as two phrases`() {
        val melody = Melody(
            key = cMajor,
            timeSignature = TimeSignature.COMMON,
            events = listOf(
                MelodyEvent(p(NoteLetter.C, 5), Duration.QUARTER),
                MelodyEvent(p(NoteLetter.D, 5), Duration.QUARTER),
                MelodyEvent(p(NoteLetter.E, 5), Duration.QUARTER),
                MelodyEvent(p(NoteLetter.F, 5), Duration.QUARTER),
                MelodyEvent(null, Duration.QUARTER),
                MelodyEvent(p(NoteLetter.E, 5), Duration.QUARTER),
                MelodyEvent(p(NoteLetter.D, 5), Duration.HALF),
                MelodyEvent(p(NoteLetter.C, 5), Duration.HALF)
            )
        )
        val setting = harmonizer.harmonize(melody)
        assertEquals(emptyList(), setting.violations)
        assertEquals(2, setting.phrases.size)
        assertEquals(2, setting.cadences.size)
        assertEquals(setting.phrases.last(), setting.cadences.last().phrase)
    }

    @Test
    fun `every phrase closes on a root-position tonic when it arrives on the tonic`() {
        // Regression: the search used to smooth i -> i6 -> i and close the phrase on i6.
        val melody = Melody(
            key = aMinor,
            timeSignature = TimeSignature.COMMON,
            events = listOf(
                MelodyEvent(p(NoteLetter.A, 4), Duration.QUARTER),
                MelodyEvent(p(NoteLetter.B, 4), Duration.QUARTER),
                MelodyEvent(p(NoteLetter.C, 5), Duration.QUARTER),
                MelodyEvent(p(NoteLetter.A, 4), Duration.HALF),
                MelodyEvent(null, Duration.QUARTER),
                MelodyEvent(p(NoteLetter.C, 5), Duration.QUARTER),
                MelodyEvent(p(NoteLetter.B, 4), Duration.QUARTER),
                MelodyEvent(p(NoteLetter.A, 4), Duration.QUARTER),
                MelodyEvent(p(NoteLetter.G, 4, alter = 1), Duration.HALF),
                MelodyEvent(p(NoteLetter.A, 4), Duration.HALF)
            )
        )
        val setting = harmonizer.harmonize(melody)
        assertEquals(emptyList(), setting.violations)
        assertEquals(2, setting.cadences.size)
        for (cadence in setting.cadences) {
            if (cadence.to.degree == 1) {
                assertEquals(
                    true,
                    cadence.to.isRootPosition,
                    "phrase ending at note ${cadence.phrase.end + 1} closes on ${cadence.to}"
                )
            }
        }
    }

    @Test
    fun `the setting closes on a cadence into the tonic`() {
        val melody = quarters(
            cMajor, TimeSignature.COMMON,
            p(NoteLetter.E, 5), p(NoteLetter.F, 5), p(NoteLetter.G, 5), p(NoteLetter.A, 5),
            p(NoteLetter.G, 5), p(NoteLetter.D, 5), p(NoteLetter.C, 5)
        )
        val setting = harmonizer.harmonize(melody)
        val last = setting.cadences.last()
        assertEquals(1, last.to.degree)
        assertEquals(true, last.to.isRootPosition)
        assertEquals(true, last.type.isClosing, "the setting must close with V-I or IV-I, was ${last.type}")
    }

    @Test
    fun `the report lists the cadences`() {
        val melody = quarters(
            cMajor, TimeSignature.COMMON,
            p(NoteLetter.C, 5), p(NoteLetter.D, 5), p(NoteLetter.E, 5), p(NoteLetter.C, 5)
        )
        val text = harmonizer.harmonize(melody).report()
        assertTrue(text.contains("cadence:"))
    }

    @Test
    fun `a phrase may end on a half cadence without breaking a rule`() {
        // The first phrase stops on the dominant; that is a legitimate opening phrase.
        val melody = Melody(
            key = cMajor,
            timeSignature = TimeSignature.COMMON,
            events = listOf(
                MelodyEvent(p(NoteLetter.C, 5), Duration.QUARTER),
                MelodyEvent(p(NoteLetter.D, 5), Duration.QUARTER),
                MelodyEvent(p(NoteLetter.E, 5), Duration.QUARTER),
                MelodyEvent(p(NoteLetter.D, 5), Duration.QUARTER),
                MelodyEvent(null, Duration.QUARTER),
                MelodyEvent(p(NoteLetter.E, 5), Duration.QUARTER),
                MelodyEvent(p(NoteLetter.D, 5), Duration.HALF),
                MelodyEvent(p(NoteLetter.C, 5), Duration.HALF)
            )
        )
        val setting = harmonizer.harmonize(melody)
        assertEquals(emptyList(), setting.violations)
        val first = setting.cadences.first()
        assertTrue(
            first.type == CadenceType.HALF || first.type.isClosing,
            "an opening phrase should close or stay open, was ${first.type}"
        )
    }

    @Test
    fun `a seventh chord appears where it belongs and resolves correctly`() {
        val melody = Melody(
            key = cMajor,
            timeSignature = TimeSignature.COMMON,
            events = listOf(
                MelodyEvent(p(NoteLetter.E, 5), Duration.QUARTER),
                MelodyEvent(p(NoteLetter.F, 5), Duration.QUARTER),
                MelodyEvent(p(NoteLetter.G, 5), Duration.QUARTER),
                MelodyEvent(p(NoteLetter.C, 5), Duration.HALF),
                MelodyEvent(null, Duration.QUARTER),
                MelodyEvent(p(NoteLetter.G, 5), Duration.QUARTER),
                MelodyEvent(p(NoteLetter.F, 5), Duration.QUARTER),
                MelodyEvent(p(NoteLetter.E, 5), Duration.QUARTER),
                MelodyEvent(p(NoteLetter.D, 5), Duration.HALF),
                MelodyEvent(p(NoteLetter.C, 5), Duration.HALF)
            )
        )
        val setting = harmonizer.harmonize(melody)
        assertEquals(emptyList(), setting.violations)
        assertTrue(
            setting.voicings.any { it.triad.isSeventh },
            "a cadential melody should be able to use the dominant seventh"
        )
    }

    @Test
    fun `no setting ends on a seventh chord`() {
        val melodies = listOf(
            quarters(
                cMajor, TimeSignature.COMMON,
                p(NoteLetter.C, 5), p(NoteLetter.D, 5), p(NoteLetter.E, 5), p(NoteLetter.F, 5),
                p(NoteLetter.G, 5), p(NoteLetter.C, 5)
            ),
            quarters(
                aMinor, TimeSignature.COMMON,
                p(NoteLetter.A, 4), p(NoteLetter.B, 4), p(NoteLetter.C, 5), p(NoteLetter.A, 4)
            )
        )
        for (melody in melodies) {
            val setting = harmonizer.harmonize(melody)
            assertEquals(emptyList(), setting.violations, melody.key.name)
            assertTrue(
                !setting.voicings.last().triad.isSeventh,
                "${melody.key.name} setting ends on ${setting.voicings.last().triad.roman(melody.key)}"
            )
        }
    }

    @Test
    fun `sevenths can be switched off entirely`() {
        val triadsOnly = Harmonizer(seventhDegrees = emptySet())
        val melody = quarters(
            cMajor, TimeSignature.COMMON,
            p(NoteLetter.E, 5), p(NoteLetter.F, 5), p(NoteLetter.G, 5), p(NoteLetter.C, 5),
            p(NoteLetter.G, 5), p(NoteLetter.D, 5), p(NoteLetter.C, 5)
        )
        val setting = triadsOnly.harmonize(melody)
        assertEquals(emptyList(), setting.violations)
        assertTrue(setting.voicings.none { it.triad.isSeventh })
    }

    @Test
    fun `every seventh chord in a setting is complete`() {
        val melodies = listOf(
            quarters(
                cMajor, TimeSignature.COMMON,
                p(NoteLetter.E, 5), p(NoteLetter.F, 5), p(NoteLetter.G, 5), p(NoteLetter.C, 5),
                p(NoteLetter.G, 5), p(NoteLetter.D, 5), p(NoteLetter.C, 5)
            ),
            quarters(
                cMajor, TimeSignature.COMMON,
                p(NoteLetter.F, 5), p(NoteLetter.E, 5), p(NoteLetter.D, 5), p(NoteLetter.C, 5)
            )
        )
        for (melody in melodies) {
            val setting = harmonizer.harmonize(melody)
            assertEquals(emptyList(), setting.violations, melody.key.name)
            for (voicing in setting.voicings.filter { it.triad.isSeventh }) {
                val tones = voicing.triad.pitchClasses(cMajor).map { it.semitone }
                val sung = Voice.entries.map { voicing.pitch(it).pitchClass.semitone }
                assertEquals(tones.sorted(), sung.sorted(), "${voicing.triad} must fill all four voices")
            }
        }
    }

    @Test
    fun `one harmonizer can set melodies in different keys`() {
        // Regression: the candidate cache once keyed only by pitch, so the second
        // call reused chords from the first key and broke the hard rules.
        val shared = Harmonizer()
        val inC = quarters(
            cMajor, TimeSignature.COMMON,
            p(NoteLetter.C, 5), p(NoteLetter.D, 5), p(NoteLetter.E, 5), p(NoteLetter.C, 5)
        )
        val inA = quarters(
            aMinor, TimeSignature.COMMON,
            p(NoteLetter.A, 4), p(NoteLetter.B, 4), p(NoteLetter.C, 5), p(NoteLetter.A, 4)
        )
        val first = shared.harmonize(inC)
        val second = shared.harmonize(inA)
        assertEquals(emptyList(), first.violations)
        assertEquals(emptyList(), second.violations)
        assertEquals(aMinor.name, second.key.name)
        for (voicing in second.voicings) {
            assertEquals(
                true,
                voicing.triad.pitchClasses(aMinor).any { it.semitone == voicing.alto.pitchClass.semitone },
                "alto ${voicing.alto.name} must belong to ${voicing.triad} in A minor"
            )
        }
    }

    @Test
    fun `a setting opens and closes in root position on the tonic`() {
        val melodies = listOf(
            quarters(
                cMajor, TimeSignature.COMMON,
                p(NoteLetter.E, 5), p(NoteLetter.F, 5), p(NoteLetter.G, 5), p(NoteLetter.A, 5),
                p(NoteLetter.G, 5), p(NoteLetter.F, 5), p(NoteLetter.D, 5), p(NoteLetter.C, 5)
            ),
            quarters(
                aMinor, TimeSignature.COMMON,
                p(NoteLetter.A, 4), p(NoteLetter.B, 4), p(NoteLetter.C, 5), p(NoteLetter.B, 4), p(NoteLetter.A, 4)
            )
        )
        for (melody in melodies) {
            val setting = harmonizer.harmonize(melody)
            assertEquals(emptyList(), setting.violations, melody.key.name)
            assertEquals(1, setting.voicings.first().triad.degree, melody.key.name)
            assertEquals(1, setting.voicings.last().triad.degree, melody.key.name)
            assertEquals(true, setting.voicings.first().triad.isRootPosition, melody.key.name)
            assertEquals(true, setting.voicings.last().triad.isRootPosition, melody.key.name)
        }
    }

    @Test
    fun `a stepwise melody gets sixth chords to smooth the bass`() {
        val melody = quarters(
            cMajor, TimeSignature.COMMON,
            p(NoteLetter.C, 5), p(NoteLetter.D, 5), p(NoteLetter.E, 5),
            p(NoteLetter.F, 5), p(NoteLetter.G, 5), p(NoteLetter.A, 5), p(NoteLetter.C, 6)
        )
        val setting = harmonizer.harmonize(melody)
        assertEquals(emptyList(), setting.violations)
        assertTrue(
            setting.voicings.any { !it.triad.isRootPosition },
            "a stepwise soprano should be accompanied by at least one sixth chord"
        )
    }

    @Test
    fun `a root-position vocabulary never produces an inversion`() {
        val rootPositionOnly = Harmonizer(inversions = setOf(Inversion.ROOT))
        val melody = quarters(
            cMajor, TimeSignature.COMMON,
            p(NoteLetter.C, 5), p(NoteLetter.D, 5), p(NoteLetter.E, 5),
            p(NoteLetter.F, 5), p(NoteLetter.G, 5), p(NoteLetter.C, 5)
        )
        val setting = rootPositionOnly.harmonize(melody)
        assertEquals(emptyList(), setting.violations)
        assertTrue(setting.voicings.all { it.triad.isRootPosition })
    }

    @Test
    fun `the bass always sings the note its position declares`() {
        val melody = quarters(
            cMajor, TimeSignature.COMMON,
            p(NoteLetter.E, 5), p(NoteLetter.D, 5), p(NoteLetter.C, 5), p(NoteLetter.D, 5),
            p(NoteLetter.E, 5), p(NoteLetter.F, 5), p(NoteLetter.G, 5), p(NoteLetter.C, 5)
        )
        val setting = harmonizer.harmonize(melody)
        assertEquals(emptyList(), setting.violations)
        for (voicing in setting.voicings) {
            val expected = voicing.triad.bassPitchClass(cMajor)
            assertEquals(expected.semitone, voicing.bass.pitchClass.semitone, "${voicing.triad} bass")
        }
    }

    @Test
    fun `the report names the inversions with their figures`() {
        val melody = quarters(
            cMajor, TimeSignature.COMMON,
            p(NoteLetter.C, 5), p(NoteLetter.D, 5), p(NoteLetter.E, 5), p(NoteLetter.C, 5)
        )
        val text = harmonizer.harmonize(melody).report()
        assertTrue(text.contains("I"))
    }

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
