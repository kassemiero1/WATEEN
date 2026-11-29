package com.wateen.android.ble

import android.annotation.SuppressLint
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
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import com.wateen.core.band.BandCommand
import com.wateen.core.band.BandVariant
import com.wateen.core.band.BandVariantDetector
import com.wateen.core.band.BatteryEvent
import com.wateen.core.band.CommandResponse
import com.wateen.core.band.ConsoleDecoder
import com.wateen.core.band.FrameAssembler
import com.wateen.core.band.HeartRateDecoder
import com.wateen.core.band.HelloInfo
import com.wateen.core.band.HistoryMeta
import com.wateen.core.band.WhoopPacket
import com.wateen.core.band.hex
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

// MARK: Band test over Android Bluetooth (guest safe mode)
//
// Follows research/whoop5-ble-protocol.md, like the iOS WhoopBLETransport:
// find the fd4b0001 service, read Device Information first (it tells the
// firmware and the band type), subscribe to the Whoop channels and the
// standard Heart Rate Measurement 0x2A37.
//
// Guest safe mode, for a band that the official Whoop app also uses:
//   0 Listen only: nothing is written to the band except turning on
//     notifications. Same as iOS benchmark mode.
//   1 Band info: also sends CLIENT_HELLO and a battery request.
//   2 History peek: also starts a history offload and reads the first chunk,
//     but NEVER sends the ack (command 23), so the band keeps every record for
//     the Whoop app. Then it disconnects.
// Wateen never forges, replays or reads out the WHOOP token. No alarms,
// haptics or settings are ever written by this screen.
// Android requires one GATT operation at a time, so everything goes through
// a small queue. All work runs on the main thread.

object WhoopUuid {
    private fun whoop(n: Int) = UUID.fromString("fd4b%04x-cce1-4033-93ce-002d5875f58a".format(n))
    val service: UUID = whoop(1)
    val command: UUID = whoop(2)
    val responses: UUID = whoop(3)
    val events: UUID = whoop(4)
    val data: UUID = whoop(5)
    val diagnostics: UUID = whoop(7)
    private fun sig(n: Int) = UUID.fromString("0000%04x-0000-1000-8000-00805f9b34fb".format(n))
    val deviceInfo = sig(0x180A)
    val model = sig(0x2A24)
    val serial = sig(0x2A25)
    val firmware = sig(0x2A26)
    val hardware = sig(0x2A27)
    val heartRate = sig(0x180D)
    val hrMeasurement = sig(0x2A37)
    val battery = sig(0x180F)
    val batteryLevel = sig(0x2A19)
    val cccd = sig(0x2902)
}

enum class Phase { IDLE, SCANNING, CONNECTING, CONNECTED, DISCONNECTED }

data class BandTestState(
    val running: Boolean = false,
    val mode: Int = 0,
    val phase: Phase = Phase.IDLE,
    val scanTimedOut: Boolean = false,
    val bandName: String? = null,
    val infoRead: Boolean = false,
    val model: String? = null,
    val firmware: String? = null,
    val hardware: String? = null,
    val serialSuffix: String? = null,
    val variant: BandVariant = BandVariant.UNKNOWN,
    val evidence: List<String> = emptyList(),
    val liveBpm: Int? = null,
    val liveSource: String? = null,
    val liveAtMillis: Long = 0,
    val battery: Double? = null,
    val charging: Boolean = false,
    val whoopFrames: Int = 0,
    val framesByType: Map<Int, Int> = emptyMap(),
    val helloSent: Boolean = false,
    val helloAnswered: Boolean = false,
    val historyAsked: Boolean = false,
    val historyFrames: Int = 0,
    val historyChunkEnded: Boolean = false,
    val historyTimedOut: Boolean = false,
    val authProblem: Boolean = false,
    val finished: Boolean = false,
)

@SuppressLint("MissingPermission")
class BandTester(context: Context) {
    private val app = context.applicationContext
    private val manager = app.getSystemService(BluetoothManager::class.java)
    private val main = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(BandTestState())
    val state: StateFlow<BandTestState> = _state.asStateFlow()

    /** Human-readable log for the test report (identifiers redacted). */
    val log = mutableListOf<String>()
    /** Raw frames as hex, for protocol checks. Hello replies are never kept (they carry the serial). */
    val raw = mutableListOf<String>()
    private var startedAt = 0L

    private var gatt: BluetoothGatt? = null
    private var detector = BandVariantDetector()
    private val assemblers = mutableMapOf<UUID, FrameAssembler>()
    private val found = mutableMapOf<String, Pair<BluetoothDevice, Int>>()
    private var lastType40 = 0L
    private var sequence = 1
    private var stopping = false

    val bluetoothOn: Boolean get() = manager?.adapter?.isEnabled == true

    // MARK: Start / stop

