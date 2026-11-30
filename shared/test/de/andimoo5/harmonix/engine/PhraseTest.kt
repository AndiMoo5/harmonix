package de.andimoo5.harmonix.engine

import de.andimoo5.harmonix.music.Duration
import de.andimoo5.harmonix.music.Key
import de.andimoo5.harmonix.music.Melody
import de.andimoo5.harmonix.music.MelodyEvent
import de.andimoo5.harmonix.music.NoteLetter
import de.andimoo5.harmonix.music.Pitch
import de.andimoo5.harmonix.music.PitchClass
import de.andimoo5.harmonix.music.Rational
import de.andimoo5.harmonix.music.TimeSignature
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PhraseTest {

    private val cMajor = Key(PitchClass(NoteLetter.C))
    private fun p(letter: NoteLetter, octave: Int = 5) = Pitch(letter, octave)

    private fun melody(vararg events: MelodyEvent) =
        Melody(key = cMajor, timeSignature = TimeSignature.COMMON, events = events.toList())

    private fun note(letter: NoteLetter, duration: Rational = Duration.QUARTER) =
        MelodyEvent(p(letter), duration)

    private fun rest(duration: Rational = Duration.QUARTER) = MelodyEvent(null, duration)

    @Test
    fun `a melody without rests or long notes is one phrase`() {
        val single = melody(
            note(NoteLetter.C), note(NoteLetter.D), note(NoteLetter.E), note(NoteLetter.F)
        )
        assertEquals(listOf(Phrase(0, 3)), Phrases.detect(single))
    }

    @Test
    fun `a rest ends the phrase`() {
        val twoPhrases = melody(
            note(NoteLetter.C), note(NoteLetter.D),
            rest(),
            note(NoteLetter.E), note(NoteLetter.F)
        )
        assertEquals(listOf(Phrase(0, 1), Phrase(2, 3)), Phrases.detect(twoPhrases))
    }

    @Test
    fun `a long note ending on a bar line ends the phrase`() {
        // Four quarters fill one bar of 4/4; the half note closes the second.
        val acrossBars = melody(
            note(NoteLetter.C), note(NoteLetter.D), note(NoteLetter.E), note(NoteLetter.F),
            note(NoteLetter.G, Duration.QUARTER), note(NoteLetter.A, Duration.QUARTER),
            note(NoteLetter.G, Duration.HALF),
            note(NoteLetter.F), note(NoteLetter.E), note(NoteLetter.D), note(NoteLetter.C)
        )
        val phrases = Phrases.detect(acrossBars)
        assertEquals(listOf(Phrase(0, 6), Phrase(7, 10)), phrases)
    }

    @Test
    fun `a short note at a bar line does not end the phrase`() {
        // Every note is a quarter, so every fourth one lands on a bar line; none of
        // them may split the phrase, because a quarter note is no phrase ending.
        val running = melody(
            note(NoteLetter.C), note(NoteLetter.D), note(NoteLetter.E), note(NoteLetter.F),
            note(NoteLetter.G), note(NoteLetter.A), note(NoteLetter.B), note(NoteLetter.C)
        )
        assertEquals(listOf(Phrase(0, 7)), Phrases.detect(running))
    }

    @Test
    fun `the last note always ends a phrase`() {
        val phrases = Phrases.detect(melody(note(NoteLetter.C), note(NoteLetter.D)))
        assertEquals(1, phrases.size)
        assertEquals(1, phrases.last().end)
    }

    @Test
    fun `phrases cover the melody without gaps or overlap`() {
        val melodyWithBreaks = melody(
            note(NoteLetter.C, Duration.HALF), note(NoteLetter.D, Duration.HALF),
            rest(Duration.HALF),
            note(NoteLetter.E), note(NoteLetter.F), note(NoteLetter.G, Duration.HALF)
        )
        val phrases = Phrases.detect(melodyWithBreaks)
        assertEquals(0, phrases.first().start)
        assertEquals(melodyWithBreaks.soundingNotes.lastIndex, phrases.last().end)
        for (index in 0 until phrases.lastIndex) {
            assertEquals(phrases[index].end + 1, phrases[index + 1].start)
        }
        assertTrue(phrases.all { it.length >= 1 })
    }

    @Test
    fun `phrase ends are reported as note indices`() {
        val twoPhrases = melody(
            note(NoteLetter.C), note(NoteLetter.D),
            rest(),
            note(NoteLetter.E), note(NoteLetter.F)
        )
        assertEquals(setOf(1, 3), Phrases.endIndices(twoPhrases))
    }

    @Test
    fun `a melody of a single note has a single phrase`() {
        val one = melody(note(NoteLetter.C, Duration.WHOLE))
        assertEquals(listOf(Phrase(0, 0)), Phrases.detect(one))
    }
}
