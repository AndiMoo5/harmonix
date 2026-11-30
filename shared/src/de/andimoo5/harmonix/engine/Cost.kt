package de.andimoo5.harmonix.engine

import de.andimoo5.harmonix.music.Inversion
import de.andimoo5.harmonix.music.Key
import de.andimoo5.harmonix.music.PitchClass
import de.andimoo5.harmonix.music.Triad
import kotlin.math.abs

/** The individual charges that make up the cost of a harmonic step. */
enum class CostTerm(val label: String) {
    COMMON_TONES("common tones retained"),
    VOICE_MOTION("voice motion"),
    INNER_LEAP("inner-voice leaps"),
    CONTRARY_MOTION("contrary outer voices"),
    SIMILAR_MOTION("similar outer voices"),
    BASS_LEAP("bass leap"),
    BASS_LEAP_SEQUENCE("consecutive bass leaps"),
    FUNCTION("harmonic function order"),
    ROOT_MOTION("root motion"),
    MELODY_REATTACK("repeated melody note on the same chord"),
    WEAK_BEAT_CHANGE("chord change on a weak beat"),
    OPENING("opening chord"),
    FINAL("final chord"),
    LEADING_TONE("leading tone in the melody"),
    SEVENTH_DEGREE_ROOT("seventh degree in root position"),
    DOUBLING("unidiomatic doubling"),
    SIXTH_CHORD_LEAP("sixth chord left or entered by leap"),
    STATIC_BASS("bass repeats while the harmony changes"),
    SEVENTH_RESOLUTION("seventh chord resolution"),
    CADENCE("cadence at the phrase end"),
    CADENCE_POSITION("phrase ends on an inversion")
}

/**
 * The cost of one harmonic step, itemised.
 *
 * Keeping the charges apart instead of summing them on the fly is what lets the
 * result be explained: every generated chord can say which terms pulled it in
 * one direction and which pushed it the other way.
 */
class CostBreakdown {

    private val terms = LinkedHashMap<CostTerm, Double>()

    /** Adds a charge; a negative value is a bonus. */
    fun add(term: CostTerm, value: Double) {
        if (value == 0.0) return
        terms[term] = (terms[term] ?: 0.0) + value
    }

    /** The sum of all charges; lower is better. */
    fun total(): Double = terms.values.sum()

    /** The charge recorded for one term. */
    fun of(term: CostTerm): Double = terms[term] ?: 0.0

    /** Folds another breakdown into this one, term by term. */
    fun absorb(other: CostBreakdown) {
        for ((term, value) in other.entries()) add(term, value)
    }

    /** A copy holding this breakdown and another one added to it. */
    fun plus(other: CostBreakdown): CostBreakdown =
        CostBreakdown().also {
            it.absorb(this)
            it.absorb(other)
        }

    /** The recorded terms, for copying. */
    fun entries(): Map<CostTerm, Double> = terms.toMap()

    /** The charges that actually occurred, largest effect first. */
    fun explain(): List<Pair<CostTerm, Double>> =
        terms.entries.filter { it.value != 0.0 }.sortedByDescending { abs(it.value) }
            .map { it.key to it.value }

    override fun toString(): String =
        explain().joinToString(", ") { "${it.first.label} ${format(it.second)}" }

    private fun format(value: Double): String {
        val rounded = kotlin.math.round(value * 10.0) / 10.0
        return if (rounded >= 0.0) "+$rounded" else rounded.toString()
    }
}

/** How a pair of chords in the bass counts for the leap rule. */
enum class BassLeap {
    /** No fourth or fifth leap. */
    NONE,

    /** A fourth or fifth upwards. */
    UP,

    /** A fourth or fifth downwards. */
    DOWN;

    /** True when the step is one of the leaps the rule watches. */
    val isLeap: Boolean get() = this != NONE

    companion object {
        /** Classifies the bass motion between two chords. */
        fun between(previous: SatbVoicing, next: SatbVoicing): BassLeap {
            val move = next.midi(Voice.BASS) - previous.midi(Voice.BASS)
            return when {
                abs(move) == 5 || abs(move) == 7 -> if (move > 0) UP else DOWN
                else -> NONE
            }
        }
    }
}

