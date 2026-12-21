import SafariServices
import SwiftUI

@main
struct ThreeNewsApp: App {
    @UIApplicationDelegateAdaptor(ThreeNewsAppDelegate.self) private var appDelegate

    var body: some Scene {
        WindowGroup {
            HeadlinesView()
                .preferredColorScheme(.dark)
        }
    }
}

private struct RefreshSchedule: Equatable {
    let active: Bool
    let source: Outlet
    let minutes: Int
    let wifiOnly: Bool
    let request: Int
}

private struct HeadlineArticle: Identifiable {
    let id: URL
}

struct HeadlinesView: View {
    @StateObject private var preferences = Preferences()
    @StateObject private var store = NewsStore()
    @Environment(\.openURL) private var openURL
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var showSettings = false
    @State private var article: HeadlineArticle?
    @State private var refreshRequest = 0
    @State private var handledRequest = 0

    private var schedule: RefreshSchedule {
        RefreshSchedule(active: scenePhase == .active, source: preferences.source,
                        minutes: preferences.refreshMinutes, wifiOnly: preferences.wifiOnly, request: refreshRequest)
    }

    var body: some View {
        GeometryReader { safeArea in
            GeometryReader { screen in
                if let edition = store.edition {
                    panes(edition, size: screen.size, insets: safeArea.safeAreaInsets)
                } else {
                    emptyDisplay
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                }
            }
            .background(Color(red: 0.07, green: 0.12, blue: 0.2))
            .ignoresSafeArea()
            .overlay {
                if preferences.night {
                    Color.black.opacity(preferences.dim)
                        .ignoresSafeArea()
                        .allowsHitTesting(false)
                }
            }
            .overlay(alignment: .top) { controls }
        }
        .statusBarHidden(!showSettings && article == nil)
        .persistentSystemOverlays(.hidden)
        .sheet(isPresented: $showSettings, onDismiss: logDisplay) {
            SettingsView(preferences: preferences, refresh: requestRefresh)
        }
        .sheet(item: $article, onDismiss: logDisplay) { SafariArticle(url: $0.id).ignoresSafeArea() }
        .task(id: schedule) { await runSchedule(schedule) }
        .onAppear {
            updateIdleTimer()
            logDisplay()
        }
        .onChange(of: scenePhase) { _ in updateIdleTimer() }
        .onChange(of: preferences.awake) { _ in updateIdleTimer() }
        .onDisappear { UIApplication.shared.isIdleTimerDisabled = false }
    }

    private func logDisplay() {
        AnalyticsService.screen(.newsDisplay)
    }

    private func requestRefresh() {
        AnalyticsService.manualRefresh(source: preferences.source)
        refreshRequest += 1
    }

    private func runSchedule(_ schedule: RefreshSchedule) async {
        guard schedule.active else { return }
        let advance = handledRequest != schedule.request
        handledRequest = schedule.request
        await store.refresh(source: schedule.source, advance: advance, wifiOnly: schedule.wifiOnly)
        while !Task.isCancelled {
            do {
                try await Task.sleep(nanoseconds: UInt64(max(1, schedule.minutes)) * 60_000_000_000)
            } catch {
                return
            }
            guard !Task.isCancelled else { return }
            await store.refresh(source: schedule.source, advance: true, wifiOnly: schedule.wifiOnly)
        }
    }

    private func updateIdleTimer() {
        UIApplication.shared.isIdleTimerDisabled = scenePhase == .active && preferences.awake
    }

    private func panes(_ edition: Edition, size: CGSize, insets: EdgeInsets) -> some View {
        let landscape = size.width > size.height
        let leadWidth = (size.width - 1) * 0.59
        let fade = preferences.crossfade && !reduceMotion ? Animation.easeInOut(duration: 0.5) : nil
        return Group {
            if landscape {
                HStack(spacing: 1) {
                    pane(0, in: edition, large: true, leading: insets.leading, trailing: 0, bottom: insets.bottom)
                        .frame(width: leadWidth)
                    VStack(spacing: 1) {
                        pane(1, in: edition, large: false, leading: 0, trailing: insets.trailing, bottom: 0)
                        pane(2, in: edition, large: false, leading: 0, trailing: insets.trailing, bottom: insets.bottom)
                    }
                }
            } else {
                VStack(spacing: 1) {
                    ForEach(0..<3) { index in
                        pane(index, in: edition, large: false, leading: insets.leading, trailing: insets.trailing,
                             bottom: index == 2 ? insets.bottom : 0)
                    }
                }
            }
        }
        .frame(width: size.width, height: size.height)
        .background(.black)
        .animation(fade, value: edition.stories)
    }

