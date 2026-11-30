package de.andimoo5.harmonix.engine

import de.andimoo5.harmonix.music.Accent
import de.andimoo5.harmonix.music.Inversion
import de.andimoo5.harmonix.music.Key
import de.andimoo5.harmonix.music.Melody
import de.andimoo5.harmonix.music.Pitch
import de.andimoo5.harmonix.music.PitchClass
import de.andimoo5.harmonix.music.SoundingNote
import de.andimoo5.harmonix.music.TimeSignature
import de.andimoo5.harmonix.music.Triad
import de.andimoo5.harmonix.music.TriadQuality

/**
 * A finished four-part setting of a melody.
 *
 * @property notes The melody notes, after any octave adjustment.
 * @property voicings One chord per sounding note.
 * @property cost Total cost of the chosen path; lower is better.
 * @property steps The cost of the opening, of every transition and of the close.
 * @property phrases The phrases the melody was divided into.
 * @property cadences How each phrase closes.
 * @property warnings Things the user should know, e.g. a melody that had to be
 *   moved into the soprano range or a final note that cannot close on the tonic.
 * @property violations Hard rules that the result nevertheless breaks. This
 *   list is empty for every setting the search produced normally; it exists so
 *   that a failure is reported instead of hidden.
 */
data class Harmonization(
    val key: Key,
    val timeSignature: TimeSignature,
    val notes: List<SoundingNote>,
    val voicings: List<SatbVoicing>,
    val cost: Double,
    val steps: List<CostBreakdown>,
    val phrases: List<Phrase>,
    val cadences: List<Cadence>,
    val warnings: List<String>,
    val violations: List<RuleViolation>
) {
    /** Chord of a note, for the notation layer. */
    fun triadAt(index: Int): Triad = voicings[index].triad

    /** A plain-text summary, used by the console and by tests. */
    fun report(): String {
        val out = StringBuilder()
        out.appendLine("${key.name}, $timeSignature, ${notes.size} notes, cost ${formatCost(cost)}")
        out.appendLine()
        out.appendLine("  #  chord  S    A    T    B")
        for (index in voicings.indices) {
            val voicing = voicings[index]
            out.append("  ")
            out.append((index + 1).toString().padStart(3))
            out.append("  ")
            out.append(voicing.triad.roman(key).padEnd(5))
            out.append("  ")
            out.append(voicing.soprano.name.padEnd(5))
            out.append(voicing.alto.name.padEnd(5))
            out.append(voicing.tenor.name.padEnd(5))
            out.appendLine(voicing.bass.name)
        }
        if (cadences.isNotEmpty()) {
            out.appendLine()
            cadences.forEach { out.appendLine("  cadence: ${it.describe(key)}") }
        }
        if (warnings.isNotEmpty()) {
            out.appendLine()
            warnings.forEach { out.appendLine("  note: $it") }
        }
        if (violations.isNotEmpty()) {
            out.appendLine()
            violations.forEach { out.appendLine("  violation: ${it.description}") }
        }
        return out.toString().trimEnd()
    }

    private fun formatCost(value: Double): String {
        val rounded = kotlin.math.round(value * 10.0) / 10.0
        return rounded.toString()
    }
}

/**
 * Turns a monophonic melody into a four-part choral setting.
 *
 * The melody is the soprano. Every other voice may take any chord note that
 * respects its compass and the doubling rule, so the search space per note is
 * the set of legal chords over each of the seven diatonic triads. Between two
 * notes the hard rules of [VoiceLeading] reject transitions outright; the
 * remaining steps are ranked by [HarmonyCost].
 *
 * The search is an exact dynamic program, not a beam. A state is the previous
 * chord plus the direction of the last fourth or fifth leap in the bass, which
 * is all the next step needs to judge. Because the state is complete, the
 * cheapest path found is the cheapest path that exists, and the result does not
 * depend on the order in which candidates happen to be enumerated.
 */