/**
 * The weights of the soft rules.
 *
 * Positive numbers are penalties, the four bonus terms are subtracted. The
 * values are a deliberate starting point, not a calibration against a corpus:
 * they order the preferences the way the textbook does, and the relative order
 * is what the tests pin down.
 */
data class Weights(
    /** Bonus per voice that keeps its note while the chord changes. */
    val commonTone: Double = 6.0,
    /** Cost per semitone in alto and tenor. */
    val voiceMotion: Double = 0.8,
    /** Extra cost for a leap in an inner voice. */
    val innerLeap: Double = 1.5,
    /** Bonus when the outer voices move in opposite directions. */
    val contraryMotion: Double = 4.0,
    /** Cost when both outer voices move in the same direction. */
    val similarMotion: Double = 1.5,
    /** Cost of a bass leap wider than a seventh, which no root progression needs. */
    val bassWideLeap: Double = 4.0,
    /** Cost of a second such leap in the same direction. */
    val bassLeapSequence: Double = 25.0,
    /** Cost of a retrogression in the tonal functions. */
    val functionOrder: Double = 6.0,
    /** Bonus for a root motion of a descending fifth. */
    val rootMotionFifth: Double = 2.0,
    /** Cost of a root motion of a second. */
    val rootMotionStep: Double = 1.0,
    /** Cost of a root motion of a third, the weakest connection of all. */
    val rootMotionThird: Double = 2.0,
    /** Cost of keeping the chord when the melody plays the same note again. */
    val melodyReattack: Double = 20.0,
    /** Small cost for a chord change on a weak beat. */
    val weakBeatChange: Double = 1.0,
    /** Cost of opening on a chord other than the tonic. */
    val openingNonTonic: Double = 12.0,
    /** Cost of opening on a sixth chord instead of a root position. */
    val openingNotRootPosition: Double = 8.0,
    /** Cost of a final chord other than the tonic. */
    val finalNonTonic: Double = 60.0,
    /**
     * Cost of a final chord that is not in root position.
     *
     * A setting closes on the tonic in root position; a closing sixth chord sounds
     * unresolved. The charge is high enough to be effectively a prohibition, but it
     * stays a charge so that a melody which admits nothing else still gets a setting.
     */
    val finalNotRootPosition: Double = 60.0,
    /** Cost of leaving the leading tone unresolved in the melody. */
    val leadingToneInSoprano: Double = 40.0,
    /** Cost of the seventh degree in root position; the textbook prefers its first inversion. */
    val seventhDegreeRoot: Double = 8.0,
    /** Cost of doubling a chord note other than the idiomatic one. */
    val unidiomaticDoubling: Double = 3.0,
    /** Cost when the bass enters or leaves a sixth chord by a leap wider than a third. */
    val sixthChordLeap: Double = 4.0,
    /** Cost when the bass repeats while the harmony changes underneath. */
    val staticBass: Double = 5.0,

    /**
     * Bonus for a seventh chord that resolves where it belongs: a fifth down.
     *
     * That is the natural resolution of every seventh chord in this vocabulary
     * (V7 to I, ii7 to V) and the reason the seventh exists at all. The charge model
     * would otherwise always prefer the plain triad, which needs no resolution and
     * can double a note freely.
     */
    val seventhResolution: Double = 6.0,
    /** Small cost for a seventh chord outside its usual resolution, so it stays deliberate. */
    val seventhElsewhere: Double = 2.0,

    /** Bonus for closing a phrase with V to I. */
    val cadenceAuthentic: Double = 18.0,
    /**
     * Bonus for closing a phrase with V7 to I.
     *
     * The dominant seventh is the stronger form of the dominant, so an authentic
     * close over it counts for more than one over the plain triad.
     */
    val cadenceAuthenticSeventh: Double = 24.0,
    /** Bonus for closing a phrase with IV to I. */
    val cadencePlagal: Double = 10.0,
    /** Bonus for leaving a phrase open on the dominant. */
    val cadenceHalf: Double = 8.0,
    /** Cost of a deceptive close, which turns away from the tonic. */
    val cadenceDeceptive: Double = 6.0,
    /** Cost of a phrase that closes on nothing in particular. */
    val cadenceNone: Double = 12.0,
    /**
     * Bonus for a phrase that stops on the tonic without a cadential progression.
     *
     * It is a weak close, not a cadence, but it is still an arrival home and is
     * preferable to a phrase that simply stops on the submediant.
     */
    val cadenceTonicArrival: Double = 5.0,
    /**
     * Cost of a phrase that arrives on the tonic but does not stand in root position.
     *
     * High enough to outweigh the common-tone bonus that a change of position earns:
     * a phrase close is heard as an arrival, and an inverted tonic does not arrive.
     */
    val cadenceInverted: Double = 25.0
)

