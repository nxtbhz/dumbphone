package com.dumbphone.launcher.data.local

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsPoliciesTest {
    @Test
    fun goalsAreTrimmedLimitedAndEmptyValuesRemoved() {
        val longGoal = "x".repeat(140)

        val result = GoalPolicy.sanitize(
            listOf("  first  ", " ", longGoal, "ignored fourth goal")
        )

        assertEquals(listOf("first", "x".repeat(120), "ignored fourth goal"), result)
    }

    @Test
    fun unlockCounterResetsOnANewDay() {
        assertEquals(1, UnlockCounter.next(storedDay = 100, storedCount = 9, today = 101))
        assertEquals(0, UnlockCounter.countForDay(storedDay = 100, storedCount = 9, today = 101))
    }

    @Test
    fun unlockCounterIncrementsOnTheSameDay() {
        assertEquals(10, UnlockCounter.next(storedDay = 100, storedCount = 9, today = 100))
        assertEquals(9, UnlockCounter.countForDay(storedDay = 100, storedCount = 9, today = 100))
    }

    @Test
    fun unlockCounterHandlesInvalidOrSaturatedValues() {
        assertEquals(1, UnlockCounter.next(storedDay = 100, storedCount = -1, today = 100))
        assertEquals(0, UnlockCounter.countForDay(storedDay = 100, storedCount = -1, today = 100))
        assertEquals(Int.MAX_VALUE, UnlockCounter.next(100, Int.MAX_VALUE, 100))
    }
}
