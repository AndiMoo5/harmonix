package de.andimoo5.harmonix.notation

import de.andimoo5.harmonix.music.NoteLetter
import de.andimoo5.harmonix.music.Pitch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StaffTest {

    private fun p(letter: NoteLetter, octave: Int, alter: Int = 0) = Pitch(letter, octave, alter)

    @Test
    fun `the treble staff runs from E4 to F5`() {
        assertEquals(0, Staff.stepOf(p(NoteLetter.E, 4), Clef.TREBLE).step)
        assertEquals(1, Staff.stepOf(p(NoteLetter.F, 4), Clef.TREBLE).step)
        assertEquals(2, Staff.stepOf(p(NoteLetter.G, 4), Clef.TREBLE).step)
        assertEquals(4, Staff.stepOf(p(NoteLetter.B, 4), Clef.TREBLE).step)
        assertEquals(8, Staff.stepOf(p(NoteLetter.F, 5), Clef.TREBLE).step)
    }

    @Test
    fun `the bass staff runs from G2 to A3`() {
        assertEquals(0, Staff.stepOf(p(NoteLetter.G, 2), Clef.BASS).step)
        assertEquals(2, Staff.stepOf(p(NoteLetter.B, 2), Clef.BASS).step)
        assertEquals(6, Staff.stepOf(p(NoteLetter.F, 3), Clef.BASS).step)
        assertEquals(8, Staff.stepOf(p(NoteLetter.A, 3), Clef.BASS).step)
    }

    @Test
    fun `an accidental does not move a note on the staff`() {
        assertEquals(
            Staff.stepOf(p(NoteLetter.F, 5), Clef.TREBLE).step,
            Staff.stepOf(p(NoteLetter.F, 5, alter = 1), Clef.TREBLE).step
        )
        assertEquals(
            Staff.stepOf(p(NoteLetter.B, 4), Clef.TREBLE).step,
            Staff.stepOf(p(NoteLetter.B, 4, alter = -1), Clef.TREBLE).step
        )
    }

    @Test
    fun `notes on a line and notes in a space are told apart`() {
        assertTrue(Staff.stepOf(p(NoteLetter.E, 4), Clef.TREBLE).isOnLine)
        assertTrue(!Staff.stepOf(p(NoteLetter.F, 4), Clef.TREBLE).isOnLine)
        assertTrue(Staff.stepOf(p(NoteLetter.F, 5), Clef.TREBLE).isOnLine)
        assertTrue(!Staff.stepOf(p(NoteLetter.G, 5), Clef.TREBLE).isOnLine)
    }

    @Test
    fun `notes just outside the staff need no ledger line`() {
        assertEquals(0, Staff.stepOf(p(NoteLetter.D, 4), Clef.TREBLE).ledgerLines)
        assertEquals(0, Staff.stepOf(p(NoteLetter.G, 5), Clef.TREBLE).ledgerLines)
        assertTrue(Staff.isInsideStaff(p(NoteLetter.D, 4), Clef.TREBLE).not())
        assertTrue(Staff.isInsideStaff(p(NoteLetter.E, 4), Clef.TREBLE))
        assertTrue(Staff.isInsideStaff(p(NoteLetter.F, 5), Clef.TREBLE))
    }

    @Test
    fun `middle C needs one ledger line below the treble staff`() {
        val middleC = Staff.stepOf(p(NoteLetter.C, 4), Clef.TREBLE)
        assertEquals(-2, middleC.step)
        assertEquals(1, middleC.ledgerLines)
        assertEquals(listOf(-2), middleC.ledgerLineSteps())
    }

    @Test
    fun `a note two steps below middle C needs two ledger lines`() {
        val lowA = Staff.stepOf(p(NoteLetter.A, 3), Clef.TREBLE)
        assertEquals(-4, lowA.step)
        assertEquals(2, lowA.ledgerLines)
        assertEquals(listOf(-2, -4), lowA.ledgerLineSteps())
    }

    @Test
    fun `ledger lines above the staff are counted the same way`() {
        val highA = Staff.stepOf(p(NoteLetter.A, 5), Clef.TREBLE)
        assertEquals(10, highA.step)
        assertEquals(1, highA.ledgerLines)
        assertEquals(listOf(10), highA.ledgerLineSteps())

        val highC = Staff.stepOf(p(NoteLetter.C, 6), Clef.TREBLE)
        assertEquals(12, highC.step)
        assertEquals(2, highC.ledgerLines)
        assertEquals(listOf(10, 12), highC.ledgerLineSteps())
    }

    @Test
    fun `the clef is chosen by which needs fewer ledger lines`() {
        val low = listOf(p(NoteLetter.C, 3), p(NoteLetter.E, 3), p(NoteLetter.G, 3))
        assertEquals(Clef.BASS, Staff.bestClef(low))

        val high = listOf(p(NoteLetter.C, 5), p(NoteLetter.E, 5), p(NoteLetter.G, 5))
        assertEquals(Clef.TREBLE, Staff.bestClef(high))
    }

    @Test
    fun `middle C reads on the first ledger line of either staff`() {
        assertEquals(1, Staff.stepOf(p(NoteLetter.C, 4), Clef.TREBLE).ledgerLines)
        assertEquals(1, Staff.stepOf(p(NoteLetter.C, 4), Clef.BASS).ledgerLines)
        assertEquals(10, Staff.stepOf(p(NoteLetter.C, 4), Clef.BASS).step)
    }
}
