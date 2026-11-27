import Foundation
import WateenCore

/// The person's own AI connection. Provider, model and address live in
/// UserDefaults; the key lives only in the Keychain (one per provider).
enum AIStore {
    static var provider: AIProvider {
        get { AIProvider(rawValue: UserDefaults.standard.string(forKey: SettingsKey.aiProvider) ?? "") ?? .anthropic }
        set { UserDefaults.standard.set(newValue.rawValue, forKey: SettingsKey.aiProvider) }
    }

    static func key(for provider: AIProvider) -> String { Keychain.get(provider.rawValue) ?? "" }
    static func setKey(_ key: String, for provider: AIProvider) {
        Keychain.set(key.trimmingCharacters(in: .whitespacesAndNewlines), for: provider.rawValue)
    }

    static func model(for provider: AIProvider) -> String {
        let saved = UserDefaults.standard.string(forKey: SettingsKey.aiModel + "." + provider.rawValue) ?? ""
        return saved.isEmpty ? provider.defaultModel : saved
    }
    static func setModel(_ model: String, for provider: AIProvider) {
        UserDefaults.standard.set(model.trimmingCharacters(in: .whitespaces), forKey: SettingsKey.aiModel + "." + provider.rawValue)
    }

    static var baseURL: String {
        get { UserDefaults.standard.string(forKey: SettingsKey.aiBaseURL) ?? "" }
        set { UserDefaults.standard.set(newValue.trimmingCharacters(in: .whitespaces), forKey: SettingsKey.aiBaseURL) }
    }

    static func config(for provider: AIProvider) -> AIConfig {
        AIConfig(provider: provider, apiKey: key(for: provider), model: model(for: provider), baseURL: baseURL)
    }

    /// The active client, or nil when nothing is connected.
    static var client: AIClient? {
        guard UserDefaults.standard.bool(forKey: SettingsKey.aiConnected) else { return nil }
        let c = config(for: provider)
        return c.apiKey.isEmpty || c.model.isEmpty ? nil : AIClient(config: c)
    }

    /// Sends a one-line message to check the key and model.
    static func test(_ config: AIConfig) async throws {
        _ = try await AIClient(config: config).complete(system: "Reply with the single word OK.",
                                                        messages: [AIMessage(role: .user, text: "Test")],
                                                        maxTokens: 2000, effort: "low")
    }
}