/** What the harmonizer knows about a step besides the two chords. */
data class StepContext(
    /** Does the new chord fall on a strong beat? */
    val strongBeat: Boolean = true,
    /** Does the melody repeat the previous note, i.e. strike it again? */
    val melodyRepeats: Boolean = false,
    /** Does a phrase end with this chord? */
    val atPhraseEnd: Boolean = false,
    /** Is this the last chord of the setting? */
    val isFinal: Boolean = false,
    /** Was the step before this one also a fourth or fifth leap in the bass? */
    val previousBassLeap: BassLeap = BassLeap.NONE
)

/**
 * The soft rules, expressed as costs.
 *
 * Each function returns the charges of one step; nothing here rejects a chord,
 * that is [VoiceLeading]'s job.
 */
object HarmonyCost {

    /** Tonal function of a scale degree. */
    private enum class Function { TONIC, SUBDOMINANT, DOMINANT }

    private fun functionOf(degree: Int): Function = when (degree) {
        1, 3, 6 -> Function.TONIC
        2, 4 -> Function.SUBDOMINANT
        else -> Function.DOMINANT
    }

    /** Cost of the step from [previous] to [next]. */
    fun transition(
        previous: SatbVoicing,
        next: SatbVoicing,
        key: Key,
        weights: Weights,
        context: StepContext
    ): CostBreakdown {
        val cost = CostBreakdown()
        val harmonyChanges = previous.triad.degree != next.triad.degree
        val voicingChanges = previous.triad != next.triad

        if (voicingChanges) {
            for (voice in Voice.entries) {
                if (previous.midi(voice) == next.midi(voice)) cost.add(CostTerm.COMMON_TONES, -weights.commonTone)
            }
        }

        val altoMove = abs(next.midi(Voice.ALTO) - previous.midi(Voice.ALTO))
        val tenorMove = abs(next.midi(Voice.TENOR) - previous.midi(Voice.TENOR))
        val bassMove = next.midi(Voice.BASS) - previous.midi(Voice.BASS)
        cost.add(
            CostTerm.VOICE_MOTION,
            (altoMove + tenorMove) * weights.voiceMotion + abs(bassMove) * weights.voiceMotion * 0.4
        )
        for (move in intArrayOf(altoMove, tenorMove)) {
            if (move > 2) cost.add(CostTerm.INNER_LEAP, weights.innerLeap)
            if (move > 7) cost.add(CostTerm.INNER_LEAP, weights.innerLeap)
        }

        val sopranoMove = next.midi(Voice.SOPRANO) - previous.midi(Voice.SOPRANO)
        if (sopranoMove != 0 && bassMove != 0) {
            if ((sopranoMove > 0) != (bassMove > 0)) {
                cost.add(CostTerm.CONTRARY_MOTION, -weights.contraryMotion)
            } else {
                cost.add(CostTerm.SIMILAR_MOTION, weights.similarMotion)
            }
        }

        val leap = BassLeap.between(previous, next)
        // In root position every chord change moves the bass;
        // a fourth or fifth is the normal case and is not charged,
        // only an awkwardly wide leap and a run of leaps in one direction are.
        if (abs(bassMove) > 7 && abs(bassMove) != 12) {
            cost.add(CostTerm.BASS_LEAP, weights.bassWideLeap)
        }
        if (leap.isLeap && context.previousBassLeap == leap) {
            cost.add(CostTerm.BASS_LEAP_SEQUENCE, weights.bassLeapSequence)
        }

        cost.add(CostTerm.FUNCTION, functionCost(previous.triad.degree, next.triad.degree, weights))
        cost.add(CostTerm.ROOT_MOTION, rootMotionCost(previous.triad, next.triad, weights))

        if (context.melodyRepeats && !harmonyChanges) {
            cost.add(CostTerm.MELODY_REATTACK, weights.melodyReattack)
        }
        if (harmonyChanges && !context.strongBeat) {
            cost.add(CostTerm.WEAK_BEAT_CHANGE, weights.weakBeatChange)
        }

        // A sixth chord belongs in a stepwise or third-wise bass: a wide leap in or
        // out of it turns the inversion into a makeshift and loses the position.
        if ((previous.triad.inversion == Inversion.FIRST || next.triad.inversion == Inversion.FIRST) &&
            abs(bassMove) > 4
        ) {
            cost.add(CostTerm.SIXTH_CHORD_LEAP, weights.sixthChordLeap)
        }

        // The bass repeating while the harmony changes leaves the lowest voice
        // standing still and the chords floating above it.
        if (harmonyChanges && bassMove == 0) {
            cost.add(CostTerm.STATIC_BASS, weights.staticBass)
        }

        // A seventh chord exists in order to resolve. Resolving a fifth down is the
        // usual destination; anywhere else it is charged a little so that sevenths
        // stay a deliberate choice and do not multiply for colour alone.
        if (previous.triad.isSeventh) {
            val resolvesDownAFifth = ((next.triad.degree - previous.triad.degree) % 7 + 7) % 7 == 3
            cost.add(
                CostTerm.SEVENTH_RESOLUTION,
                if (resolvesDownAFifth) -weights.seventhResolution else weights.seventhElsewhere
            )
        }

        addLeadingToneCost(previous, next, key, weights, cost)
        if (context.atPhraseEnd) addCadenceCost(previous, next, key, weights, context.isFinal, cost)

        return cost
    }

