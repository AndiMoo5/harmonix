package de.andimoo5.harmonix.music

import kotlin.test.Test
import kotlin.test.assertEquals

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
        assertEquals("C", Triad(1).doubledPitchClass(cMajor).name)
        assertEquals("E", Triad(5).doubledPitchClass(aHarmonicMinor).name)
        assertEquals("D", Triad(7).doubledPitchClass(cMajor).name)
        assertEquals("D", Triad(2).doubledPitchClass(aHarmonicMinor).name)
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
