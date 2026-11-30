package de.andimoo5.harmonix.engine

import de.andimoo5.harmonix.music.Key
import de.andimoo5.harmonix.music.Pitch
import de.andimoo5.harmonix.music.PitchClass
import de.andimoo5.harmonix.music.Triad
import de.andimoo5.harmonix.music.TriadQuality
import kotlin.math.abs

/** The rule families of elementary four-part writing. */
enum class Rule(val label: String) {
    RANGE("voice range"),
    VOICE_ORDER("voice order"),
    SPACING("spacing"),
    BASS_POSITION("bass position"),
    CHORD_TONE("chord membership"),
    DOUBLING("doubling"),
    AUGMENTED("augmented triad"),
    SEVENTH("seventh resolution"),
    PARALLEL("parallel perfect interval"),
    HIDDEN("hidden perfect interval"),
    LEADING_TONE("leading-tone resolution")
}

/** A broken rule, with the detail needed to explain it to the user. */
sealed interface RuleViolation {
    val rule: Rule
    val description: String
}

/** A voice is asked to sing outside its compass. */
data class OutOfRange(val voice: Voice, val pitch: Pitch, val range: IntRange) : RuleViolation {
    override val rule: Rule get() = Rule.RANGE
    override val description: String
        get() = "${voice.label} ${pitch.name} lies outside its range ${range.first}..${range.last}"
}

/** Two voices cross: the upper one is not above the lower one. */
data class VoiceCrossing(val upper: Voice, val lower: Voice) : RuleViolation {
    override val rule: Rule get() = Rule.VOICE_ORDER
    override val description: String
        get() = "${upper.label} is not above ${lower.label}"
}

/** Neighbouring voices stand further apart than the spacing allows. */
data class SpacingTooWide(
    val upper: Voice,
    val lower: Voice,
    val semitones: Int,
    val limit: Int
) : RuleViolation {
    override val rule: Rule get() = Rule.SPACING
    override val description: String
        get() = "${upper.label} to ${lower.label} spans $semitones semitones, at most $limit allowed"
}

/** A voice sings a note that does not belong to the triad. */
data class NotAChordTone(val voice: Voice, val pitch: Pitch, val triad: Triad) : RuleViolation {
    override val rule: Rule get() = Rule.CHORD_TONE
    override val description: String
        get() = "${voice.label} ${pitch.name} is not a note of $triad"
}

/**
 * The bass does not sing the note this position of the triad requires.
 *
 * A triad with the third in the bass is a sixth chord and must be declared as
 * one: the bass note is what fixes the position, so a chord whose bass disagrees
 * with its declared inversion is not a poorly voiced sixth chord, it is no chord
 * of the vocabulary at all.
 */
data class WrongBassPosition(
    val bass: Pitch,
    val expected: PitchClass,
    val triad: Triad
) : RuleViolation {
    override val rule: Rule get() = Rule.BASS_POSITION
    override val description: String
        get() = "the bass sings ${bass.name}, but $triad puts ${expected.name} in the bass"
}

/** The doubled pitch class is not the one this triad calls for. */
data class WrongDoubling(val doubled: PitchClass?, val expected: PitchClass) : RuleViolation {
    override val rule: Rule get() = Rule.DOUBLING
    override val description: String
        get() = "doubled ${doubled?.name ?: "none"}, but ${expected.name} must be doubled"
}

/** The leading tone appears twice. */
data class DoubledLeadingTone(val leadingTone: PitchClass, val voices: List<Voice>) : RuleViolation {
    override val rule: Rule get() = Rule.DOUBLING
    override val description: String
        get() = "leading tone ${leadingTone.name} is doubled in ${voices.joinToString { it.label }}"
}

/** An augmented triad is outside elementary four-part writing. */
data object AugmentedTriad : RuleViolation {
    override val rule: Rule get() = Rule.AUGMENTED
    override val description: String get() = "augmented triads are not used in elementary part writing"
}

