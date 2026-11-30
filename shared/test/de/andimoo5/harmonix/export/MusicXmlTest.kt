package de.andimoo5.harmonix.export

import de.andimoo5.harmonix.engine.Harmonizer
import de.andimoo5.harmonix.music.Duration
import de.andimoo5.harmonix.music.Key
import de.andimoo5.harmonix.music.Melody
import de.andimoo5.harmonix.music.MelodyEvent
import de.andimoo5.harmonix.music.Mode
import de.andimoo5.harmonix.music.NoteLetter
import de.andimoo5.harmonix.music.Pitch
import de.andimoo5.harmonix.music.PitchClass
import de.andimoo5.harmonix.music.TimeSignature
import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.w3c.dom.Document
import org.w3c.dom.Element

/**
 * Checks the MusicXML output by parsing it.
 *
 * A well-formedness check alone would pass for a document with the notes in the
 * wrong places, so the structural claims are checked too: every measure must add up
 * to the bar length in both voices, both staves must be present, and an accidental
 * that the key signature demands must actually be printed.
 */
class MusicXmlTest {

    private fun p(letter: NoteLetter, octave: Int, alter: Int = 0) = Pitch(letter, octave, alter)
    private val cMajor = Key(PitchClass(NoteLetter.C))
    private val aMinor = Key(PitchClass(NoteLetter.A), Mode.HARMONIC_MINOR)

    private fun quarters(key: Key, vararg pitches: Pitch) = Melody(
        key = key,
        timeSignature = TimeSignature.COMMON,
        events = pitches.map { MelodyEvent(it, Duration.QUARTER) }
    )

