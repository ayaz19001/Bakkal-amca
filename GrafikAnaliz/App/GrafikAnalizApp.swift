import SwiftUI

@main
struct GrafikAnalizApp: App {
    @StateObject private var history = HistoryStore()

    var body: some Scene {
        WindowGroup {
            #if DEBUG
            if ProcessInfo.processInfo.arguments.contains("-demo") {
                NavigationStack { ResultView(record: Demo.record).environmentObject(history) }
            } else {
                HomeView().environmentObject(history)
            }
            #else
            HomeView().environmentObject(history)
            #endif
        }
    }
}

#if DEBUG
/// CI'da ekran görüntüsü almak için örnek sonuç (gerçek analiz değildir).
enum Demo {
    static let json = """
    {"is_chart":true,"symbol":"XAUUSD","timeframe":"H1","last_price":"2650.40","trend":"up","decision":"buy",
    "buy_probability":62,"sell_probability":38,"confidence":"medium",
    "summary":"Fiyat yükselen dipler yapıyor ve 2642 desteğinden döndü. Ancak 2658 direnci yakın.",
    "reasons":[
    {"side":"buy","title":"Yükselen dipler","detail":"Son üç dip 2631, 2637 ve 2642; alıcılar her seferinde daha yukarıdan giriyor.","strength":3},
    {"side":"buy","title":"Destekten dönüş","detail":"2642 bölgesinde uzun alt fitilli mum var.","strength":2},
    {"side":"sell","title":"Yakın direnç","detail":"2658 iki kez denendi ve kırılamadı.","strength":2}],
    "supports":["2642.00","2631.50"],"resistances":["2658.00","2671.00"],
    "entry":"2650.40","stop_loss":"2640.00","take_profit_1":"2658.00","take_profit_2":"2671.00",
    "invalidation":"H1 mumu 2640 altında kapanırsa alış senaryosu bozulur.",
    "warnings":["RSI değeri görselde okunamıyor."]}
    """
    static var record: AnalysisRecord {
        AnalysisRecord(analysis: try! Analysis.parse(json), engine: "Demo", thumbnail: nil)
    }
}
#endif
