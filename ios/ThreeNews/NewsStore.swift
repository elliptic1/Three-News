import Foundation
import ImageIO
import Network
import OSLog
import UIKit

enum DisplayStatus {
    case refreshing, current, offline, wifiRequired, failed
}

struct Edition: Codable, Equatable {
    let outlet: Outlet
    let stories: [Story]
    let fetchedAt: Date
}

@MainActor
final class NewsStore: ObservableObject {
    @Published private(set) var edition: Edition?
    @Published private(set) var status: DisplayStatus = .refreshing

    private var rotationCursor: Outlet?
    private let monitor = NWPathMonitor()
    private let cache: URL
    private let defaults: UserDefaults
    private let fetch: (URL, Bool) async throws -> [Story]
    private let logger = Logger(subsystem: "com.tbse.threenews", category: "Feed")

    init(cache: URL = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("Editions", isDirectory: true),
         defaults: UserDefaults = .standard,
         fetch: @escaping (URL, Bool) async throws -> [Story] = NewsNetwork.fetchFeed) {
        self.cache = cache
        self.defaults = defaults
        self.fetch = fetch
        monitor.start(queue: DispatchQueue(label: "ThreeNews.Network"))
    }

    deinit { monitor.cancel() }

    func refresh(source: Outlet, advance: Bool, wifiOnly: Bool) async {
        let previous = edition?.outlet
        let outlet: Outlet
        if source == .rotate {
            let current = rotationCursor ?? previous ?? lastOutlet() ?? .bbc
            let index = Outlet.feeds.firstIndex(of: current) ?? 0
            outlet = advance ? Outlet.feeds[(index + 1) % Outlet.feeds.count] : current
            rotationCursor = outlet
        } else {
            rotationCursor = nil
            outlet = source
            if previous != outlet, let saved = read(outlet) { edition = saved }
        }
        if edition == nil { edition = read(outlet) ?? mostRecent() }
        status = .refreshing
        if wifiOnly {
            if monitor.currentPath.status != .satisfied {
                try? await Task.sleep(nanoseconds: 350_000_000)
            }
            guard !Task.isCancelled else { return }
            let path = monitor.currentPath
            guard path.status == .satisfied, path.usesInterfaceType(.wifi) else {
                status = path.status == .satisfied ? .wifiRequired : .offline
                return
            }
        }
        guard let url = outlet.feedURL else { return }
        do {
            let result = try await fetch(url, wifiOnly)
            try Task.checkCancellation()
            guard !result.isEmpty else { throw FeedError.emptyFeed }
            let next = Edition(outlet: outlet, stories: Array(result.prefix(3)), fetchedAt: .now)
            edition = next
            status = .current
            write(next)
            defaults.set(outlet.rawValue, forKey: "lastOutlet")
            logger.info("Loaded \(next.stories.count) headlines from \(outlet.rawValue, privacy: .public)")
        } catch {
            guard !Task.isCancelled else { return }
            status = monitor.currentPath.status == .satisfied ? .failed : .offline
            logger.warning("Refresh failed for \(outlet.rawValue, privacy: .public): \(error.localizedDescription, privacy: .public)")
        }
    }

    private func cacheURL(_ outlet: Outlet) -> URL {
        cache.appendingPathComponent(outlet.rawValue).appendingPathExtension("json")
    }

    private func read(_ outlet: Outlet) -> Edition? {
        guard let data = try? Data(contentsOf: cacheURL(outlet)) else { return nil }
        return try? JSONDecoder().decode(Edition.self, from: data)
    }

    private func mostRecent() -> Edition? {
        Outlet.feeds.compactMap(read).max { $0.fetchedAt < $1.fetchedAt }
    }

    private func lastOutlet() -> Outlet? {
        defaults.string(forKey: "lastOutlet").flatMap(Outlet.init(rawValue:))
    }

    private func write(_ edition: Edition) {
        do {
            try FileManager.default.createDirectory(at: cache, withIntermediateDirectories: true)
            try JSONEncoder().encode(edition).write(to: cacheURL(edition.outlet), options: .atomic)
            var directory = cache
            var resourceValues = URLResourceValues()
            resourceValues.isExcludedFromBackup = true
            try directory.setResourceValues(resourceValues)
        } catch {
            logger.warning("Unable to cache the feed: \(error.localizedDescription, privacy: .public)")
        }
    }
}

