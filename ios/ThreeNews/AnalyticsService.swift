import FirebaseAnalytics
import FirebaseCore
import Foundation
import OSLog
import UIKit

final class ThreeNewsAppDelegate: NSObject, UIApplicationDelegate {
    func application(_ application: UIApplication,
                     didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        AnalyticsService.configure()
        return true
    }
}

enum AnalyticsService {
    enum Screen: String {
        case newsDisplay = "news_display"
        case settings
        case about
    }

    private static let logger = Logger(subsystem: "com.tbse.threenews", category: "Analytics")

    static func configure() {
        guard FirebaseApp.app() == nil else { return }
        guard let path = Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist") else {
            logger.notice("Firebase Analytics disabled: GoogleService-Info.plist is absent")
            return
        }
        guard let options = FirebaseOptions(contentsOfFile: path),
              options.bundleID == Bundle.main.bundleIdentifier, !options.googleAppID.isEmpty else {
            logger.error("Firebase Analytics disabled: invalid configuration for this bundle")
            return
        }
        FirebaseApp.configure()
        logger.notice("Firebase Analytics configured")
    }

    static func screen(_ screen: Screen) {
        log(AnalyticsEventScreenView, [
            AnalyticsParameterScreenName: screen.rawValue,
            AnalyticsParameterScreenClass: screen.rawValue
        ])
    }

    static func storyOpened(source: Outlet, position: Int, externalSafari: Bool) {
        log("story_opened", [
            "source": source.rawValue,
            "position": position,
            "open_mode": externalSafari ? "external_safari" : "in_app_safari"
        ])
    }

    static func sourceChanged(_ source: Outlet) {
        log("source_changed", ["source": source.rawValue, "rotate_all": source == .rotate ? 1 : 0])
    }

    static func manualRefresh(source: Outlet) {
        log("manual_refresh", ["source": source.rawValue])
    }

    static func settingChanged(_ setting: String, value: String) {
        log("setting_changed", ["setting": setting, "value": value])
    }

    private static func log(_ name: String, _ parameters: [String: Any]) {
        guard FirebaseApp.app() != nil else { return }
        Analytics.logEvent(name, parameters: parameters)
    }
}
