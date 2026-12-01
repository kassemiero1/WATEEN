import Charts
import PDFKit
import PhotosUI
import SwiftUI
import UniformTypeIdentifiers
import WateenCore

// MARK: - Blood test results: read from a photo or PDF by your own AI, kept on this iPhone.

struct LabMarker: Codable, Hashable, Identifiable {
    var id = UUID()
    var name: String
    var value: Double
    var unit: String
    var low: Double?
    var high: Double?

    enum Flag { case low, normal, high, unknown }
    var flag: Flag {
        if let low, value < low { return .low }
        if let high, value > high { return .high }
        return low == nil && high == nil ? .unknown : .normal
    }
    var rangeText: String {
        switch (low, high) {
        case let (l?, h?): return "\(Fmt.decimal(l, 2))–\(Fmt.decimal(h, 2))"
        case let (l?, nil): return "≥ " + Fmt.decimal(l, 2)
        case let (nil, h?): return "≤ " + Fmt.decimal(h, 2)
        default: return "—"
        }
    }
}

struct LabReport: Codable, Hashable, Identifiable {
    var id = UUID()
    var date: Date
    var lab: String
    var markers: [LabMarker]
}

enum LabStore {
    private static var url: URL {
        let dir = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir.appendingPathComponent("labs.json")
    }
    static var reports: [LabReport] {
        get { (try? Data(contentsOf: url)).flatMap { try? JSONDecoder().decode([LabReport].self, from: $0) } ?? [] }
        set { try? JSONEncoder().encode(newValue.sorted { $0.date > $1.date }).write(to: url, options: [.atomic, .completeFileProtection]) }
    }

    static let instructions = """
    You read medical lab reports (blood tests). Extract every test result you can see.
    Reply with ONLY JSON, no prose, in this shape:
    {"date":"YYYY-MM-DD or null","lab":"lab name or null","results":[{"name":"Vitamin D (25-OH)","value":23.4,"unit":"ng/mL","low":30,"high":100}]}
    Rules: copy the reference range printed by the lab into low/high (null when missing). Use the test's common English name.
    Numbers use Western digits and a dot for decimals. Skip results without a number. Never invent values or ranges.
    """

    static func parse(_ reply: String) -> (date: Date?, lab: String?, markers: [LabMarker])? {
        guard let start = reply.firstIndex(of: "{"), let end = reply.lastIndex(of: "}"),
              let data = String(reply[start...end]).data(using: .utf8),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let rows = obj["results"] as? [[String: Any]] else { return nil }
        func num(_ v: Any?) -> Double? { (v as? NSNumber)?.doubleValue ?? (v as? String).flatMap { Double($0.latinDigits) } }
        let markers = rows.compactMap { r -> LabMarker? in
            guard let name = r["name"] as? String, let value = num(r["value"]) else { return nil }
            return LabMarker(name: name, value: value, unit: r["unit"] as? String ?? "", low: num(r["low"]), high: num(r["high"]))
        }
        let f = DateFormatter(); f.calendar = Calendar(identifier: .gregorian); f.locale = Locale(identifier: "en_US_POSIX"); f.dateFormat = "yyyy-MM-dd"
        return ((obj["date"] as? String).flatMap { f.date(from: $0) }, obj["lab"] as? String, markers)
    }

    /// Every value of one marker across reports, oldest first.
    static func history(_ name: String) -> [(Date, Double)] {
        reports.flatMap { r in r.markers.filter { $0.name.caseInsensitiveCompare(name) == .orderedSame }.map { (r.date, $0.value) } }
            .sorted { $0.0 < $1.0 }
    }
}

struct LabResultsView: View {
    @State private var reports = LabStore.reports
    @State private var showAdd = false

