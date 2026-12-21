import Foundation

enum Outlet: String, CaseIterable, Codable, Identifiable {
    case bbc = "BBC News"
    case abc = "ABC News"
    case sky = "Sky News"
    case ars = "Ars Technica"
    case wired = "WIRED"
    case rotate = "Rotate All Outlets"

    var id: String { rawValue }
    static let feeds: [Outlet] = [.bbc, .abc, .sky, .ars, .wired]

    var feedURL: URL? {
        let address: String
        switch self {
        case .bbc: address = "https://feeds.bbci.co.uk/news/rss.xml"
        case .abc: address = "https://abcnews.go.com/abcnews/topstories"
        case .sky: address = "https://feeds.skynews.com/feeds/rss/world.xml"
        case .ars: address = "https://feeds.arstechnica.com/arstechnica/index"
        case .wired: address = "https://www.wired.com/feed/rss"
        case .rotate: return nil
        }
        return URL(string: address)
    }
}

struct Story: Codable, Identifiable, Hashable {
    let title: String
    let link: URL
    let date: Date?
    let images: [URL]
    var id: URL { link }
}

enum FeedError: Error {
    case invalidFeed, emptyFeed, insecureResponse, invalidResponse
}

final class RSSParser: NSObject, XMLParserDelegate {
    private struct ImageCandidate {
        let url: URL
        let priority: Int
        let width: Int
    }

    private struct Entry {
        var title = ""
        var link: URL?
        var date: Date?
        var images: [ImageCandidate] = []
    }

    private struct Element {
        let name: String
        let base: URL
        var text = ""
    }

    private let base: URL
    private var entry: Entry?
    private var entryDepth = 0
    private var stack: [Element] = []
    private var stories: [Story] = []

    private let rssDate: DateFormatter = {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        return formatter
    }()

    private init(base: URL) { self.base = base }

    static func parse(_ data: Data, base: URL) throws -> [Story] {
        let reader = RSSParser(base: base)
        let parser = XMLParser(data: data)
        parser.delegate = reader
        parser.shouldResolveExternalEntities = false
        guard parser.parse() else { throw parser.parserError ?? FeedError.invalidFeed }
        guard !reader.stories.isEmpty else { throw FeedError.emptyFeed }
        return reader.stories
    }

    func parser(_ parser: XMLParser, didStartElement elementName: String, namespaceURI: String?,
                qualifiedName: String?, attributes: [String: String]) {
        let name = elementName.lowercased()
        let parentBase = stack.last?.base ?? base
        let elementBase = attributes["xml:base"]
            .flatMap { URL(string: $0, relativeTo: parentBase)?.absoluteURL } ?? parentBase
        stack.append(Element(name: name, base: elementBase))

        if entry == nil, (name == "item" || name == "entry") {
            entry = Entry()
            entryDepth = stack.count
            return
        }
        guard entry != nil else { return }

        let type = attributes["type"]?.lowercased()
        switch name {
        case "link" where stack.count == entryDepth + 1:
            if [nil, "alternate"].contains(attributes["rel"]), let href = attributes["href"] {
                entry?.link = webURL(href, relativeTo: elementBase)
            }
        case "media:content":
            if (type == nil && [nil, "image"].contains(attributes["medium"])) || type?.hasPrefix("image/") == true {
                addImage(attributes["url"], priority: 5, width: attributes["width"], base: elementBase)
            }
        case "enclosure":
            if type?.hasPrefix("image/") == true || (type == nil && isImagePath(attributes["url"])) {
                addImage(attributes["url"], priority: 4, base: elementBase)
            }
        case "media:thumbnail":
            addImage(attributes["url"], priority: 3, width: attributes["width"], base: elementBase)
        case "itunes:image":
            addImage(attributes["href"], priority: 2, base: elementBase)
        case "img" where stack.dropLast().contains(where: { Self.htmlFields.contains($0.name) }):
            addImage(attributes["src"] ?? attributes["data-src"], priority: 1, width: attributes["width"], base: elementBase)
        default:
            break
        }
    }

    func parser(_ parser: XMLParser, foundCharacters string: String) {
        guard !stack.isEmpty else { return }
        stack[stack.count - 1].text += string
    }

    func parser(_ parser: XMLParser, foundCDATA CDATABlock: Data) {
        self.parser(parser, foundCharacters: String(decoding: CDATABlock, as: UTF8.self))
    }

