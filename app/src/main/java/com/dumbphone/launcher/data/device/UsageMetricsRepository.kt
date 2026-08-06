package com.dumbphone.launcher.data.device

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageEventsQuery
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import android.util.Log
import com.dumbphone.launcher.domain.DeviceUsageEvent
import com.dumbphone.launcher.domain.DeviceUsageEventType
import com.dumbphone.launcher.domain.UsageMetrics
import com.dumbphone.launcher.domain.UsageMetricsCalculator
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface UsageMetricsResult {
    data class Available(val metrics: UsageMetrics) : UsageMetricsResult
    data object PermissionRequired : UsageMetricsResult
    data object Unsupported : UsageMetricsResult
    data class Error(val cause: Throwable) : UsageMetricsResult
}

@Singleton
class UsageMetricsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val cacheMutex = Mutex()
    private var cachedDayStart: Long? = null
    private var cachedThrough = 0L
    private val cachedEvents = mutableListOf<DeviceUsageEvent>()

    suspend fun loadToday(): UsageMetricsResult = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return@withContext UsageMetricsResult.Unsupported
        }
        if (!hasPermission()) {
            return@withContext UsageMetricsResult.PermissionRequired
        }

        runCatching {
            val now = System.currentTimeMillis()
            val startOfDay = LocalDate.now(ZoneId.systemDefault())
                .atStartOfDay(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()

            cacheMutex.withLock {
                val cacheIsInvalid = cachedDayStart != startOfDay || now < cachedThrough
                if (cacheIsInvalid) {
                    val events = queryRelevantEvents(startOfDay - EVENT_LOOKBACK_MILLIS, now)
                    cachedEvents.clear()
                    cachedEvents.addAll(events)
                    cachedDayStart = startOfDay
                    cachedThrough = now
                } else if (now > cachedThrough) {
                    val queryStart = (cachedThrough - INCREMENTAL_QUERY_OVERLAP_MILLIS)
                        .coerceAtLeast(startOfDay - EVENT_LOOKBACK_MILLIS)
                    val knownEvents = cachedEvents.toHashSet()
                    queryRelevantEvents(queryStart, now).forEach { event ->
                        if (knownEvents.add(event)) cachedEvents += event
                    }
                    cachedThrough = now
                }

                UsageMetricsResult.Available(
                    UsageMetricsCalculator.calculate(startOfDay, now, cachedEvents)
                )
            }
        }.getOrElse { cause ->
            Log.e(TAG, "Unable to read usage events", cause)
            UsageMetricsResult.Error(cause)
        }
    }

    fun hasPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun queryRelevantEvents(beginMillis: Long, endMillis: Long): List<DeviceUsageEvent> {
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val usageEvents = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            manager.queryEvents(
                UsageEventsQuery.Builder(beginMillis, endMillis)
                    .setEventTypes(
                        UsageEvents.Event.SCREEN_INTERACTIVE,
                        UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                        UsageEvents.Event.KEYGUARD_HIDDEN
                    )
                    .build()
            )
        } else {
            manager.queryEvents(beginMillis, endMillis)
        }) ?: throw IllegalStateException("Usage events are unavailable")
        val event = UsageEvents.Event()
        return buildList {
            while (usageEvents.hasNextEvent()) {
                usageEvents.getNextEvent(event)
                val type = when (event.eventType) {
                    UsageEvents.Event.SCREEN_INTERACTIVE -> DeviceUsageEventType.ScreenInteractive
                    UsageEvents.Event.SCREEN_NON_INTERACTIVE -> DeviceUsageEventType.ScreenNonInteractive
                    UsageEvents.Event.KEYGUARD_HIDDEN -> DeviceUsageEventType.KeyguardHidden
                    else -> null
                }
                if (type != null) add(DeviceUsageEvent(event.timeStamp, type))
            }
        }
    }

    private companion object {
        const val TAG = "UsageMetricsRepository"
        const val EVENT_LOOKBACK_MILLIS = 2 * 24 * 60 * 60 * 1000L
        const val INCREMENTAL_QUERY_OVERLAP_MILLIS = 1_000L
    }
}