/**
 * A seventh chord does not fill the four voices exactly.
 *
 * A seventh chord has four chord tones; four voices can therefore sing each of
 * them once, and no note may be doubled or left out. This is the opposite of the
 * doubling rule for triads, where one note must be doubled.
 */
data class IncompleteSeventh(
    val missing: List<PitchClass>,
    val doubled: List<PitchClass>
) : RuleViolation {
    override val rule: Rule get() = Rule.DOUBLING
    override val description: String
        get() = "a seventh chord needs each of its four notes once" +
            (if (missing.isEmpty()) "" else "; missing ${missing.joinToString { it.name }}") +
            (if (doubled.isEmpty()) "" else "; doubled ${doubled.joinToString { it.name }}")
}

/** The seventh of a chord does not resolve downwards by step. */
data class SeventhUnresolved(
    val voice: Voice,
    val pitch: Pitch,
    val next: Pitch
) : RuleViolation {
    override val rule: Rule get() = Rule.SEVENTH
    override val description: String
        get() = "the seventh ${pitch.name} in the ${voice.label} moves to ${next.name} instead of down by step"
}

/** A perfect interval between two voices. */
enum class PerfectKind(val label: String, val semitones: Int) {
    FIFTH("fifth", 7),
    OCTAVE("octave", 0)
}

/** Two voices move in the same direction from one perfect interval to another. */
data class ParallelPerfect(
    val upper: Voice,
    val lower: Voice,
    val kind: PerfectKind
) : RuleViolation {
    override val rule: Rule get() = Rule.PARALLEL
    override val description: String
        get() = "parallel ${kind.label}s between ${upper.label} and ${lower.label}"
}

/** The outer voices arrive at a perfect interval in similar motion after a leap. */
data class HiddenPerfect(val kind: PerfectKind) : RuleViolation {
    override val rule: Rule get() = Rule.HIDDEN
    override val description: String
        get() = "hidden ${kind.label} between soprano and bass"
}

/** The leading tone does not resolve as the textbook requires. */
data class LeadingToneUnresolved(
    val voice: Voice,
    val pitch: Pitch,
    val next: Pitch
) : RuleViolation {
    override val rule: Rule get() = Rule.LEADING_TONE
    override val description: String
        get() = "leading tone ${pitch.name} in the ${voice.label} moves to ${next.name}"
}

/**
 * The hard rules of four-part writing.
 *
 * These are predicates, not penalties: a chord or a progression that breaks one
 * of them is not a poorer setting, it is not a setting at all. [checkChord]
 * judges a single chord, [checkTransition] judges two consecutive chords, and
 * [check] judges a complete setting.
 */
object VoiceLeading {

    /** Interval class between two sounding pitches, 0..11. */
    private fun intervalClass(first: Int, second: Int): Int = ((first - second) % 12 + 12) % 12

    /**
     * Checks one chord against ranges, order, spacing, chord membership,
     * doubling and the augmented-triad ban.
     */
    fun checkChord(
        voicing: SatbVoicing,
        key: Key,
        ranges: VoiceRanges,
        spacing: Spacing
    ): List<RuleViolation> {
        val out = ArrayList<RuleViolation>(4)

        for (voice in Voice.entries) {
            val range = ranges.of(voice)
            val pitch = voicing.pitch(voice)
            if (pitch.midi !in range) out += OutOfRange(voice, pitch, range)
        }

        val voices = Voice.entries
        for (index in 0 until voices.lastIndex) {
            val upper = voices[index]
            val lower = voices[index + 1]
            if (voicing.midi(upper) <= voicing.midi(lower)) out += VoiceCrossing(upper, lower)
        }

        val upperGaps = listOf(Voice.SOPRANO to Voice.ALTO, Voice.ALTO to Voice.TENOR)
        for ((upper, lower) in upperGaps) {
            val span = voicing.midi(upper) - voicing.midi(lower)
            if (span > spacing.maxUpperInterval) {
                out += SpacingTooWide(upper, lower, span, spacing.maxUpperInterval)
            }
        }
        val bassSpan = voicing.midi(Voice.TENOR) - voicing.midi(Voice.BASS)
        if (bassSpan > spacing.maxBassInterval) {
            out += SpacingTooWide(Voice.TENOR, Voice.BASS, bassSpan, spacing.maxBassInterval)
        }

        if (voicing.triad.quality(key) == TriadQuality.AUGMENTED) out += AugmentedTriad

        val tones = voicing.triad.pitchClasses(key)
        for (voice in Voice.entries) {
            val pitch = voicing.pitch(voice)
            if (tones.none { it.semitone == pitch.pitchClass.semitone }) {
                out += NotAChordTone(voice, pitch, voicing.triad)
            }
        }

        val expectedBass = voicing.triad.bassPitchClass(key)
        if (voicing.bass.pitchClass.semitone != expectedBass.semitone) {
            out += WrongBassPosition(voicing.bass, expectedBass, voicing.triad)
        }

        val doubling = checkDoubling(voicing, key)
        if (doubling != null) out += doubling

        return out
    }

