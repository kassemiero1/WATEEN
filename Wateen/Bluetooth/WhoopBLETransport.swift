import CoreBluetooth
import Foundation
import WateenCore

// MARK: - Whoop 5.0 over CoreBluetooth
//
// Follows research/whoop5-ble-protocol.md (sections 2-11):
//   scan for service fd4b0001, connect, read Device Information first (it
//   tells the firmware), subscribe to 0003/0004/0005/0007 and the standard
//   Heart Rate Measurement 0x2A37, write CLIENT_HELLO once per connection,
//   ask for battery and history. History chunks are written to disk and only
//   then acknowledged. Every received frame goes to the raw log (minus hello
//   replies and console text, which carry the serial and the session token).
// Wateen never forges, replays or extracts the WHOOP token. On firmware that
// withholds data it falls back to the standard live heart rate.
// Everything runs on the main queue.
//
// Whoop MG: same service, hello, framing and history as the 5.0, so it pairs
// and syncs through the same path. Which one it is comes from Device
// Information and the hello (BandVariant.swift). MG-only ECG (R16/R17) is in
// ECG.swift; it is only started when the band is known to be an MG.
// None of the MG parts are verified on hardware (Mazen owns a 5.0).

enum WhoopUUID {
    static func whoop(_ n: Int) -> CBUUID { CBUUID(string: String(format: "FD4B%04X-CCE1-4033-93CE-002D5875F58A", n)) }
    static let service = whoop(1)
    static let command = whoop(2), responses = whoop(3), events = whoop(4), data = whoop(5), diagnostics = whoop(7)
    static let deviceInfo = CBUUID(string: "180A")
    static let heartRate = CBUUID(string: "180D"), hrMeasurement = CBUUID(string: "2A37")
    static let battery = CBUUID(string: "180F"), batteryLevel = CBUUID(string: "2A19")
    static let model = CBUUID(string: "2A24"), serial = CBUUID(string: "2A25")
    static let firmware = CBUUID(string: "2A26"), hardware = CBUUID(string: "2A27")
}

final class WhoopBLETransport: NSObject, ObservableObject, BandTransport, @unchecked Sendable {
    enum Phase: Equatable {
        case unavailable(String)
        case idle
        case scanning
        case connecting
        case connected
    }

    enum SyncStatus: Equatable {
        case idle
        case syncing(records: Int)
        case done(records: Int, at: Date)
        case failed(String)
    }

    struct Found: Identifiable, Equatable {
        let id: UUID
        let name: String
        let rssi: Int
    }

    // Published state for the UI.
    @Published private(set) var phase: Phase = .idle
    @Published private(set) var found: [Found] = []
    @Published private(set) var firmware: String?
    @Published private(set) var model: String?
    @Published private(set) var serialSuffix: String?
    @Published private(set) var battery: Double?
    @Published private(set) var charging = false
    @Published private(set) var liveBPM: Int?
    @Published private(set) var liveAt: Date?
    @Published private(set) var lock: LockDetector.State = .unknown
    @Published private(set) var sync: SyncStatus = .idle
    @Published private(set) var problem: String?
    @Published private(set) var lastSync: Date? = UserDefaults.standard.object(forKey: Keys.lastSync) as? Date
    @Published private(set) var savedID: UUID? = UserDefaults.standard.string(forKey: Keys.peripheral).flatMap(UUID.init)
    /// Whoop 5.0 or MG. Remembered, so it shows before Device Information answers.
    @Published private(set) var variant: BandVariant =
        UserDefaults.standard.string(forKey: "band.variant").flatMap(BandVariant.init) ?? .unknown
    /// MG ECG: what the current or last reading did, and its filtered waveform
    /// (raw, uncalibrated amplitude, newest last).
    @Published private(set) var ecgOutcome: ECGSessionOutcome?
    @Published private(set) var ecgWave: [Int32] = []
    var ecgRunning: Bool { ecgOpen }

    var isPaired: Bool { savedID != nil }

    /// Benchmark mode (the Whoop membership month): Wateen only listens. It
    /// writes nothing to the band (no hello, no history request, no ack, no
    /// alarms), so the Whoop app keeps every night to score. Live heart rate
    /// comes from the standard 0x2A37 stream next to the Whoop app.
    @Published var benchmark: Bool = WhoopBLETransport.benchmarkDefault {
        didSet {
            UserDefaults.standard.set(benchmark, forKey: Keys.benchmark)
            if !benchmark && phase == .connected { sendHelloIfReady() }
        }
    }

