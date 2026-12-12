import SwiftUI
import UniformTypeIdentifiers

@main
struct BMCHUSICApp: App {
    @StateObject private var player = Player()
    @StateObject private var library = Library()

    var body: some Scene {
        WindowGroup {
            ContentView()
                .environmentObject(player)
                .environmentObject(library)
                .preferredColorScheme(.dark)
                .tint(.pink)
        }
    }
}

private enum Page: String, CaseIterable {
    case search = "Search", favorites = "Favorites", local = "Files"

    var icon: String {
        switch self {
        case .search: return "magnifyingglass"
        case .favorites: return "heart.fill"
        case .local: return "folder.fill"
        }
    }
}

private struct ContentView: View {
    @EnvironmentObject private var library: Library
    @EnvironmentObject private var player: Player
    @Environment(\.scenePhase) private var phase
    @State private var page: Page = .search
    @State private var showPlayer = false
    @State private var showImporter = false
    @State private var importing = false
    @State private var query = ""
    @State private var results: [Track] = []
    @State private var searching = false
    @State private var searchError: String?
    @State private var searchTask: Task<Void, Never>?
    @FocusState private var focused: Bool

    private var tracks: [Track] {
        switch page {
        case .search: return results
        case .favorites: return library.favorites
        case .local: return library.files
        }
    }

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Image(systemName: "waveform").foregroundColor(.pink)
                Text("BMCHUSIC").fontWeight(.black).tracking(1.5)
                Spacer()
                if page == .local {
                    Button { showImporter = true } label: {
                        Label("Import", systemImage: "plus")
                    }.disabled(importing)
                }
            }
            .font(.title3).padding()
            if page == .search { searchBar }
            if page == .search && searching || page == .local && importing {
                ProgressView().frame(maxWidth: .infinity, maxHeight: .infinity)
            } else if tracks.isEmpty {
                emptyView
            } else {
                TrackList(tracks: tracks)
            }
            if let track = player.current {
                MiniPlayer(track: track) { showPlayer = true }
            }
            Divider()
            HStack {
                ForEach(Page.allCases, id: \.self) { item in
                    Button {
                        focused = false
                        page = item
                        if item == .local { library.refresh() }
                    } label: {
                        VStack(spacing: 4) {
                            Image(systemName: item.icon).font(.title3)
                            Text(item.rawValue).font(.caption)
                        }
                        .frame(maxWidth: .infinity).padding(.vertical, 10)
                        .contentShape(Rectangle())
                    }
                    .foregroundColor(page == item ? .pink : .secondary)
                    .accessibilityAddTraits(page == item ? .isSelected : [])
                }
            }
        }
        .background(LinearGradient(colors: [Color.pink.opacity(0.14), .black], startPoint: .topLeading, endPoint: .center).ignoresSafeArea())
        .sheet(isPresented: $showPlayer) { NowPlaying() }
        .onChange(of: phase) { if $0 == .active { library.refresh() } }
        .fileImporter(isPresented: $showImporter, allowedContentTypes: [.audio], allowsMultipleSelection: true) { result in
            switch result {
            case .success(let files):
                importing = true
                Task {
                    await library.add(files)
                    importing = false
                }
            case .failure(let error):
                library.message = error.localizedDescription
            }
        }
        .alert("Music files", isPresented: Binding(
            get: { library.message != nil }, set: { if !$0 { library.message = nil } }
        )) {
            Button("OK", role: .cancel) {}
        } message: { Text(library.message ?? "") }
    }

    private var searchBar: some View {
        HStack {
            Image(systemName: "magnifyingglass").foregroundColor(.secondary)
            TextField("Search YouTube Music", text: $query)
                .focused($focused)
                .submitLabel(.search)
                .onSubmit(search)
                .onChange(of: query) { _ in
                    searchTask?.cancel()
                    searching = false
                    results = []
                    searchError = nil
                }
            if !query.isEmpty {
                Button { query = "" } label: {
                    Image(systemName: "xmark.circle.fill").foregroundColor(.secondary)
                }.accessibilityLabel("Clear search")
            }
        }
        .padding(12).background(.thinMaterial, in: RoundedRectangle(cornerRadius: 14))
        .padding(.horizontal).padding(.bottom, 10)
    }

    private func search() {
        let term = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !term.isEmpty else { return }
        focused = false
        searchTask?.cancel()
        searching = true
        searchError = nil
        searchTask = Task {
            do {
                let songs = try await MusicService.search(term)
                guard !Task.isCancelled else { return }
                results = songs
                if songs.isEmpty { searchError = "No songs found. Try a different search." }
            } catch {
                guard !Task.isCancelled else { return }
                results = []
                searchError = error.localizedDescription
            }
            searching = false
        }
    }

    private var emptyView: some View {
        VStack(spacing: 14) {
            Image(systemName: page.icon).font(.largeTitle).foregroundColor(.pink)
            switch page {
            case .search:
                Text(searchError ?? "Enter a song or artist and tap Search.")
                if searchError != nil { Button("Try again", action: search) }
            case .favorites:
                Text("Tap the heart beside a song to save it here.")
            case .local:
                Text("Import audio from Files or copy songs over USB with Finder or Apple Devices.")
                Button("Import audio") { showImporter = true }.buttonStyle(.borderedProminent)
            }
        }
        .multilineTextAlignment(.center).foregroundColor(.secondary).padding(32)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

struct TrackList: View {
    let tracks: [Track]
    @EnvironmentObject private var player: Player

    var body: some View {
        ScrollView {
            LazyVStack(spacing: 0) {
                ForEach(Array(tracks.enumerated()), id: \.element.id) { index, track in
                    HStack {
                        Button { player.play(tracks, at: index) } label: {
                            HStack(spacing: 12) {
                                Cover(track: track).frame(width: 54, height: 54)
                                TrackLabel(track: track)
                                    .foregroundColor(player.current?.id == track.id ? .pink : .primary)
                            }
                            .contentShape(Rectangle())
                        }.buttonStyle(.plain)
                        FavoriteButton(track: track)
                    }
                    .padding(.vertical, 7).padding(.horizontal)
                }
            }
        }.scrollDismissesKeyboard(.immediately)
    }
}

struct Cover: View {
    let track: Track

    var body: some View {
        ZStack {
            LinearGradient(colors: [.pink, .purple, .black], startPoint: .topLeading, endPoint: .bottomTrailing)
            AsyncImage(url: track.artwork) { phase in
                if let image = phase.image {
                    image.resizable().scaledToFill()
                } else {
                    Image(systemName: "music.note").font(.title).foregroundColor(.white)
                }
            }
        }
        .aspectRatio(1, contentMode: .fit)
        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
        .accessibilityHidden(true)
    }
}

struct TrackLabel: View {
    let track: Track
    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(track.title).fontWeight(.semibold)
            Text(track.artist).font(.subheadline).foregroundColor(.secondary)
        }
        .lineLimit(1).frame(maxWidth: .infinity, alignment: .leading)
    }
}

struct FavoriteButton: View {
    let track: Track
    @EnvironmentObject private var library: Library
    var body: some View {
        let saved = library.isFavorite(track)
        Button { library.toggle(track) } label: {
            Image(systemName: saved ? "heart.fill" : "heart")
                .foregroundColor(saved ? .pink : .secondary)
                .frame(width: 44, height: 44)
        }
        .accessibilityLabel(saved ? "Remove from favorites" : "Add to favorites")
    }
}
