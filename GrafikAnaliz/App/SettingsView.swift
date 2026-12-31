import SwiftUI

struct SettingsView: View {
    @Environment(\.dismiss) private var dismiss
    @State private var provider = AIProvider.current
    @State private var key = ""
    @State private var saved = AIProvider.current.key != nil
    @State private var checking = false
    @State private var message: String?
    @AppStorage("gemini.tier") private var tier = GeminiClient.Tier.fast.rawValue

    var body: some View {
        NavigationStack {
            Form {
                Section("Yapay zekâ") {
                    Picker("Motor", selection: $provider) {
                        ForEach(AIProvider.allCases) { Text($0.title).tag($0) }
                    }
                    .pickerStyle(.segmented)
                    if provider == .gemini {
                        Picker("Model", selection: $tier) {
                            Text("Hızlı (Flash)").tag(GeminiClient.Tier.fast.rawValue)
                            Text("Güçlü (Pro)").tag(GeminiClient.Tier.smart.rawValue)
                        }
                    }
                }
                Section {
                    if saved { Label("Anahtar kayıtlı", systemImage: "checkmark.circle.fill").foregroundStyle(.green) }
                    SecureField(provider.keyPlaceholder, text: $key)
                        .textInputAutocapitalization(.never).autocorrectionDisabled()
                    Button(action: save) {
                        if checking { ProgressView() } else { Text("Doğrula ve kaydet") }
                    }
                    .disabled(checking || key.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                    if saved {
                        Button("Anahtarı sil", role: .destructive) {
                            Keychain.set("", for: provider.keyAccount)
                            saved = provider.key != nil
                        }
                    }
                    if let message { Text(message).font(.subheadline).foregroundStyle(.red) }
                    Link("Anahtar al", destination: provider.keyURL)
                } header: { Text("\(provider.title) anahtarı") } footer: { Text(provider.keySteps) }
                Section("Gizlilik") {
                    Text("Görseller analiz için \(provider == .gemini ? "Google" : "Anthropic")'a gönderilir. Hesap numaran veya bakiyen görünüyorsa önce kırp. Anahtar ve geçmiş telefonunda kalır.")
                        .font(.subheadline)
                }
            }
            .navigationTitle("Ayarlar").navigationBarTitleDisplayMode(.inline)
            .toolbar { Button("Bitti") { dismiss() } }
            .disabled(checking)
            .onChange(of: provider) { _, new in
                AIProvider.current = new
                key = ""; message = nil
                saved = new.key != nil
            }
        }
    }

    private func save() {
        let value = key.trimmingCharacters(in: .whitespacesAndNewlines), target = provider
        checking = true; message = nil
        Task {
            message = await target.validate(value)
            checking = false
            guard message == nil else { return }
            Keychain.set(value, for: target.keyAccount)
            AIProvider.current = target
            saved = target.key != nil
            if saved { key = "" } else { message = "Anahtar telefona kaydedilemedi." }
        }
    }
}
