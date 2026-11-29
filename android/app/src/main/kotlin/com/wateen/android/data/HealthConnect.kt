package com.wateen.android.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Volume
import com.wateen.android.WateenApp
import com.wateen.android.l10n.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import kotlin.reflect.KClass

// MARK: - Health Connect (HealthSync.swift)
//
// Optional. Writes what you log (water, caffeine, meal calories and macros) to
// Health Connect, and reads your weight and height for calorie targets. Each
// record carries the entry's sync identifier so deleting in Wateen deletes it
// in Health Connect too. On a phone without Health Connect, isAvailable is
// false and everything here quietly does nothing.

object HealthConnectSync {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ctx: Context get() = WateenApp.ctx

    val writePermissions = setOf(
        HealthPermission.getWritePermission(HydrationRecord::class),
        HealthPermission.getWritePermission(NutritionRecord::class),
    )
    val readPermissions = setOf(
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getReadPermission(HeightRecord::class),
    )
    val permissions = writePermissions + readPermissions

    val isAvailable: Boolean get() = HealthConnectClient.getSdkStatus(ctx) == HealthConnectClient.SDK_AVAILABLE

    /** Health Connect is on the phone but needs an update first (Android 13). */
    val needsUpdate: Boolean get() = HealthConnectClient.getSdkStatus(ctx) == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED

    val enabled: Boolean get() = S.healthSync && isAvailable

    private val client: HealthConnectClient get() = HealthConnectClient.getOrCreate(ctx)

    /** Why the last request failed, in plain words (null if it worked). */
    var lastProblem: String? = null

    /** True when any type Wateen saves is allowed. */
    suspend fun writeAuthorized(): Boolean {
        if (!isAvailable) return false
        return runCatching { client.permissionController.getGrantedPermissions().any { it in writePermissions } }.getOrDefault(false)
    }

    /** Call after the permission screen closes with what it granted. */
    fun handleGrant(granted: Set<String>): Boolean {
        val ok = granted.any { it in writePermissions }
        lastProblem = if (ok) null else tr("Apple Health didn't allow access. You can try again later in Settings.")
        return ok
    }

    fun save(e: IntakeEntry) {
        if (!enabled || e.syncID == null) return
        val at = Instant.ofEpochMilli(e.date)
        // Health Connect needs an end after the start: one minute, like a sip.
        val end = at.plusSeconds(60)
        val zone = ZoneId.systemDefault().rules.getOffset(at)
        fun meta(type: String) = Metadata.manualEntry(clientRecordId = "$type.${e.syncID}", clientRecordVersion = 1)
        val record: Record? = when (e.kind) {
            IntakeKind.WATER -> if (e.amount > 0) HydrationRecord(at, zone, end, zone, Volume.milliliters(e.amount), meta("water")) else null
            IntakeKind.CAFFEINE -> if (e.amount > 0) NutritionRecord(startTime = at, startZoneOffset = zone, endTime = end, endZoneOffset = zone,
                caffeine = Mass.milligrams(e.amount), name = e.label, metadata = meta("caffeine")) else null
            IntakeKind.MEAL -> NutritionRecord(startTime = at, startZoneOffset = zone, endTime = end, endZoneOffset = zone,
                energy = e.amount.takeIf { it > 0 }?.let(Energy::kilocalories),
                protein = e.protein?.takeIf { it > 0 }?.let(Mass::grams),
                totalCarbohydrate = e.carbs?.takeIf { it > 0 }?.let(Mass::grams),
                totalFat = e.fat?.takeIf { it > 0 }?.let(Mass::grams),
                name = e.label, metadata = meta("meal"))
        }
        record ?: return
        scope.launch { runCatching { client.insertRecords(listOf(record)) } }
    }

    fun delete(e: IntakeEntry) {
        if (!enabled || e.syncID == null) return
        val (type, kind) = when (e.kind) {
            IntakeKind.WATER -> HydrationRecord::class to "water"
            IntakeKind.CAFFEINE -> NutritionRecord::class to "caffeine"
            IntakeKind.MEAL -> NutritionRecord::class to "meal"
        }
        scope.launch { runCatching { client.deleteRecords(type as KClass<out Record>, emptyList(), listOf("$kind.${e.syncID}")) } }
    }

    /** Latest weight (kg) and height (cm) from Health Connect, if any. */
    suspend fun latestBody(): Pair<Double?, Double?> {
        if (!isAvailable) return null to null
        val w = runCatching {
            client.readRecords(ReadRecordsRequest(WeightRecord::class, TimeRangeFilter.before(Instant.now()), ascendingOrder = false, pageSize = 1))
                .records.firstOrNull()?.weight?.inKilograms
        }.getOrNull()
        val h = runCatching {
            client.readRecords(ReadRecordsRequest(HeightRecord::class, TimeRangeFilter.before(Instant.now()), ascendingOrder = false, pageSize = 1))
                .records.firstOrNull()?.height?.inMeters?.times(100)
        }.getOrNull()
        return w to h
    }
}