    /**
     * Verifies the chord is filled as its size requires: a triad doubles exactly one
     * note, a seventh chord doubles nothing and leaves nothing out.
     */
    private fun checkDoubling(voicing: SatbVoicing, key: Key): RuleViolation? {
        if (voicing.triad.isSeventh) return checkSeventhCompleteness(voicing, key)
        return checkTriadDoubling(voicing, key)
    }

    /** Every one of the four chord tones must be sung exactly once. */
    private fun checkSeventhCompleteness(voicing: SatbVoicing, key: Key): RuleViolation? {
        val tones = voicing.triad.pitchClasses(key)
        val counts = tones.map { tone ->
            tone to Voice.entries.count { voicing.pitch(it).pitchClass.semitone == tone.semitone }
        }
        val missing = counts.filter { it.second == 0 }.map { it.first }
        val doubled = counts.filter { it.second > 1 }.map { it.first }
        if (missing.isEmpty() && doubled.isEmpty()) return null
        return IncompleteSeventh(missing, doubled)
    }

    /**
     * Verifies that exactly one chord note is doubled and that it is one the
     * triad may double in this position.
     *
     * A doubled leading tone is reported on its own, because that mistake has a
     * name and a reason of its own: the leading tone has to rise, and two voices
     * cannot both rise into the tonic.
     */
    private fun checkTriadDoubling(voicing: SatbVoicing, key: Key): RuleViolation? {
        val tones = voicing.triad.pitchClasses(key)
        val counts = tones.associateWith { tone ->
            Voice.entries.filter { voicing.pitch(it).pitchClass.semitone == tone.semitone }
        }

        val leadingTone = key.leadingTone
        if (leadingTone != null) {
            val holders = counts.entries
                .firstOrNull { it.key.semitone == leadingTone.semitone }
                ?.value
                .orEmpty()
            if (holders.size > 1) return DoubledLeadingTone(leadingTone, holders)
        }

        val options = voicing.triad.doublingOptions(key)
        val doubled = counts.entries.singleOrNull { it.value.size == 2 }?.key
        val missing = counts.entries.any { it.value.isEmpty() }
        if (missing || doubled == null) return WrongDoubling(doubled, options.first())
        if (options.none { it.semitone == doubled.semitone }) {
            return WrongDoubling(doubled, options.first())
        }
        return null
    }

