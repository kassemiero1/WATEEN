package com.wateen.android.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.wateen.android.WateenApp
import com.wateen.android.data.BandStore
import com.wateen.android.data.BoolPref
import com.wateen.android.data.Prefs
import com.wateen.android.data.S
import com.wateen.android.data.UnlockWindow
import com.wateen.android.l10n.tr
import com.wateen.core.band.BandCommand
import com.wateen.core.band.BandRecord
import com.wateen.core.band.BatteryEvent
import com.wateen.core.band.CommandResponse
import com.wateen.core.band.ConsoleDecoder
import com.wateen.core.band.FirmwareVersion
import com.wateen.core.band.FrameAssembler
import com.wateen.core.band.HeartBeat
import com.wateen.core.band.HeartRateDecoder
import com.wateen.core.band.HelloInfo
import com.wateen.core.band.HistoryMeta
import com.wateen.core.band.HistoryOffload
import com.wateen.core.band.LockDetector
import com.wateen.core.band.WhoopPacket
import com.wateen.core.band.u16
import com.wateen.core.time.Date
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.UUID
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

// MARK: - Whoop 5.0 / MG over Android Bluetooth (WhoopBLETransport.swift)
//
// Follows research/whoop5-ble-protocol.md: scan for service fd4b0001, connect,
// read Device Information first (it tells the firmware), subscribe to
// 0003/0004/0005/0007 and the standard Heart Rate Measurement 0x2A37, write
// CLIENT_HELLO once per connection, ask for battery and history. History chunks
// are written to disk and only then acknowledged. Every received frame goes to
// the raw log (minus hello replies and console text, which carry the serial and
// the session token). Wateen never forges, replays or extracts the WHOOP token;
// on firmware that withholds data it falls back to the standard live heart rate.
// Android allows one GATT operation at a time, so they go through a queue.
// Everything runs on the main thread.

/** Why a command to the band didn't go through (BandError). */
sealed class BandError(msg: String) : Exception(msg) {
    object NotConnected : BandError("not connected")
    object Timeout : BandError("timeout")
    object ListenOnly : BandError("listen only")
    object InvalidCommand : BandError("invalid command")
    class Rejected(val detail: Int) : BandError("rejected $detail")
}