    /**
     * Charges or rewards the close of a phrase.
     *
     * No look-ahead is needed here, unlike in a beam search: the search in this
     * engine is exact, so the cost of the cadence is evaluated on the very
     * transition that realises it and the optimum accounts for it by construction.
     */
    private fun addCadenceCost(
        previous: SatbVoicing,
        next: SatbVoicing,
        key: Key,
        weights: Weights,
        isFinal: Boolean,
        cost: CostBreakdown
    ) {
        val type = Cadences.classify(previous.triad, next.triad, key)
        if (isFinal) {
            // The close of the whole setting is judged by [final]; here only the
            // cadential bonus distinguishes a real close from a mere arrival.
            when (type) {
                CadenceType.AUTHENTIC -> cost.add(
                    CostTerm.CADENCE,
                    -(if (previous.triad.isSeventh) weights.cadenceAuthenticSeventh else weights.cadenceAuthentic)
                )
                CadenceType.PLAGAL -> cost.add(CostTerm.CADENCE, -weights.cadencePlagal)
                else -> Unit
            }
            return
        }
        when (type) {
            CadenceType.AUTHENTIC -> cost.add(
                CostTerm.CADENCE,
                -(if (previous.triad.isSeventh) weights.cadenceAuthenticSeventh else weights.cadenceAuthentic)
            )
            CadenceType.PLAGAL -> cost.add(CostTerm.CADENCE, -weights.cadencePlagal)
            CadenceType.HALF -> cost.add(CostTerm.CADENCE, -weights.cadenceHalf)
            CadenceType.DECEPTIVE -> cost.add(CostTerm.CADENCE, weights.cadenceDeceptive)
            CadenceType.NONE -> cost.add(CostTerm.CADENCE, weights.cadenceNone)
        }
        if (type == CadenceType.NONE && next.triad.degree == 1) {
            cost.add(CostTerm.CADENCE, -weights.cadenceTonicArrival)
        }
        // A phrase that arrives on the tonic should stand in root position, whether
        // or not it got there through a cadential progression. A dominant at a phrase
        // end may well be a sixth chord, so only the tonic is judged here.
        if (next.triad.degree == 1 && !next.triad.isRootPosition) {
            cost.add(CostTerm.CADENCE_POSITION, weights.cadenceInverted)
        }
    }