    /**
     * Checks the move from one chord to the next.
     *
     * Covers parallel fifths and octaves between every pair of voices, hidden
     * fifths and octaves between the outer voices, and the resolution of the
     * leading tone in the bass and the inner voices.
     *
     * The soprano is deliberately not judged here: it is the user's melody and
     * cannot be rewritten. An unresolved leading tone in the melody is charged
     * as a cost instead, so the setting can still be produced and the reason
     * stays visible.
     */
    fun checkTransition(previous: SatbVoicing, next: SatbVoicing, key: Key): List<RuleViolation> {
        val out = ArrayList<RuleViolation>(2)

        for (i in 0 until Voice.entries.lastIndex) {
            for (j in i + 1 until Voice.entries.size) {
                val upper = Voice.entries[i]
                val lower = Voice.entries[j]
                val upperMotion = next.midi(upper) - previous.midi(upper)
                val lowerMotion = next.midi(lower) - previous.midi(lower)
                if (upperMotion == 0 || lowerMotion == 0) continue
                if ((upperMotion > 0) != (lowerMotion > 0)) continue
                val before = intervalClass(previous.midi(upper), previous.midi(lower))
                val after = intervalClass(next.midi(upper), next.midi(lower))
                if (before == PerfectKind.FIFTH.semitones && after == PerfectKind.FIFTH.semitones) {
                    out += ParallelPerfect(upper, lower, PerfectKind.FIFTH)
                }
                if (before == PerfectKind.OCTAVE.semitones && after == PerfectKind.OCTAVE.semitones) {
                    out += ParallelPerfect(upper, lower, PerfectKind.OCTAVE)
                }
            }
        }

        val sopranoMotion = next.midi(Voice.SOPRANO) - previous.midi(Voice.SOPRANO)
        val bassMotion = next.midi(Voice.BASS) - previous.midi(Voice.BASS)
        if (sopranoMotion != 0 && bassMotion != 0 &&
            (sopranoMotion > 0) == (bassMotion > 0) && abs(sopranoMotion) > 2
        ) {
            val before = intervalClass(previous.midi(Voice.SOPRANO), previous.midi(Voice.BASS))
            val after = intervalClass(next.midi(Voice.SOPRANO), next.midi(Voice.BASS))
            // Arriving at the same perfect interval is a parallel and is reported as one;
            // "hidden" describes similar motion that only now reaches a fifth or octave.
            if (before != after) {
                when (after) {
                    PerfectKind.FIFTH.semitones -> out += HiddenPerfect(PerfectKind.FIFTH)
                    PerfectKind.OCTAVE.semitones -> out += HiddenPerfect(PerfectKind.OCTAVE)
                }
            }
        }

        val leadingTone = key.leadingTone
        if (leadingTone != null) {
            val tonalityHeld = previous.triad == next.triad
            for (voice in listOf(Voice.BASS, Voice.TENOR, Voice.ALTO)) {
                val from = previous.pitch(voice)
                if (from.pitchClass.semitone != leadingTone.semitone) continue
                val to = next.pitch(voice)
                if (tonalityHeld && to.midi == from.midi) continue
                val risesToTonic = to.midi == from.midi + 1 && to.pitchClass.semitone == key.tonic.semitone
                val fallsToFifth = voice != Voice.BASS &&
                    to.pitchClass.semitone == (key.tonic.semitone + PerfectKind.FIFTH.semitones) % 12
                if (!risesToTonic && !fallsToFifth) out += LeadingToneUnresolved(voice, from, to)
            }
        }

        val seventh = previous.triad.seventhPitchClass(key)
        if (seventh != null) {
            val nextTones = next.triad.pitchClasses(key).map { it.semitone }
            val sameChord = previous.triad == next.triad
            for (voice in Voice.entries) {
                val from = previous.pitch(voice)
                if (from.pitchClass.semitone != seventh.semitone) continue
                val to = next.pitch(voice)
                // A repeated seventh chord may keep its seventh; nothing has changed.
                if (sameChord && to.midi == from.midi) continue
                val step = to.midi - from.midi
                val downByStep = step == -1 || step == -2
                val landsOnChordTone = to.pitchClass.semitone in nextTones
                if (!downByStep || !landsOnChordTone) out += SeventhUnresolved(voice, from, to)
            }
        }

        return out
    }

    /** Checks a complete setting, chord by chord and transition by transition. */
    fun check(setting: List<SatbVoicing>, key: Key, ranges: VoiceRanges, spacing: Spacing): List<RuleViolation> {
        val out = ArrayList<RuleViolation>()
        for (index in setting.indices) {
            out += checkChord(setting[index], key, ranges, spacing)
            if (index > 0) out += checkTransition(setting[index - 1], setting[index], key)
        }
        return out
    }
}
