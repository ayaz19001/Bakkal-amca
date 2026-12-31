import Foundation

struct AnalysisRecord: Codable, Identifiable {
    enum Outcome: String, Codable { case hit, miss }
    var id = UUID()
    var date = Date()
    let analysis: Analysis
    let engine: String
    let thumbnail: Data?
    var outcome: Outcome?
}

/// Geçmiş analizler ve gerçekte tutup tutmadıkları (yalnızca telefonda saklanır).
@MainActor
final class HistoryStore: ObservableObject {
    @Published private(set) var records: [AnalysisRecord] = []
    private let url = URL.documentsDirectory.appending(path: "gecmis.json")
    private let limit = 200

    init() {
        guard let data = try? Data(contentsOf: url) else { return }
        records = (try? JSONDecoder().decode([AnalysisRecord].self, from: data)) ?? []
    }

    func add(_ r: AnalysisRecord) {
        records.insert(r, at: 0)
        records = Array(records.prefix(limit))
        save()
    }

    func setOutcome(_ outcome: AnalysisRecord.Outcome?, for id: UUID) {
        guard let i = records.firstIndex(where: { $0.id == id }) else { return }
        records[i].outcome = outcome
        save()
    }

    func delete(at offsets: IndexSet) {
        records.remove(atOffsets: offsets)
        save()
    }

    /// (sonucu işaretlenen işlem sayısı, gerçek isabet %, yapay zekânın söylediği ortalama %)
    var score: (count: Int, actual: Int, claimed: Int)? {
        let done = records.filter { $0.outcome != nil && $0.analysis.decision != .wait }
        guard !done.isEmpty else { return nil }
        let hits = done.filter { $0.outcome == .hit }.count
        let claimed = done.map { max($0.analysis.buyProbability, $0.analysis.sellProbability) }.reduce(0, +)
        return (done.count, Int((Double(hits) * 100 / Double(done.count)).rounded()), claimed / done.count)
    }

    private func save() {
        if let data = try? JSONEncoder().encode(records) { try? data.write(to: url, options: .atomic) }
    }
}
