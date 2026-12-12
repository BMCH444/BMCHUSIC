import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

/// Signed-out requests only. A stream URL is short-lived and is resolved again for each play.
enum MusicService {
    private static let session = URLSession(configuration: .ephemeral)

    // Match the web player's VISIONOS client (web/docs/youtube-playback.md) on media requests too.
    static let mediaUserAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15"

    enum Failure: LocalizedError, Equatable {
        case http(Int)
        case unexpectedResponse
        case unavailable(String)
        case noAudio

        var errorDescription: String? {
            switch self {
            case .http(let code): return "YouTube Music returned HTTP \(code). Try again later."
            case .unexpectedResponse: return "Couldn’t read the response from YouTube Music."
            case .unavailable(let reason): return "YouTube Music: \(reason)"
            case .noAudio: return "YouTube didn’t provide a direct audio stream compatible with this iPhone. Try another song."
            }
        }
    }

    static func search(_ query: String) async throws -> [Track] {
        let text = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty else { return [] }
        let data = try await post(
            "https://music.youtube.com/youtubei/v1/search?prettyPrint=false",
            clientID: "67", client: ["clientName": "WEB_REMIX", "clientVersion": "1.20260707.12.00"],
            // SearchFilter.SONGS in shared/.../model/Models.kt
            body: ["query": text, "params": "EgWKAQIIAWoKEAkQChAFEAMQBA=="]
        )
        return try parseSearch(data)
    }

    static func streamURL(for videoID: String) async throws -> URL {
        let data = try await post(
            "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
            clientID: "101",
            client: [
                "clientName": "VISIONOS", "clientVersion": "1.02", "platform": "MOBILE",
                "deviceMake": "Apple", "deviceModel": "RealityDevice17,1",
                "osName": "visionOS", "osVersion": "26.5.23O471", "userAgent": mediaUserAgent
            ],
            body: ["videoId": videoID]
        )
        return try parsePlayer(data)
    }

    private static func post(_ endpoint: String, clientID: String, client: [String: String],
                             body: [String: String]) async throws -> Data {
        guard let url = URL(string: endpoint) else { throw URLError(.badURL) }
        var request = URLRequest(url: url, timeoutInterval: 20)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.setValue(clientID, forHTTPHeaderField: "X-YouTube-Client-Name")
        request.setValue(client["clientVersion"], forHTTPHeaderField: "X-YouTube-Client-Version")
        request.setValue(mediaUserAgent, forHTTPHeaderField: "User-Agent")
        if client["clientName"] == "WEB_REMIX" {
            request.setValue("https://music.youtube.com", forHTTPHeaderField: "Origin")
            request.setValue("https://music.youtube.com/", forHTTPHeaderField: "Referer")
        }
        var payload: [String: Any] = body
        var localizedClient = client
        localizedClient["hl"] = "en"
        localizedClient["gl"] = Locale.current.region?.identifier
        payload["context"] = ["client": localizedClient]
        request.httpBody = try JSONSerialization.data(withJSONObject: payload)
        let (data, response) = try await session.data(for: request)
        try Task.checkCancellation()
        guard let http = response as? HTTPURLResponse else { throw Failure.unexpectedResponse }
        guard (200...299).contains(http.statusCode) else { throw Failure.http(http.statusCode) }
        return data
    }

    static func parseSearch(_ data: Data) throws -> [Track] {
        let root = try object(data)
        guard let tabs = root.value("contents", "tabbedSearchResultsRenderer", "tabs") as? [Object],
              let sections = tabs.first?.value("tabRenderer", "content", "sectionListRenderer", "contents") as? [Object]
        else { throw Failure.unexpectedResponse }

        var results = [Track]()
        var seen = Set<String>()
        for section in sections {
            guard let items = section.value("musicShelfRenderer", "contents") as? [Object] else { continue }
            for item in items {
                if let row = item["musicResponsiveListItemRenderer"] as? Object,
                   let track = song(row), seen.insert(track.id).inserted {
                    results.append(track)
                }
            }
        }
        return results
    }

    private static func song(_ row: Object) -> Track? {
        guard let columns = row["flexColumns"] as? [Object], columns.count >= 2 else { return nil }
        func runs(_ column: Object) -> [Object] {
            column.value("musicResponsiveListItemFlexColumnRenderer", "text", "runs") as? [Object] ?? []
        }
        let titleRuns = runs(columns[0])
        let title = titleRuns.compactMap { $0["text"] as? String }.joined()
        let videoID = row.value("playlistItemData", "videoId") as? String
            ?? titleRuns.first?.value("navigationEndpoint", "watchEndpoint", "videoId") as? String
        guard let videoID, !videoID.isEmpty, !title.isEmpty else { return nil }

        let details = runs(columns[1]).compactMap { $0["text"] as? String }
        let artist = details.prefix { !$0.contains("•") }.joined().trimmingCharacters(in: .whitespaces)
        let thumbnails = row.value("thumbnail", "musicThumbnailRenderer", "thumbnail", "thumbnails") as? [Object]
        let image = thumbnails?.last?["url"] as? String
        let artwork = image?.replacingOccurrences(of: "=w[0-9]+-h[0-9]+", with: "=w640-h640", options: .regularExpression)
        return Track(id: videoID, title: title, artist: artist, artwork: artwork.flatMap { URL(string: $0) },
                     duration: details.last.flatMap(seconds))
    }

    private static func seconds(_ timestamp: String) -> Double? {
        let components = timestamp.split(separator: ":", omittingEmptySubsequences: false)
        guard (2...3).contains(components.count) else { return nil }
        var total = 0.0
        for (index, component) in components.enumerated() {
            guard let number = Int(component), number >= 0, index == 0 || number < 60 else { return nil }
            total = total * 60 + Double(number)
        }
        return total
    }

    static func parsePlayer(_ data: Data) throws -> URL {
        let root = try object(data)
        guard let status = root.value("playabilityStatus", "status") as? String else {
            throw Failure.unexpectedResponse
        }
        guard status == "OK" else {
            let reason = root.value("playabilityStatus", "reason") as? String
            throw Failure.unavailable(reason ?? "This track is unavailable while signed out.")
        }
        // AVPlayer accepts AAC in MP4. Ignore video, WebM, protected formats and cipher-only entries.
        let formats = root.value("streamingData", "adaptiveFormats") as? [Object] ?? []
        let candidates = formats.compactMap { format -> (url: URL, bitrate: Int)? in
            guard let mime = format["mimeType"] as? String, mime.hasPrefix("audio/mp4"),
                  !mime.contains("codecs") || mime.contains("mp4a"),
                  format["drmFamilies"] == nil, format["drmTrackType"] == nil,
                  let text = format["url"] as? String, let url = URL(string: text),
                  url.scheme == "https", url.host?.lowercased().hasSuffix(".googlevideo.com") == true
            else { return nil }
            return (url, format["bitrate"] as? Int ?? 0)
        }
        guard let best = candidates.max(by: { $0.bitrate < $1.bitrate }) else { throw Failure.noAudio }
        return best.url
    }

    private static func object(_ data: Data) throws -> Object {
        guard let json = try? JSONSerialization.jsonObject(with: data) as? Object else {
            throw Failure.unexpectedResponse
        }
        return json
    }
}

private typealias Object = [String: Any]

private extension Dictionary where Key == String, Value == Any {
    /// Read a path through the nested renderer objects without traversing unrelated menus or recommendations.
    func value(_ keys: String...) -> Any? {
        var current: Any? = self
        for key in keys { current = (current as? Object)?[key] }
        return current
    }
}