    var body: some View {
        Screen(title: "Lab results", glow: .coach) {
            Text("Upload a blood test as a photo or PDF. Your AI reads the values and the lab's own ranges; nothing leaves your iPhone except to your AI.")
                .font(.footnote).foregroundStyle(.wText2)
            Button { showAdd = true } label: { Label(tr("Add a lab report"), systemImage: "doc.viewfinder").frame(maxWidth: .infinity) }
                .buttonStyle(.wPrimary)
            if reports.isEmpty {
                PendingNote(text: "Your reports and how each marker changes over time appear here.")
            }
            ForEach(reports) { r in
                SectionHeader(title: r.date.wLongDate + (r.lab.isEmpty ? "" : " · " + r.lab)) {
                    Menu {
                        Button(tr("Delete"), role: .destructive) {
                            reports.removeAll { $0.id == r.id }; LabStore.reports = reports
                        }
                    } label: { Image(systemName: "ellipsis.circle") }
                }
                Card {
                    VStack(spacing: Spacing.xs) {
                        let flagged = r.markers.filter { $0.flag == .low || $0.flag == .high }
                        if !flagged.isEmpty {
                            Text(tr("%lld outside the lab's range", flagged.count)).font(.footnote.weight(.semibold))
                                .foregroundStyle(Palette.caution).frame(maxWidth: .infinity, alignment: .leading)
                        }
                        ForEach(r.markers.sorted { rank($0) < rank($1) }) { m in
                            NavigationLink { LabMarkerView(marker: m) } label: { MarkerRow(marker: m) }
                                .buttonStyle(.plain)
                        }
                    }
                }
            }
            HStack(alignment: .firstTextBaseline, spacing: Spacing.xs) {
                ClaimChip(kind: .measured)
                Text("Values are the lab's. Read by AI, so check them against the report. Talk to your doctor about anything flagged.")
                    .font(.caption).foregroundStyle(.wText3)
            }
        }
        .sheet(isPresented: $showAdd, onDismiss: { reports = LabStore.reports }) { AddLabSheet() }
    }

    private func rank(_ m: LabMarker) -> Int { m.flag == .high || m.flag == .low ? 0 : 1 }
}

struct MarkerRow: View {
    let marker: LabMarker
    var body: some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(marker.name).font(.subheadline.weight(.semibold)).foregroundStyle(.wText)
                Text(tr("Range %@", marker.rangeText.displayDigits)).font(.caption).foregroundStyle(.wText3)
            }
            Spacer()
            Text("\(Fmt.decimal(marker.value, 2)) \(marker.unit)".displayDigits).font(.subheadline.weight(.semibold)).monospacedDigit()
                .foregroundStyle(color)
            if marker.flag == .low || marker.flag == .high {
                Text(tr(marker.flag == .low ? "Low" : "High")).font(.caption2.weight(.bold))
                    .padding(.horizontal, 6).padding(.vertical, 2)
                    .background(color.opacity(0.15), in: Capsule()).foregroundStyle(color)
            }
        }
        .padding(.vertical, 4)
        .contentShape(Rectangle())
    }
    private var color: Color {
        switch marker.flag { case .low, .high: Palette.caution; case .normal: Palette.recovery; case .unknown: Palette.textPrimary }
    }
}

struct LabMarkerView: View {
    let marker: LabMarker
    var body: some View {
        let points = LabStore.history(marker.name)
        Screen(title: marker.name, glow: .coach) {
            Card {
                VStack(alignment: .leading, spacing: Spacing.s) {
                    MarkerRow(marker: marker)
                    if points.count >= 2 {
                        Chart {
                            if let l = marker.low, let h = marker.high {
                                RectangleMark(yStart: .value("low", l), yEnd: .value("high", h)).foregroundStyle(Palette.recovery.opacity(0.12))
                            }
                            ForEach(points, id: \.0) { p in
                                LineMark(x: .value("Date", p.0), y: .value("Value", p.1)).foregroundStyle(Palette.ai)
                                PointMark(x: .value("Date", p.0), y: .value("Value", p.1)).foregroundStyle(Palette.ai)
                            }
                        }
                        .frame(height: 180)
                        .environment(\.layoutDirection, .leftToRight)
                    } else {
                        PendingNote(text: "Add another report with this marker to see how it changes.")
                    }
                }
            }
            NavigationLink { CoachView(prefill: tr("Explain my %@ result: %@ %@ (lab range %@). What could affect it, and what should I ask my doctor?", marker.name, Fmt.decimal(marker.value, 2), marker.unit, marker.rangeText)) } label: {
                Label(tr("Ask Coach about this"), systemImage: "sparkles").frame(maxWidth: .infinity)
            }
            .buttonStyle(.wSecondary)
        }
    }
}

struct AddLabSheet: View {
    @Environment(\.dismiss) private var dismiss
    @State private var pick: PhotosPickerItem?
    @State private var pages: [UIImage] = []
    @State private var showCamera = false
    @State private var showFile = false
    @State private var working = false
    @State private var error: String?
    @State private var draft: LabReport?