    /// When unsure, Wateen never acks: on unless the person turned it off.
    private static var benchmarkDefault: Bool {
        (UserDefaults.standard.object(forKey: "band.benchmark") as? Bool) ?? true
    }

    /// The Mac test band (Tools/FakeBand). Nothing it sends is saved, and it
    /// leaves no trace in the real band's state (saved band, firmware, lock).
    var isFake: Bool {
        (firmware?.hasPrefix("FAKE") ?? false) || (peripheral?.name?.localizedCaseInsensitiveContains("fake") ?? false)
    }

    /// Signs that the Whoop membership just started: switch to listening.
    private func protectWhoopHistory(_ why: String) {
        guard !benchmark else { return }
        benchmark = true
        sync = .failed(tr("Switched to benchmark mode: %@. Wateen won't touch history so the Whoop app keeps every night.", tr(why)))
    }

    // BandTransport streams.
    let states: AsyncStream<BandConnectionState>
    let samples: AsyncStream<BandSample>
    private let stateOut: AsyncStream<BandConnectionState>.Continuation
    private let sampleOut: AsyncStream<BandSample>.Continuation

    private enum Keys {
        static let peripheral = "band.peripheralID"
        static let lastSync = "band.lastSync"
        static let restore = "com.wateen.band.central"
        static let benchmark = "band.benchmark"
        static let variant = "band.variant"
        /// An ECG start went out and no stop has been confirmed yet.
        static let ecgOpen = "band.ecgOpen"
    }

    private var central: CBCentralManager?
    private var peripheral: CBPeripheral?
    private var discovered: [UUID: CBPeripheral] = [:]
    private var chars: [CBUUID: CBCharacteristic] = [:]
    private var assemblers: [CBUUID: FrameAssembler] = [:]
    private var wantScan = false
    private var userDisconnected = false
    private var helloSent = false
    private var sequence: UInt8 = 1
    private var offload = HistoryOffload()
    private var detector = LockDetector()
    private var lastType40: Date?
    private var liveBuffer: [BandRecord] = []
    private var timer: Timer?
    private var helloFallback: DispatchWorkItem?
    private var variantDetector = BandVariantDetector()
    private var ecgOpen = UserDefaults.standard.bool(forKey: "band.ecgOpen") {
        didSet { UserDefaults.standard.set(ecgOpen, forKey: Keys.ecgOpen) }
    }
    private var ecgRecords = 0

    private struct PendingKey: Hashable { let command: UInt8; let sequence: UInt8 }
    private var pending: [PendingKey: CheckedContinuation<Void, Error>] = [:]

    /// Called with the new records after each saved chunk and when a sync ends.
    var onNewData: (() -> Void)?

    override init() {
        let s = AsyncStream<BandConnectionState>.makeStream()
        states = s.stream; stateOut = s.continuation
        let m = AsyncStream<BandSample>.makeStream()
        samples = m.stream; sampleOut = m.continuation
        super.init()
        stateOut.yield(savedID == nil ? .unpaired : .disconnected(reason: nil))
    }

    /// Creating the central asks for Bluetooth permission, so it waits until
    /// the person pairs, or the app starts with a band already paired.
    private func ensureCentral() {
        guard central == nil else { return }
        central = CBCentralManager(delegate: self, queue: .main, options: [
            CBCentralManagerOptionRestoreIdentifierKey: Keys.restore,
            CBCentralManagerOptionShowPowerAlertKey: true,
        ])
    }

    /// App launch: reconnect to the saved band, if any.
    func resume() {
        guard isPaired else { return }
        userDisconnected = false
        ensureCentral()
        if central?.state == .poweredOn { reconnectSaved() }
    }

    // MARK: BandTransport

    func startScanning() {
        DispatchQueue.main.async { [self] in
            wantScan = true
            found = []
            ensureCentral()
            if central?.state == .poweredOn { beginScan() }
        }
    }

    func stopScanning() {
        DispatchQueue.main.async { [self] in
            wantScan = false
            central?.stopScan()
            if phase == .scanning { phase = .idle }
        }
    }

    /// Connects to the strongest band found, or the saved one.
    func connect() {
        DispatchQueue.main.async { [self] in
            if let best = found.max(by: { $0.rssi < $1.rssi }) { connect(id: best.id) } else { reconnectSaved() }
        }
    }

