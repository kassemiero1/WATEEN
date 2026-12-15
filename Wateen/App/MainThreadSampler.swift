#if DEBUG && arch(arm64)
import Darwin
import Foundation
import ObjectiveC

/// Test builds only: records what the main thread is doing every millisecond, for the
/// CI "profile" job (macOS's own samplers could not read the simulator app's stacks).
/// Started by the launch environment WATEEN_PROFILE_DIR; stops when the test writes
/// `stop` there, then writes `stacks.txt` (raw addresses; CI turns them into names).
enum MainThreadSampler {
    private static let maxFrames = 256

    /// Call on the main thread at launch.
    static func startIfAsked() {
        guard let dir = ProcessInfo.processInfo.environment["WATEEN_PROFILE_DIR"], !dir.isEmpty else { return }
        let thread = mach_thread_self()
        let pthread = pthread_self()
        let top = UInt(bitPattern: pthread_get_stackaddr_np(pthread))
        let size = UInt(pthread_get_stacksize_np(pthread))
        let start = Date()
        let worker = Thread { run(thread: thread, low: top &- size, high: top, dir: dir, start: start) }
        worker.qualityOfService = .userInteractive
        worker.name = "wateen.sampler"
        worker.start()
    }

    private static func run(thread: thread_act_t, low: UInt, high: UInt, dir: String, start: Date) {
        let frames = UnsafeMutablePointer<UInt>.allocate(capacity: maxFrames)
        defer { frames.deallocate() }
        var stackIDs: [[UInt]: Int32] = [:]
        var stacks: [[UInt]] = []
        var samples: [(ms: UInt32, id: Int32)] = []
        samples.reserveCapacity(400_000)
        let stop = URL(fileURLWithPath: dir).appendingPathComponent("stop").path
        var lastCheck = Date()
        let clock = ContinuousClock()
        let t0 = clock.now

        while true {
            // Nothing may allocate between suspend and resume: the main thread could hold the malloc lock.
            var count = 0
            if thread_suspend(thread) == KERN_SUCCESS {
                var state = arm_thread_state64_t()
                var n = mach_msg_type_number_t(MemoryLayout<arm_thread_state64_t>.size / MemoryLayout<natural_t>.size)
                let kr = withUnsafeMutablePointer(to: &state) {
                    $0.withMemoryRebound(to: natural_t.self, capacity: Int(n)) {
                        thread_get_state(thread, thread_state_flavor_t(ARM_THREAD_STATE64), $0, &n)
                    }
                }
                if kr == KERN_SUCCESS {
                    frames[0] = UInt(state.__pc); count = 1
                    var fp = UInt(state.__fp)
                    while count < maxFrames, fp >= low, fp &+ 16 <= high, fp % 8 == 0 {
                        let link = UnsafePointer<UInt>(bitPattern: fp)!
                        let ret = link[1]
                        if ret == 0 { break }
                        frames[count] = ret; count += 1
                        let next = link[0]
                        if next <= fp { break }
                        fp = next
                    }
                }
                thread_resume(thread)
            }
            if count > 0 {
                let stack = Array(UnsafeBufferPointer(start: frames, count: count))
                let id: Int32
                if let known = stackIDs[stack] { id = known } else {
                    id = Int32(stacks.count); stackIDs[stack] = id; stacks.append(stack)
                }
                let d = (clock.now - t0).components
                let ms = UInt32(d.seconds * 1000 + d.attoseconds / 1_000_000_000_000_000)
                samples.append((ms, id))
            }
            if Date().timeIntervalSince(lastCheck) > 0.5 {
                lastCheck = Date()
                if FileManager.default.fileExists(atPath: stop) || Date().timeIntervalSince(start) > 600 { break }
            }
            usleep(1000)
        }
        write(stacks: stacks, samples: samples, dir: dir, start: start)
    }

    private static func write(stacks: [[UInt]], samples: [(ms: UInt32, id: Int32)], dir: String, start: Date) {
        var out = "WATEEN-STACKS 1\nSTART \(start.timeIntervalSince1970)\n"
        // Which translation lookups go through LocalizedLookupCache, and which exist.
        out += "NOTE text cache on: \(LocalizedLookupCache.active.joined(separator: " "))\n"
        var n: UInt32 = 0
        if let list = class_copyMethodList(Bundle.self, &n) {
            let names = (0..<Int(n)).map { NSStringFromSelector(method_getName(list[$0])) }
                .filter { $0.lowercased().contains("localiz") && $0.contains("ForKey") }
            free(list)
            out += "NOTE bundle lookups: \(names.sorted().joined(separator: " "))\n"
        }
        // Every address once: its image (path and load address) and the nearest exported name.
        var seen = Set<UInt>()
        for stack in stacks { for a in stack where seen.insert(a).inserted {
            var info = Dl_info()
            // A return address points after the call; look up the call itself.
            let lookup = a &- 1
            if dladdr(UnsafeRawPointer(bitPattern: lookup), &info) != 0 {
                let path = info.dli_fname.map { String(cString: $0) } ?? "?"
                let base = UInt(bitPattern: info.dli_fbase)
                let name = info.dli_sname.map { String(cString: $0) } ?? "?"
                out += "A \(String(a, radix: 16)) \(String(base, radix: 16)) \(path)\t\(name)\n"
            } else {
                out += "A \(String(a, radix: 16)) 0 ?\t?\n"
            }
        } }
        for (i, stack) in stacks.enumerated() {
            out += "S \(i) " + stack.map { String($0, radix: 16) }.joined(separator: " ") + "\n"
        }
        for s in samples { out += "T \(s.ms) \(s.id)\n" }
        let url = URL(fileURLWithPath: dir).appendingPathComponent("stacks.txt")
        try? out.write(to: url, atomically: true, encoding: .utf8)
    }
}
#endif