class Harmonizer(
    private val weights: Weights = Weights(),
    private val ranges: VoiceRanges = VoiceRanges(),
    private val spacing: Spacing = Spacing.choral,
    /** Which positions of a triad the vocabulary contains. */
    private val inversions: Set<Inversion> = setOf(Inversion.ROOT, Inversion.FIRST),
    /**
     * Which scale degrees may carry a diatonic seventh.
     *
     * Only the three seventh chords that elementary harmony uses have a place in
     * this vocabulary: ii7 (the preparation of the dominant), V7 (the dominant
     * seventh) and vii°7 (the leading-tone seventh). A tonic or subdominant seventh
     * chord would need its own justification and is not offered rather than being
     * penalised into harmlessness.
     */
    private val seventhDegrees: Set<Int> = setOf(2, 5, 7)
) {

    /**
     * Cache of legal chords per written soprano note **and** key.
     *
     * The key belongs in the identity: the same soprano note has entirely
     * different chords in C major and A minor, and a cache keyed by pitch alone
     * would hand back chords of the previous key.
     */
    private val candidateCache = HashMap<Pair<Pitch, Key>, List<SatbVoicing>>()

    /** Harmonizes [melody] in its own key and metre. */
    fun harmonize(melody: Melody): Harmonization {
        require(melody.soundingNotes.isNotEmpty()) { "The melody contains no notes." }
        require(inversions.isNotEmpty()) { "The vocabulary needs at least one triad position." }

        val warnings = ArrayList<String>()
        val notes = fitSopranoRange(melody.soundingNotes, warnings)
        val key = melody.key
        val metre = melody.timeSignature
        val phrases = Phrases.detect(melody)
        val phraseEnds = phrases.map { it.end }.toSet()

        val candidates = notes.map { candidatesFor(it.pitch, key) }
        notes.forEachIndexed { index, note ->
            require(candidates[index].isNotEmpty()) {
                "No legal four-part chord exists for ${note.pitch.name} in ${key.name}."
            }
        }

        val slotCandidates = restrictSlots(candidates, phraseEnds, warnings)

        val lastIndex = notes.lastIndex
        val closing = notes[lastIndex].pitch
        if (candidates[lastIndex].none { it.triad.degree == 1 && it.triad.isRootPosition }) {
            warnings += "The melody ends on ${closing.name}, which is not part of the tonic triad of " +
                "${key.name}; the setting cannot close on the tonic."
        }

        val path = search(notes, slotCandidates, key, metre, phraseEnds)
        val steps = describeSteps(notes, path, key, metre, phraseEnds)
        val violations = VoiceLeading.check(path, key, ranges, spacing)
        val cadences = Cadences.collect(phrases, path, key)
        val total = steps.sumOf { it.total() }

        return Harmonization(
            key = key,
            timeSignature = metre,
            notes = notes,
            voicings = path,
            cost = total,
            steps = steps,
            phrases = phrases,
            cadences = cadences,
            warnings = warnings,
            violations = violations
        )
    }

    /**
     * Applies the restrictions that follow from where a chord stands.
     *
     * Two rules live here.
     *
     * A phrase that arrives on the tonic is heard as a close, and a close stands in
     * root position; a sixth chord over the tonic sounds like the harmony is still
     * moving. The restriction is needed because the smoothing that sixth chords
     * otherwise earn outweighs any affordable charge.
     *
     * The last chord of the setting must not be a seventh chord: a seventh has to
     * resolve, and after the final chord there is nothing left to resolve into.
     *
     * Both rules fall back to the unrestricted slot when a melody admits nothing
     * else, and report the compromise instead of failing.
     */
    private fun restrictSlots(
        candidates: List<List<SatbVoicing>>,
        phraseEnds: Set<Int>,
        warnings: MutableList<String>
    ): List<List<SatbVoicing>> = candidates.mapIndexed { index, pool ->
        var restricted = pool
        if (index in phraseEnds) {
            val rooted = restricted.filter { it.triad.degree != 1 || it.triad.isRootPosition }
            if (rooted.isEmpty()) {
                warnings += "Note ${index + 1} closes a phrase, but the melody admits no root-position " +
                    "tonic there; the phrase closes in an inversion."
            } else {
                restricted = rooted
            }
        }
        if (index == candidates.lastIndex) {
            val settled = restricted.filter { !it.triad.isSeventh }
            if (settled.isEmpty()) {
                warnings += "The melody admits no closing chord without a seventh; the setting ends " +
                    "on an unresolved seventh chord."
            } else {
                restricted = settled
            }
        }
        restricted
    }

    /**
     * Recomputes the itemised cost of a finished path.
     *
     * Entry `i` holds every charge that belongs to the chord at `i`: the step that
     * led to it, its own doubling cost and, for the last chord, the closing cost. The
     * sum of the entries is the cost of the whole setting, exactly as the search
     * counted it.
     */
    private fun describeSteps(
        notes: List<SoundingNote>,
        path: List<SatbVoicing>,
        key: Key,
        metre: TimeSignature,
        phraseEnds: Set<Int>
    ): List<CostBreakdown> {
        val steps = ArrayList<CostBreakdown>(path.size)
        for (index in path.indices) {
            var step = if (index == 0) {
                HarmonyCost.opening(path[0], weights)
            } else {
                val leapBefore = if (index > 1) BassLeap.between(path[index - 2], path[index - 1]) else BassLeap.NONE
                HarmonyCost.transition(
                    path[index - 1],
                    path[index],
                    key,
                    weights,
                    StepContext(
                        strongBeat = metre.accentAt(notes[index].start) == Accent.STRONG,
                        melodyRepeats = notes[index].pitch == notes[index - 1].pitch,
                        atPhraseEnd = index in phraseEnds,
                        isFinal = index == path.lastIndex,
                        previousBassLeap = leapBefore
                    )
                )
            }
            step = step.plus(HarmonyCost.chord(path[index], key, weights))
            if (index == path.lastIndex) step = step.plus(HarmonyCost.final(path[index], weights))
            steps += step
        }
        return steps
    }

    // ------------------------------------------------------------------
    // Search
    // ------------------------------------------------------------------

    /**
     * Exact shortest-path search over the layers of candidate chords.
     *
     * The arrays of a layer are sized by its own candidate list, so the search
     * never compares chords of different layers by index.
     */
    private fun search(
        notes: List<SoundingNote>,
        candidates: List<List<SatbVoicing>>,
        key: Key,
        metre: TimeSignature,
        phraseEnds: Set<Int>
    ): List<SatbVoicing> {
        val layers = ArrayList<Layer>(notes.size)
        val firstNotes = candidates.first()
        val first = Layer(firstNotes)
        val singleNote = notes.size == 1
        for (index in firstNotes.indices) {
            var cost = HarmonyCost.opening(firstNotes[index], weights).total()
            cost += HarmonyCost.chord(firstNotes[index], key, weights).total()
            if (singleNote) cost += HarmonyCost.final(firstNotes[index], weights).total()
            first.best[BassLeap.NONE.ordinal][index] = cost
        }
        layers += first

        for (index in 1 until notes.size) {
            val previousLayer = layers[index - 1]
            val layer = Layer(candidates[index])
            val isFinal = index == notes.lastIndex
            val atPhraseEnd = index in phraseEnds
            val strongBeat = metre.accentAt(notes[index].start) == Accent.STRONG
            val melodyRepeats = notes[index].pitch == notes[index - 1].pitch
            // Everything that belongs to the chord itself is constant across the
            // predecessors, so it is computed once per candidate.
            val ownedCosts = DoubleArray(candidates[index].size) { position ->
                val next = candidates[index][position]
                var own = HarmonyCost.chord(next, key, weights).total()
                if (isFinal) own += HarmonyCost.final(next, weights).total()
                own
            }

            for (previousIndex in previousLayer.candidates.indices) {
                val previous = previousLayer.candidates[previousIndex]
                for (nextIndex in layer.candidates.indices) {
                    val next = candidates[index][nextIndex]
                    if (VoiceLeading.checkTransition(previous, next, key).isNotEmpty()) continue
                    val leap = BassLeap.between(previous, next)
                    for (flag in BassLeap.entries) {
                        val base = previousLayer.best[flag.ordinal][previousIndex]
                        if (base == Double.POSITIVE_INFINITY) continue
                        val context = StepContext(
                            strongBeat = strongBeat,
                            melodyRepeats = melodyRepeats,
                            atPhraseEnd = atPhraseEnd,
                            isFinal = isFinal,
                            previousBassLeap = flag
                        )
                        val step = HarmonyCost.transition(previous, next, key, weights, context).total()
                        val total = base + step + ownedCosts[nextIndex]
                        if (total < layer.best[leap.ordinal][nextIndex]) {
                            layer.best[leap.ordinal][nextIndex] = total
                            layer.back[leap.ordinal][nextIndex] =
                                previousIndex * BassLeap.entries.size + flag.ordinal
                        }
                    }
                }
            }
            check(layer.reachable().isNotEmpty()) {
                "The search reached a dead end at note ${index + 1}."
            }
            layers += layer
        }

        val last = layers.last()
        var bestFlag = BassLeap.NONE
        var bestIndex = -1
        var bestCost = Double.POSITIVE_INFINITY
        for (flag in BassLeap.entries) {
            for (index in last.candidates.indices) {
                val value = last.best[flag.ordinal][index]
                if (value < bestCost) {
                    bestCost = value
                    bestFlag = flag
                    bestIndex = index
                }
            }
        }
        check(bestIndex >= 0) { "The search produced no setting." }

        val path = ArrayList<SatbVoicing>(layers.size)
        var flag = bestFlag
        var index = bestIndex
        for (layerIndex in layers.indices.reversed()) {
            path += layers[layerIndex].candidates[index]
            if (layerIndex > 0) {
                val encoded = layers[layerIndex].back[flag.ordinal][index]
                check(encoded >= 0) { "The search path is incomplete." }
                index = encoded / BassLeap.entries.size
                flag = BassLeap.entries[encoded % BassLeap.entries.size]
            }
        }
        path.reverse()
        return path
    }

    /** One layer of the dynamic program: its candidates and its best arrivals. */
    private class Layer(val candidates: List<SatbVoicing>) {
        val best: Array<DoubleArray> =
            Array(BassLeap.entries.size) { DoubleArray(candidates.size) { Double.POSITIVE_INFINITY } }
        val back: Array<IntArray> = Array(BassLeap.entries.size) { IntArray(candidates.size) { -1 } }

        fun reachable(): List<Int> =
            candidates.indices.filter { index -> BassLeap.entries.any { best[it.ordinal][index] < Double.POSITIVE_INFINITY } }
    }

    // ------------------------------------------------------------------
    // Candidates
    // ------------------------------------------------------------------

    /** All legal chords that put [soprano] on top, cached per written pitch and key. */
    private fun candidatesFor(soprano: Pitch, key: Key): List<SatbVoicing> =
        candidateCache.getOrPut(soprano to key) { buildCandidates(soprano, key) }

    private fun buildCandidates(soprano: Pitch, key: Key): List<SatbVoicing> {
        val out = ArrayList<SatbVoicing>(128)
        for (degree in 1..7) {
            val seventhOptions = if (degree in seventhDegrees) listOf(false, true) else listOf(false)
            for (inversion in inversions) {
                for (withSeventh in seventhOptions) {
                    // A seventh chord exists in root position only; the inversion loop is
                    // narrowed here rather than filtered later so the reason stays visible.
                    if (withSeventh && inversion != Inversion.ROOT) continue
                    val triad = Triad(degree, inversion, withSeventh)
                    if (triad.quality(key) == TriadQuality.AUGMENTED) continue
                    val tones = triad.pitchClasses(key)
                    if (tones.none { it.semitone == soprano.pitchClass.semitone }) continue

                    val altos = pitchesIn(ranges.alto, tones)
                    val tenors = pitchesIn(ranges.tenor, tones)
                    val basses = pitchesIn(ranges.bass, tones)

                    for (alto in altos) {
                        if (alto.midi >= soprano.midi) continue
                        if (soprano.midi - alto.midi > spacing.maxUpperInterval) continue
                        for (tenor in tenors) {
                            if (tenor.midi >= alto.midi) continue
                            if (alto.midi - tenor.midi > spacing.maxUpperInterval) continue
                            for (bass in basses) {
                                if (bass.midi >= tenor.midi) continue
                                if (tenor.midi - bass.midi > spacing.maxBassInterval) continue
                                val voicing = SatbVoicing(soprano, alto, tenor, bass, triad)
                                if (VoiceLeading.checkChord(voicing, key, ranges, spacing).isEmpty()) {
                                    out += voicing
                                }
                            }
                        }
                    }
                }
            }
        }
        return out.sortedWith(
            compareBy(
                { it.triad.degree },
                { it.triad.inversion.index },
                { it.triad.seventh },
                { it.bass.midi },
                { it.tenor.midi },
                { it.alto.midi }
            )
        )
    }

    /** Every written note of [tones] that sounds inside [range]. */
    private fun pitchesIn(range: IntRange, tones: List<PitchClass>): List<Pitch> {
        val out = ArrayList<Pitch>(8)
        for (tone in tones) {
            for (octave in 0..9) {
                val pitch = Pitch.of(tone, octave)
                if (pitch.midi in range) out += pitch
            }
        }
        return out.sortedBy { it.midi }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /**
     * Moves the melody into the soprano compass.
     *
     * A melody written an octave too low is ordinary and the shift is harmless,
     * so it is done and reported instead of rejected.
     */
    private fun fitSopranoRange(notes: List<SoundingNote>, warnings: MutableList<String>): List<SoundingNote> {
        if (notes.all { it.pitch.midi in ranges.soprano }) return notes
        for (shift in intArrayOf(12, -12, 24, -24, 36, -36)) {
            val moved = notes.map { note ->
                note.copy(pitch = Pitch(note.pitch.letter, note.pitch.octave + shift / 12, note.pitch.alter))
            }
            if (moved.all { it.pitch.midi in ranges.soprano }) {
                warnings += "The melody was moved by $shift semitones to fit the soprano range."
                return moved
            }
        }
        throw IllegalArgumentException(
            "The melody does not fit the soprano range ${ranges.soprano.first}..${ranges.soprano.last}."
        )
    }
}