    func parser(_ parser: XMLParser, didEndElement elementName: String, namespaceURI: String?,
                qualifiedName: String?) {
        guard let element = stack.popLast(), entry != nil else { return }
        let text = element.text.trimmingCharacters(in: .whitespacesAndNewlines)
        if stack.count == entryDepth {
            switch element.name {
            case "title":
                let plain = text.replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression)
                entry?.title = decodeHTML(plain).split(whereSeparator: \.isWhitespace).joined(separator: " ")
            case "link":
                if !text.isEmpty { entry?.link = webURL(text, relativeTo: element.base) ?? entry?.link }
            case "pubdate", "published", "dc:date", "updated":
                if element.name != "updated" || entry?.date == nil {
                    entry?.date = parseDate(text) ?? entry?.date
                }
            case let name where Self.htmlFields.contains(name):
                for match in Self.imageTags.matches(in: text, range: NSRange(text.startIndex..., in: text)) {
                    for index in 1..<match.numberOfRanges {
                        if let range = Range(match.range(at: index), in: text) {
                            addImage(String(text[range]), priority: 1, base: element.base)
                            break
                        }
                    }
                }
            default:
                break
            }
        } else if stack.count == entryDepth - 1, let current = entry {
            defer { entry = nil }
            guard let link = current.link, !current.title.isEmpty,
                  !stories.contains(where: { $0.link == link }) else { return }
            let ranked = current.images.enumerated().sorted { lhs, rhs in
                if lhs.element.priority != rhs.element.priority { return lhs.element.priority > rhs.element.priority }
                if lhs.element.width != rhs.element.width { return lhs.element.width > rhs.element.width }
                return lhs.offset < rhs.offset
            }
            var used: Set<URL> = []
            let images = ranked.map(\.element.url).filter { used.insert($0).inserted }
            // ABC inserts a permanent link to its television stream among its stories.
            if current.title.caseInsensitiveCompare("LIVE: ABC News Live") == .orderedSame,
               link.host == "abcnews.com" || link.host == "abcnews.go.com" {
                return
            }
            stories.append(Story(title: current.title, link: link, date: current.date, images: images))
        } else if !stack.isEmpty {
            // Atom XHTML titles can put their text inside child elements.
            stack[stack.count - 1].text += element.text
        }
    }

    private static let htmlFields: Set<String> = ["description", "content:encoded", "content", "summary"]
    private static let imageTags = try! NSRegularExpression(
        pattern: #"<img\b[^>]*?\s(?:src|data-src)\s*=\s*(?:"([^"]+)"|'([^']+)'|([^\s>]+))"#,
        options: .caseInsensitive
    )

    private func addImage(_ value: String?, priority: Int, width: String? = nil, base: URL) {
        guard let value, var url = webURL(decodeHTML(value), relativeTo: base),
              var components = URLComponents(url: url, resolvingAgainstBaseURL: true) else { return }
        let path = url.path.lowercased()
        let fileName = url.deletingPathExtension().lastPathComponent.lowercased()
        let markers = fileName.split(whereSeparator: { !$0.isLetter && !$0.isNumber })
        let size = width.flatMap(Int.init) ?? 0
        guard !path.contains("/logos/"), !markers.contains("logo"), !markers.contains("pixel"),
              size == 0 || size >= 80 else { return }
        if components.scheme == "http" {
            components.scheme = "https"
            if components.port == 80 { components.port = nil }
            guard let upgraded = components.url else { return }
            url = upgraded
        }
        // BBC supplies a 240-pixel thumbnail URL. Its image service exposes the
        // same crop at larger widths. Keep the supplied URL as a fallback.
        if let host = url.host, host == "ichef.bbci.co.uk", size > 0, size < 1536,
           var image = URLComponents(url: url, resolvingAgainstBaseURL: false) {
            let prefix = "/ace/standard/\(size)/"
            if image.path.hasPrefix(prefix) {
                image.path = "/ace/standard/1536/" + image.path.dropFirst(prefix.count)
                if let large = image.url {
                    entry?.images.append(ImageCandidate(url: large, priority: priority, width: 1536))
                }
            }
        }
        entry?.images.append(ImageCandidate(url: url, priority: priority, width: size))
    }

    private func webURL(_ value: String, relativeTo base: URL) -> URL? {
        let trimmed = value.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, let url = URL(string: trimmed, relativeTo: base)?.absoluteURL,
              let scheme = url.scheme?.lowercased(), ["https", "http"].contains(scheme), url.host != nil,
              url.user == nil, url.password == nil else { return nil }
        return url
    }

    private func isImagePath(_ value: String?) -> Bool {
        guard let value, let url = URL(string: value) else { return false }
        return ["jpg", "jpeg", "png", "gif", "webp", "avif", "heic"].contains(url.pathExtension.lowercased())
    }

    private func parseDate(_ value: String) -> Date? {
        let iso = ISO8601DateFormatter()
        if let date = iso.date(from: value) { return date }
        iso.formatOptions.insert(.withFractionalSeconds)
        if let date = iso.date(from: value) { return date }
        for format in ["EEE, d MMM yyyy HH:mm:ss Z", "d MMM yyyy HH:mm:ss Z", "EEE, d MMM yyyy HH:mm:ss z"] {
            rssDate.dateFormat = format
            if let date = rssDate.date(from: value) { return date }
        }
        return nil
    }

    private func decodeHTML(_ text: String) -> String {
        text.replacingOccurrences(of: "&quot;", with: "\"")
            .replacingOccurrences(of: "&#39;", with: "'")
            .replacingOccurrences(of: "&apos;", with: "'")
            .replacingOccurrences(of: "&nbsp;", with: " ")
            .replacingOccurrences(of: "&lt;", with: "<")
            .replacingOccurrences(of: "&gt;", with: ">")
            .replacingOccurrences(of: "&amp;", with: "&")
    }
}
