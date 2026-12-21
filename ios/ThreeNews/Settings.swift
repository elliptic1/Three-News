import SwiftUI

enum HeadlineSize: String, CaseIterable, Identifiable {
    case compact = "Compact"
    case standard = "Standard"
    case large = "Large"

    var id: String { rawValue }
    var multiplier: CGFloat {
        switch self {
        case .compact: return 0.84
        case .standard: return 1
        case .large: return 1.2
        }
    }
}

@MainActor
final class Preferences: ObservableObject {
    @Published var source: Outlet {
        didSet {
            guard source != oldValue else { return }
            defaults.set(source.rawValue, forKey: "source")
            AnalyticsService.sourceChanged(source)
        }
    }

    @Published var refreshMinutes: Int { didSet { save(refreshMinutes, was: oldValue, key: "refreshMinutes") } }
    @Published var wifiOnly: Bool { didSet { save(wifiOnly, was: oldValue, key: "wifiOnly") } }
    @Published var awake: Bool { didSet { save(awake, was: oldValue, key: "awake") } }
    @Published var motion: Bool { didSet { save(motion, was: oldValue, key: "motion") } }
    @Published var crossfade: Bool { didSet { save(crossfade, was: oldValue, key: "crossfade") } }
    @Published var night: Bool { didSet { save(night, was: oldValue, key: "night") } }
    @Published var dim: Double {
        didSet {
            defaults.set(dim, forKey: "dim")
            let percent = Int((dim * 100).rounded())
            guard percent != Int((oldValue * 100).rounded()) else { return }
            AnalyticsService.settingChanged("dim", value: String(percent))
        }
    }
    @Published var clock: Bool { didSet { save(clock, was: oldValue, key: "clock") } }
    @Published var headlineSize: HeadlineSize {
        didSet { save(headlineSize.rawValue, was: oldValue.rawValue, key: "headlineSize") }
    }
    @Published var timestamps: Bool { didSet { save(timestamps, was: oldValue, key: "timestamps") } }
    @Published var lineLimit: Int { didSet { save(lineLimit, was: oldValue, key: "lineLimit") } }
    @Published var externalSafari: Bool { didSet { save(externalSafari, was: oldValue, key: "externalSafari") } }

    private let defaults = UserDefaults.standard

    init() {
        defaults.register(defaults: [
            "source": Outlet.bbc.rawValue, "refreshMinutes": 5, "wifiOnly": false,
            "awake": true, "motion": true, "crossfade": true, "night": false,
            "dim": 0.35, "clock": false, "headlineSize": HeadlineSize.standard.rawValue,
            "timestamps": false, "lineLimit": 3, "externalSafari": false
        ])
        source = defaults.string(forKey: "source").flatMap(Outlet.init(rawValue:)) ?? .bbc
        refreshMinutes = defaults.integer(forKey: "refreshMinutes")
        wifiOnly = defaults.bool(forKey: "wifiOnly")
        awake = defaults.bool(forKey: "awake")
        motion = defaults.bool(forKey: "motion")
        crossfade = defaults.bool(forKey: "crossfade")
        night = defaults.bool(forKey: "night")
        dim = defaults.double(forKey: "dim")
        clock = defaults.bool(forKey: "clock")
        headlineSize = defaults.string(forKey: "headlineSize").flatMap(HeadlineSize.init(rawValue:)) ?? .standard
        timestamps = defaults.bool(forKey: "timestamps")
        lineLimit = defaults.integer(forKey: "lineLimit")
        externalSafari = defaults.bool(forKey: "externalSafari")
    }

    private func save<Value: Equatable>(_ value: Value, was previous: Value, key: String) {
        guard value != previous else { return }
        defaults.set(value, forKey: key)
        AnalyticsService.settingChanged(key, value: String(describing: value))
    }