    func connect(id: UUID) {
        DispatchQueue.main.async { [self] in
            guard let central, let p = discovered[id] ?? central.retrievePeripherals(withIdentifiers: [id]).first else { return }
            wantScan = false
            central.stopScan()
            userDisconnected = false
            peripheral = p
            savedID = id
            // The Mac test band is remembered for this session only.
            if !(p.name?.localizedCaseInsensitiveContains("fake") ?? false) {
                UserDefaults.standard.set(id.uuidString, forKey: Keys.peripheral)
            }
            p.delegate = self
            phase = .connecting
            stateOut.yield(.connecting)
            central.connect(p, options: nil)
        }
    }

    func disconnect() {
        DispatchQueue.main.async { [self] in
            userDisconnected = true
            if let p = peripheral { central?.cancelPeripheralConnection(p) }
        }
    }

    /// Disconnects and forgets the band (data on the iPhone is kept).
    func forget() {
        DispatchQueue.main.async { [self] in
            userDisconnected = true
            if let p = peripheral { central?.cancelPeripheralConnection(p) }
            peripheral = nil
            savedID = nil
            UserDefaults.standard.removeObject(forKey: Keys.peripheral)
            firmware = nil; model = nil; serialSuffix = nil; battery = nil; liveBPM = nil
            lock = .unknown; problem = nil
            variant = .unknown; UserDefaults.standard.removeObject(forKey: Keys.variant)
            ecgOpen = false; ecgOutcome = nil; ecgWave = []
            phase = .idle
            stateOut.yield(.unpaired)
        }
    }

    func requestHistory(since: Date) { syncNow() }

    func syncNow() {
        DispatchQueue.main.async { [self] in
            guard !benchmark, phase == .connected, helloSent else { return }
            offload = HistoryOffload()
            detector.historyRequested(at: .now)
            sync = .syncing(records: 0)
            fire(.startHistory)
        }
    }

    func send(_ command: BandCommand) async throws {
        try await withCheckedThrowingContinuation { (c: CheckedContinuation<Void, Error>) in
            DispatchQueue.main.async { [self] in
                if benchmark { c.resume(throwing: BandError.listenOnly); return }
                guard let p = peripheral, p.state == .connected, let ch = chars[WhoopUUID.command], helloSent else {
                    c.resume(throwing: BandError.notConnected); return
                }
                let seq = nextSequence()
                let key = PendingKey(command: command.number, sequence: seq)
                pending[key] = c
                p.writeValue(Data(command.frame(sequence: seq)), for: ch, type: .withResponse)
                DispatchQueue.main.asyncAfter(deadline: .now() + 8) { [self] in
                    pending.removeValue(forKey: key)?.resume(throwing: BandError.timeout)
                }
            }
        }
    }

    // MARK: Internals

    private func nextSequence() -> UInt8 {
        sequence = sequence == 255 ? 2 : sequence + 1
        return sequence
    }

    /// Writes a command without waiting for its reply.
    private func fire(_ command: BandCommand, sequence fixed: UInt8? = nil) {
        guard !benchmark, let p = peripheral, let ch = chars[WhoopUUID.command] else { return }
        let seq = fixed ?? nextSequence()
        p.writeValue(Data(command.frame(sequence: seq)), for: ch, type: .withResponse)
    }

    private func beginScan() {
        guard let central else { return }
        phase = .scanning
        stateOut.yield(.scanning)
        // Bands already connected to iOS don't advertise; list those too.
        for p in central.retrieveConnectedPeripherals(withServices: [WhoopUUID.service]) {
            discovered[p.identifier] = p
            if !found.contains(where: { $0.id == p.identifier }) {
                found.append(Found(id: p.identifier, name: p.name ?? "Whoop", rssi: -40))
            }
        }
        central.scanForPeripherals(withServices: [WhoopUUID.service], options: [CBCentralManagerScanOptionAllowDuplicatesKey: false])
    }

    private func reconnectSaved() {
        guard let central, let id = savedID, !userDisconnected else { return }
        let p = peripheral ?? central.retrievePeripherals(withIdentifiers: [id]).first
        guard let p else { return }
        peripheral = p
        p.delegate = self
        if p.state == .connected {
            didConnect(p)
        } else if p.state != .connecting {
            phase = .connecting
            // A pending connect has no timeout; iOS completes it when the band is in range.
            central.connect(p, options: nil)
        }
    }

