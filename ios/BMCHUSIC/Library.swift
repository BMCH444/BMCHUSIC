import Foundation
import Combine

@MainActor
final class Library: ObservableObject {
    @Published private(set) var favorites: [Track] = []
    @Published private(set) var files: [Track] = []
    @Published var message: String?

    init() {
        if let data = UserDefaults.standard.data(forKey: "favorites"),
           let saved = try? JSONDecoder().decode([Track].self, from: data) {
            favorites = saved
        }
        refresh()
    }

    func isFavorite(_ track: Track) -> Bool {
        favorites.contains { $0.id == track.id }
    }

    func toggle(_ track: Track) {
        if isFavorite(track) {
            favorites.removeAll { $0.id == track.id }
        } else {
            favorites.insert(track, at: 0)
        }
        save()
    }

    private func save() {
        UserDefaults.standard.set(try? JSONEncoder().encode(favorites), forKey: "favorites")
    }

    func refresh() {
        do {
            files = try FileManager.default.contentsOfDirectory(
                at: Track.documents, includingPropertiesForKeys: [.isRegularFileKey], options: .skipsHiddenFiles
            ).filter { file in
                Track.audioExtensions.contains(file.pathExtension.lowercased()) &&
                    (try? file.resourceValues(forKeys: [.isRegularFileKey]).isRegularFile) == true
            }.map(Track.local).sorted { $0.title.localizedStandardCompare($1.title) == .orderedAscending }
            let ids = Set(files.map(\.id))
            favorites.removeAll { $0.localURL != nil && !ids.contains($0.id) }
            save()
        } catch {
            message = error.localizedDescription
        }
    }

    func add(_ urls: [URL]) async {
        let failures = await Task.detached(priority: .userInitiated) {
            urls.compactMap { source -> String? in
                let scoped = source.startAccessingSecurityScopedResource()
                defer { if scoped { source.stopAccessingSecurityScopedResource() } }
                guard Track.audioExtensions.contains(source.pathExtension.lowercased()) else {
                    return source.lastPathComponent + " — unsupported file type"
                }
                let destination = Track.documents.appendingPathComponent(source.lastPathComponent)
                if source.standardizedFileURL == destination.standardizedFileURL { return nil }
                do {
                    try FileManager.default.copyItem(at: source, to: destination)
                    return nil
                } catch {
                    return error.localizedDescription
                }
            }
        }.value
        refresh()
        if !failures.isEmpty { message = failures.joined(separator: "\n") }
    }
}
