package de.andimoo5.harmonix.music

/**
 * An exact rational number, used for every duration and position.
 *
 * Musical time is arithmetic on fractions: a bar of 4/4 holds four quarters, a
 * bar of 6/8 holds three, and a dotted eighth is three sixteenths. Doing that in
 * floating point accumulates error until a bar line falls at 0.9999999 and an
 * accent is silently lost. Here the arithmetic is exact by construction.
 */
class Rational private constructor(val numerator: Long, val denominator: Long) :
    Comparable<Rational> {

    operator fun plus(other: Rational): Rational =
        of(numerator * other.denominator + other.numerator * denominator, denominator * other.denominator)

    operator fun minus(other: Rational): Rational =
        of(numerator * other.denominator - other.numerator * denominator, denominator * other.denominator)

    operator fun times(other: Rational): Rational =
        of(numerator * other.numerator, denominator * other.denominator)

    operator fun times(factor: Long): Rational = of(numerator * factor, denominator)

    operator fun div(other: Rational): Rational =
        of(numerator * other.denominator, denominator * other.numerator)

    operator fun unaryMinus(): Rational = of(-numerator, denominator)

    override fun compareTo(other: Rational): Int =
        (numerator * other.denominator).compareTo(other.numerator * denominator)

    /** Largest integer not greater than this value. */
    fun floorDiv(other: Rational): Long =
        floorDiv(numerator * other.denominator, denominator * other.numerator)

    /** True when this value is an exact multiple of [other]. */
    fun isMultipleOf(other: Rational): Boolean {
        require(other.numerator != 0L) { "Cannot divide by zero." }
        val scaled = this / other
        return scaled.denominator == 1L
    }

    /** The value as a double, for reporting only. */
    fun toDouble(): Double = numerator.toDouble() / denominator.toDouble()

    override fun equals(other: Any?): Boolean =
        other is Rational && numerator == other.numerator && denominator == other.denominator

    override fun hashCode(): Int = 31 * numerator.hashCode() + denominator.hashCode()

    override fun toString(): String =
        if (denominator == 1L) numerator.toString() else "$numerator/$denominator"

    companion object {
        val ZERO: Rational = Rational(0, 1)
        val ONE: Rational = Rational(1, 1)

        /** A reduced rational; the sign is carried by the numerator. */
        fun of(numerator: Long, denominator: Long = 1): Rational {
            require(denominator != 0L) { "A rational needs a non-zero denominator." }
            val sign = if (denominator < 0) -1L else 1L
            val n = numerator * sign
            val d = denominator * sign
            val divisor = greatestCommonDivisor(n, d)
            return Rational(n / divisor, d / divisor)
        }

        private fun greatestCommonDivisor(a: Long, b: Long): Long {
            var x = if (a < 0) -a else a
            var y = if (b < 0) -b else b
            while (y != 0L) {
                val remainder = x % y
                x = y
                y = remainder
            }
            return if (x == 0L) 1L else x
        }
    }
}

/** Metric weight of a position inside a bar. */
enum class Accent {
    /** First beat of a bar. */
    STRONG,

    /** Middle of a duple or the second group of a compound bar. */
    MEDIUM,

    /** Any other beat, and every off-beat. */
    WEAK
}

/**
 * A time signature.
 *
 * Compound metres (6/8, 9/8, 12/8) are grouped in threes; duple and quadruple
 * metres are grouped by the half bar.
 */
data class TimeSignature(val beats: Int, val beatUnit: Int) {

    init {
        require(beats > 0) { "A time signature needs a positive number of beats." }
        require(beatUnit > 0) { "A time signature needs a positive beat unit." }
    }

    /** Length of one bar, measured in whole notes. */
    val barLength: Rational get() = Rational.of(beats.toLong(), beatUnit.toLong())

    /** Length of one counted beat, measured in whole notes. */
    val beatLength: Rational get() = Rational.of(1, beatUnit.toLong())

    /** True for 6/8, 9/8, 12/8 and their relatives. */
    val isCompound: Boolean get() = beats % 3 == 0 && beats > 3

    /** The position inside its bar, 0 at every bar line. */
    fun positionInBar(position: Rational): Rational =
        position - barLength * position.floorDiv(barLength)

    /** The bar number of a position, counting from zero. */
    fun barIndex(position: Rational): Int = position.floorDiv(barLength).toInt()

    /** True when the position falls exactly on a bar line. */
    fun isBarStart(position: Rational): Boolean = positionInBar(position) == Rational.ZERO

    /** Metric weight at a position. */
    fun accentAt(position: Rational): Accent {
        val inBar = positionInBar(position)
        if (inBar == Rational.ZERO) return Accent.STRONG
        if (!inBar.isMultipleOf(beatLength)) return Accent.WEAK
        if (isCompound) {
            return if (inBar.isMultipleOf(beatLength * 3)) Accent.MEDIUM else Accent.WEAK
        }
        if (beats % 2 == 0) {
            val half = barLength * Rational.of(1, 2)
            return if (inBar == half) Accent.MEDIUM else Accent.WEAK
        }
        return Accent.WEAK
    }

    /** Readable form, e.g. `4/4`. */
    override fun toString(): String = "$beats/$beatUnit"

    companion object {
        val COMMON: TimeSignature = TimeSignature(4, 4)
        val THREE_FOUR: TimeSignature = TimeSignature(3, 4)
        val SIX_EIGHT: TimeSignature = TimeSignature(6, 8)
    }
}

/** Common note values as fractions of a whole note. */
object Duration {
    val WHOLE: Rational = Rational.ONE
    val HALF: Rational = Rational.of(1, 2)
    val QUARTER: Rational = Rational.of(1, 4)
    val EIGHTH: Rational = Rational.of(1, 8)
    val SIXTEENTH: Rational = Rational.of(1, 16)

    /** A dotted value, i.e. one and a half times the plain value. */
    fun dotted(value: Rational): Rational = value * Rational.of(3, 2)
}

/** Wraps [steps] into the range 0 until 7. */
internal fun wrapStep(steps: Int): Int = ((steps % 7) + 7) % 7

/** Floor division of two longs, correct for negative operands. */
internal fun floorDiv(a: Long, b: Long): Long {
    require(b != 0L) { "Division by zero." }
    val quotient = a / b
    return if (a % b != 0L && (a < 0) != (b < 0)) quotient - 1 else quotient
}

/** Floor division of two ints, correct for negative operands. */
internal fun floorDiv(a: Int, b: Int): Int = floorDiv(a.toLong(), b.toLong()).toInt()
