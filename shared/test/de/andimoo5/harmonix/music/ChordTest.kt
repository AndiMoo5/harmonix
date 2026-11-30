package de.andimoo5.harmonix.music

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ChordTest {

    private val cMajor = Key(PitchClass(NoteLetter.C))
    private val aHarmonicMinor = Key(PitchClass(NoteLetter.A), Mode.HARMONIC_MINOR)

    private fun qualities(key: Key): List<TriadQuality> =
        (1..7).map { Triad(it).quality(key) }

    @Test
    fun `triad qualities follow the major scale`() {
        assertEquals(
            listOf(
                TriadQuality.MAJOR,
                TriadQuality.MINOR,
                TriadQuality.MINOR,
                TriadQuality.MAJOR,
                TriadQuality.MAJOR,
                TriadQuality.MINOR,
                TriadQuality.DIMINISHED
            ),
            qualities(cMajor)
        )
    }

    @Test
    fun `harmonic minor gives a major dominant and an augmented mediant`() {
        assertEquals(
            listOf(
                TriadQuality.MINOR,
                TriadQuality.DIMINISHED,
                TriadQuality.AUGMENTED,
                TriadQuality.MINOR,
                TriadQuality.MAJOR,
                TriadQuality.MAJOR,
                TriadQuality.DIMINISHED
            ),
            qualities(aHarmonicMinor)
        )
    }

    @Test
    fun `chord notes are spelled from the key`() {
        assertEquals(listOf("C", "E", "G"), Triad(1).pitchClasses(cMajor).map { it.name })
        assertEquals(listOf("B", "D", "F"), Triad(7).pitchClasses(cMajor).map { it.name })
        assertEquals(listOf("E", "G#", "B"), Triad(5).pitchClasses(aHarmonicMinor).map { it.name })
    }

    @Test
    fun `roman numerals mark quality`() {
        assertEquals(listOf("I", "ii", "iii", "IV", "V", "vi", "vii\u00b0"), (1..7).map { Triad(it).roman(cMajor) })
        assertEquals("i", Triad(1).roman(aHarmonicMinor))
        assertEquals("III+", Triad(3).roman(aHarmonicMinor))
        assertEquals("V", Triad(5).roman(aHarmonicMinor))
        assertEquals("vii\u00b0", Triad(7).roman(aHarmonicMinor))
    }

    @Test
    fun `the root is doubled, and a diminished triad doubles its third`() {
        assertEquals("C", Triad(1).doubledPitchClass(cMajor)?.name)
        assertEquals("E", Triad(5).doubledPitchClass(aHarmonicMinor)?.name)
        assertEquals("D", Triad(7).doubledPitchClass(cMajor)?.name)
        assertEquals("D", Triad(2).doubledPitchClass(aHarmonicMinor)?.name)
    }

    @Test
    fun `a seventh chord is never doubled`() {
        assertEquals(null, Triad(5, seventh = true).doubledPitchClass(cMajor))
        assertEquals(emptyList(), Triad(5, seventh = true).doublingOptions(cMajor))
    }

    @Test
    fun `a seventh chord adds the diatonic seventh`() {
        assertEquals(listOf("G", "B", "D", "F"), Triad(5, seventh = true).pitchClasses(cMajor).map { it.name })
        assertEquals("F", Triad(5, seventh = true).seventhPitchClass(cMajor)?.name)
        assertEquals(null, Triad(5).seventhPitchClass(cMajor))
        assertEquals(3, Triad(5).pitchClasses(cMajor).size)
        assertEquals(4, Triad(5, seventh = true).pitchClasses(cMajor).size)
    }

    @Test
    fun `the seventh is spelled from the key, not from the interval alone`() {
        // ii7 in C is D F A C; V7 in A harmonic minor is E G# B D; vii°7 is G# B D F.
        assertEquals(listOf("D", "F", "A", "C"), Triad(2, seventh = true).pitchClasses(cMajor).map { it.name })
        assertEquals(
            listOf("E", "G#", "B", "D"),
            Triad(5, seventh = true).pitchClasses(aHarmonicMinor).map { it.name }
        )
        assertEquals(
            listOf("G#", "B", "D", "F"),
            Triad(7, seventh = true).pitchClasses(aHarmonicMinor).map { it.name }
        )
    }

    @Test
    fun `a seventh chord is labelled with its seventh`() {
        assertEquals("V7", Triad(5, seventh = true).roman(cMajor))
        assertEquals("ii7", Triad(2, seventh = true).roman(cMajor))
        assertEquals("vii\u00b07", Triad(7, seventh = true).roman(cMajor))
        assertEquals("V7", Triad(5, seventh = true).roman(aHarmonicMinor))
    }

    @Test
    fun `a seventh chord exists in root position only`() {
        assertFailsWith<IllegalArgumentException> {
            Triad(5, Inversion.FIRST, seventh = true)
        }
    }

    @Test
    fun `an inversion names the note the bass has to sing`() {
        assertEquals("C", Triad(1).bassPitchClass(cMajor).name)
        assertEquals("E", Triad(1, Inversion.FIRST).bassPitchClass(cMajor).name)
        assertEquals("G", Triad(1, Inversion.SECOND).bassPitchClass(cMajor).name)
        assertEquals("G", Triad(5).bassPitchClass(cMajor).name)
        assertEquals("B", Triad(5, Inversion.FIRST).bassPitchClass(cMajor).name)
    }

    @Test
    fun `a sixth chord may double root or fifth but never the third`() {
        assertEquals(listOf("C", "G"), Triad(1, Inversion.FIRST).doublingOptions(cMajor).map { it.name })
        assertEquals(listOf("C"), Triad(1).doublingOptions(cMajor).map { it.name })
        // V6 = B D G: the leading tone B is barred by the general rule, not by the position.
        assertEquals(listOf("G", "D"), Triad(5, Inversion.FIRST).doublingOptions(cMajor).map { it.name })
    }

    @Test
    fun `figures appear in the roman numeral`() {
        assertEquals("I", Triad(1).roman(cMajor))
        assertEquals("I6", Triad(1, Inversion.FIRST).roman(cMajor))
        assertEquals("V6", Triad(5, Inversion.FIRST).roman(cMajor))
        assertEquals("vii\u00b06", Triad(7, Inversion.FIRST).roman(cMajor))
        assertEquals("i6", Triad(1, Inversion.FIRST).roman(aHarmonicMinor))
        assertEquals("V64", Triad(5, Inversion.SECOND).roman(cMajor))
    }

    @Test
    fun `positions differ as chords and share a degree`() {
        assertEquals(false, Triad(1) == Triad(1, Inversion.FIRST))
        assertEquals(Triad(1), Triad(1, Inversion.FIRST).asRootPosition())
        assertEquals(true, Triad(1, Inversion.FIRST).isRootPosition.not())
        assertEquals(true, Triad(1).isRootPosition)
    }

    @Test
    fun `every diatonic triad stacks two thirds`() {
        for (degree in 1..7) {
            val triad = Triad(degree)
            val tones = triad.pitchClasses(cMajor)
            assertEquals(3, tones.size)
            val root = tones[0].semitone
            val third = (tones[1].semitone - root + 12) % 12
            val fifth = (tones[2].semitone - root + 12) % 12
            assertEquals(true, third == 3 || third == 4, "degree $degree third")
            assertEquals(true, fifth == 6 || fifth == 7 || fifth == 8, "degree $degree fifth")
        }
    }
}
