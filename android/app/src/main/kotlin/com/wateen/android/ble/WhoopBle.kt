package com.wateen.android.ble

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wateen.android.data.BoolPref
import com.wateen.android.data.Prefs
import com.wateen.core.band.LockDetector
import com.wateen.core.time.Date

/**
 * The band connection (WhoopBLETransport.swift): pairing, live heart rate,
 * history sync, alarm and haptics. State is Compose state for the screens.
 */
class WhoopBle {
    sealed interface Phase {
        data class Unavailable(val reason: String) : Phase
        data object Idle : Phase
        data object Scanning : Phase
        data object Connecting : Phase
        data object Connected : Phase
    }

    sealed interface SyncStatus {
        data object Idle : SyncStatus
        data class Syncing(val records: Int) : SyncStatus
        data class Done(val records: Int, val at: Date) : SyncStatus
        data class Failed(val message: String) : SyncStatus
    }

    data class Found(val id: String, val name: String, val rssi: Int)

    var phase by mutableStateOf<Phase>(Phase.Idle); internal set
    var found by mutableStateOf<List<Found>>(emptyList()); internal set
    var firmware by mutableStateOf<String?>(null); internal set
    var model by mutableStateOf<String?>(null); internal set
    var serialSuffix by mutableStateOf<String?>(null); internal set
    var battery by mutableStateOf<Double?>(null); internal set
    var charging by mutableStateOf(false); internal set
    var liveBPM by mutableStateOf<Int?>(null); internal set
    var liveAt by mutableStateOf<Date?>(null); internal set
    var lock by mutableStateOf<LockDetector.State>(LockDetector.State.Unknown); internal set
    var sync by mutableStateOf<SyncStatus>(SyncStatus.Idle); internal set
    var problem by mutableStateOf<String?>(null); internal set
    var lastSync by mutableStateOf(Prefs.sp.getString("band.lastSync", null)?.toDoubleOrNull()?.let(::Date)); internal set
    var savedID by mutableStateOf(Prefs.sp.getString("band.peripheralID", null)); internal set

    val isPaired: Boolean get() = savedID != null

    /** Benchmark mode: Wateen only listens and writes nothing to the band. On unless turned off. */
    var benchmark by BoolPref("band.benchmark", true)

    /** Called after each saved chunk and when a sync ends. */
    var onNewData: (() -> Unit)? = null
}

/** The one band connection for the app. */
object BandHub {
    val ble = WhoopBle()
}
