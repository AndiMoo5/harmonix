package de.andimoo5.harmonix.music

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RhythmTest {

    @Test
    fun `rationals reduce and compare exactly`() {
        assertEquals(Rational.of(1, 2), Rational.of(2, 4))
        assertEquals(Rational.of(-1, 2), Rational.of(1, -2))
        assertEquals("3/4", Rational.of(6, 8).toString())
        assertEquals("2", Rational.of(4, 2).toString())
        assertTrue(Rational.of(1, 3) < Rational.of(1, 2))
    }

    @Test
    fun `a third of a quarter plus a sixth is a half`() {
        val sum = Rational.of(1, 12) + Rational.of(1, 6)
        assertEquals(Rational.of(1, 4), sum)
        assertEquals(Rational.of(1, 12), Rational.of(1, 3) * Rational.of(1, 4))
    }

    @Test
    fun `a dotted quarter is three eighths`() {
        assertEquals(Rational.of(3, 8), Duration.dotted(Duration.QUARTER))
        assertEquals(Rational.of(3, 4), Duration.dotted(Duration.HALF))
    }

    @Test
    fun `a rational refuses a zero denominator`() {
        assertFailsWith<IllegalArgumentException> { Rational.of(1, 0) }
    }

    @Test
    fun `bar lines fall on exact fractions`() {
        val common = TimeSignature.COMMON
        assertEquals(Rational.ONE, common.barLength)
        assertTrue(common.isBarStart(Rational.ZERO))
        assertTrue(common.isBarStart(Rational.of(1, 1)))
        assertTrue(common.isBarStart(Rational.of(3, 1)))
        assertTrue(!common.isBarStart(Rational.of(1, 4)))
        assertEquals(1, common.barIndex(Rational.of(5, 4)))
    }

    @Test
    fun `accents in common time are strong, weak, medium, weak`() {
        val common = TimeSignature.COMMON
        assertEquals(Accent.STRONG, common.accentAt(Rational.ZERO))
        assertEquals(Accent.WEAK, common.accentAt(Rational.of(1, 4)))
        assertEquals(Accent.MEDIUM, common.accentAt(Rational.of(1, 2)))
        assertEquals(Accent.WEAK, common.accentAt(Rational.of(3, 4)))
        assertEquals(Accent.WEAK, common.accentAt(Rational.of(1, 8)))
    }

    @Test
    fun `a waltz has one strong beat`() {
        val waltz = TimeSignature.THREE_FOUR
        assertEquals(Accent.STRONG, waltz.accentAt(Rational.ZERO))
        assertEquals(Accent.WEAK, waltz.accentAt(Rational.of(1, 4)))
        assertEquals(Accent.WEAK, waltz.accentAt(Rational.of(2, 4)))
    }

    @Test
    fun `compound time accents every third eighth`() {
        val sixEight = TimeSignature.SIX_EIGHT
        assertEquals(Rational.of(3, 4), sixEight.barLength)
        assertEquals(Accent.STRONG, sixEight.accentAt(Rational.ZERO))
        assertEquals(Accent.WEAK, sixEight.accentAt(Rational.of(1, 8)))
        assertEquals(Accent.MEDIUM, sixEight.accentAt(Rational.of(3, 8)))
        assertTrue(sixEight.isBarStart(Rational.of(3, 4)))
        assertTrue(sixEight.isCompound)
    }
}
