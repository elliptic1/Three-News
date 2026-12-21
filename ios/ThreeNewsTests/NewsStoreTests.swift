import XCTest
@testable import ThreeNews

final class NewsStoreTests: XCTestCase {
    @MainActor
    func testFailedRefreshPreservesEditionAcrossLaunchesAndOutletChanges() async throws {
        let name = UUID().uuidString
        let cache = FileManager.default.temporaryDirectory.appendingPathComponent(name)
        let defaults = try XCTUnwrap(UserDefaults(suiteName: name))
        defer {
            defaults.removePersistentDomain(forName: name)
            try? FileManager.default.removeItem(at: cache)
        }

        let stories = (1...4).map { Story(title: "Headline \($0)", link: URL(string: "https://example.com/\($0)")!,
                                         date: nil, images: []) }
        let online = NewsStore(cache: cache, defaults: defaults) { _, _ in stories }
        await online.refresh(source: .bbc, advance: false, wifiOnly: false)
        let saved = try XCTUnwrap(online.edition)
        XCTAssertEqual(saved.stories, Array(stories.prefix(3)))

        let offline = NewsStore(cache: cache, defaults: defaults) { _, _ in
            throw URLError(.notConnectedToInternet)
        }
        await offline.refresh(source: .bbc, advance: false, wifiOnly: false)
        XCTAssertEqual(offline.edition, saved)
        switch offline.status {
        case .offline, .failed: break
        default: XCTFail("Expected a saved-headlines status")
        }
        await offline.refresh(source: .wired, advance: false, wifiOnly: false)
        XCTAssertEqual(offline.edition, saved)
    }

    @MainActor
    func testRotateAdvancesPastAnUnavailableOutlet() async throws {
        let name = UUID().uuidString
        let cache = FileManager.default.temporaryDirectory.appendingPathComponent(name)
        let defaults = try XCTUnwrap(UserDefaults(suiteName: name))
        defer {
            defaults.removePersistentDomain(forName: name)
            try? FileManager.default.removeItem(at: cache)
        }

        let store = NewsStore(cache: cache, defaults: defaults) { url, _ in
            if url == Outlet.abc.feedURL { throw URLError(.timedOut) }
            return [Story(title: "Headline", link: url, date: nil, images: [])]
        }
        await store.refresh(source: .rotate, advance: false, wifiOnly: false)
        XCTAssertEqual(store.edition?.outlet, .bbc)
        await store.refresh(source: .rotate, advance: true, wifiOnly: false)
        XCTAssertEqual(store.edition?.outlet, .bbc)
        await store.refresh(source: .rotate, advance: true, wifiOnly: false)
        XCTAssertEqual(store.edition?.outlet, .sky)
    }
}
