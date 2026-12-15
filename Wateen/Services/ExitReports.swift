import Foundation
import MetricKit

/// iOS's own reports on why Wateen was closed, written into the band's connection log
/// (it goes into backups), so a night lost to the app being closed can be traced.
/// Only counts and iOS's reason codes are kept: no call stacks, no band data.
///
/// 15 Dec 2026: from 14 Dec iOS relaunched Wateen in the background about once a minute
/// and the night's band data was lost while it was closed. The log could show that it
/// was closed, not why: these reports say why.
final class ExitReports: NSObject, MXMetricManagerSubscriber {
    static let shared = ExitReports()

    func start() { MXMetricManager.shared.add(self) }

    /// Daily summary: how many times iOS closed Wateen in the background, by reason.
    func didReceive(_ payloads: [MXMetricPayload]) {
        for p in payloads {
            guard let b = p.applicationExitMetrics?.backgroundExitData else { continue }
            let counts: [(String, Int)] = [
                ("processor limit", b.cumulativeCPUResourceLimitExitCount),
                ("memory limit", b.cumulativeMemoryResourceLimitExitCount),
                ("memory pressure", b.cumulativeMemoryPressureExitCount),
                ("watchdog", b.cumulativeAppWatchdogExitCount),
                ("locked file", b.cumulativeSuspendedWithLockedFileExitCount),
                ("background task overran", b.cumulativeBackgroundTaskAssertionTimeoutExitCount),
                ("bad memory access", b.cumulativeBadAccessExitCount),
                ("illegal instruction", b.cumulativeIllegalInstructionExitCount),
                ("other crash", b.cumulativeAbnormalExitCount),
                ("normal", b.cumulativeNormalAppExitCount),
            ]
            let text = counts.filter { $0.1 > 0 }.map { "\($0.0) \($0.1)" }.joined(separator: ", ")
            Self.log("iOS report \(Self.day(p.timeStampBegin))-\(Self.day(p.timeStampEnd)): background exits: \(text.isEmpty ? "none" : text)")
        }
    }

    /// Each crash, processor-limit exception and hang, as it happened.
    func didReceive(_ payloads: [MXDiagnosticPayload]) {
        for p in payloads {
            let when = Self.day(p.timeStampEnd)
            for c in p.crashDiagnostics ?? [] {
                let type = c.exceptionType.map { "exception \($0)" } ?? ""
                let signal = c.signal.map { "signal \($0)" } ?? ""
                let reason = c.terminationReason ?? ""
                Self.log("iOS report \(when): crash \([type, signal, reason].filter { !$0.isEmpty }.joined(separator: " "))")
            }
            for c in p.cpuExceptionDiagnostics ?? [] {
                Self.log("iOS report \(when): processor limit, \(Self.seconds(c.totalCPUTime)) of processor in \(Self.seconds(c.totalSampledTime))")
            }
            for h in p.hangDiagnostics ?? [] {
                Self.log("iOS report \(when): hang of \(Self.seconds(h.hangDuration))")
            }
        }
    }

    private static func log(_ line: String) {
        DispatchQueue.main.async { ConnectionLog.add(line) }
    }

    private static func seconds(_ m: Measurement<UnitDuration>) -> String {
        String(format: "%.0f s", m.converted(to: .seconds).value)
    }

    private static func day(_ d: Date) -> String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.dateFormat = "MM-dd HH:mm"
        return f.string(from: d)
    }
}