enum NewsNetwork {
    private static let wifiSession: URLSession = {
        let configuration = URLSessionConfiguration.default
        configuration.allowsCellularAccess = false
        return URLSession(configuration: configuration)
    }()

    static func session(wifiOnly: Bool) -> URLSession { wifiOnly ? wifiSession : .shared }

    static func fetchFeed(_ url: URL, wifiOnly: Bool) async throws -> [Story] {
        let request = URLRequest(url: url, cachePolicy: .reloadRevalidatingCacheData, timeoutInterval: 20)
        let (data, response) = try await session(wifiOnly: wifiOnly).data(for: request)
        try validate(response)
        return try RSSParser.parse(data, base: response.url ?? url)
    }

    static func validate(_ response: URLResponse) throws {
        guard response.url?.scheme == "https" else { throw FeedError.insecureResponse }
        guard let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode) else {
            throw FeedError.invalidResponse
        }
    }
}

actor StoryPhotos {
    static let shared = StoryPhotos()
    private let logger = Logger(subsystem: "com.tbse.threenews", category: "Photo")
    private let cache = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0]
        .appendingPathComponent("StoryPhotos", isDirectory: true)
    private let fileLimit = 45

    func photo(for story: Story, wifiOnly: Bool) async -> UIImage? {
        let key = story.link.absoluteString + "\n" + story.images.map(\.absoluteString).joined(separator: "\n")
        // Use a stable filename without placing article URLs on disk.
        var hash: UInt64 = 14_695_981_039_346_656_037
        for byte in key.utf8 { hash = (hash ^ UInt64(byte)) &* 1_099_511_628_211 }
        let file = cache.appendingPathComponent(String(hash, radix: 16)).appendingPathExtension("jpg")
        if let data = try? Data(contentsOf: file), let image = UIImage(data: data) { return image }
        for url in story.images {
            guard !Task.isCancelled else { return nil }
            do {
                var request = URLRequest(url: url, timeoutInterval: 12)
                request.setValue("image/avif,image/webp,image/*,*/*;q=0.5", forHTTPHeaderField: "Accept")
                let (data, response) = try await NewsNetwork.session(wifiOnly: wifiOnly).data(for: request)
                try Task.checkCancellation()
                try NewsNetwork.validate(response)
                guard let source = CGImageSourceCreateWithData(data as CFData, nil),
                      let thumbnail = CGImageSourceCreateThumbnailAtIndex(source, 0, [
                        kCGImageSourceCreateThumbnailFromImageAlways: true,
                        kCGImageSourceCreateThumbnailWithTransform: true,
                        kCGImageSourceThumbnailMaxPixelSize: 1800
                      ] as CFDictionary), thumbnail.width >= 100, thumbnail.height >= 65 else { continue }
                let image = UIImage(cgImage: thumbnail)
                if let jpeg = image.jpegData(compressionQuality: 0.86) {
                    save(jpeg, to: file)
                }
                logger.info("Loaded HTTPS photo from \(url.host ?? "", privacy: .public)")
                return image
            } catch {
                continue
            }
        }
        return nil
    }

    private func save(_ data: Data, to file: URL) {
        let manager = FileManager.default
        do {
            try manager.createDirectory(at: cache, withIntermediateDirectories: true)
            try data.write(to: file, options: .atomic)
            let files = try manager.contentsOfDirectory(at: cache, includingPropertiesForKeys: [.contentModificationDateKey])
            let dated = files.map { file in
                (file, (try? file.resourceValues(forKeys: [.contentModificationDateKey]).contentModificationDate) ?? .distantPast)
            }
            for (oldFile, _) in dated.sorted(by: { $0.1 > $1.1 }).dropFirst(fileLimit) {
                try? manager.removeItem(at: oldFile)
            }
        } catch {
            logger.warning("Unable to cache a story photo: \(error.localizedDescription, privacy: .public)")
        }
    }
}
