package com.wateen.android.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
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
import com.wateen.core.analytics.SleepNight
import com.wateen.core.analytics.SleepStage
import com.wateen.core.time.Date
import kotlinx.serialization.Serializable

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

    /** For Settings > Import from Health Connect: sleep (Samsung Health, Whoop and others write it) and resting heart rate. */
    val importPermissions = setOf(
        HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.getReadPermission(RestingHeartRateRecord::class),
    )

    /** What the import asks for: the two above plus history older than 30 days, when the phone supports it. */
    val importRequest: Set<String> get() = importPermissions + "android.permission.health.READ_HEALTH_DATA_HISTORY"

    suspend fun grantedPermissions(): Set<String> = client.permissionController.getGrantedPermissions()

    /** Reads the last two years of sleep sessions into nights, like the iPhone reads the Health export. */
    suspend fun readHistory(): HealthImport {
        val now = Instant.now()
        val from = now.minusSeconds(730L * 86400)
        val sessions = mutableListOf<SleepSessionRecord>()
        var token: String? = null
        do {
            val page = client.readRecords(ReadRecordsRequest(SleepSessionRecord::class, TimeRangeFilter.between(from, now), pageSize = 1000, pageToken = token))
            sessions += page.records
            token = page.pageToken
        } while (token != null)
        val resting = runCatching {
            client.readRecords(ReadRecordsRequest(RestingHeartRateRecord::class, TimeRangeFilter.between(from, now), pageSize = 5000)).records
        }.getOrDefault(emptyList())
        val zone = ZoneId.systemDefault()
        // One night per wake day: the longest session ending that day.
        val byDay = sessions.groupBy { it.endTime.atZone(zone).toLocalDate() }.mapValues { (_, list) -> list.maxBy { it.endTime.epochSecond - it.startTime.epochSecond } }
        val nights = byDay.values.mapNotNull { s ->
            val inBedMin = (s.endTime.epochSecond - s.startTime.epochSecond) / 60.0
            if (inBedMin < 60) return@mapNotNull null
            val minutes = mutableMapOf<SleepStage, Double>()
            for (st in s.stages) {
                val m = (st.endTime.epochSecond - st.startTime.epochSecond) / 60.0
                val stage = when (st.stage) {
                    SleepSessionRecord.STAGE_TYPE_LIGHT, SleepSessionRecord.STAGE_TYPE_SLEEPING -> SleepStage.LIGHT
                    SleepSessionRecord.STAGE_TYPE_DEEP -> SleepStage.DEEP
                    SleepSessionRecord.STAGE_TYPE_REM -> SleepStage.REM
                    SleepSessionRecord.STAGE_TYPE_AWAKE, SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED, SleepSessionRecord.STAGE_TYPE_OUT_OF_BED -> SleepStage.AWAKE
                    else -> null
                } ?: continue
                minutes[stage] = (minutes[stage] ?: 0.0) + m
            }
            val asleep = if (minutes.isEmpty()) inBedMin else (minutes[SleepStage.LIGHT] ?: 0.0) + (minutes[SleepStage.DEEP] ?: 0.0) + (minutes[SleepStage.REM] ?: 0.0)
            val day = s.endTime.atZone(zone).toLocalDate()
            val rhr = resting.filter { it.time.atZone(zone).toLocalDate() == day }.minOfOrNull { it.beatsPerMinute.toDouble() }
            SleepNight(Date(s.startTime.epochSecond.toDouble()), Date(s.endTime.epochSecond.toDouble()), emptyList(), asleep,
                if (inBedMin > 0) asleep / inBedMin else 0.0, 0.0, 0, minutes, null, rhr, null, source = "apple")
        }.sortedBy { it.outOfBed.t }
        val days = (sessions.map { it.endTime.atZone(zone).toLocalDate() } + resting.map { it.time.atZone(zone).toLocalDate() })
            .distinct().sorted().map { Date(it.atStartOfDay(zone).toEpochSecond().toDouble()) }
        return HealthImport(nights, days, sessions.size + resting.size)
    }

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

/** What came from Health Connect (the iPhone's AppleHealthImport). */
@Serializable
data class HealthImport(val nights: List<SleepNight>, val days: List<Date>, val recordsRead: Int) {
    val first: Date? get() = days.minByOrNull { it.t }
    val last: Date? get() = days.maxByOrNull { it.t }
}