    private func didConnect(_ p: CBPeripheral) {
        phase = .connected
        problem = nil
        chars = [:]
        assemblers = [:]
        helloSent = false
        sequence = 1
        detector = LockDetector()
        lock = .unknown
        variantDetector = BandVariantDetector()
        stateOut.yield(.connected(BandInfo(name: p.name ?? variant.displayName, firmware: firmware, batteryPercent: battery.map { Int($0) })))
        p.discoverServices([WhoopUUID.service, WhoopUUID.deviceInfo, WhoopUUID.heartRate, WhoopUUID.battery])
        startTimer()
    }

    private func startTimer() {
        timer?.invalidate()
        timer = Timer.scheduledTimer(withTimeInterval: 5, repeats: true) { [weak self] _ in self?.tick() }
    }

    private func tick() {
        let now = Date()
        let fw = firmware.flatMap(FirmwareVersion.init)
        let state = detector.evaluate(now: now, firmware: fw)
        if state != lock {
            lock = state
            if case .locked = state, !isFake { UserDefaults.standard.set(true, forKey: "band.wasLocked") }
        }
        if case .locked = state, case .syncing = sync {
            sync = .failed("The band didn't send history. Live heart rate still works.")
        }
        if case .syncing(let n) = sync, offload.isIdle(now: now) {
            finishSync(records: n)
        }
        flushLive()
    }

    private func flushLive() {
        if isFake { liveBuffer.removeAll(); return }
        guard !liveBuffer.isEmpty else { return }
        if BandStore.shared.save(liveBuffer) { liveBuffer.removeAll() }
        BandStore.shared.flushRaw()
    }

    /// The hello goes out once per connection, after the firmware is known
    /// (or after 2 s if Device Information doesn't answer).
    private func sendHelloIfReady() {
        guard !benchmark, !helloSent, chars[WhoopUUID.command] != nil,
              chars[WhoopUUID.data]?.isNotifying ?? false else { return }
        helloSent = true
        helloFallback?.cancel()
        fire(.hello, sequence: 1)
        DispatchQueue.main.asyncAfter(deadline: .now() + 1) { [self] in
            fire(.battery)
            // A reading left open by a disconnect or a crash: stop it first.
            if ecgOpen { Task { await self.stopECG() } }
            DispatchQueue.main.asyncAfter(deadline: .now() + 1) { [self] in syncNow() }
        }
    }

    private func finishSync(records: Int) {
        BandStore.shared.flushRaw()
        lastSync = .now
        UserDefaults.standard.set(lastSync, forKey: Keys.lastSync)
        sync = .done(records: records, at: .now)
        onNewData?()
        // The band clears an alarm once it fires, and alarms set before pairing
        // never reached it: re-arm after every sync.
        if UserDefaults.standard.bool(forKey: SettingsKey.alarmOn) {
            Task { @MainActor in _ = await BandAlarmSync.apply() }
        }
    }

    // MARK: Whoop MG

    /// Takes what the signals agree on. An unclear answer keeps the last one.
    private func updateVariant() {
        guard !isFake else { return }
        let v = variantDetector.variant
        guard v != .unknown, v != variant else { return }
        variant = v
        UserDefaults.standard.set(v.rawValue, forKey: Keys.variant)
    }

    private func liveECG(_ e: ECGRecord) {
        guard ecgOpen else { return }
        ecgRecords += 1
        ecgOutcome = .receiving(records: ecgRecords)
        if e.kind == .filtered {
            ecgWave.append(contentsOf: e.samples)
            if ecgWave.count > 2_000 { ecgWave.removeFirst(ecgWave.count - 2_000) }
        }
    }

    /// One MG ECG reading: wrist, then outputs (live filtered, raw saved to
    /// history), then start. Success here means the band accepted it; samples
    /// show up in `ecgWave` only if it really runs. Call `stopECG` to end.
    @discardableResult
    func startECG(wrist: ECGWrist) async -> ECGSessionOutcome {
        let ready: ECGSessionOutcome? = await MainActor.run { () -> ECGSessionOutcome? in
            guard variant.hasECG else { return .notMG }
            if ecgOpen { return ecgOutcome ?? .acknowledgedNoData }   // one session at a time
            ecgOpen = true; ecgRecords = 0; ecgWave = []; ecgOutcome = nil
            return nil
        }
        if let ready { return ready }
        let plan = ECGSessionPlan.start(wrist: wrist)
        for (i, command) in plan.enumerated() {
            do { try await send(command) } catch {
                var refused = false
                if let e = error as? BandError, case .rejected = e { refused = true }
                let outcome: ECGSessionOutcome = !refused ? .notReady : i == 0 ? .wristRefused : .startRefused
                // Undo the gates that did go on. If the band may not have
                // heard us, the stop is retried after the next hello.
                if i > 0 { await stopECG() } else { await MainActor.run { ecgOpen = false } }
                await MainActor.run { ecgOutcome = outcome }
                return outcome
            }
        }
        return await MainActor.run { () -> ECGSessionOutcome in
            if ecgOutcome == nil { ecgOutcome = .acknowledgedNoData }
            return ecgOutcome!
        }
    }