    func reset() {
        source = .bbc
        refreshMinutes = 5
        wifiOnly = false
        awake = true
        motion = true
        crossfade = true
        night = false
        dim = 0.35
        clock = false
        headlineSize = .standard
        timestamps = false
        lineLimit = 3
        externalSafari = false
    }
}

struct SettingsView: View {
    @ObservedObject var preferences: Preferences
    let refresh: () -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var showReset = false
    @State private var viewedAbout = false

    var body: some View {
        NavigationStack {
            Form {
                Section("News Source") {
                    Picker("Outlet", selection: $preferences.source) {
                        ForEach(Outlet.allCases) { Text($0.rawValue).tag($0) }
                    }
                }
                Section("Refresh") {
                    Picker("Refresh Interval", selection: $preferences.refreshMinutes) {
                        ForEach([1, 5, 15, 30, 60], id: \.self) { minutes in
                            Text("\(minutes) min").tag(minutes)
                        }
                    }
                    Toggle("Wi-Fi Only", isOn: $preferences.wifiOnly)
                    Button("Refresh Now") {
                        refresh()
                        dismiss()
                    }
                }
                Section("Ambient Display") {
                    Toggle("Keep Screen Awake", isOn: $preferences.awake)
                    Toggle("Slow Photo Motion", isOn: $preferences.motion)
                    Toggle("Crossfade Transitions", isOn: $preferences.crossfade)
                    Toggle("Night Dim Mode", isOn: $preferences.night)
                    if preferences.night {
                        Slider(value: $preferences.dim, in: 0.1...0.75, step: 0.05) {
                            Text("Screen Dimming")
                        } minimumValueLabel: {
                            Image(systemName: "sun.max")
                        } maximumValueLabel: {
                            Image(systemName: "moon")
                        }
                        .accessibilityValue("\(Int(preferences.dim * 100)) percent")
                    }
                    Toggle("Clock Overlay", isOn: $preferences.clock)
                }
                Section("Typography & Captions") {
                    Picker("Headline Text Size", selection: $preferences.headlineSize) {
                        ForEach(HeadlineSize.allCases) { Text($0.rawValue).tag($0) }
                    }
                    Toggle("Show Timestamp", isOn: $preferences.timestamps)
                    Picker("Headline Max Lines", selection: $preferences.lineLimit) {
                        ForEach([2, 3, 4], id: \.self) { Text("\($0)").tag($0) }
                    }
                    Picker("Open Articles In", selection: $preferences.externalSafari) {
                        Text("In-App Safari").tag(false)
                        Text("External Safari").tag(true)
                    }
                }
                Section("About Three News") {
                    LabeledContent("Version", value: version)
                        .onAppear {
                            guard !viewedAbout else { return }
                            viewedAbout = true
                            AnalyticsService.screen(.about)
                        }
                    Text("Three News is an independent app. It is not affiliated with, sponsored by, or endorsed by BBC News, ABC News, Sky News, Ars Technica, WIRED, or any other news organization.")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                    Link("Privacy Policy", destination: URL(string: "https://elliptic1.github.io/Three-News/privacy-policy.html")!)
                    Link("Support", destination: URL(string: "https://elliptic1.github.io/Three-News/")!)
                    Link("elliptic1@gmail.com", destination: URL(string: "mailto:elliptic1@gmail.com")!)
                }
                Section {
                    Button("Reset to Defaults", role: .destructive) { showReset = true }
                }
            }
            .navigationTitle("Settings")
            .toolbar {
                ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } }
            }
            .confirmationDialog("Reset all display and feed settings?", isPresented: $showReset, titleVisibility: .visible) {
                Button("Reset to Defaults", role: .destructive) { preferences.reset() }
            }
        }
        .tint(Color(red: 1, green: 0.53, blue: 0.45))
        .onAppear { AnalyticsService.screen(.settings) }
    }

    private var version: String {
        let version = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "1.0"
        let build = Bundle.main.object(forInfoDictionaryKey: "CFBundleVersion") as? String ?? "1"
        return "\(version) (\(build))"
    }
}
