import Foundation

/// Modelin döndürdüğü analiz. Fiyatlar grafikteki basamak sayısı korunsun diye metin olarak tutulur.
struct Analysis: Codable {
    enum Side: String, Codable { case buy, sell }
    enum Decision: String, Codable { case buy, sell, wait }
    enum Trend: String, Codable { case up, down, sideways, unclear }
    enum Confidence: String, Codable { case low, medium, high }

    struct Reason: Codable {
        let side: Side
        let title: String
        let detail: String
        let strength: Int
    }

    let isChart: Bool
    let symbol: String?
    let timeframe: String?
    let lastPrice: String?
    let trend: Trend
    var decision: Decision
    var buyProbability: Int
    var sellProbability: Int
    let confidence: Confidence
    let summary: String
    let reasons: [Reason]
    let supports: [String]
    let resistances: [String]
    var entry: String?
    var stopLoss: String?
    var takeProfit1: String?
    var takeProfit2: String?
    let invalidation: String
    var warnings: [String]

    enum CodingKeys: String, CodingKey {
        case isChart = "is_chart", symbol, timeframe, lastPrice = "last_price", trend, decision
        case buyProbability = "buy_probability", sellProbability = "sell_probability"
        case confidence, summary, reasons, supports, resistances, entry
        case stopLoss = "stop_loss", takeProfit1 = "take_profit_1", takeProfit2 = "take_profit_2"
        case invalidation, warnings
    }

    static func parse(_ text: String) throws -> Analysis {
        do {
            var a = try JSONDecoder().decode(Analysis.self, from: Data(text.utf8))
            a.makeConsistent()
            return a
        } catch {
            throw ClaudeError(message: "Yapay zekâ cevabı eksik ya da bozuk geldi. Tekrar dene.")
        }
    }

    /// Model kendisiyle çelişirse yanıltıcı işlem planı göstermeyiz.
    private mutating func makeConsistent() {
        let buy = max(0, buyProbability), sell = max(0, sellProbability)
        buyProbability = buy + sell > 0 ? Int((Double(buy) * 100 / Double(buy + sell)).rounded()) : 50
        sellProbability = 100 - buyProbability

        if (decision == .buy && buyProbability <= sellProbability)
            || (decision == .sell && sellProbability <= buyProbability) {
            decision = .wait
            warnings.append("Karar ile olasılık çeliştiği için sonuç BEKLE olarak gösterildi.")
        }
        guard decision != .wait else { return clearPlan() }

        guard let e = Self.number(entry), let sl = Self.number(stopLoss), let tp = Self.number(takeProfit1) else {
            if entry != nil || stopLoss != nil || takeProfit1 != nil {
                clearPlan()
                warnings.append("Fiyatlar tam okunamadığı için giriş/stop/hedef gösterilmedi.")
            }
            return
        }
        let direction: Double = decision == .buy ? 1 : -1
        guard (e - sl) * direction > 0, (tp - e) * direction > 0 else {
            clearPlan()
            warnings.append("Önerilen seviyeler yönle çeliştiği için giriş/stop/hedef gösterilmedi.")
            return
        }
        if let second = takeProfit2, let tp2 = Self.number(second), (tp2 - tp) * direction > 0 { return }
        takeProfit2 = nil
    }

    private mutating func clearPlan() {
        entry = nil; stopLoss = nil; takeProfit1 = nil; takeProfit2 = nil
    }

    static func number(_ s: String?) -> Double? {
        guard let s, let v = Double(s.trimmingCharacters(in: .whitespaces)), v.isFinite else { return nil }
        return v
    }

    /// Hedefin, riske edilen mesafeye oranı.
    func riskReward(_ target: String?) -> Double? {
        guard let e = Self.number(entry), let sl = Self.number(stopLoss), let tp = Self.number(target), e != sl else { return nil }
        return abs(tp - e) / abs(e - sl)
    }

    /// Claude ve Gemini için ortak JSON şeması.
    static let schema: [String: Any] = {
        let text: [String: Any] = ["type": "string"]
        let optional: [String: Any] = ["type": ["string", "null"]]
        let list: [String: Any] = ["type": "array", "items": text]
        func choice(_ v: [String]) -> [String: Any] { ["type": "string", "enum": v] }
        func object(_ p: [String: Any]) -> [String: Any] {
            ["type": "object", "properties": p, "required": p.keys.sorted(), "additionalProperties": false]
        }
        return object([
            "is_chart": ["type": "boolean"],
            "symbol": optional, "timeframe": optional, "last_price": optional,
            "trend": choice(["up", "down", "sideways", "unclear"]),
            "decision": choice(["buy", "sell", "wait"]),
            "buy_probability": ["type": "integer"], "sell_probability": ["type": "integer"],
            "confidence": choice(["low", "medium", "high"]),
            "summary": text,
            "reasons": ["type": "array", "items": object([
                "side": choice(["buy", "sell"]), "title": text, "detail": text,
                "strength": ["type": "integer", "enum": [1, 2, 3]]
            ])],
            "supports": list, "resistances": list,
            "entry": optional, "stop_loss": optional, "take_profit_1": optional, "take_profit_2": optional,
            "invalidation": text, "warnings": list
        ])
    }()
}
