import SwiftData
import SwiftUI
import WateenCore

/// Lab: the raw data room. Trends, patterns with their evidence, and the data
/// itself. No glow here on purpose.
struct LabView: View {
    enum Segment: String, CaseIterable, Identifiable { case trends = "Trends", patterns = "Patterns", data = "Data"
        var id: Self { self }
    }

    @State private var segment = Segment.trends
    @Query(sort: \IntakeEntry.date) private var entries: [IntakeEntry]
    @AppStorage(SettingsKey.caffeineHalfLife) private var halfLife = 5.0
    @ObservedObject private var insights = BandInsights.shared
    @ObservedObject private var band = BandHub.ble

    var body: some View {
        Screen(title: "Lab") {
            Text("Your raw data, trends and patterns")
                .font(.footnote.weight(.semibold)).foregroundStyle(.wText2)
                .padding(.top, -Spacing.xxs)

            Picker("Section", selection: $segment) {
                ForEach(Segment.allCases) { Text($0.rawValue).tag($0) }
            }
            .pickerStyle(.segmented)

            switch segment {
            case .trends: trends
            case .patterns: patterns
            case .data: data
            }
        }
        .onAppear { insights.refresh() }
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                ShareLink(item: CSVExport(entries: entries), preview: SharePreview("Wateen log.csv")) {
                    Image(systemName: "square.and.arrow.up")
                }
                .accessibilityLabel("Export your log as CSV")
            }
        }
    }

    // MARK: Trends

    @ViewBuilder private var trends: some View {
        let nights = insights.monthNights
        let hrvs = nights.compactMap(\.rmssd)
        let rhrs = nights.compactMap(\.restingHR)
        let recs = insights.recoveryHistory.map(\.score)
        Card {
            VStack(alignment: .leading, spacing: Spacing.xs) {
                CardTitle(title: "HRV, 30 days", symbol: "waveform.path.ecg", color: Palette.hrv)
                HStack(alignment: .lastTextBaseline, spacing: 4) {
                    Text(hrvs.last.map { "\(Int($0.rounded()))" } ?? "—").metric(MetricSize.card)
                        .foregroundStyle(hrvs.isEmpty ? Palette.textTertiary : Palette.textPrimary)
                    Text("ms").font(.caption).foregroundStyle(.wText2)
                    if let b = insights.baseline.lnRMSSD {
                        Text("usual \(Int(exp(b.mean - b.sd)))–\(Int(exp(b.mean + b.sd)))").font(.caption).foregroundStyle(.wText2)
                    }
                }
                if hrvs.count >= 2 {
                    HRVMonthChart(nights: nights, baseline: insights.baseline).frame(height: 140)
                    if nights.contains(where: \.isImported) {
                        Text("Grey dots are nights imported from Whoop.").font(.caption2).foregroundStyle(.wText3)
                    }
                } else {
                    PendingNote(text: "Your HRV line, baseline and normal range appear after the first nights with the band.")
                }
            }
        }
        HStack(spacing: Spacing.s) {
            Card {
                VStack(alignment: .leading, spacing: 4) {
                    CardTitle(title: "Resting HR", symbol: "heart.fill", color: Palette.heartRate)
                    Text(rhrs.last.map { "\(Int($0.rounded()))" } ?? "—").metric(MetricSize.card)
                        .foregroundStyle(rhrs.isEmpty ? Palette.textTertiary : Palette.textPrimary)
                    Text(rhrs.count >= 2 ? "bpm · 30-day avg \(Int((rhrs.reduce(0, +) / Double(rhrs.count)).rounded()))" : "bpm")
                        .font(.caption).foregroundStyle(.wText2)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            Card {
                VStack(alignment: .leading, spacing: 4) {
                    CardTitle(title: "Recovery", symbol: "circle.dashed", color: Palette.recovery)
                    Text(recs.isEmpty ? "—" : "\(recs.reduce(0, +) / recs.count)%").metric(MetricSize.card)
                        .foregroundStyle(recs.isEmpty ? Palette.textTertiary : Palette.textPrimary)
                    Text(recs.isEmpty ? "30-day average" : "30-day average, \(recs.count) days").font(.caption).foregroundStyle(.wText2)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
    }

    // MARK: Patterns

    @ViewBuilder private var patterns: some View {
        AICard(title: "How patterns work") {
            VStack(alignment: .leading, spacing: Spacing.xs) {
                Text("Wateen compares nights and days with and without something you did, like a late meal or afternoon coffee.")
                HStack(alignment: .firstTextBaseline, spacing: Spacing.xs) {
                    ClaimChip(kind: .pattern)
                    Text("Each pattern shows the actual days as dots, how often it held, its strength, and \"not proven\".")
                }
            }
        }
        Card {
            VStack(alignment: .leading, spacing: Spacing.xs) {
                Text("No patterns yet").font(.subheadline.weight(.semibold)).foregroundStyle(.wText)
                HStack(spacing: Spacing.xs) {
                    StrengthDots(value: 0)
                    Text("Needs about two weeks of band data plus your logs.").font(.caption).foregroundStyle(.wText2)
                }
            }
        }
    }

    // MARK: Data

    @ViewBuilder private var data: some View {
        VStack(spacing: 0) {
            ShareLink(item: CSVExport(entries: entries), preview: SharePreview("Wateen log.csv")) {
                dataRow("Export as CSV", "\(entries.count) entries", symbol: "doc.text")
            }
            Divider().overlay(.wSeparator)
            NavigationLink { BandView() } label: {
                dataRow("Raw band data", rawSize, symbol: "chevron.right")
            }
            .buttonStyle(.plain)
            Divider().overlay(.wSeparator)
            dataRow("Algorithms", "Caffeine model v1 · \(String(format: "%.1f", halfLife)) h half-life\nSleep, recovery and strain v1 (open methods, estimates)", symbol: nil)
            Divider().overlay(.wSeparator)
            dataRow("Band", bandText, symbol: nil)
        }
        .padding(.horizontal, Spacing.m)
        .background(.wSurface, in: RoundedRectangle(cornerRadius: Radius.card, style: .continuous))
        Text("Everything stays on this iPhone unless you export it.").font(.caption).foregroundStyle(.wText3)
    }

    private var rawSize: String {
        let bytes = BandStore.shared.totalBytes
        return bytes == 0 ? "None yet" : ByteCountFormatter.string(fromByteCount: Int64(bytes), countStyle: .file)
    }

    private var bandText: String {
        guard band.isPaired else { return "Whoop 5.0, not paired" }
        return "Whoop 5.0" + (band.firmware.map { ", firmware \($0)" } ?? "") + (band.phase == .connected ? ", connected" : "")
    }

    private func dataRow(_ title: String, _ value: String, symbol: String?) -> some View {
        HStack {
            Text(title).font(.subheadline).foregroundStyle(.wText)
            Spacer()
            Text(value).font(.footnote).foregroundStyle(.wText2).multilineTextAlignment(.trailing)
            if let symbol { Image(systemName: symbol).foregroundStyle(.wText2).accessibilityHidden(true) }
        }
        .padding(.vertical, 14)
        .contentShape(Rectangle())
    }
}

/// Your logs as CSV, generated when shared.
struct CSVExport: Transferable, Sendable {
    let csv: String

    init(entries: [IntakeEntry]) { csv = Self.makeCSV(entries) }

    static var transferRepresentation: some TransferRepresentation {
        DataRepresentation(exportedContentType: .commaSeparatedText) { export in
            Data(export.csv.utf8)
        }
        .suggestedFileName("wateen-log.csv")
    }

    private static func makeCSV(_ entries: [IntakeEntry]) -> String {
        let iso = ISO8601DateFormatter()
        iso.timeZone = .current
        func esc(_ s: String) -> String { "\"" + s.replacingOccurrences(of: "\"", with: "\"\"") + "\"" }
        func num(_ d: Double?) -> String { d.map { String(format: "%g", $0) } ?? "" }
        var lines = ["time,kind,label,amount,unit,protein_g,carbs_g,fat_g"]
        for e in entries {
            let unit = e.kind == .caffeine ? "mg" : e.kind == .water ? "ml" : "kcal"
            lines.append([iso.string(from: e.date), e.kindRaw, esc(e.label), num(e.amount), unit,
                          num(e.protein), num(e.carbs), num(e.fat)].joined(separator: ","))
        }
        return lines.joined(separator: "\n")
    }
}