    /// Stops generation and turns the outputs off. Safe to call twice.
    func stopECG() async {
        // A refusal still means the band heard it; only an unheard stop
        // (not connected, timeout) is retried after the next hello.
        var unheard = false
        for c in ECGSessionPlan.stop() {
            do { try await send(c) } catch {
                if let e = error as? BandError, case .rejected = e { continue }
                unheard = true
            }
        }
        await MainActor.run {
            ecgOpen = unheard
            ecgOutcome = .stopped(records: ecgRecords)
        }
    }

    // MARK: Incoming frames

    private func handle(_ p: WhoopPacket, channel: BandStore.Channel) {
        let isHello = p.kind == .commandResponse && p.byte10 == BandCommand.hello.number
        if isFake {
            // Test band: show live heart rate and battery only.
            if p.kind == .realtimeHR, let beat = HeartRateDecoder.realtime(p) { lastType40 = .now; live(beat) }
            if p.kind == .event, let e = BatteryEvent(p) { battery = e.percent; charging = e.charging }
            return
        }
        if !isHello && p.kind != .console { BandStore.shared.logRaw(p.raw, channel: channel) }

        switch p.kind {
        case .commandResponse:
            guard let r = CommandResponse(p) else { return }
            if isHello, r.result == .success {
                let info = HelloInfo(body: r.body)
                variantDetector.helloInfo(info)
                updateVariant()
                if let b = info.batteryPercent, b > 0, b <= 100 { battery = b }
                if firmware == nil { firmware = info.firmware }
            }
            if r.command == BandCommand.battery.number, r.result == .success, r.body.count >= 2 {
                let tenths = Double(r.body.u16le(at: 0)) / 10
                if tenths > 0 && tenths <= 100 { battery = tenths }
            }
            let key = PendingKey(command: r.command, sequence: r.originSeq)
            switch r.result {
            case .pending: break
            case .success: pending.removeValue(forKey: key)?.resume()
            default: pending.removeValue(forKey: key)?.resume(throwing: BandError.rejected(detail: r.resultByte))
            }
        case .realtimeHR:
            if let beat = HeartRateDecoder.realtime(p) { lastType40 = .now; live(beat) }
        case .realtimeRaw:
            // Type 43 with layout 16/17 is MG ECG (already in the raw log).
            if let ecg = ECGRecord(p) { liveECG(ecg) }
        case .history:
            // History arriving after the band was locked means a WHOOP token
            // was written (membership activated): stop before any ack.
            if UserDefaults.standard.bool(forKey: "band.wasLocked") {
                UserDefaults.standard.set(false, forKey: "band.wasLocked")
                protectWhoopHistory(tr("the band unlocked after being locked"))
            }
            detector.sawHistoryData()
            UnlockWindow.sawUnlocked()
            lock = .unlocked
            _ = offload.handle(p)
        case .event:
            if let e = BatteryEvent(p) { battery = e.percent; charging = e.charging }
        case .console:
            if let text = ConsoleDecoder.text(p) { detector.console(text) }
        default:
            break
        }

        if p.kind != .history, HistoryMeta(p) != nil, let event = offload.handle(p) {
            switch event {
            case .persist(let chunk):
                // Benchmark: these are the Whoop app's history frames. Keep a
                // copy, never ack (the Whoop app does that itself).
                if benchmark { BandStore.shared.save(chunk.records); BandStore.shared.flushRaw(); onNewData?(); return }
                // Save first; the ack lets the band delete these records.
                guard BandStore.shared.save(chunk.records) else {
                    sync = .failed("Couldn't save to the iPhone. The band keeps the data until next time.")
                    return
                }
                BandStore.shared.flushRaw()
                if let ack = offload.saved(token: chunk.token) { fire(ack) }
                sync = .syncing(records: offload.totalRecords)
                onNewData?()
            case .finished(let total):
                finishSync(records: total)
            }
        }
    }

