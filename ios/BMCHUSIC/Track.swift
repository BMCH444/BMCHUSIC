import Foundation

struct Track: Identifiable, Codable, Equatable {
    let id: String
    let title: String
    let artist: String
    let artwork: URL?
    let duration: Double?

    static let documents = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
    static let audioExtensions: Set<String> = ["mp3", "m4a", "aac", "wav", "aif", "aiff", "caf", "flac"]

    // Keep only the filename. The sandbox root can move when the app is updated.
    static func local(_ url: URL) -> Track {
        Track(id: "file:" + url.lastPathComponent, title: url.deletingPathExtension().lastPathComponent,
              artist: "On my iPhone", artwork: nil, duration: nil)
    }

    var localURL: URL? {
        guard id.hasPrefix("file:") else { return nil }
        return Self.documents.appendingPathComponent(String(id.dropFirst(5)))
    }
}