    private func pane(_ index: Int, in edition: Edition, large: Bool, leading: CGFloat,
                      trailing: CGFloat, bottom: CGFloat) -> some View {
        Group {
            if edition.stories.indices.contains(index) {
                let story = edition.stories[index]
                Button {
                    AnalyticsService.storyOpened(source: edition.outlet, position: index + 1,
                                                 externalSafari: preferences.externalSafari)
                    if preferences.externalSafari { openURL(story.link) }
                    else { article = HeadlineArticle(id: story.link) }
                } label: {
                    StoryPane(story: story, outlet: edition.outlet, preferences: preferences,
                              index: index, large: large, leading: leading, trailing: trailing, bottom: bottom)
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("story-\(index + 1)")
                .id(story)
                .transition(.opacity)
            } else {
                LinearGradient(colors: [Color(red: 0.13, green: 0.24, blue: 0.39), .black],
                               startPoint: .topLeading, endPoint: .bottomTrailing)
                    .accessibilityHidden(true)
            }
        }
    }

    private var controls: some View {
        HStack(alignment: .top, spacing: 9) {
            VStack(alignment: .leading, spacing: 6) {
                if preferences.clock {
                    TimelineView(.everyMinute) { context in
                        Label {
                            Text(context.date, format: .dateTime.hour().minute())
                                .monospacedDigit()
                        } icon: {
                            Image(systemName: "clock")
                        }
                        .font(.system(size: 15, weight: .semibold))
                        .padding(.horizontal, 12)
                        .frame(height: 36)
                        .background(.black.opacity(0.65), in: Capsule())
                        .accessibilityIdentifier("display-clock")
                    }
                }
                if let label = statusText, store.edition != nil {
                    Text(label)
                        .font(.caption.weight(.semibold))
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(.black.opacity(0.72), in: Capsule())
                        .accessibilityIdentifier("feed-status")
                }
            }
            Spacer()
            control("Refresh", icon: "arrow.clockwise", action: requestRefresh)
            control("Settings", icon: "gearshape") { showSettings = true }
        }
        .foregroundStyle(.white)
        .padding(.horizontal, 14)
        .padding(.top, 9)
    }

    private func control(_ title: String, icon: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: icon)
                .font(.system(size: 17, weight: .semibold))
                .frame(width: 44, height: 44)
                .background(.black.opacity(0.64), in: Circle())
                .overlay { Circle().strokeBorder(.white.opacity(0.22), lineWidth: 1) }
        }
        .buttonStyle(.plain)
        .accessibilityLabel(title)
    }

    private var statusText: String? {
        switch store.status {
        case .refreshing, .current: return nil
        case .offline: return store.edition == nil ? "You’re offline" : "Offline · Saved headlines"
        case .wifiRequired: return "Waiting for Wi-Fi"
        case .failed: return store.edition == nil ? "Feed unavailable" : "Refresh failed · Saved headlines"
        }
    }

    private var emptyDisplay: some View {
        VStack(spacing: 14) {
            Image(systemName: "newspaper")
                .font(.system(size: 32, weight: .light))
                .foregroundStyle(.secondary)
            Text("Three News").font(.largeTitle.bold())
            if let statusText {
                Text(statusText).foregroundStyle(.secondary)
                Button("Try Again", action: requestRefresh)
                    .buttonStyle(.borderedProminent)
                    .tint(Color(red: 0.66, green: 0.24, blue: 0.19))
            } else {
                ProgressView("Loading headlines")
            }
        }
        .multilineTextAlignment(.center)
        .padding(24)
    }
}

private struct PhotoRequest: Equatable {
    let story: Story
    let wifiOnly: Bool
}