    /**
     * Cost of a chord on its own, independent of what came before.
     *
     * This is charged once per chord and covers everything that only depends on
     * the chord itself: the doubling and the position of the seventh degree.
     */
    fun chord(voicing: SatbVoicing, key: Key, weights: Weights): CostBreakdown {
        val cost = CostBreakdown()
        val doubled = doubledPitchClass(voicing)
        val idiomatic = voicing.triad.doubledPitchClass(key)
        if (doubled != null && idiomatic != null && doubled.semitone != idiomatic.semitone) {
            cost.add(CostTerm.DOUBLING, weights.unidiomaticDoubling)
        }
        // The leading-tone triad belongs in its first inversion (vii°6); the
        // leading-tone seventh chord does not — as a seventh chord it stands in root
        // position like every other seventh chord in this vocabulary.
        if (voicing.triad.degree == 7 && voicing.triad.isRootPosition && !voicing.triad.isSeventh) {
            cost.add(CostTerm.SEVENTH_DEGREE_ROOT, weights.seventhDegreeRoot)
        }
        return cost
    }

    /** The pitch class a chord doubles, or `null` when none or several are doubled. */
    fun doubledPitchClass(voicing: SatbVoicing): PitchClass? {
        val byPitch = Voice.entries.groupBy { voicing.pitch(it).pitchClass.semitone }
        val doubledVoice = byPitch.entries.singleOrNull { it.value.size == 2 }?.value?.first() ?: return null
        return voicing.pitch(doubledVoice).pitchClass
    }

    /** Cost of the opening chord, judged on its own. */
    fun opening(voicing: SatbVoicing, weights: Weights): CostBreakdown {
        val cost = CostBreakdown()
        if (voicing.triad.degree != 1) cost.add(CostTerm.OPENING, weights.openingNonTonic)
        if (!voicing.triad.isRootPosition) cost.add(CostTerm.OPENING, weights.openingNotRootPosition)
        return cost
    }

    /** Cost of the final chord, judged on its own. */
    fun final(voicing: SatbVoicing, weights: Weights): CostBreakdown {
        val cost = CostBreakdown()
        if (voicing.triad.degree != 1) cost.add(CostTerm.FINAL, weights.finalNonTonic)
        if (!voicing.triad.isRootPosition) cost.add(CostTerm.FINAL, weights.finalNotRootPosition)
        return cost
    }

    /**
     * Charges a leading tone in the melody that does not rise to the tonic.
     *
     * The rule itself lives in [VoiceLeading] for the bass and the inner voices.
     * The melody is given and cannot be rewritten, so an unresolved leading tone
     * there is charged rather than forbidden: otherwise a perfectly ordinary
     * melody could have no setting at all.
     */
    private fun addLeadingToneCost(
        previous: SatbVoicing,
        next: SatbVoicing,
        key: Key,
        weights: Weights,
        cost: CostBreakdown
    ) {
        val leadingTone = key.leadingTone ?: return
        val from = previous.soprano
        if (from.pitchClass.semitone != leadingTone.semitone) return
        val to = next.soprano
        if (previous.triad == next.triad && to.midi == from.midi) return
        val risesToTonic = to.midi == from.midi + 1 && to.pitchClass.semitone == key.tonic.semitone
        if (!risesToTonic) cost.add(CostTerm.LEADING_TONE, weights.leadingToneInSoprano)
    }

    /** Penalty for a progression that runs backwards through tonic, subdominant and dominant. */
    private fun functionCost(from: Int, to: Int, weights: Weights): Double {
        if (from == to) return 0.0
        val first = functionOf(from)
        val second = functionOf(to)
        return when {
            first == Function.TONIC && second == Function.SUBDOMINANT -> 0.0
            first == Function.TONIC && second == Function.DOMINANT -> 0.0
            first == Function.SUBDOMINANT && second == Function.DOMINANT -> 0.0
            first == Function.DOMINANT && second == Function.TONIC -> 0.0
            first == Function.SUBDOMINANT && second == Function.TONIC -> weights.functionOrder * 0.3
            first == Function.DOMINANT && second == Function.SUBDOMINANT -> weights.functionOrder
            else -> weights.functionOrder * 0.5
        }
    }

    /** Preference for root motion by descending fifth, dislike of motion by second or third. */
    private fun rootMotionCost(from: Triad, to: Triad, weights: Weights): Double {
        if (from.degree == to.degree) return 0.0
        return when (((to.degree - from.degree) % 7 + 7) % 7) {
            3 -> -weights.rootMotionFifth
            4 -> -weights.rootMotionFifth
            1, 6 -> weights.rootMotionStep
            else -> weights.rootMotionThird
        }
    }
}
