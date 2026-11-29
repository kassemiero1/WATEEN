package com.wateen.android.data

import com.wateen.core.analytics.DetectedWorkout
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import com.wateen.core.store.WJson
import java.util.UUID

/** Names you give detected workouts, and activities you add by hand (ActivityStore). */
object ActivityStore {
    @Serializable
    data class Manual(val id: String = UUID.randomUUID().toString(), val name: String, val start: Double, val minutes: Double)

    private val names = MapSerializer(String.serializer(), String.serializer())
    private val manualList = ListSerializer(Manual.serializer())
    /** Bumped on every change, for screens to redraw. */
    val stamp = androidx.compose.runtime.mutableIntStateOf(0)

    private fun allNames(): Map<String, String> =
        Prefs.sp.getString("activities.names", null)?.let { runCatching { WJson.decodeFromString(names, it) }.getOrNull() } ?: emptyMap()

    fun name(w: DetectedWorkout): String? = allNames()[key(w.start.t)]

    fun setName(name: String, w: DetectedWorkout) {
        Prefs.sp.edit().putString("activities.names", WJson.encodeToString(names, allNames() + (key(w.start.t) to name))).apply()
        stamp.intValue++
    }

    var manual: List<Manual>
        get() = Prefs.sp.getString("activities.manual", null)?.let { runCatching { WJson.decodeFromString(manualList, it) }.getOrNull() } ?: emptyList()
        set(v) { Prefs.sp.edit().putString("activities.manual", WJson.encodeToString(manualList, v)).apply(); stamp.intValue++ }

    private fun key(t: Double) = (t / 60).toLong().toString()
}
