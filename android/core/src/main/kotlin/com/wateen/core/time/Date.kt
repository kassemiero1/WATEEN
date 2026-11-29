package com.wateen.core.time

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Seconds since 1970, a Double like Swift's Date, so the ported algorithms
 * do the same arithmetic as the iPhone app and give the same numbers.
 */
@Serializable(with = DateSerializer::class)
@JvmInline
value class Date(val t: Double) : Comparable<Date> {
    fun timeIntervalSince(o: Date): Double = t - o.t
    fun addingTimeInterval(s: Double): Date = Date(t + s)
    operator fun plus(s: Double) = Date(t + s)
    operator fun minus(s: Double) = Date(t - s)
    override fun compareTo(other: Date): Int = t.compareTo(other.t)
    val millis: Long get() = floor(t * 1000).toLong()
    override fun toString() = Instant.ofEpochMilli(millis).toString()

    companion object {
        fun now() = Date(System.currentTimeMillis() / 1000.0)
        fun ofMillis(ms: Long) = Date(ms / 1000.0)
        val distantPast = Date(-62135769600.0)
    }
}

/** Swift's .rounded(): half away from zero. */
fun Double.swiftRounded(): Double = if (this >= 0) floor(this + 0.5) else ceil(this - 0.5)

/** Calendar math in one time zone (Swift's Calendar.current by default). */
class WCalendar(val zone: ZoneId = ZoneId.systemDefault()) {
    private fun zdt(d: Date): ZonedDateTime = Instant.ofEpochMilli(d.millis).plusNanos(((d.t * 1000 - floor(d.t * 1000)) * 1e6).toLong()).atZone(zone)
    private fun of(z: ZonedDateTime) = Date(z.toEpochSecond() + z.nano / 1e9)

    fun startOfDay(d: Date): Date = of(zdt(d).toLocalDate().atStartOfDay(zone))
    fun isSameDay(a: Date, b: Date) = zdt(a).toLocalDate() == zdt(b).toLocalDate()
    fun bySetting(hour: Int, minute: Int, second: Int = 0, of: Date): Date =
        of(zdt(of).toLocalDate().atTime(hour, minute, second).atZone(zone))
    fun addingDays(n: Int, to: Date): Date = of(zdt(to).plusDays(n.toLong()))
    fun addingMinutes(n: Int, to: Date): Date = of(zdt(to).plusMinutes(n.toLong()))
    /** 1 = Sunday ... 7 = Saturday, like Swift. */
    fun weekday(d: Date): Int = zdt(d).dayOfWeek.value % 7 + 1
    fun hour(d: Date) = zdt(d).hour
    fun minute(d: Date) = zdt(d).minute
    fun minuteOfDay(d: Date) = zdt(d).let { it.hour * 60 + it.minute }
    fun year(d: Date) = zdt(d).year
    fun month(d: Date) = zdt(d).monthValue
    fun dayOfMonth(d: Date) = zdt(d).dayOfMonth
    /** Whole days from a to b, by calendar day. */
    fun daysBetween(a: Date, b: Date): Int =
        java.time.temporal.ChronoUnit.DAYS.between(zdt(a).toLocalDate(), zdt(b).toLocalDate()).toInt()

    companion object {
        val current: WCalendar get() = WCalendar()
        val gregorianUTC = WCalendar(ZoneId.of("UTC"))
    }
}

/** Stored as seconds since 1970, like the iPhone's JSON. */
object DateSerializer : KSerializer<Date> {
    override val descriptor = PrimitiveSerialDescriptor("WDate", PrimitiveKind.DOUBLE)
    override fun serialize(encoder: Encoder, value: Date) = encoder.encodeDouble(value.t)
    override fun deserialize(decoder: Decoder) = Date(decoder.decodeDouble())
}
