package com.dumbphone.launcher.domain

data class UsageMetrics(
    val interactiveMillis: Long,
    val unlocks: Int
)

enum class DeviceUsageEventType {
    ScreenInteractive,
    ScreenNonInteractive,
    KeyguardHidden
}

data class DeviceUsageEvent(
    val timestampMillis: Long,
    val type: DeviceUsageEventType
)

object UsageMetricsCalculator {
    fun calculate(
        startMillis: Long,
        endMillis: Long,
        events: List<DeviceUsageEvent>
    ): UsageMetrics {
        require(endMillis >= startMillis)

        var screenStateKnown = false
        var isInteractive = false
        var interactiveStartedAt: Long? = null
        var interactiveMillis = 0L
        var unlocks = 0

        events.sortedBy(DeviceUsageEvent::timestampMillis).forEach { event ->
            if (event.timestampMillis > endMillis) return@forEach

            if (event.timestampMillis < startMillis) {
                when (event.type) {
                    DeviceUsageEventType.ScreenInteractive -> {
                        screenStateKnown = true
                        isInteractive = true
                    }
                    DeviceUsageEventType.ScreenNonInteractive -> {
                        screenStateKnown = true
                        isInteractive = false
                    }
                    DeviceUsageEventType.KeyguardHidden -> Unit
                }
                return@forEach
            }

            when (event.type) {
                DeviceUsageEventType.ScreenInteractive -> {
                    if (!isInteractive) interactiveStartedAt = event.timestampMillis
                    screenStateKnown = true
                    isInteractive = true
                }
                DeviceUsageEventType.ScreenNonInteractive -> {
                    if (!screenStateKnown) {
                        interactiveStartedAt = startMillis
                        isInteractive = true
                    }
                    if (isInteractive) {
                        interactiveMillis += event.timestampMillis - (interactiveStartedAt ?: startMillis)
                    }
                    screenStateKnown = true
                    isInteractive = false
                    interactiveStartedAt = null
                }
                DeviceUsageEventType.KeyguardHidden -> unlocks += 1
            }
        }

        if (isInteractive) {
            interactiveMillis += endMillis - (interactiveStartedAt ?: startMillis)
        }

        return UsageMetrics(
            interactiveMillis = interactiveMillis.coerceIn(0L, endMillis - startMillis),
            unlocks = unlocks
        )
    }
}