    private func live(_ beat: HeartBeat) {
        liveBPM = beat.bpm
        liveAt = beat.time
        sampleOut.yield(.heartRate(bpm: beat.bpm, at: beat.time))
        if !beat.rr.isEmpty { sampleOut.yield(.rrIntervals(milliseconds: beat.rr, at: beat.time)) }
        if (25...230).contains(beat.bpm) {
            liveBuffer.append(BandRecord(time: beat.time, bpm: beat.bpm, rr: beat.rr))
        }
    }

    private static func string(_ c: CBCharacteristic) -> String? {
        c.value.flatMap { String(data: $0, encoding: .utf8) }?.trimmingCharacters(in: .controlCharacters.union(.whitespaces))
    }
}

private extension Array where Element == UInt8 {
    func u16le(at i: Int) -> UInt16 { i + 1 < count ? UInt16(self[i]) | UInt16(self[i + 1]) << 8 : 0 }
}

// MARK: - CBCentralManagerDelegate

extension WhoopBLETransport: CBCentralManagerDelegate {
    func centralManagerDidUpdateState(_ c: CBCentralManager) {
        switch c.state {
        case .poweredOn:
            if phase != .connecting && phase != .connected { phase = .idle }
            if wantScan { beginScan() } else { reconnectSaved() }
        case .unauthorized:
            phase = .unavailable(tr("Bluetooth is off for Wateen. Turn it on in Settings > Wateen."))
        case .poweredOff:
            phase = .unavailable("Bluetooth is off. Turn it on in Control Center.")
        case .unsupported:
            phase = .unavailable("This iPhone doesn't support Bluetooth LE.")
        default:
            break
        }
    }

    func centralManager(_ c: CBCentralManager, willRestoreState dict: [String: Any]) {
        if let ps = dict[CBCentralManagerRestoredStatePeripheralsKey] as? [CBPeripheral],
           let p = ps.first(where: { $0.identifier == savedID }) ?? ps.first {
            peripheral = p
            p.delegate = self
        }
    }

    func centralManager(_ c: CBCentralManager, didDiscover p: CBPeripheral, advertisementData: [String: Any], rssi: NSNumber) {
        discovered[p.identifier] = p
        let name = (advertisementData[CBAdvertisementDataLocalNameKey] as? String) ?? p.name ?? "Whoop"
        let item = Found(id: p.identifier, name: name, rssi: rssi.intValue)
        if let i = found.firstIndex(where: { $0.id == p.identifier }) { found[i] = item } else { found.append(item) }
    }

    func centralManager(_ c: CBCentralManager, didConnect p: CBPeripheral) {
        didConnect(p)
    }

    func centralManager(_ c: CBCentralManager, didFailToConnect p: CBPeripheral, error: Error?) {
        phase = .idle
        problem = "Couldn't connect to the band. Keep it close and try again."
        stateOut.yield(.disconnected(reason: error?.localizedDescription))
    }

    func centralManager(_ c: CBCentralManager, didDisconnectPeripheral p: CBPeripheral, error: Error?) {
        timer?.invalidate()
        flushLive()
        for (_, cont) in pending { cont.resume(throwing: BandError.notConnected) }
        pending.removeAll()
        if case .syncing = sync { sync = .failed("The band disconnected. Sync resumes next time.") }
        helloSent = false
        liveBPM = nil
        // An ECG session isn't resumed on reconnect (the doc says never resend
        // start); ecgOpen stays set so the next hello sends the stop.
        if ecgOpen, case .receiving(let n)? = ecgOutcome { ecgOutcome = .stopped(records: n) }
        phase = .idle
        stateOut.yield(.disconnected(reason: error?.localizedDescription))
        // Stay connected: queue a reconnect unless the person disconnected.
        if !userDisconnected, savedID == p.identifier {
            phase = .connecting
            c.connect(p, options: nil)
        }
    }
}

// MARK: - CBPeripheralDelegate

extension WhoopBLETransport: CBPeripheralDelegate {
    func peripheral(_ p: CBPeripheral, didDiscoverServices error: Error?) {
        for s in p.services ?? [] { p.discoverCharacteristics(nil, for: s) }
    }