    fun start(mode: Int) {
        stop()
        stopping = false
        log.clear(); raw.clear()
        startedAt = System.currentTimeMillis()
        detector = BandVariantDetector()
        assemblers.clear(); found.clear()
        lastType40 = 0; sequence = 1
        _state.value = BandTestState(running = true, mode = mode, phase = Phase.SCANNING)
        note("Test started, mode $mode (${listOf("listen only", "band info", "history peek")[mode]})")
        val adapter = manager?.adapter
        if (adapter == null || !adapter.isEnabled) { note("Bluetooth is off"); finish(); return }

        // A band the phone is already connected to (the Whoop app) doesn't
        // advertise. Wateen can share that connection.
        val connected = manager.getConnectedDevices(BluetoothProfile.GATT).filter { isWhoopName(it.name) }
        if (connected.isNotEmpty()) {
            note("Band already connected to this phone (shared connection)")
            connect(connected.first())
            return
        }
        val scanner = adapter.bluetoothLeScanner
        if (scanner == null) { note("No BLE scanner"); finish(); return }
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(WhoopUuid.service)).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        scanner.startScan(listOf(filter), settings, scanCallback)
        note("Scanning for the Whoop service")
        // Pick the strongest band 3 s after the first one shows up; give up after 25 s.
        main.postDelayed(scanTimeout, 25_000)
    }

    fun stop() {
        stopping = true
        main.removeCallbacksAndMessages(null)
        runCatching { manager?.adapter?.bluetoothLeScanner?.stopScan(scanCallback) }
        gatt?.let { g -> runCatching { g.disconnect(); g.close() } }
        gatt = null
        queue.clear(); busy = false
        if (_state.value.running) {
            note("Test stopped")
            _state.update { it.copy(running = false, phase = if (it.phase == Phase.CONNECTED) Phase.DISCONNECTED else it.phase) }
        }
    }

    private fun finish() {
        stop()
        _state.update { it.copy(finished = true) }
    }

    private val scanTimeout: Runnable = Runnable {
        runCatching { manager?.adapter?.bluetoothLeScanner?.stopScan(scanCallback) }
        note("No band found in 25 s")
        _state.update { it.copy(scanTimedOut = true) }
        finish()
    }

    private val pickBest: Runnable = Runnable {
        runCatching { manager?.adapter?.bluetoothLeScanner?.stopScan(scanCallback) }
        main.removeCallbacks(scanTimeout)
        val best = found.values.maxByOrNull { it.second } ?: return@Runnable
        note("Found ${found.size} band(s), connecting to the strongest (${best.second} dBm)")
        connect(best.first)
    }

    private val scanCallback: ScanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            main.post {
                if (_state.value.phase != Phase.SCANNING) return@post
                val first = found.isEmpty()
                found[result.device.address] = result.device to result.rssi
                if (first) main.postDelayed(pickBest, 3_000)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            main.post { note("Scan failed ($errorCode)"); finish() }
        }
    }

    private fun connect(device: BluetoothDevice) {
        _state.update { it.copy(phase = Phase.CONNECTING, bandName = redactName(device.name)) }
        note("Connecting to ${redactName(device.name)}, bonded: ${device.bondState == BluetoothDevice.BOND_BONDED}")
        gatt = device.connectGatt(app, false, callback, BluetoothDevice.TRANSPORT_LE)
    }

    // MARK: GATT queue

    private sealed interface Op {
        data class Read(val ch: BluetoothGattCharacteristic) : Op
        data class Notify(val ch: BluetoothGattCharacteristic) : Op
        data class Write(val ch: BluetoothGattCharacteristic, val bytes: ByteArray, val label: String) : Op
        data class Run(val block: () -> Unit) : Op
    }

    private val queue = ArrayDeque<Op>()
    private var busy = false
    private val opTimeout: Runnable = Runnable { busy = false; next() }

    private fun enqueue(op: Op): Unit { queue.addLast(op); if (!busy) next() }

    private fun done(): Unit { main.removeCallbacks(opTimeout); busy = false; next() }

    private fun next(): Unit {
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
            is Op.Write -> {
                note("Sent ${op.label}")
                g.writeCharacteristic(op.ch, op.bytes, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothGatt.GATT_SUCCESS
            }
            is Op.Run -> { op.block(); false }
        }
        if (!ok) done()
    }

    private fun nextSequence(): Int { sequence = if (sequence == 255) 2 else sequence + 1; return sequence }

    private fun sendCommand(cmd: BandCommand, label: String, seq: Int = nextSequence()) {
        val g = gatt ?: return
        val ch = g.getService(WhoopUuid.service)?.getCharacteristic(WhoopUuid.command) ?: return
        // Guest safe mode: the history ack is never sent from the band test.
        if (cmd is BandCommand.HistoryAck) return
        enqueue(Op.Write(ch, cmd.frame(seq), label))
    }

    // MARK: Callbacks

    private val callback: BluetoothGattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            main.post {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    note("Connected (status $status)")
                    _state.update { it.copy(phase = Phase.CONNECTED) }
                    g.requestMtu(247)
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    note("Disconnected (status $status)")
                    g.close()
                    if (gatt === g) gatt = null
                    queue.clear(); busy = false
                    _state.update { it.copy(phase = Phase.DISCONNECTED) }
                    if (!stopping) finish()
                }
            }
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            main.post { note("MTU $mtu"); g.discoverServices() }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            main.post { setUp(g) }
        }

        override fun onCharacteristicRead(g: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
            main.post {
                if (status == BluetoothGatt.GATT_SUCCESS) didRead(ch.uuid, value) else gattProblem("read ${short(ch.uuid)}", status)
                done()
            }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            main.post {
                if (status != BluetoothGatt.GATT_SUCCESS) gattProblem("subscribe ${short(d.characteristic.uuid)}", status)
                done()
            }
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, ch: BluetoothGattCharacteristic, status: Int) {
            main.post {
                if (status != BluetoothGatt.GATT_SUCCESS) gattProblem("write", status)
                done()
            }
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray) {
            main.post { didNotify(ch.uuid, value) }
        }
    }

    private fun gattProblem(what: String, status: Int) {
        note("GATT error on $what: $status")
        // 5 insufficient authentication, 15 insufficient encryption: Android asks to pair.
        if (status == 5 || status == 15 || status == 137) _state.update { it.copy(authProblem = true) }
    }

    private fun setUp(g: BluetoothGatt) {
        val services = g.services.map { short(it.uuid) }
        note("Services: ${services.joinToString()}")
        val dis = g.getService(WhoopUuid.deviceInfo)
        // Device Information first: it tells the firmware and MG vs 5.0.
        for (u in listOf(WhoopUuid.model, WhoopUuid.serial, WhoopUuid.firmware, WhoopUuid.hardware)) {
            dis?.getCharacteristic(u)?.let { enqueue(Op.Read(it)) }
        }
        enqueue(Op.Run { _state.update { it.copy(infoRead = true, variant = detector.variant, evidence = detector.evidence) } })
        g.getService(WhoopUuid.battery)?.getCharacteristic(WhoopUuid.batteryLevel)?.let { ch ->
            enqueue(Op.Read(ch))
            if (ch.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) enqueue(Op.Notify(ch))
        }
        val whoop = g.getService(WhoopUuid.service)
        if (whoop == null) note("Whoop service missing")
        for (u in listOf(WhoopUuid.responses, WhoopUuid.events, WhoopUuid.data)) {
            whoop?.getCharacteristic(u)?.let { enqueue(Op.Notify(it)) }
        }
        g.getService(WhoopUuid.heartRate)?.getCharacteristic(WhoopUuid.hrMeasurement)?.let { enqueue(Op.Notify(it)) }
        enqueue(Op.Run { note("Setup done"); afterSetup() })
    }

    private fun afterSetup() {
        val mode = _state.value.mode
        if (mode < 1) return
        _state.update { it.copy(helloSent = true) }
        sendCommand(BandCommand.Hello, "hello", seq = 1)
        main.postDelayed({ sendCommand(BandCommand.Battery, "battery request") }, 1_000)
        if (mode < 2) return
        main.postDelayed({
            _state.update { it.copy(historyAsked = true) }
            sendCommand(BandCommand.StartHistory, "history start (will not confirm)")
        }, 2_500)
        main.postDelayed({
            if (_state.value.historyFrames == 0) {
                note("No history in 45 s")
                _state.update { it.copy(historyTimedOut = true) }
            }
        }, 47_500)
    }

    private fun didRead(u: UUID, value: ByteArray) {
        val s = String(value, Charsets.UTF_8).trim { it <= ' ' }
        when (u) {
            WhoopUuid.model -> { detector.modelNumber(s); _state.update { it.copy(model = s) }; note("Model: $s") }
            WhoopUuid.serial -> {
                detector.serialNumber(s)
                // Only the prefix vote and the last four characters are kept.
                _state.update { it.copy(serialSuffix = s.takeLast(4)) }
                note("Serial: prefix ${s.take(3)}, ends ${s.takeLast(4)}")
            }
            WhoopUuid.firmware -> { _state.update { it.copy(firmware = s) }; note("Firmware: $s") }
            WhoopUuid.hardware -> { detector.hardwareRevision(s); _state.update { it.copy(hardware = s) }; note("Hardware: $s") }
            WhoopUuid.batteryLevel -> value.firstOrNull()?.toInt()?.and(0xFF)?.takeIf { it <= 100 }?.let { b ->
                _state.update { it.copy(battery = b.toDouble()) }
            }
        }
    }

    private fun didNotify(u: UUID, value: ByteArray) {
        when (u) {
            WhoopUuid.hrMeasurement -> {
                if (raw.count { it.startsWith("2A37") } < 120) raw += "2A37 ${stamp()} ${value.hex()}"
                if (System.currentTimeMillis() - lastType40 > 5_000) {
                    HeartRateDecoder.standard(value, System.currentTimeMillis() / 1000)?.let { live(it.bpm, "0x2A37") }
                }
            }
            WhoopUuid.batteryLevel -> didRead(u, value)
            WhoopUuid.responses, WhoopUuid.events, WhoopUuid.data -> {
                val a = assemblers.getOrPut(u) { FrameAssembler() }
                for (p in a.feed(value)) handle(p, short(u))
            }
        }
    }

    private fun handle(p: WhoopPacket, channel: String) {
        _state.update { s ->
            s.copy(whoopFrames = s.whoopFrames + 1, framesByType = s.framesByType + (p.type to (s.framesByType[p.type] ?: 0) + 1))
        }
        val isHello = p.kind == WhoopPacket.Kind.COMMAND_RESPONSE && p.byte10 == BandCommand.Hello.number
        if (!isHello && p.kind != WhoopPacket.Kind.CONSOLE && raw.size < 400) raw += "$channel ${stamp()} ${p.raw.hex()}"

        when (p.kind) {
            WhoopPacket.Kind.COMMAND_RESPONSE -> {
                val r = CommandResponse.from(p) ?: return
                note("Reply to command ${r.command}: result ${r.result}")
                if (isHello && r.success) {
                    val info = HelloInfo(r.body)
                    detector.helloInfo(info)
                    _state.update { s ->
                        s.copy(
                            helloAnswered = true,
                            firmware = s.firmware ?: info.firmware,
                            battery = info.batteryPercent?.takeIf { it > 0 && it <= 100 } ?: s.battery,
                            variant = detector.variant, evidence = detector.evidence,
                        )
                    }
                    note("Hello: revision ${info.revision}, firmware ${info.firmware}, optical id ${info.opticalDiscriminator}")
                }
                if (r.command == BandCommand.Battery.number && r.success && r.body.size >= 2) {
                    val tenths = ((r.body[0].toInt() and 0xFF) or ((r.body[1].toInt() and 0xFF) shl 8)) / 10.0
                    if (tenths > 0 && tenths <= 100) _state.update { it.copy(battery = tenths) }
                }
            }
            WhoopPacket.Kind.REALTIME_HR -> HeartRateDecoder.realtime(p)?.let { lastType40 = System.currentTimeMillis(); live(it.bpm, "type 40") }
            WhoopPacket.Kind.HISTORY -> _state.update { it.copy(historyFrames = it.historyFrames + 1) }
            WhoopPacket.Kind.EVENT -> BatteryEvent.from(p)?.let { e -> _state.update { it.copy(battery = e.percent, charging = e.charging) } }
            WhoopPacket.Kind.CONSOLE -> ConsoleDecoder.text(p)?.takeIf { it.isNotBlank() }?.let { if (log.size < 600) note("Console: ${it.take(160)}") }
            else -> {}
        }

        when (val meta = HistoryMeta.from(p)) {
            is HistoryMeta.End -> {
                // Guest safe mode: never ack. The band keeps the chunk for the Whoop app.
                note("History chunk ended after ${_state.value.historyFrames} records. Not confirmed (guest mode).")
                _state.update { it.copy(historyChunkEnded = true) }
                if (_state.value.mode == 2) main.postDelayed({ note("Peek done, disconnecting"); finish() }, 1_500)
            }
            is HistoryMeta.Start -> note("History chunk start")
            is HistoryMeta.Complete -> note("History complete")
            else -> {}
        }
    }

    private fun live(bpm: Int, source: String) {
        if (bpm !in 25..230) return
        _state.update { it.copy(liveBpm = bpm, liveSource = source, liveAtMillis = System.currentTimeMillis()) }
    }

    // MARK: Helpers

    private fun note(s: String) {
        log += "${stamp()} $s"
    }

    private fun stamp(): String {
        val t = (System.currentTimeMillis() - startedAt) / 100
        return "+%d.%ds".format(t / 10, t % 10)
    }

    private fun short(u: UUID): String {
        val s = u.toString()
        return if (s.endsWith("-0000-1000-8000-00805f9b34fb")) s.substring(4, 8).uppercase() else s.substring(0, 8)
    }

    companion object {
        fun isWhoopName(name: String?): Boolean = name?.contains("whoop", ignoreCase = true) == true

        /** Keeps "WHOOP" and the last 4 characters of any long id in the name. */
        fun redactName(name: String?): String =
            (name ?: "Whoop").replace(Regex("[A-Za-z0-9]{6,}")) { "…" + it.value.takeLast(4) }
    }
}
