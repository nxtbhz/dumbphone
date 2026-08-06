package com.dumbphone.launcher.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class UsageMetricsCalculatorTest {
    @Test
    fun calculatesInteractiveIntervalsAndUnlocks() {
        val result = UsageMetricsCalculator.calculate(
            startMillis = 1_000,
            endMillis = 10_000,
            events = listOf(
                DeviceUsageEvent(2_000, DeviceUsageEventType.ScreenInteractive),
                DeviceUsageEvent(2_500, DeviceUsageEventType.KeyguardHidden),
                DeviceUsageEvent(5_000, DeviceUsageEventType.ScreenNonInteractive),
                DeviceUsageEvent(7_000, DeviceUsageEventType.ScreenInteractive),
                DeviceUsageEvent(9_000, DeviceUsageEventType.ScreenNonInteractive)
            )
        )

        assertEquals(5_000, result.interactiveMillis)
        assertEquals(1, result.unlocks)
    }

    @Test
    fun carriesInteractiveStateAcrossMidnight() {
        val result = UsageMetricsCalculator.calculate(
            startMillis = 10_000,
            endMillis = 20_000,
            events = listOf(
                DeviceUsageEvent(9_000, DeviceUsageEventType.ScreenInteractive),
                DeviceUsageEvent(12_000, DeviceUsageEventType.ScreenNonInteractive)
            )
        )

        assertEquals(2_000, result.interactiveMillis)
    }

    @Test
    fun infersInteractiveStartWhenFirstEventTurnsScreenOff() {
        val result = UsageMetricsCalculator.calculate(
            startMillis = 10_000,
            endMillis = 20_000,
            events = listOf(DeviceUsageEvent(13_000, DeviceUsageEventType.ScreenNonInteractive))
        )

        assertEquals(3_000, result.interactiveMillis)
    }

    @Test
    fun ignoresUnlocksOutsideTheRequestedDayAndFutureEvents() {
        val result = UsageMetricsCalculator.calculate(
            startMillis = 10_000,
            endMillis = 20_000,
            events = listOf(
                DeviceUsageEvent(9_000, DeviceUsageEventType.KeyguardHidden),
                DeviceUsageEvent(12_000, DeviceUsageEventType.KeyguardHidden),
                DeviceUsageEvent(21_000, DeviceUsageEventType.KeyguardHidden),
                DeviceUsageEvent(21_000, DeviceUsageEventType.ScreenInteractive)
            )
        )

        assertEquals(0, result.interactiveMillis)
        assertEquals(1, result.unlocks)
    }
}
