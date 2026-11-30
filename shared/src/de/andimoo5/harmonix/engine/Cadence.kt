package de.andimoo5.harmonix.engine

import de.andimoo5.harmonix.music.Key
import de.andimoo5.harmonix.music.Triad

/** The kinds of close a phrase can have. */
enum class CadenceType(val label: String) {
    /** V to I, the strongest close. */
    AUTHENTIC("authentic"),

    /** IV to I, the softer close. */
    PLAGAL("plagal"),

    /** V to vi: the arrival is turned away from the tonic. */
    DECEPTIVE("deceptive"),

    /** The phrase stops on the dominant, leaving the sentence open. */
    HALF("half"),

    /** Nothing cadential: the phrase just stops. */
    NONE("none");

    /** True for the closes that end on the tonic. */
    val isClosing: Boolean get() = this == AUTHENTIC || this == PLAGAL
}

/** Where a phrase of the setting closes and how. */
data class Cadence(
    val phrase: Phrase,
    val from: Triad?,
    val to: Triad,
    val type: CadenceType
) {
    /** Readable form, e.g. `notes 1-4: V - I, authentic`. */
    fun describe(key: Key): String {
        val from = from?.let { "${it.roman(key)} -> " } ?: ""
        return "notes ${phrase.start + 1}-${phrase.end + 1}: $from${to.roman(key)}, ${type.label}"
    }
}

/**
 * Classifies how a phrase closes.
 *
 * The classification looks at the last two chords of a phrase, because that is
 * what the ear hears as the close: the chord of arrival and the chord that led to
 * it. A phrase of one note has no arrival to speak of, and is classified by the
 * chord it stops on alone.
 */
object Cadences {

    /** Classifies the close of a phrase from its final two chords. */
    fun classify(previous: Triad?, last: Triad, key: Key): CadenceType {
        // A phrase of one chord has no progression, so it has no cadence either.
        if (previous == null) return CadenceType.NONE
        val lastDegree = last.degree
        return when {
            previous.degree == 5 && lastDegree == 1 -> CadenceType.AUTHENTIC
            previous.degree == 4 && lastDegree == 1 -> CadenceType.PLAGAL
            previous.degree == 5 && lastDegree == 6 -> CadenceType.DECEPTIVE
            lastDegree == 5 -> CadenceType.HALF
            else -> CadenceType.NONE
        }
    }

    /** Collects the cadence of every phrase of a finished setting. */
    fun collect(phrases: List<Phrase>, voicings: List<SatbVoicing>, key: Key): List<Cadence> =
        phrases.mapNotNull { phrase ->
            val last = voicings.getOrNull(phrase.end) ?: return@mapNotNull null
            val previous = if (phrase.length > 1) voicings.getOrNull(phrase.end - 1)?.triad else null
            Cadence(phrase, previous, last.triad, classify(previous, last.triad, key))
        }
}
