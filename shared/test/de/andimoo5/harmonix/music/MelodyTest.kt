package de.andimoo5.harmonix.music

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MelodyTest {

    private val cMajor = Key(PitchClass(NoteLetter.C))
    private fun pitch(name: NoteLetter, octave: Int = 5, alter: Int = 0) = Pitch(name, octave, alter)

    @Test
    fun `a tie merges two entries into one sounding note`() {
        val melody = Melody(
            key = cMajor,
            timeSignature = TimeSignature.COMMON,
            events = listOf(
                MelodyEvent(pitch(NoteLetter.C), Duration.HALF),
                MelodyEvent(pitch(NoteLetter.C), Duration.QUARTER, tie = true),
                MelodyEvent(pitch(NoteLetter.D), Duration.QUARTER)
            )
        )
        assertEquals(2, melody.soundingNotes.size)
        val first = melody.soundingNotes[0]
        assertEquals("C5", first.pitch.name)
        assertEquals(Rational.of(3, 4), first.duration)
        assertEquals(Rational.of(3, 4), melody.soundingNotes[1].start)
        assertEquals(Rational.ONE, melody.totalDuration)
    }

    @Test
    fun `a repeated note without a tie is two attacks`() {
        val melody = Melody(
            key = cMajor,
            timeSignature = TimeSignature.COMMON,
            events = listOf(
                MelodyEvent(pitch(NoteLetter.C), Duration.QUARTER),
                MelodyEvent(pitch(NoteLetter.C), Duration.QUARTER)
            )
        )
        assertEquals(2, melody.soundingNotes.size)
        assertEquals(Rational.of(1, 4), melody.soundingNotes[1].start)
    }

    @Test
    fun `a rest moves the clock without creating a note`() {
        val melody = Melody(
            key = cMajor,
            timeSignature = TimeSignature.COMMON,
            events = listOf(
                MelodyEvent(pitch(NoteLetter.C), Duration.QUARTER),
                MelodyEvent(null, Duration.QUARTER),
                MelodyEvent(pitch(NoteLetter.E), Duration.HALF)
            )
        )
        assertEquals(2, melody.soundingNotes.size)
        assertEquals(Rational.of(1, 2), melody.soundingNotes[1].start)
        assertEquals(Rational.ONE, melody.totalDuration)
        assertTrue(melody.problems().isEmpty())
    }

    @Test
    fun `a tie to a different pitch is reported and treated as a fresh attack`() {
        val melody = Melody(
            key = cMajor,
            timeSignature = TimeSignature.COMMON,
            events = listOf(
                MelodyEvent(pitch(NoteLetter.C), Duration.QUARTER),
                MelodyEvent(pitch(NoteLetter.E), Duration.QUARTER, tie = true)
            )
        )
        assertEquals(2, melody.soundingNotes.size)
        assertEquals(1, melody.problems().size)
        assertTrue(melody.problems().first().contains("tied"))
    }

    @Test
    fun `a melody of rests alone is reported as unusable`() {
        val melody = Melody(
            key = cMajor,
            timeSignature = TimeSignature.COMMON,
            events = listOf(MelodyEvent(null, Duration.WHOLE))
        )
        assertTrue(melody.soundingNotes.isEmpty())
        assertEquals(1, melody.problems().size)
    }
}
