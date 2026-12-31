import PhotosUI
import SwiftUI

struct HomeView: View {
    @EnvironmentObject private var history: HistoryStore
    @AppStorage("style") private var style: TradeStyle = .intraday
    @State private var images: [UIImage] = []
    @State private var picks: [PhotosPickerItem] = []
    @State private var note = ""
    @State private var task: Task<Void, Never>?
    @State private var error: String?
    @State private var showSettings = false
    @State private var path: [UUID] = []
    @State private var provider = AIProvider.usable
    private let maxImages = 4

    var body: some View {
        NavigationStack(path: $path) {
            List {
                if provider == nil {
                    Section {
                        Button { showSettings = true } label: {
                            Label("Başlamak için API anahtarı ekle", systemImage: "key.fill")
                        }
                    } footer: { Text("Gemini anahtarı ücretsiz alınabilir.") }
                }

                Section {
                    if !images.isEmpty { thumbnails }
                    PhotosPicker(selection: $picks, maxSelectionCount: maxImages, matching: .images) {
                        Label(images.isEmpty ? "Ekran görüntüsü seç" : "Görselleri değiştir", systemImage: "photo.on.rectangle")
                    }
                    PasteButton(supportedContentTypes: [.image]) { paste($0) }
                } header: { Text("MT5 ekran görüntüsü") } footer: {
                    Text("En fazla \(maxImages) görsel. Aynı sembolün H4, H1 ve M15 grafiklerini birlikte ekle. Fiyat ekseni ve sembol adı görünsün.")
                }

                Section("İşlem tarzı") {
                    Picker("İşlem tarzı", selection: $style) {
                        ForEach(TradeStyle.allCases) { Text($0.rawValue).tag($0) }
                    }
                    .pickerStyle(.segmented)
                    TextField("Not (isteğe bağlı)", text: $note, axis: .vertical).lineLimit(1...4)
                }

                Section {
                    if task != nil {
                        HStack {
                            ProgressView()
                            Text("Grafik inceleniyor…").padding(.leading, 6)
                            Spacer()
                            Button("Vazgeç", role: .cancel) { task?.cancel(); task = nil }
                        }
                    } else {
                        Button(action: analyze) {
                            Text("Analiz et").font(.headline).frame(maxWidth: .infinity).padding(.vertical, 4)
                        }
                        .buttonStyle(.borderedProminent)
                        .disabled(images.isEmpty)
                        .listRowInsets(EdgeInsets())
                        .listRowBackground(Color.clear)
                    }
                }

                historySection
            }
            .navigationTitle("Grafik Analiz")
            .toolbar {
                Button { showSettings = true } label: { Image(systemName: "gearshape") }
                    .accessibilityLabel("Ayarlar")
            }
            .navigationDestination(for: UUID.self) { id in
                if let r = history.records.first(where: { $0.id == id }) { ResultView(record: r) }
            }
            .sheet(isPresented: $showSettings, onDismiss: { provider = AIProvider.usable }) { SettingsView() }
            .alert("Olmadı", isPresented: Binding(get: { error != nil }, set: { if !$0 { error = nil } })) {
                Button("Tamam", role: .cancel) {}
            } message: { Text(error ?? "") }
            .onChange(of: picks) { _, new in load(new) }
        }
    }

    private var thumbnails: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 10) {
                ForEach(Array(images.enumerated()), id: \.offset) { i, img in
                    Image(uiImage: img).resizable().scaledToFill()
                        .frame(width: 96, height: 150)
                        .clipShape(RoundedRectangle(cornerRadius: 10))
                        .overlay(alignment: .topTrailing) {
                            Button { images.remove(at: i) } label: {
                                Image(systemName: "xmark.circle.fill").font(.title2)
                                    .symbolRenderingMode(.palette).foregroundStyle(.white, .black.opacity(0.6))
                                    .padding(4)
                            }
                            .buttonStyle(.plain)
                            .accessibilityLabel("\(i + 1). görseli kaldır")
                        }
                }
            }
        }
        .disabled(task != nil)
    }

    @ViewBuilder private var historySection: some View {
        if let s = history.score {
            Section("Gerçek isabet") {
                LabeledContent("Tutan işlemler", value: "%\(s.actual)")
                LabeledContent("Yapay zekânın dediği (ort.)", value: "%\(s.claimed)")
                LabeledContent("Sonucu işaretlenen", value: "\(s.count)")
            }
        }
        if !history.records.isEmpty {
            Section("Geçmiş") {
                ForEach(history.records) { r in
                    NavigationLink(value: r.id) { HistoryRow(record: r) }
                }
                .onDelete { history.delete(at: $0) }
            }
        }
    }

    private func load(_ items: [PhotosPickerItem]) {
        guard !items.isEmpty else { return }
        Task {
            var loaded: [UIImage] = []
            for item in items {
                if let data = try? await item.loadTransferable(type: Data.self), let img = UIImage(data: data) { loaded.append(img) }
            }
            if loaded.count < items.count { error = "Bazı görseller açılamadı." }
            if !loaded.isEmpty { images = loaded }
            picks = []
        }
    }

    private func paste(_ providers: [NSItemProvider]) {
        for p in providers where p.canLoadObject(ofClass: UIImage.self) {
            _ = p.loadObject(ofClass: UIImage.self) { object, _ in
                guard let img = object as? UIImage else { return }
                Task { @MainActor in if images.count < maxImages { images.append(img) } }
            }
        }
    }

    private func analyze() {
        guard let provider = AIProvider.usable, let key = provider.key else { showSettings = true; return }
        let shots = images, style = style, note = note
        task = Task {
            do {
                let result = try await Analyzer.run(images: shots, style: style, note: note, provider: provider, key: key)
                try Task.checkCancellation()
                let thumb = shots.first?.amcaJPEGBase64(maxSide: 500, quality: 0.6).flatMap { Data(base64Encoded: $0) }
                let record = AnalysisRecord(analysis: result, engine: provider.title, thumbnail: thumb)
                task = nil
                if result.isChart {
                    history.add(record)
                    path = [record.id]
                    images = []
                    self.note = ""
                } else {
                    error = result.summary
                }
            } catch {
                guard !Task.isCancelled else { return }   // Vazgeç'e basıldı
                task = nil
                self.error = error.localizedDescription
            }
        }
    }
}

struct HistoryRow: View {
    let record: AnalysisRecord

    var body: some View {
        let a = record.analysis
        HStack(spacing: 12) {
            Image(systemName: a.decision.icon).foregroundStyle(a.decision.color).font(.title2)
            VStack(alignment: .leading, spacing: 2) {
                Text([a.symbol, a.timeframe].compactMap { $0 }.joined(separator: " · ").ifEmpty("Bilinmeyen sembol")).font(.headline)
                Text(record.date, format: .dateTime.day().month().hour().minute()).font(.caption).foregroundStyle(.secondary)
            }
            Spacer()
            VStack(alignment: .trailing, spacing: 2) {
                Text(a.decision.title).font(.subheadline.bold()).foregroundStyle(a.decision.color)
                if let o = record.outcome {
                    Text(o == .hit ? "Tuttu" : "Tutmadı").font(.caption).foregroundStyle(.secondary)
                }
            }
        }
    }
}

extension String {
    func ifEmpty(_ other: String) -> String { isEmpty ? other : self }
}