private struct StoryPane: View {
    let story: Story
    let outlet: Outlet
    @ObservedObject var preferences: Preferences
    let index: Int
    let large: Bool
    let leading: CGFloat
    let trailing: CGFloat
    let bottom: CGFloat

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.scenePhase) private var scenePhase
    @ScaledMetric(relativeTo: .title2) private var textScale: CGFloat = 1
    @State private var image: UIImage?
    @State private var zoomed = false

    private var animated: Bool { preferences.motion && !reduceMotion && scenePhase == .active }

    var body: some View {
        GeometryReader { pane in
            let typeSize = headlineFontSize(pane.size)
            ZStack(alignment: .bottomLeading) {
                LinearGradient(colors: backdrop, startPoint: .topLeading, endPoint: .bottomTrailing)
                if let image {
                    Image(uiImage: image)
                        .resizable()
                        .scaledToFill()
                        .frame(width: pane.size.width, height: pane.size.height)
                        .scaleEffect(zoomed ? 1.10 : 1.0, anchor: index == 1 ? .bottomLeading : .topTrailing)
                        .clipped()
                        .transition(.opacity)
                        .accessibilityHidden(true)
                }
                LinearGradient(stops: [
                    .init(color: .black.opacity(0.05), location: 0),
                    .init(color: .clear, location: 0.23),
                    .init(color: .black.opacity(0.47), location: 0.56),
                    .init(color: .black.opacity(0.91), location: 1)
                ], startPoint: .top, endPoint: .bottom)
                VStack(alignment: .leading, spacing: min(9, typeSize * 0.22)) {
                    HStack(spacing: 8) {
                        Capsule()
                            .fill(Color(red: 1, green: 0.43, blue: 0.36))
                            .frame(width: 14, height: 2)
                            .accessibilityHidden(true)
                        Text(outlet.rawValue)
                            .font(.system(size: min(18, max(12, typeSize * 0.44)), weight: .semibold))
                        if preferences.timestamps, let date = story.date {
                            Text("·").accessibilityHidden(true)
                            Text(date, format: .dateTime.month(.abbreviated).day().hour().minute())
                                .font(.caption)
                                .lineLimit(1)
                        }
                    }
                    .foregroundStyle(.white.opacity(0.95))
                    Text(story.title)
                        .font(.system(size: typeSize, weight: .bold))
                        .tracking(-0.025 * typeSize)
                        .lineLimit(preferences.lineLimit)
                        .minimumScaleFactor(0.72)
                        .foregroundStyle(.white)
                        .fixedSize(horizontal: false, vertical: true)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.leading, leading + (large ? 30 : 20))
                .padding(.trailing, trailing + 20)
                .padding(.bottom, bottom + (large ? 28 : 17))
            }
            .contentShape(Rectangle())
            .clipped()
        }
        .accessibilityElement(children: .combine)
        .task(id: PhotoRequest(story: story, wifiOnly: preferences.wifiOnly)) {
            let loaded = await StoryPhotos.shared.photo(for: story, wifiOnly: preferences.wifiOnly)
            guard !Task.isCancelled else { return }
            withAnimation(preferences.crossfade && !reduceMotion ? .easeInOut(duration: 0.55) : nil) {
                if let loaded { image = loaded }
            }
        }
        .task(id: animated && image != nil) {
            if animated && image != nil {
                withAnimation(.easeInOut(duration: 23).repeatForever(autoreverses: true)) { zoomed = true }
            } else {
                withAnimation(.easeOut(duration: 0.3)) { zoomed = false }
            }
        }
    }

    private var backdrop: [Color] {
        let palettes: [[Color]] = [
            [Color(red: 0.18, green: 0.34, blue: 0.52), Color(red: 0.07, green: 0.12, blue: 0.21)],
            [Color(red: 0.24, green: 0.34, blue: 0.40), Color(red: 0.09, green: 0.13, blue: 0.19)],
            [Color(red: 0.26, green: 0.27, blue: 0.39), Color(red: 0.09, green: 0.12, blue: 0.23)]
        ]
        return palettes[index]
    }

    private func headlineFontSize(_ size: CGSize) -> CGFloat {
        let baseline = large ? min(55, max(25, size.width * 0.075))
            : min(36, max(19, size.width * 0.065))
        let maximum = max(19, size.height * 0.22)
        return min(maximum, baseline * preferences.headlineSize.multiplier * min(1.8, textScale))
    }
}

private struct SafariArticle: UIViewControllerRepresentable {
    let url: URL

    func makeUIViewController(context: Context) -> SFSafariViewController {
        SFSafariViewController(url: url)
    }

    func updateUIViewController(_ controller: SFSafariViewController, context: Context) {}
}
