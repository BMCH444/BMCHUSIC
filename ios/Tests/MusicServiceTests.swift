import Foundation

// Run from the repo root with swiftc ios/BMCHUSIC/{Track,MusicService}.swift ios/Tests/MusicServiceTests.swift -o /tmp/music-tests && /tmp/music-tests
@main
enum MusicServiceTests {
    static func main() throws {
        let base = URL(fileURLWithPath: "web/fixtures/innertube", isDirectory: true)
        let songs = try MusicService.parseSearch(Data(contentsOf: base.appendingPathComponent("search-songs.json")))
        precondition(songs.count == 20)
        precondition(songs[0].id == "ZVgHPSyEIqk" && songs[0].title == "Let Down" && songs[0].artist == "Radiohead")
        precondition(songs[0].duration == 300 && songs[0].artwork?.scheme == "https")
        precondition(songs[14].artist == "Smudge Mason & Wolfgang Black" && songs[14].duration == 174)

        let unavailable = try Data(contentsOf: base.appendingPathComponent("player-web-remix-no-potoken.json"))
        try expectError(.unavailable("Video unavailable")) { _ = try MusicService.parsePlayer(unavailable) }
        try expectError(.unexpectedResponse) { _ = try MusicService.parseSearch(Data("{}".utf8)) }

        // No real signed media URLs in source control.
        let unsupported = [
            ["mimeType": "video/mp4", "url": "https://test.googlevideo.com/video"],
            ["mimeType": "audio/webm", "url": "https://test.googlevideo.com/opus"],
            ["mimeType": "audio/mp4", "signatureCipher": "opaque"],
            ["mimeType": "audio/mp4", "url": "https://test.googlevideo.com.invalid/other"],
            ["mimeType": "audio/mp4", "url": "http://test.googlevideo.com/plaintext"]
        ]
        try expectError(.noAudio) { _ = try MusicService.parsePlayer(player(unsupported)) }
        let formats: [[String: Any]] = unsupported + [
            ["mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "bitrate": 128000, "url": "https://test.googlevideo.com/high"],
            ["mimeType": "audio/mp4", "bitrate": 64000, "url": "https://test.googlevideo.com/low"]
        ]
        let stream = try MusicService.parsePlayer(player(formats))
        precondition(stream.absoluteString == "https://test.googlevideo.com/high")
        print("BMCHUSIC music service tests passed")
    }

    static func player(_ formats: [[String: Any]]) throws -> Data {
        let response: [String: Any] = [
            "playabilityStatus": ["status": "OK"], "streamingData": ["adaptiveFormats": formats]
        ]
        return try JSONSerialization.data(withJSONObject: response)
    }

    static func expectError(_ expected: MusicService.Failure, _ work: () throws -> Void) throws {
        do {
            try work()
            preconditionFailure("Expected \(expected)")
        } catch let failure as MusicService.Failure {
            precondition(failure == expected)
        }
    }
}