@SuppressLint("MissingPermission")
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

    // State for the screens.
    var phase by mutableStateOf<Phase>(Phase.Idle); private set
    var found by mutableStateOf<List<Found>>(emptyList()); private set
    var firmware by mutableStateOf<String?>(null); private set
    var model by mutableStateOf<String?>(null); private set
    var serialSuffix by mutableStateOf<String?>(null); private set
    var battery by mutableStateOf<Double?>(null); private set
    var charging by mutableStateOf(false); private set
    var liveBPM by mutableStateOf<Int?>(null); private set
    var liveAt by mutableStateOf<Date?>(null); private set
    var lock by mutableStateOf<LockDetector.State>(LockDetector.State.Unknown); private set
    var sync by mutableStateOf<SyncStatus>(SyncStatus.Idle); private set
    var problem by mutableStateOf<String?>(null); private set
    var lastSync by mutableStateOf(Prefs.sp.getString(KEY_LAST_SYNC, null)?.toDoubleOrNull()?.let(::Date)); private set
    var savedID by mutableStateOf(Prefs.sp.getString(KEY_PERIPHERAL, null)); private set

    val isPaired: Boolean get() = savedID != null

    /** Whoop 5.0 or MG. Remembered, so it shows before Device Information answers. */
    var variant by mutableStateOf(Prefs.sp.getString("band.variant", null)?.let { v -> com.wateen.core.band.BandVariant.entries.firstOrNull { it.name == v } } ?: com.wateen.core.band.BandVariant.UNKNOWN); private set
    private var variantDetector = com.wateen.core.band.BandVariantDetector()

    /** MG ECG: what the current or last reading did, and its filtered trace (raw amplitude, newest last). */
    var ecgOutcome by mutableStateOf<com.wateen.core.band.ECGOutcome?>(null); private set
    var ecgWave by mutableStateOf<List<Int>>(emptyList()); private set
    var ecgFinger by mutableStateOf(false); private set
    var ecgProgress by mutableStateOf<Int?>(null); private set
    private val ecgOpenState = mutableStateOf(Prefs.sp.getBoolean("band.ecgOpen", false))
    private var ecgOpen: Boolean
        get() = ecgOpenState.value
        set(v) { ecgOpenState.value = v; Prefs.sp.edit().putBoolean("band.ecgOpen", v).apply() }
    val ecgRunning: Boolean get() = ecgOpen
    private var ecgRecords = 0

    private var benchmarkStored by BoolPref("band.benchmark", true)

    /**
     * Benchmark mode (the Whoop membership month): Wateen only listens. It
     * writes nothing to the band (no hello, no history request, no ack, no
     * alarms), so the Whoop app keeps every night to score. When unsure, Wateen
     * never acks: on unless the person turned it off.
     */
    var benchmark: Boolean
        get() = benchmarkStored
        set(v) {
            benchmarkStored = v
            if (!v && phase == Phase.Connected) sendHelloIfReady()
        }

    /** The test band (Tools/FakeBand). Nothing it sends is saved. */
    val isFake: Boolean get() = firmware?.startsWith("FAKE") == true || deviceName?.contains("fake", ignoreCase = true) == true

    /** Called after each saved chunk and when a sync ends. */
    var onNewData: (() -> Unit)? = null

    private val ctx get() = WateenApp.ctx
    private val main = Handler(Looper.getMainLooper())
    private val adapter: BluetoothAdapter? get() = ctx.getSystemService(BluetoothManager::class.java)?.adapter

    private var gatt: BluetoothGatt? = null
    private var deviceName: String? = null
    private val discovered = mutableMapOf<String, BluetoothDevice>()
    private val chars = mutableMapOf<UUID, BluetoothGattCharacteristic>()
    private val notifying = mutableSetOf<UUID>()
    private val assemblers = mutableMapOf<UUID, FrameAssembler>()
    private var wantScan = false
    private var userDisconnected = false
    private var helloSent = false
    private var sequence = 1
    private var offload = HistoryOffload()
    private var detector = LockDetector()
    private var lastType40 = 0L
    private val liveBuffer = mutableListOf<BandRecord>()
    private var receiverRegistered = false

    private data class PendingKey(val command: Int, val sequence: Int)
    private val pending = mutableMapOf<PendingKey, Continuation<Unit>>()

    val hasPermission: Boolean get() = listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        .all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }

    // MARK: Start, scan, connect

    /** Bluetooth needs permission and the radio on; says why when it can't start. */
    private fun ready(): Boolean {
        if (!receiverRegistered) {
            receiverRegistered = true
            ContextCompat.registerReceiver(ctx, stateReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        }
        if (!hasPermission) { phase = Phase.Unavailable("Bluetooth is off for Wateen. Allow Nearby devices for Wateen in Settings."); return false }
        val a = adapter ?: run { phase = Phase.Unavailable("This iPhone doesn't support Bluetooth LE."); return false }
        if (!a.isEnabled) { phase = Phase.Unavailable("Bluetooth is off. Turn it on in Quick Settings."); return false }
        if (phase is Phase.Unavailable) phase = Phase.Idle
        return true
    }

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)) {
                BluetoothAdapter.STATE_ON -> {
                    if (phase !is Phase.Connecting && phase !is Phase.Connected) phase = Phase.Idle
                    if (wantScan) beginScan() else reconnectSaved()
                }
                BluetoothAdapter.STATE_OFF -> {
                    teardown(); gatt?.close(); gatt = null
                    phase = Phase.Unavailable("Bluetooth is off. Turn it on in Quick Settings.")
                }
            }
        }
    }

    /** App launch: reconnect to the saved band, if any. */
    fun resume() {
        main.post {
            if (!isPaired) return@post
            userDisconnected = false
            if (ready()) reconnectSaved()
        }
    }

    fun startScanning() {
        main.post {
            wantScan = true
            found = emptyList()
            if (ready()) beginScan()
        }
    }

    fun stopScanning() {
        main.post {
            wantScan = false
            runCatching { adapter?.bluetoothLeScanner?.stopScan(scanCallback) }
            if (phase == Phase.Scanning) phase = Phase.Idle
        }
    }

    /** Connects to the strongest band found, or the saved one. */
    fun connect() { main.post { found.maxByOrNull { it.rssi }?.let { connect(it.id) } ?: reconnectSaved() } }

    fun connect(id: String) {
        main.post {
            if (!ready()) return@post
            val d = discovered[id] ?: runCatching { adapter?.getRemoteDevice(id) }.getOrNull() ?: return@post
            wantScan = false
            runCatching { adapter?.bluetoothLeScanner?.stopScan(scanCallback) }
            userDisconnected = false
            savedID = id
            deviceName = d.name
            // The test band is remembered for this session only.
            if (d.name?.contains("fake", ignoreCase = true) != true) Prefs.sp.edit().putString(KEY_PERIPHERAL, id).apply()
            phase = Phase.Connecting
            open(d, auto = false)
            BandService.start(ctx)
        }
    }

    fun disconnect() { main.post { userDisconnected = true; gatt?.disconnect() } }

    /** Disconnects and forgets the band (data on the phone is kept). */
    fun forget() {
        main.post {
            userDisconnected = true
            teardown()
            gatt?.disconnect(); gatt?.close(); gatt = null
            savedID = null
            Prefs.sp.edit().remove(KEY_PERIPHERAL).apply()
            firmware = null; model = null; serialSuffix = null; battery = null; liveBPM = null
            lock = LockDetector.State.Unknown; problem = null
            variant = com.wateen.core.band.BandVariant.UNKNOWN; Prefs.sp.edit().remove("band.variant").apply()
            ecgOpen = false; ecgOutcome = null; ecgWave = emptyList()
            phase = Phase.Idle
            BandService.stop(ctx)
        }
    }

    fun syncNow() {
        main.post {
            if (benchmark || phase != Phase.Connected || !helloSent) return@post
            offload = HistoryOffload()
            detector.historyRequested(Date.now())
            sync = SyncStatus.Syncing(0)
            fire(BandCommand.StartHistory)
        }
    }

    /** Sends a command and waits for the band's answer (8 s). */
    suspend fun send(command: BandCommand): Unit = suspendCancellableCoroutine { cont ->
        main.post {
            if (benchmark) { cont.resumeWithException(BandError.ListenOnly); return@post }
            val ch = chars[WhoopUuid.command]
            if (gatt == null || phase != Phase.Connected || ch == null || !helloSent) { cont.resumeWithException(BandError.NotConnected); return@post }
            if (command is BandCommand.SetAlarm && !command.alarm.isValid) { cont.resumeWithException(BandError.InvalidCommand); return@post }
            val seq = nextSequence()
            val key = PendingKey(command.number, seq)
            pending[key] = cont
            enqueue(Op.Write(ch, command.frame(seq)))
            main.postDelayed({ pending.remove(key)?.resumeWithException(BandError.Timeout) }, 8_000)
        }
    }

    // MARK: Internals

    private fun nextSequence(): Int { sequence = if (sequence == 255) 2 else sequence + 1; return sequence }

    /** Writes a command without waiting for its reply. */
    private fun fire(command: BandCommand, fixed: Int? = null) {
        if (benchmark) return
        val ch = chars[WhoopUuid.command] ?: return
        enqueue(Op.Write(ch, command.frame(fixed ?: nextSequence())))
    }

    private fun beginScan() {
        val scanner = adapter?.bluetoothLeScanner ?: return
        phase = Phase.Scanning
        // Bands already connected to the phone don't advertise; list those too.
        ctx.getSystemService(BluetoothManager::class.java)?.getConnectedDevices(BluetoothProfile.GATT)?.forEach { d ->
            if (d.name?.contains("whoop", ignoreCase = true) == true) {
                discovered[d.address] = d
                if (found.none { it.id == d.address }) found = found + Found(d.address, d.name ?: "Whoop 5.0", -40)
            }
        }
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(WhoopUuid.service)).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        runCatching { scanner.startScan(listOf(filter), settings, scanCallback) }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            main.post {
                val d = result.device
                discovered[d.address] = d
                val name = result.scanRecord?.deviceName ?: d.name ?: "Whoop 5.0"
                val item = Found(d.address, name, result.rssi)
                found = if (found.any { it.id == d.address }) found.map { if (it.id == d.address) item else it } else found + item
            }
        }

        override fun onScanFailed(errorCode: Int) {
            main.post { problem = "Couldn't search for bands. Turn Bluetooth off and on, then try again."; phase = Phase.Idle }
        }
    }

    private fun reconnectSaved() {
        val id = savedID ?: return
        if (userDisconnected || gatt != null || !ready()) return
        val d = runCatching { adapter?.getRemoteDevice(id) }.getOrNull() ?: return
        deviceName = d.name
        phase = Phase.Connecting
        // autoConnect: Android completes it whenever the band comes in range, like iOS's pending connect.
        open(d, auto = true)
    }

    private fun open(d: BluetoothDevice, auto: Boolean) {
        gatt?.close()
        gatt = d.connectGatt(ctx, auto, callback, BluetoothDevice.TRANSPORT_LE)
    }

    private fun teardown() {
        main.removeCallbacks(tick)
        flushLive()
        for ((_, c) in pending) c.resumeWithException(BandError.NotConnected)
        pending.clear()
        queue.clear(); busy = false
        if (sync is SyncStatus.Syncing) sync = SyncStatus.Failed("The band disconnected. Sync resumes next time.")
        helloSent = false
        liveBPM = null
    }

    private fun didConnect(g: BluetoothGatt) {
        phase = Phase.Connected
        problem = null
        chars.clear(); notifying.clear(); assemblers.clear()
        helloSent = false
        sequence = 1
        detector = LockDetector()
        variantDetector = com.wateen.core.band.BandVariantDetector()
        lock = LockDetector.State.Unknown
        g.requestMtu(247)
        main.removeCallbacks(tick)
        main.postDelayed(tick, 5_000)
    }

    private val tick: Runnable = object : Runnable {
        override fun run() {
            val now = Date.now()
            val state = detector.evaluate(now, FirmwareVersion.parse(firmware))
            if (state != lock) {
                lock = state
                if (state is LockDetector.State.Locked && !isFake) Prefs.sp.edit().putBoolean("band.wasLocked", true).apply()
            }
            if (state is LockDetector.State.Locked && sync is SyncStatus.Syncing) sync = SyncStatus.Failed("The band didn't send history. Live heart rate still works.")
            (sync as? SyncStatus.Syncing)?.let { if (offload.isIdle(now)) finishSync(it.records) }
            flushLive()
            if (phase == Phase.Connected) main.postDelayed(this, 5_000)
        }
    }

    private fun flushLive() {
        if (isFake) { liveBuffer.clear(); return }
        if (liveBuffer.isEmpty()) return
        if (BandStore.save(liveBuffer.toList())) liveBuffer.clear()
        BandStore.flushRaw()
    }

    /** The hello goes out once per connection, after the firmware is known (or after 2 s). */
    private fun sendHelloIfReady() {
        if (benchmark || helloSent || chars[WhoopUuid.command] == null || WhoopUuid.data !in notifying) return
        helloSent = true
        main.removeCallbacks(helloFallback)
        fire(BandCommand.Hello, fixed = 1)
        main.postDelayed({ fire(BandCommand.Battery); main.postDelayed({ syncNow() }, 1_000) }, 1_000)
    }

    private val helloFallback = Runnable { sendHelloIfReady() }

    private fun finishSync(records: Int) {
        BandStore.flushRaw()
        val now = Date.now()
        lastSync = now
        Prefs.sp.edit().putString(KEY_LAST_SYNC, now.t.toString()).apply()
        sync = SyncStatus.Done(records, now)
        onNewData?.invoke()
        // The band clears an alarm once it fires, and alarms set before pairing never reached it: re-arm after every sync.
        if (S.alarmOn) com.wateen.android.alarm.BandAlarmSync.applyLater()
    }

    /** Signs that the Whoop membership just started: switch to listening. */
    private fun protectWhoopHistory(why: String) {
        if (benchmark) return
        benchmark = true
        sync = SyncStatus.Failed(tr("Switched to benchmark mode: %@. Wateen won't touch history so the Whoop app keeps every night.", why))
    }

    // MARK: Whoop MG

    /** Takes what the signals agree on. An unclear answer keeps the last one. */
    private fun updateVariant() {
        if (isFake) return
        val v = variantDetector.variant
        if (v == com.wateen.core.band.BandVariant.UNKNOWN || v == variant) return
        variant = v
        Prefs.sp.edit().putString("band.variant", v.name).apply()
    }

    private fun liveECG(e: com.wateen.core.band.ECGRecord) {
        if (!ecgOpen) return
        ecgRecords += 1
        ecgOutcome = com.wateen.core.band.ECGOutcome.Receiving(ecgRecords)
        ecgFinger = e.status.present
        ecgProgress = e.status.progress.takeIf { it in 0..100 }
        if (e.filtered) ecgWave = (ecgWave + e.samples.toList()).takeLast(2_000)
    }

    /**
     * Sends one ECG command. Allowed in listening mode too: the ECG commands
     * never ask for, ack or write history, so the Whoop app's data is untouched.
     * The hello (band info only) goes out first if it hasn't yet.
     */
    private suspend fun sendECG(command: BandCommand): Unit = suspendCancellableCoroutine { cont ->
        main.post {
            val ch = chars[WhoopUuid.command]
            if (gatt == null || phase != Phase.Connected || ch == null) { cont.resumeWithException(BandError.NotConnected); return@post }
            if (!helloSent) { helloSent = true; enqueue(Op.Write(ch, BandCommand.Hello.frame(1))) }
            val seq = nextSequence()
            val key = PendingKey(command.number, seq)
            pending[key] = cont
            enqueue(Op.Write(ch, command.frame(seq)))
            main.postDelayed({ pending.remove(key)?.resumeWithException(BandError.Timeout) }, 8_000)
        }
    }

    /** One MG ECG reading: wrist, live filtered output, then start. Call [stopECG] to end. */
    suspend fun startECG(wrist: com.wateen.core.band.ECGWrist): com.wateen.core.band.ECGOutcome {
        if (!variant.hasECG) return com.wateen.core.band.ECGOutcome.NotMG.also { ecgOutcome = it }
        if (ecgOpen) return ecgOutcome ?: com.wateen.core.band.ECGOutcome.AcknowledgedNoData
        ecgOpen = true; ecgRecords = 0; ecgWave = emptyList(); ecgOutcome = null; ecgFinger = false; ecgProgress = null
        com.wateen.core.band.ECGSessionPlan.start(wrist).forEachIndexed { i, command ->
            try { sendECG(command) } catch (e: Throwable) {
                val refused = e is BandError.Rejected
                val outcome = if (!refused) com.wateen.core.band.ECGOutcome.NotReady
                    else if (i == 0) com.wateen.core.band.ECGOutcome.WristRefused else com.wateen.core.band.ECGOutcome.StartRefused
                if (i > 0) stopECG() else ecgOpen = false
                ecgOutcome = outcome
                return outcome
            }
        }
        if (ecgOutcome == null) ecgOutcome = com.wateen.core.band.ECGOutcome.AcknowledgedNoData
        return ecgOutcome!!
    }

    /** Stops generation and turns the output off. Safe to call twice. */
    suspend fun stopECG() {
        var unheard = false
        for (c in com.wateen.core.band.ECGSessionPlan.stop()) {
            try { sendECG(c) } catch (e: Throwable) { if (e !is BandError.Rejected) unheard = true }
        }
        ecgOpen = unheard
        ecgOutcome = com.wateen.core.band.ECGOutcome.Stopped(ecgRecords)
    }

    // MARK: Incoming frames

    private fun handle(p: WhoopPacket, channel: BandStore.Channel) {
        val isHello = p.kind == WhoopPacket.Kind.COMMAND_RESPONSE && p.byte10 == BandCommand.Hello.number
        if (isFake) {
            // Test band: show live heart rate and battery only.
            if (p.kind == WhoopPacket.Kind.REALTIME_HR) HeartRateDecoder.realtime(p)?.let { lastType40 = System.currentTimeMillis(); live(it) }
            if (p.kind == WhoopPacket.Kind.EVENT) BatteryEvent.from(p)?.let { battery = it.percent; charging = it.charging }
            return
        }
        if (!isHello && p.kind != WhoopPacket.Kind.CONSOLE) BandStore.logRaw(p.raw, channel)

        // MG ECG records (type 43 live / 47 history, layout 16 or 17) are shown, never treated as sleep history.
        if (ecgOpen || p.type == 43) com.wateen.core.band.ECGRecord.from(p)?.let { liveECG(it); return }

        when (p.kind) {
            WhoopPacket.Kind.COMMAND_RESPONSE -> {
                val r = CommandResponse.from(p) ?: return
                if (isHello && r.result == RESULT_SUCCESS) {
                    val info = HelloInfo(r.body)
                    variantDetector.helloInfo(info); updateVariant()
                    info.batteryPercent?.let { if (it > 0 && it <= 100) battery = it }
                    if (firmware == null) firmware = info.firmware
                }
                if (r.command == BandCommand.Battery.number && r.result == RESULT_SUCCESS && r.body.size >= 2) {
                    val tenths = r.body.u16(0) / 10.0
                    if (tenths > 0 && tenths <= 100) battery = tenths
                }
                val key = PendingKey(r.command, r.originSeq)
                when (r.result) {
                    RESULT_PENDING -> {}
                    RESULT_SUCCESS -> pending.remove(key)?.resume(Unit)
                    else -> pending.remove(key)?.resumeWithException(BandError.Rejected(r.result))
                }
            }
            WhoopPacket.Kind.REALTIME_HR -> HeartRateDecoder.realtime(p)?.let { lastType40 = System.currentTimeMillis(); live(it) }
            WhoopPacket.Kind.HISTORY -> {
                // History arriving after the band was locked means a WHOOP token was written (membership activated): stop before any ack.
                if (Prefs.sp.getBoolean("band.wasLocked", false)) {
                    Prefs.sp.edit().putBoolean("band.wasLocked", false).apply()
                    protectWhoopHistory(tr("the band unlocked after being locked"))
                }
                detector.sawHistoryData()
                UnlockWindow.sawUnlocked()
                lock = LockDetector.State.Unlocked
                offload.handle(p)
            }
            WhoopPacket.Kind.EVENT -> BatteryEvent.from(p)?.let { battery = it.percent; charging = it.charging }
            WhoopPacket.Kind.CONSOLE -> ConsoleDecoder.text(p)?.let { detector.console(it) }
            else -> {}
        }

        if (p.kind != WhoopPacket.Kind.HISTORY && HistoryMeta.from(p) != null) {
            when (val event = offload.handle(p)) {
                is HistoryOffload.Event.Persist -> {
                    // Benchmark: these are the Whoop app's history frames. Keep a copy, never ack.
                    if (benchmark) { BandStore.save(event.chunk.records); BandStore.flushRaw(); onNewData?.invoke(); return }
                    // Save first; the ack lets the band delete these records.
                    if (!BandStore.save(event.chunk.records)) {
                        sync = SyncStatus.Failed("Couldn't save to the iPhone. The band keeps the data until next time.")
                        return
                    }
                    BandStore.flushRaw()
                    offload.saved(event.chunk.token)?.let { fire(it) }
                    sync = SyncStatus.Syncing(offload.totalRecords)
                    onNewData?.invoke()
                }
                is HistoryOffload.Event.Finished -> finishSync(event.totalRecords)
                null -> {}
            }
        }
    }

    private fun live(beat: HeartBeat) {
        val t = Date(beat.timeUnix.toDouble())
        liveBPM = beat.bpm
        liveAt = t
        if (beat.bpm in 25..230) liveBuffer += BandRecord(t, beat.bpm, beat.rrMs)
    }

    // MARK: GATT queue

    private sealed interface Op {
        class Read(val ch: BluetoothGattCharacteristic) : Op
        class Notify(val ch: BluetoothGattCharacteristic) : Op
        class Write(val ch: BluetoothGattCharacteristic, val bytes: ByteArray) : Op
    }

    private val queue = ArrayDeque<Op>()
    private var busy = false
    private val opTimeout = Runnable { busy = false; next() }

    private fun enqueue(op: Op) { queue.addLast(op); if (!busy) next() }
    private fun done() { main.removeCallbacks(opTimeout); busy = false; next() }

    private fun next() {
        val g = gatt ?: return
        val op = queue.removeFirstOrNull() ?: return
        busy = true
        main.postDelayed(opTimeout, 4_000)
        val ok = when (op) {
            is Op.Read -> g.readCharacteristic(op.ch)
            is Op.Notify -> {
                g.setCharacteristicNotification(op.ch, true)
                val d = op.ch.getDescriptor(WhoopUuid.cccd)
                if (d == null) false else {
                    val v = if (op.ch.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0)
                        BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE else BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                    g.writeDescriptor(d, v) == BluetoothGatt.GATT_SUCCESS
                }
            }
            is Op.Write -> g.writeCharacteristic(op.ch, op.bytes, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothGatt.GATT_SUCCESS
        }
        if (!ok) done()
    }

    private fun setUp(g: BluetoothGatt) {
        for (s in g.services) for (ch in s.characteristics) chars[ch.uuid] = ch
        // Device Information first: it tells the firmware and MG vs 5.0.
        for (u in listOf(WhoopUuid.model, WhoopUuid.serial, WhoopUuid.firmware, WhoopUuid.hardware)) chars[u]?.let { enqueue(Op.Read(it)) }
        chars[WhoopUuid.batteryLevel]?.let { ch ->
            enqueue(Op.Read(ch))
            if (ch.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) enqueue(Op.Notify(ch))
        }
        for (u in listOf(WhoopUuid.responses, WhoopUuid.events, WhoopUuid.data, WhoopUuid.diagnostics, WhoopUuid.hrMeasurement)) chars[u]?.let { enqueue(Op.Notify(it)) }
        if (chars[WhoopUuid.command] != null) { main.removeCallbacks(helloFallback); main.postDelayed(helloFallback, 2_000) }
    }

    private fun didRead(u: UUID, value: ByteArray) {
        fun text() = String(value, Charsets.UTF_8).trim { it.isWhitespace() || it.isISOControl() }
        when (u) {
            WhoopUuid.firmware -> {
                val fw = text()
                firmware = fw
                if (!isFake) {
                    val last = Prefs.sp.getString("band.lastFirmware", null)
                    if (last != null && last != fw) protectWhoopHistory(tr("the band's firmware changed (%@ to %@)", last, fw))
                    Prefs.sp.edit().putString("band.lastFirmware", fw).apply()
                }
                sendHelloIfReady()
            }
            WhoopUuid.model -> { model = text(); variantDetector.modelNumber(model); updateVariant() }
            // Only the last four characters are kept, for matching the sensor; the prefix only votes MG or 5.0.
            WhoopUuid.serial -> { val t = text(); variantDetector.serialNumber(t); updateVariant(); serialSuffix = t.takeLast(4) }
            WhoopUuid.hardware -> { variantDetector.hardwareRevision(text()); updateVariant() }
            WhoopUuid.batteryLevel -> value.firstOrNull()?.toInt()?.and(0xFF)?.let { if (it <= 100) battery = it.toDouble() }
        }
    }

    private fun didNotify(u: UUID, value: ByteArray) {
        when (u) {
            WhoopUuid.batteryLevel -> didRead(u, value)
            WhoopUuid.hrMeasurement -> {
                if (!isFake) BandStore.logRaw(value, BandStore.Channel.STANDARD_HR)
                // Type 40 is richer; use the standard one when it's absent (locked firmware).
                if (System.currentTimeMillis() - lastType40 > 5_000) HeartRateDecoder.standard(value, System.currentTimeMillis() / 1000)?.let { live(it) }
            }
            WhoopUuid.responses, WhoopUuid.events, WhoopUuid.data -> {
                val channel = when (u) {
                    WhoopUuid.responses -> BandStore.Channel.RESPONSES
                    WhoopUuid.events -> BandStore.Channel.EVENTS
                    else -> BandStore.Channel.DATA
                }
                val a = assemblers.getOrPut(u) { FrameAssembler() }
                for (packet in a.feed(value)) handle(packet, channel)
            }
            // Diagnostics (Memfault) can carry identifiers: subscribed, never stored.
            else -> {}
        }
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            main.post {
                if (g !== gatt) return@post
                if (newState == BluetoothProfile.STATE_CONNECTED) didConnect(g)
                else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    val wasConnected = phase == Phase.Connected
                    teardown()
                    phase = Phase.Idle
                    if (!wasConnected && !userDisconnected && status != 0) problem = "Couldn't connect to the band. Keep it close and try again."
                    g.close(); gatt = null
                    // Stay connected: queue a reconnect unless the person disconnected.
                    if (!userDisconnected && isPaired) main.postDelayed({ reconnectSaved() }, 1_000)
                }
            }
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) { main.post { g.discoverServices() } }
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) { main.post { setUp(g) } }

        override fun onCharacteristicRead(g: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
            main.post { if (status == BluetoothGatt.GATT_SUCCESS) didRead(ch.uuid, value); done() }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            main.post {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    notifying += d.characteristic.uuid
                    if (d.characteristic.uuid == WhoopUuid.data && firmware != null) sendHelloIfReady()
                } else if (status == 5 || status == 15 || status == 137) {
                    problem = "The band and this phone are out of step. In Settings > Connections > Bluetooth, unpair the band. Make sure no other app is using it, then pair again here."
                }
                done()
            }
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, ch: BluetoothGattCharacteristic, status: Int) {
            main.post { if (status != BluetoothGatt.GATT_SUCCESS) problem = tr("The band refused a command: %@", "GATT $status"); done() }
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray) {
            main.post { didNotify(ch.uuid, value) }
        }
    }

    companion object {
        const val KEY_PERIPHERAL = "band.peripheralID"
        const val KEY_LAST_SYNC = "band.lastSync"
        private const val RESULT_SUCCESS = 1
        private const val RESULT_PENDING = 2
    }
}

/** The one band connection the app uses. */
object BandHub {
    val ble by lazy { WhoopBle() }
}
