package de.andimoo5.harmonix.export

import de.andimoo5.harmonix.engine.Harmonization
import de.andimoo5.harmonix.music.Key
import de.andimoo5.harmonix.music.Rational
import de.andimoo5.harmonix.music.TimeSignature
import de.andimoo5.harmonix.notation.NoteValue

/**
 * Writes a harmonization as a MusicXML score.
 *
 * One part with two staves under a bracket: soprano and alto on the treble staff,
 * tenor and bass on the bass staff. Each staff is written in one voice of its own
 * and the two voices of a staff are written as chords, because all four parts move
 * together — that is what makes the result render as a choral score in any notation
 * program rather than as four separate staves.
 *
 * The layout itself comes from [ScoreLayout], so the accidentals and the ties are
 * decided before any XML is produced.
 */
object MusicXml {

    /** MusicXML divisions per quarter note, from [NoteValue]. */
    private const val DIVISIONS = NoteValue.DIVISIONS_PER_QUARTER

    /** Writes [harmonization] as a MusicXML document. */
    fun write(harmonization: Harmonization, title: String = "Organ harmonization"): String {
        val score = ScoreLayout.layout(harmonization)
        require(score.measures.isNotEmpty()) { "A score without measures cannot be written." }

        val sb = StringBuilder(8192)
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<!DOCTYPE score-partwise PUBLIC \"-//Recordare//DTD MusicXML 4.0 Partwise//EN\" ")
        sb.append("\"http://www.musicxml.org/dtds/partwise.dtd\">\n")
        sb.append("<score-partwise version=\"4.0\">\n")
        sb.append("  <work><work-title>").append(escape(title)).append("</work-title></work>\n")
        sb.append("  <part-list>\n")
        sb.append("    <score-part id=\"P1\">\n")
        sb.append("      <part-name>Choir</part-name>\n")
        sb.append("    </score-part>\n")
        sb.append("  </part-list>\n")
        sb.append("  <part id=\"P1\">\n")

        for (measure in score.measures) {
            sb.append("    <measure number=\"").append(measure.number).append("\">\n")
            if (measure.number == 1) {
                appendAttributes(sb, harmonization.key, harmonization.timeSignature)
            }
            appendStaff(sb, measure.staves[0], voice = 1, staff = 1)
            sb.append("      <backup><duration>")
                .append(divisionsOf(score.barLength))
                .append("</duration></backup>\n")
            appendStaff(sb, measure.staves[1], voice = 2, staff = 2)
            sb.append("    </measure>\n")
        }

        sb.append("  </part>\n")
        sb.append("</score-partwise>\n")
        return sb.toString()
    }

    private fun appendAttributes(sb: StringBuilder, key: Key, metre: TimeSignature) {
        sb.append("      <attributes>\n")
        sb.append("        <divisions>").append(DIVISIONS).append("</divisions>\n")
        sb.append("        <key><fifths>").append(key.keySignature).append("</fifths></key>\n")
        sb.append("        <time>\n")
        sb.append("          <beats>").append(metre.beats).append("</beats>\n")
        sb.append("          <beat-type>").append(metre.beatUnit).append("</beat-type>\n")
        sb.append("        </time>\n")
        sb.append("        <staves>2</staves>\n")
        sb.append("        <clef number=\"1\"><sign>G</sign><line>2</line></clef>\n")
        sb.append("        <clef number=\"2\"><sign>F</sign><line>4</line></clef>\n")
        sb.append("      </attributes>\n")
    }

    private fun appendStaff(sb: StringBuilder, events: List<WrittenEvent>, voice: Int, staff: Int) {
        for (event in events) {
            val values = NoteValue.decompose(NoteValue.divisionsOf(event.duration))
            for ((index, value) in values.withIndex()) {
                appendEvent(
                    sb = sb,
                    event = event,
                    value = value,
                    voice = voice,
                    staff = staff,
                    isFirst = index == 0,
                    isLast = index == values.lastIndex
                )
            }
        }
    }

    /**
     * Writes one printed note value belonging to [event].
     *
     * A sounding note that needs more than one printed value — a held note that does
     * not fit a single type — becomes a chain of tied notes. [isFirst] and [isLast]
     * say where in that chain this value stands, and a note that continues across a
     * bar line is tied by the event itself.
     */
    private fun appendEvent(
        sb: StringBuilder,
        event: WrittenEvent,
        value: NoteValue,
        voice: Int,
        staff: Int,
        isFirst: Boolean,
        isLast: Boolean
    ) {
        val tieStop = event.tieStop && isFirst
        val tieStart = event.tieStart || !isLast

        if (event.isRest) {
            sb.append("      <note>\n")
            sb.append("        <rest/>\n")
            appendDuration(sb, value)
            sb.append("        <voice>").append(voice).append("</voice>\n")
            appendType(sb, value)
            sb.append("        <staff>").append(staff).append("</staff>\n")
            sb.append("      </note>\n")
            return
        }

        for ((index, pitch) in event.notes.withIndex()) {
            sb.append("      <note>\n")
            if (index > 0) sb.append("        <chord/>\n")
            sb.append("        <pitch>")
            sb.append("<step>").append(pitch.letter.name).append("</step>")
            sb.append("<alter>").append(pitch.alter).append("</alter>")
            sb.append("<octave>").append(pitch.octave).append("</octave>")
            sb.append("</pitch>\n")
            appendDuration(sb, value)
            if (tieStop) sb.append("        <tie type=\"stop\"/>\n")
            if (tieStart) sb.append("        <tie type=\"start\"/>\n")
            sb.append("        <voice>").append(voice).append("</voice>\n")
            appendType(sb, value)
            val accidental = event.accidentals.getOrNull(index)
            if (accidental != null) {
                sb.append("        <accidental>").append(accidental.musicXml).append("</accidental>\n")
            }
            sb.append("        <staff>").append(staff).append("</staff>\n")
            if (tieStop || tieStart) {
                sb.append("        <notations>")
                if (tieStop) sb.append("<tied type=\"stop\"/>")
                if (tieStart) sb.append("<tied type=\"start\"/>")
                sb.append("</notations>\n")
            }
            sb.append("      </note>\n")
        }
    }

    private fun appendDuration(sb: StringBuilder, value: NoteValue) {
        sb.append("        <duration>").append(value.divisions).append("</duration>\n")
    }

    private fun appendType(sb: StringBuilder, value: NoteValue) {
        sb.append("        <type>").append(value.type).append("</type>\n")
        repeat(value.dots) { sb.append("        <dot/>\n") }
    }

    /** The divisions of a rational duration. */
    private fun divisionsOf(duration: Rational): Int = NoteValue.divisionsOf(duration)

    private fun escape(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
