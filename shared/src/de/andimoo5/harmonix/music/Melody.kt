package de.andimoo5.harmonix.music

/**
 * One entry of the melody as written: a note, a rest, or a continuation.
 *
 * @property pitch The written note, or `null` for a rest.
 * @property duration How long the entry lasts.
 * @property tie True when the entry continues the previous note instead of
 *   starting a new one. A tie is what makes a half note followed by a quarter
 *   one sounding note of three quarters; a repeated note of the same pitch is
 *   two entries with `tie = false` and is two attacks.
 */
data class MelodyEvent(
    val pitch: Pitch?,
    val duration: Rational,
    val tie: Boolean = false
) {
    init {
        require(duration > Rational.ZERO) { "A melody entry must have a positive duration." }
        require(!tie || pitch != null) { "A rest cannot be tied to the previous note." }
    }
}

/**
 * A sounding note: one attack and everything tied to it.
 *
 * Rests never appear here. They only move the clock, so the gap between two
 * sounding notes is [start] minus the end of the previous one.
 */
data class SoundingNote(
    val pitch: Pitch,
    val start: Rational,
    val duration: Rational
) {
    /** The position where the note stops sounding. */
    val end: Rational get() = start + duration
}

/**
 * A monophonic melody in one key and one metre.
 *
 * The melody is the soprano voice. Everything the harmonizer needs is derived
 * from the event list, so the entry format and the engine cannot drift apart.
 */
data class Melody(
    val key: Key,
    val timeSignature: TimeSignature,
    val events: List<MelodyEvent>
) {

    init {
        require(events.isNotEmpty()) { "A melody needs at least one event." }
    }

    /** The notes that actually sound, with ties merged and rests skipped. */
    val soundingNotes: List<SoundingNote> = buildSoundingNotes(events)

    /** Total written length, rests included. */
    val totalDuration: Rational = events.fold(Rational.ZERO) { sum, event -> sum + event.duration }

    /**
     * Problems that make the melody unusable, as short sentences.
     *
     * An empty list means the melody can be harmonized. The message names the
     * offending position so the entry screen can point at it.
     */
    fun problems(): List<String> {
        val out = ArrayList<String>()
        if (soundingNotes.isEmpty()) out.add("The melody contains no notes, only rests.")
        var position = Rational.ZERO
        var previous: Pitch? = null
        for ((index, event) in events.withIndex()) {
            if (event.tie && event.pitch != previous) {
                out.add(
                    "Entry ${index + 1} at $position is tied, but the pitch before it is " +
                        "${previous?.name ?: "a rest"}."
                )
            }
            previous = event.pitch
            position += event.duration
        }
        return out
    }

    private companion object {
        /**
         * Merges ties into single sounding notes.
         *
         * A tie that does not continue the same pitch is treated as a fresh
         * attack rather than an error, so the melody stays usable while
         * [problems] still reports the inconsistency.
         */
        fun buildSoundingNotes(events: List<MelodyEvent>): List<SoundingNote> {
            val out = ArrayList<SoundingNote>()
            var position = Rational.ZERO
            for (event in events) {
                val pitch = event.pitch
                val last = out.lastOrNull()
                if (event.tie && pitch != null && last != null && last.pitch == pitch) {
                    out[out.lastIndex] = last.copy(duration = last.duration + event.duration)
                } else if (pitch != null) {
                    out.add(SoundingNote(pitch, position, event.duration))
                }
                position += event.duration
            }
            return out
        }
    }
}
