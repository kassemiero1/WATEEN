import Foundation
import WateenCore

/// Placeholder for the real Whoop 5.0 Bluetooth transport.
///
/// Not implemented yet, on purpose. The protocol (service UUIDs, packet framing,
/// commands, history download) is being researched separately and must be
/// verified against the actual band, which arrives on 6 December. When it is
/// written it will:
///   1. scan with CoreBluetooth for the strap's advertised service,
///   2. connect and subscribe to the data characteristics,
///   3. decode frames into `BandSample` values,
///   4. request offline history with `requestHistory(since:)`,
///   5. log raw frames to a file so algorithms can be replayed and tested offline.
///
/// Until then the app uses no Bluetooth at all, and `MockBand` (in WateenCore)
/// is available for building screens.
final class WhoopBLETransport: BandTransport, @unchecked Sendable {
    let states: AsyncStream<BandConnectionState>
    let samples: AsyncStream<BandSample>
    private let stateContinuation: AsyncStream<BandConnectionState>.Continuation

    init() {
        let s = AsyncStream<BandConnectionState>.makeStream()
        states = s.stream
        stateContinuation = s.continuation
        samples = AsyncStream { $0.finish() }
        stateContinuation.yield(.unpaired)
    }

    func startScanning() {
        stateContinuation.yield(.disconnected(reason: "Bluetooth layer not implemented yet"))
    }
    func connect() {}
    func disconnect() {}
    func requestHistory(since: Date) {}

    /// Alarm and haptic commands. The frames are already built and unit-tested
    /// (`command.frame(sequence:)`); once the connection exists this writes
    /// them to the command characteristic fd4b0002 with response and waits for
    /// the type-36 reply (detail 5 = haptics ran, detail 1 = alarm accepted).
    func send(_ command: BandCommand) async throws {
        throw BandError.notConnected
    }
}

/// The one band connection the app uses.
enum BandHub {
    static let shared: BandTransport = WhoopBLETransport()
}