    var body: some View {
        NavigationStack {
            Form {
                if let draft = Binding($draft) {
                    Section {
                        WDatePicker("Test date", selection: draft.date, maximum: .now)
                        TextField(tr("Lab"), text: draft.lab)
                    }
                    Section(tr("%lld results found", draft.wrappedValue.markers.count)) {
                        ForEach(draft.markers) { $m in
                            VStack(alignment: .leading) {
                                TextField(tr("Name"), text: $m.name).font(.subheadline.weight(.semibold))
                                HStack {
                                    TextField(tr("Value"), value: $m.value, format: .number).keyboardType(.decimalPad)
                                    TextField(tr("Unit"), text: $m.unit).foregroundStyle(.wText2)
                                    Text(tr("Range %@", m.rangeText.displayDigits)).font(.caption).foregroundStyle(.wText3)
                                }
                            }
                        }
                        .onDelete { draft.wrappedValue.markers.remove(atOffsets: $0) }
                    }
                } else {
                    Section {
                        if UIImagePickerController.isSourceTypeAvailable(.camera) {
                            Button { showCamera = true } label: { Label(tr("Take a photo"), systemImage: "camera.fill") }
                        }
                        PhotosPicker(selection: $pick, matching: .images) { Label(tr("Choose a photo"), systemImage: "photo") }
                        Button { showFile = true } label: { Label(tr("Choose a PDF"), systemImage: "doc.richtext") }
                    } footer: {
                        Text(pages.isEmpty ? tr("Photos or the first 4 pages of a PDF go to your AI provider to read the values.")
                                           : tr("%lld pages ready.", pages.count))
                    }
                    if !pages.isEmpty {
                        Section {
                            Button { Task { await read() } } label: {
                                HStack { if working { WateenSpinner(size: 18) }; Text(tr(working ? "Reading…" : "Read results")) }
                            }
                            .disabled(working)
                        }
                    }
                    if let error { Text(tr(error)).foregroundStyle(Palette.alert).font(.footnote) }
                }
            }
            .navigationTitle(tr("Add lab report"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button(tr("Cancel")) { dismiss() } }
                if let draft {
                    ToolbarItem(placement: .confirmationAction) {
                        Button(tr("Save")) { LabStore.reports = LabStore.reports + [draft]; dismiss() }
                            .disabled(draft.markers.isEmpty)
                    }
                }
            }
            .onChange(of: pick) {
                Task { if let d = try? await pick?.loadTransferable(type: Data.self), let i = UIImage(data: d) { pages = [i] } }
            }
            .fullScreenCover(isPresented: $showCamera) { CameraPicker { pages = [$0] }.ignoresSafeArea() }
            .fileImporter(isPresented: $showFile, allowedContentTypes: [.pdf]) { result in
                guard case let .success(url) = result else { return }
                let access = url.startAccessingSecurityScopedResource()
                defer { if access { url.stopAccessingSecurityScopedResource() } }
                guard let doc = PDFDocument(url: url) else { error = "That PDF couldn't be opened."; return }
                pages = (0..<min(4, doc.pageCount)).compactMap { i in
                    doc.page(at: i).map { p in
                        let box = p.bounds(for: .mediaBox)
                        let scale = 1600 / max(box.width, box.height)
                        return p.thumbnail(of: CGSize(width: box.width * scale, height: box.height * scale), for: .mediaBox)
                    }
                }
            }
        }
    }

    private func read() async {
        guard let client = AIStore.client else { error = aiErrorText(AIError.notConfigured); return }
        working = true; error = nil
        defer { working = false }
        var report = LabReport(date: .now, lab: "", markers: [])
        do {
            for (i, page) in pages.enumerated() {
                guard let jpeg = Self.jpeg(page) else { continue }
                let reply = try await client.complete(system: LabStore.instructions,
                                                      messages: [AIMessage(role: .user, text: "Page \(i + 1) of a lab report. Extract the results.", image: jpeg)],
                                                      maxTokens: 4000, effort: "low")
                guard let parsed = LabStore.parse(reply.latinDigits) else { continue }
                if let d = parsed.date, i == 0 || report.markers.isEmpty { report.date = d }
                if let l = parsed.lab, report.lab.isEmpty { report.lab = l }
                report.markers += parsed.markers.filter { m in !report.markers.contains { $0.name == m.name } }
            }
            if report.markers.isEmpty { error = "No results could be read. Try a sharper photo." } else { draft = report }
        } catch {
            self.error = aiErrorText(error)
        }
    }

    /// Lab reports have small print: longest side 1600 px.
    static func jpeg(_ image: UIImage) -> Data? {
        let scale = min(1, 1600 / max(image.size.width, image.size.height))
        let size = CGSize(width: image.size.width * scale, height: image.size.height * scale)
        let format = UIGraphicsImageRendererFormat(); format.scale = 1
        return UIGraphicsImageRenderer(size: size, format: format).image { _ in image.draw(in: CGRect(origin: .zero, size: size)) }
            .jpegData(compressionQuality: 0.8)
    }
}