    private fun parse(xml: String): Document {
        val factory = DocumentBuilderFactory.newInstance()
        try {
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
        } catch (_: Exception) {
            // The feature is optional; parsing still works without it.
        }
        factory.isNamespaceAware = false
        return factory.newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray()))
    }

    private fun Document.elements(name: String): List<Element> {
        val nodes = getElementsByTagName(name)
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    private fun Element.childText(name: String): String? =
        getElementsByTagName(name).item(0)?.textContent

    @Test
    fun `the output is a well-formed partwise score`() {
        val setting = Harmonizer().harmonize(
            quarters(cMajor, p(NoteLetter.C, 5), p(NoteLetter.D, 5), p(NoteLetter.E, 5), p(NoteLetter.C, 5))
        )
        val document = parse(MusicXml.write(setting))
        assertEquals("score-partwise", document.documentElement.nodeName)
        assertEquals("4.0", document.documentElement.getAttribute("version"))
        assertEquals(1, document.elements("part").size)
        assertEquals(1, document.elements("score-part").size)
    }

    @Test
    fun `the attributes declare divisions, key, metre, two staves and two clefs`() {
        val setting = Harmonizer().harmonize(
            quarters(cMajor, p(NoteLetter.C, 5), p(NoteLetter.D, 5), p(NoteLetter.E, 5), p(NoteLetter.C, 5))
        )
        val document = parse(MusicXml.write(setting))
        val attributes = document.elements("attributes").first()
        assertEquals("8", attributes.childText("divisions"))
        assertEquals("0", attributes.childText("fifths"))
        assertEquals("4", attributes.childText("beats"))
        assertEquals("4", attributes.childText("beat-type"))
        assertEquals("2", attributes.childText("staves"))
        assertEquals(2, attributes.getElementsByTagName("clef").length)
    }

    @Test
    fun `a flat key spells its signature in the fifths element`() {
        val eFlat = Key(PitchClass(NoteLetter.E, -1))
        val setting = Harmonizer().harmonize(
            quarters(eFlat, p(NoteLetter.E, 4, -1), p(NoteLetter.F, 4), p(NoteLetter.G, 4), p(NoteLetter.E, 4, -1))
        )
        val document = parse(MusicXml.write(setting))
        assertEquals("-3", document.elements("fifths").first().textContent)
    }

    @Test
    fun `a melody of four quarters fills one measure`() {
        val setting = Harmonizer().harmonize(
            quarters(cMajor, p(NoteLetter.C, 5), p(NoteLetter.D, 5), p(NoteLetter.E, 5), p(NoteLetter.C, 5))
        )
        val document = parse(MusicXml.write(setting))
        assertEquals(1, document.elements("measure").size)
    }

    @Test
    fun `a melody of six quarters fills two measures`() {
        val setting = Harmonizer().harmonize(
            quarters(
                cMajor,
                p(NoteLetter.C, 5), p(NoteLetter.D, 5), p(NoteLetter.E, 5), p(NoteLetter.F, 5),
                p(NoteLetter.G, 5), p(NoteLetter.C, 5)
            )
        )
        val document = parse(MusicXml.write(setting))
        assertEquals(2, document.elements("measure").size)
    }

    @Test
    fun `every measure adds up to a full bar in both voices`() {
        val setting = Harmonizer().harmonize(
            quarters(
                cMajor,
                p(NoteLetter.C, 5), p(NoteLetter.D, 5), p(NoteLetter.E, 5), p(NoteLetter.F, 5),
                p(NoteLetter.G, 5), p(NoteLetter.A, 5), p(NoteLetter.B, 4), p(NoteLetter.C, 5),
                p(NoteLetter.C, 5), p(NoteLetter.C, 5)
            )
        )
        val document = parse(MusicXml.write(setting))
        val barLength = 4 * 8
        for (measure in document.elements("measure")) {
            val byVoice = HashMap<String, Int>()
            val notes = measure.getElementsByTagName("note")
            for (position in 0 until notes.length) {
                val element = notes.item(position) as Element
                // Only the first note of a chord carries the duration for the chord.
                if (element.getElementsByTagName("chord").length > 0) continue
                val voice = element.childText("voice") ?: "?"
                val duration = element.childText("duration")?.toInt() ?: 0
                byVoice[voice] = (byVoice[voice] ?: 0) + duration
            }
            // The backup element is not a note, so it does not disturb the sums.
            assertEquals(2, byVoice.size, "both voices must be present in every measure")
            for ((voice, total) in byVoice) {
                assertEquals(barLength, total, "voice $voice of measure ${measure.getAttribute("number")}")
            }
        }
    }

    @Test
    fun `the upper staff writes two pitches as a chord`() {
        val setting = Harmonizer().harmonize(
            quarters(cMajor, p(NoteLetter.C, 5), p(NoteLetter.D, 5), p(NoteLetter.E, 5), p(NoteLetter.C, 5))
        )
        val document = parse(MusicXml.write(setting))
        assertTrue(document.elements("chord").isNotEmpty(), "soprano and alto must form chords")
    }

    @Test
    fun `all four voices appear in the score`() {
        val setting = Harmonizer().harmonize(
            quarters(cMajor, p(NoteLetter.C, 5), p(NoteLetter.D, 5), p(NoteLetter.E, 5), p(NoteLetter.C, 5))
        )
        val document = parse(MusicXml.write(setting))
        val sung = document.elements("pitch").map { element ->
            listOf(
                element.childText("step"),
                element.childText("alter"),
                element.childText("octave")
            ).joinToString("/")
        }.toSet()
        for (voicing in setting.voicings) {
            for (pitch in voicing.midis().indices) {
                val note = voicing.pitch(de.andimoo5.harmonix.engine.Voice.entries[pitch])
                val key = listOf(note.letter.name, note.alter.toString(), note.octave.toString()).joinToString("/")
                assertTrue(sung.contains(key), "expected $key in the written score")
            }
        }
    }

    @Test
    fun `a raised seventh of harmonic minor is written with a sharp`() {
        val setting = Harmonizer().harmonize(
            quarters(aMinor, p(NoteLetter.B, 4), p(NoteLetter.C, 5), p(NoteLetter.G, 4, 1), p(NoteLetter.A, 4))
        )
        val xml = MusicXml.write(setting)
        val document = parse(xml)
        val accidentals = document.elements("accidental").map { it.textContent }
        assertTrue(accidentals.any { it == "sharp" }, "G sharp needs a printed sharp, got $accidentals")
    }

    @Test
    fun `a note held across a bar line is tied`() {
        val melody = Melody(
            key = cMajor,
            timeSignature = TimeSignature.THREE_FOUR,
            events = listOf(
                MelodyEvent(p(NoteLetter.C, 5), Duration.QUARTER),
                MelodyEvent(p(NoteLetter.D, 5), Duration.QUARTER),
                MelodyEvent(p(NoteLetter.E, 5), Duration.HALF, tie = false),
                MelodyEvent(p(NoteLetter.E, 5), Duration.QUARTER, tie = true),
                MelodyEvent(p(NoteLetter.D, 5), Duration.HALF)
            )
        )
        val setting = Harmonizer().harmonize(melody)
        val document = parse(MusicXml.write(setting))
        val ties = document.elements("tie").map { it.getAttribute("type") }
        assertTrue(ties.contains("start"), "a hold across the bar line needs a tie start")
        assertTrue(ties.contains("stop"), "a hold across the bar line needs a tie stop")
    }

    @Test
    fun `a melody with a rest writes a rest on both staves`() {
        val melody = Melody(
            key = cMajor,
            timeSignature = TimeSignature.COMMON,
            events = listOf(
                MelodyEvent(p(NoteLetter.C, 5), Duration.QUARTER),
                MelodyEvent(p(NoteLetter.E, 5), Duration.QUARTER),
                MelodyEvent(null, Duration.HALF)
            )
        )
        val setting = Harmonizer().harmonize(melody)
        val document = parse(MusicXml.write(setting))
        assertTrue(document.elements("rest").isNotEmpty(), "the silence must be written as a rest")
    }

    @Test
    fun `the document is byte-stable for the same input`() {
        val melody = quarters(
            cMajor,
            p(NoteLetter.C, 5), p(NoteLetter.D, 5), p(NoteLetter.E, 5), p(NoteLetter.C, 5)
        )
        val first = MusicXml.write(Harmonizer().harmonize(melody))
        val second = MusicXml.write(Harmonizer().harmonize(melody))
        assertEquals(first, second)
    }

    @Test
    fun `special characters in the title are escaped`() {
        val setting = Harmonizer().harmonize(
            quarters(cMajor, p(NoteLetter.C, 5), p(NoteLetter.C, 5))
        )
        val xml = MusicXml.write(setting, title = "A <b> & \"quoted\" title")
        val document = parse(xml)
        assertEquals(
            "A <b> & \"quoted\" title",
            document.elements("work-title").first().textContent
        )
    }
}