    func peripheral(_ p: CBPeripheral, didDiscoverCharacteristicsFor s: CBService, error: Error?) {
        for ch in s.characteristics ?? [] {
            chars[ch.uuid] = ch
            switch ch.uuid {
            case WhoopUUID.model, WhoopUUID.serial, WhoopUUID.firmware, WhoopUUID.hardware:
                p.readValue(for: ch)
            case WhoopUUID.responses, WhoopUUID.events, WhoopUUID.data, WhoopUUID.diagnostics, WhoopUUID.hrMeasurement:
                p.setNotifyValue(true, for: ch)
            case WhoopUUID.batteryLevel:
                p.readValue(for: ch)
                if ch.properties.contains(.notify) { p.setNotifyValue(true, for: ch) }
            default:
                break
            }
        }
        if s.uuid == WhoopUUID.service {
            helloFallback?.cancel()
            let work = DispatchWorkItem { [weak self] in self?.sendHelloIfReady() }
            helloFallback = work
            DispatchQueue.main.asyncAfter(deadline: .now() + 2, execute: work)
        }
    }

    func peripheral(_ p: CBPeripheral, didUpdateNotificationStateFor ch: CBCharacteristic, error: Error?) {
        if let error = error as NSError?, error.domain == CBATTErrorDomain,
           error.code == CBATTError.Code.insufficientAuthentication.rawValue || error.code == CBATTError.Code.insufficientEncryption.rawValue {
            problem = tr("The band and this iPhone are out of step. In Settings > Bluetooth, tap ⓘ next to the band and choose Forget This Device. Make sure no other app is using the band, then pair again here.")
            return
        }
        if ch.uuid == WhoopUUID.data && firmware != nil { sendHelloIfReady() }
    }

    func peripheral(_ p: CBPeripheral, didUpdateValueFor ch: CBCharacteristic, error: Error?) {
        guard error == nil, let value = ch.value else { return }
        let bytes = [UInt8](value)
        switch ch.uuid {
        case WhoopUUID.firmware:
            firmware = Self.string(ch)
            if let fw = firmware, !isFake {
                let last = UserDefaults.standard.string(forKey: "band.lastFirmware")
                if let last, last != fw { protectWhoopHistory(tr("the band's firmware changed (%@ to %@)", last, fw)) }
                UserDefaults.standard.set(fw, forKey: "band.lastFirmware")
            }
            sendHelloIfReady()
        case WhoopUUID.model:
            model = Self.string(ch)
            variantDetector.modelNumber(model)
            updateVariant()
        case WhoopUUID.serial:
            // Only the last four characters are kept, for matching the sensor.
            // The prefix (5AM MG, 5AG 5.0) is read here and not stored.
            let full = Self.string(ch)
            serialSuffix = full.map { String($0.suffix(4)) }
            variantDetector.serialNumber(full)
            updateVariant()
        case WhoopUUID.hardware:
            variantDetector.hardwareRevision(Self.string(ch))
            updateVariant()
        case WhoopUUID.batteryLevel:
            if let b = bytes.first, b <= 100 { battery = Double(b) }
        case WhoopUUID.hrMeasurement:
            if !isFake { BandStore.shared.logRaw(bytes, channel: .standardHR) }
            // Type 40 is richer; use the standard one when it's absent (locked firmware).
            if lastType40.map({ Date().timeIntervalSince($0) > 5 }) ?? true,
               let beat = HeartRateDecoder.standard(bytes, at: .now) { live(beat) }
        case WhoopUUID.responses, WhoopUUID.events, WhoopUUID.data, WhoopUUID.diagnostics:
            let channel: BandStore.Channel = ch.uuid == WhoopUUID.responses ? .responses
                : ch.uuid == WhoopUUID.events ? .events : ch.uuid == WhoopUUID.data ? .data : .diagnostics
            // Diagnostics (Memfault) can carry identifiers: subscribed, never stored.
            if channel == .diagnostics { return }
            var a = assemblers[ch.uuid] ?? FrameAssembler()
            let packets = a.feed(bytes)
            assemblers[ch.uuid] = a
            for packet in packets { handle(packet, channel: channel) }
        default:
            break
        }
    }

    func peripheral(_ p: CBPeripheral, didWriteValueFor ch: CBCharacteristic, error: Error?) {
        if let error { problem = tr("The band refused a command: %@", error.localizedDescription) }
    }
}

/// The one band connection the app uses.
enum BandHub {
    static let ble = WhoopBLETransport()
    static var shared: BandTransport { ble }
}
