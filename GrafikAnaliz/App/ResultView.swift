import SwiftUI

extension Analysis.Decision {
    var title: String { switch self { case .buy: "BUY"; case .sell: "SELL"; case .wait: "BEKLE" } }
    var subtitle: String { switch self { case .buy: "Alış yönü"; case .sell: "Satış yönü"; case .wait: "Net bir avantaj yok" } }
    var icon: String {
        switch self { case .buy: "arrow.up.right.circle.fill"; case .sell: "arrow.down.right.circle.fill"; case .wait: "pause.circle.fill" }
    }
    var color: Color { switch self { case .buy: .green; case .sell: .red; case .wait: .orange } }
}

struct ResultView: View {
    @EnvironmentObject private var history: HistoryStore
    let record: AnalysisRecord
    private var a: Analysis { record.analysis }

    var body: some View {
        List {
            Section { header }
            Section("Özet") { Text(a.summary) }
            reasons("Neden BUY?", .buy)
            reasons("Neden SELL?", .sell)
            plan
            Section("Seviyeler") {
                LabeledContent("Direnç", value: a.resistances.joined(separator: "  ·  ").ifEmpty("Okunamadı"))
                LabeledContent("Destek", value: a.supports.joined(separator: "  ·  ").ifEmpty("Okunamadı"))
            }
            Section(a.decision == .wait ? "Ne beklenmeli?" : "Senaryo ne zaman bozulur?") { Text(a.invalidation) }
            if !a.warnings.isEmpty {
                Section("Dikkat") {
                    ForEach(Array(a.warnings.enumerated()), id: \.offset) { _, w in
                        Label(w, systemImage: "exclamationmark.triangle").font(.subheadline)
                    }
                }
            }
            if a.decision != .wait, let saved = history.records.first(where: { $0.id == record.id }) {
                Section {
                    Picker("Sonuç", selection: Binding(get: { saved.outcome }, set: { history.setOutcome($0, for: record.id) })) {
                        Text("Belli değil").tag(AnalysisRecord.Outcome?.none)
                        Text("Tuttu").tag(AnalysisRecord.Outcome?.some(.hit))
                        Text("Tutmadı").tag(AnalysisRecord.Outcome?.some(.miss))
                    }
                    .pickerStyle(.segmented)
                } header: { Text("Sonuç ne oldu?") } footer: {
                    Text("İşaretledikçe ana ekranda gerçek isabet oranını görürsün.")
                }
            }
            if let data = record.thumbnail, let img = UIImage(data: data) {
                Section("Görsel") { Image(uiImage: img).resizable().scaledToFit().frame(maxHeight: 360).frame(maxWidth: .infinity) }
            }
            Section {} footer: {
                Text("Yüzdeler yapay zekânın tahminidir, ölçülmüş başarı oranı değildir. Yatırım tavsiyesi değildir. Motor: \(record.engine)")
            }
        }
        .navigationTitle([a.symbol, a.timeframe].compactMap { $0 }.joined(separator: " · ").ifEmpty("Sonuç"))
        .navigationBarTitleDisplayMode(.inline)
    }

    private var header: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack(spacing: 12) {
                Image(systemName: a.decision.icon).font(.system(size: 44)).foregroundStyle(a.decision.color)
                VStack(alignment: .leading) {
                    Text(a.decision.title).font(.largeTitle.bold())
                    Text(a.decision.subtitle).foregroundStyle(.secondary)
                }
                Spacer()
                if let p = a.lastPrice {
                    VStack(alignment: .trailing) {
                        Text("Fiyat").font(.caption).foregroundStyle(.secondary)
                        Text(p).font(.headline.monospacedDigit())
                    }
                }
            }
            HStack {
                Text("BUY %\(a.buyProbability)").foregroundStyle(.green)
                Spacer()
                Text("SELL %\(a.sellProbability)").foregroundStyle(.red)
            }
            .font(.title3.bold().monospacedDigit())
            GeometryReader { g in
                HStack(spacing: 2) {
                    Rectangle().fill(.green).frame(width: max(0, (g.size.width - 2) * CGFloat(a.buyProbability) / 100))
                    Rectangle().fill(.red)
                }
            }
            .frame(height: 12).clipShape(Capsule())
            .accessibilityHidden(true)
            Text("Trend: \(trend)  ·  Güven: \(confidence)").font(.subheadline).foregroundStyle(.secondary)
        }
        .padding(.vertical, 6)
    }

    @ViewBuilder private func reasons(_ title: String, _ side: Analysis.Side) -> some View {
        let list = a.reasons.filter { $0.side == side }.sorted { $0.strength > $1.strength }
        if !list.isEmpty {
            Section(title) {
                ForEach(Array(list.enumerated()), id: \.offset) { _, r in
                    VStack(alignment: .leading, spacing: 4) {
                        HStack {
                            Text(r.title).font(.headline)
                            Spacer()
                            Text(r.strength >= 3 ? "Güçlü" : r.strength == 2 ? "Orta" : "Zayıf")
                                .font(.caption.bold()).foregroundStyle(side == .buy ? .green : .red)
                        }
                        Text(r.detail).font(.subheadline).foregroundStyle(.secondary)
                    }
                    .padding(.vertical, 2)
                }
            }
        }
    }

    @ViewBuilder private var plan: some View {
        if let entry = a.entry, let sl = a.stopLoss, let tp = a.takeProfit1 {
            Section("İşlem planı") {
                LabeledContent("Giriş", value: entry)
                LabeledContent("Stop loss", value: sl)
                LabeledContent("Hedef 1", value: target(tp))
                if let tp2 = a.takeProfit2 { LabeledContent("Hedef 2", value: target(tp2)) }
            }
            .monospacedDigit()
        }
    }

    private func target(_ price: String) -> String {
        guard let rr = a.riskReward(price) else { return price }
        return price + String(format: "  (R:R 1:%.1f)", rr)
    }

    private var trend: String {
        switch a.trend { case .up: "Yükseliş"; case .down: "Düşüş"; case .sideways: "Yatay"; case .unclear: "Belirsiz" }
    }
    private var confidence: String {
        switch a.confidence { case .low: "Düşük"; case .medium: "Orta"; case .high: "Yüksek" }
    }
}
