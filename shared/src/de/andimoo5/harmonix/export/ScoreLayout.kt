package de.andimoo5.harmonix.export

import de.andimoo5.harmonix.engine.Harmonization
import de.andimoo5.harmonix.engine.SatbVoicing
import de.andimoo5.harmonix.engine.Voice
import de.andimoo5.harmonix.music.Pitch
import de.andimoo5.harmonix.music.Rational
import de.andimoo5.harmonix.notation.Accidental
import de.andimoo5.harmonix.notation.AccidentalPolicy
import de.andimoo5.harmonix.notation.Clef

/**
 * Sorts a setting into printable notation.
 *
 * This is the step between the engine and the page: the engine decides which notes
 * a voice sings, this decides how they are written. It produces no XML of its own,
 * only a list of written notes per staff, so the same layout can feed MusicXML now
 * and a Compose staff later without a second implementation.
 *
 * @property measures The measures of the score, in order.
 * @property barLength Length of one measure in whole notes.
 */
data class WrittenScore(
    val measures: List<WrittenMeasure>,
    val barLength: Rational
) {
    /** Total length of the written score. */
    val duration: Rational get() = barLength * measures.size.toLong()
}

/**
 * One measure of the written score.
 *
 * @property staves Two entries: the upper staff (soprano and alto) and the lower
 *   staff (tenor and bass), each a list of written events in time order.
 */
data class WrittenMeasure(
    val number: Int,
    val staves: List<List<WrittenEvent>>
)

/**
 * One written event: either a chord on the staff or a rest.
 *
 * @property duration How long it is written as, in whole notes.
 * @property notes The pitches, top to bottom. Empty for a rest.
 * @property tieStart True when the event continues into the next one.
 * @property tieStop True when the event continues the previous one.
 * @property accidentals The sign printed for each note, `null` where none is needed.
 */
data class WrittenEvent(
    val duration: Rational,
    val notes: List<Pitch>,
    val tieStart: Boolean = false,
    val tieStop: Boolean = false,
    val accidentals: List<Accidental?> = emptyList()
) {
    /** True for a rest. */
    val isRest: Boolean get() = notes.isEmpty()
}

/**
 * Lays a harmonization out as a two-staff score.
 *
 * The upper staff carries soprano and alto, the lower staff tenor and bass, which is
 * the grand-staff arrangement of a choral setting. Notes are cut at bar lines and
 * joined with ties; where the melody rests, both staves get a rest of the same
 * length, so the two staves always span the same time.
 */
object ScoreLayout {

    /** The clefs of the two staves, upper first. */
    val clefs: List<Clef> = listOf(Clef.TREBLE, Clef.BASS)

    /** Lays out [harmonization] as a two-staff score. */
    fun layout(harmonization: Harmonization): WrittenScore {
        val measure = harmonization.timeSignature
        val barLength = measure.barLength
        val segments = segmentsOf(harmonization)
        if (segments.isEmpty()) return WrittenScore(emptyList(), barLength)

        val total = segments.last().end
        val measureCount = ceilDiv(total, barLength)
        val policies = listOf(
            AccidentalPolicy(harmonization.key),
            AccidentalPolicy(harmonization.key)
        )

        val measures = ArrayList<WrittenMeasure>(measureCount)
        for (index in 0 until measureCount) {
            val from = barLength * index.toLong()
            val to = from + barLength
            val staves = ArrayList<List<WrittenEvent>>(2)
            for (staff in 0..1) {
                val policy = policies[staff]
                policy.nextMeasure()
                staves += staffEvents(segments, harmonization, staff, from, to, policy)
            }
            measures += WrittenMeasure(index + 1, staves)
        }
        return WrittenScore(measures, barLength)
    }

    /** The pieces covering one measure on one staff, with rests filling the gaps. */
    private fun staffEvents(
        segments: List<Segment>,
        harmonization: Harmonization,
        staff: Int,
        from: Rational,
        to: Rational,
        policy: AccidentalPolicy
    ): List<WrittenEvent> {
        val out = ArrayList<WrittenEvent>(4)
        var cursor = from
        for (segment in segments) {
            if (segment.end <= from || segment.start >= to) continue
            val pieceStart = maxOf(segment.start, from)
            val pieceEnd = minOf(segment.end, to)
            if (pieceStart > cursor) {
                out += WrittenEvent(pieceStart - cursor, emptyList())
                cursor = pieceStart
            }
            if (pieceEnd <= cursor) continue
            val pitches = pitchesFor(segment, harmonization, staff)
            val accidentals = pitches.map { policy.decide(it) }
            out += WrittenEvent(
                duration = pieceEnd - cursor,
                notes = pitches,
                tieStart = pieceEnd < segment.end,
                tieStop = pieceStart > segment.start,
                accidentals = accidentals
            )
            cursor = pieceEnd
        }
        if (cursor < to) out += WrittenEvent(to - cursor, emptyList())
        return out.filter { it.duration > Rational.ZERO }
    }

    /** The pitches of the two voices on a staff, high to low. */
    private fun pitchesFor(segment: Segment, harmonization: Harmonization, staff: Int): List<Pitch> {
        val chord = segment.chord ?: return emptyList()
        val pitches = if (staff == 0) {
            listOf(chord.pitch(Voice.SOPRANO), chord.pitch(Voice.ALTO))
        } else {
            listOf(chord.pitch(Voice.TENOR), chord.pitch(Voice.BASS))
        }
        // Dropping a voice from the page would be a silent lie about the setting, so
        // two voices on one staff sharing a pitch is refused rather than merged.
        require(pitches[0].midi != pitches[1].midi) {
            "Two voices of one staff sing ${pitches[0].name}, which cannot be written as a chord."
        }
        return pitches
    }

    /** The setting as a continuous timeline of sounding chords and gaps. */
    private fun segmentsOf(harmonization: Harmonization): List<Segment> {
        val notes = harmonization.notes
        val out = ArrayList<Segment>(notes.size * 2)
        for (index in notes.indices) {
            val note = notes[index]
            val previousEnd = out.lastOrNull()?.end ?: Rational.ZERO
            if (note.start > previousEnd) out += Segment(previousEnd, note.start, null)
            out += Segment(note.start, note.end, harmonization.voicings[index])
        }
        return out
    }

    /** One sounding span: a chord, or a silence when [chord] is `null`. */
    private data class Segment(val start: Rational, val end: Rational, val chord: SatbVoicing?)

    private fun maxOf(a: Rational, b: Rational): Rational = if (a > b) a else b

    private fun minOf(a: Rational, b: Rational): Rational = if (a < b) a else b

    /** Ceiling of `value / unit`, at least one. */
    private fun ceilDiv(value: Rational, unit: Rational): Int {
        val quotient = value / unit
        val whole = quotient.numerator / quotient.denominator
        val exact = quotient.denominator == 1L
        val result = if (exact) whole else whole + 1
        return result.toInt().coerceAtLeast(1)
    }
}
