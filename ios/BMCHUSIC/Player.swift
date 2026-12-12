import AVFoundation
import Combine
import MediaPlayer
import UIKit

@MainActor
final class Player: ObservableObject {
    enum RepeatMode { case off, all, one }

    @Published private(set) var queue: [Track] = []
    @Published private(set) var index = 0
    @Published private(set) var current: Track?
    // Keep the pause button available while a requested track buffers.
    @Published private(set) var isPlaying = false
    @Published private(set) var isLoading = false
    @Published private(set) var position: Double = 0
    @Published private(set) var duration: Double = 0
    @Published var error: String?
    @Published var repeatMode: RepeatMode = .off
    @Published var shuffle = false {
        didSet { resetShuffle() }
    }

    private let audio = AVPlayer()
    private let session = AVAudioSession.sharedInstance()
    private let info = MPNowPlayingInfoCenter.default()
    private var artwork: MPMediaItemArtwork?
    private var streamTask: Task<Void, Never>?
    private var artworkTask: Task<Void, Never>?
    private var subscriptions = Set<AnyCancellable>()
    private var itemSubscriptions = Set<AnyCancellable>()
    private var timeObserver: Any?
    private var commands: [(MPRemoteCommand, Any)] = []
    private var remaining: [Int] = []
    private var history: [Int] = []
    private var resumeAfterInterruption = false

    init() {
        configureRemoteControls()
        observeAudioSession()
        audio.publisher(for: \.timeControlStatus)
            .receive(on: DispatchQueue.main)
            .sink { [weak self] _ in self?.refreshState() }
            .store(in: &subscriptions)
        timeObserver = audio.addPeriodicTimeObserver(
            forInterval: CMTime(seconds: 0.5, preferredTimescale: 600), queue: .main
        ) { [weak self] _ in
            Task { @MainActor [weak self] in self?.updateTime() }
        }
    }

    deinit {
        streamTask?.cancel()
        artworkTask?.cancel()
        if let timeObserver { audio.removeTimeObserver(timeObserver) }
        for (command, token) in commands { command.removeTarget(token) }
    }

    func play(_ tracks: [Track], at index: Int) {
        guard tracks.indices.contains(index) else { return }
        queue = tracks
        self.index = index
        resetShuffle()
        load(index)
    }

    private func load(_ nextIndex: Int) {
        clearItem()
        index = nextIndex
        let track = queue[index]
        current = track
        error = nil
        isPlaying = true
        isLoading = true
        duration = track.duration ?? 0
        fetchArtwork(track.artwork)
        updateNowPlaying()

        if let url = track.localURL {
            prepare(AVPlayerItem(url: url))
            return
        }

        streamTask = Task { [weak self] in
            do {
                let url = try await MusicService.streamURL(for: track.id)
                guard !Task.isCancelled else { return }
                let asset = AVURLAsset(url: url, options: [
                    AVURLAssetHTTPUserAgentKey: MusicService.mediaUserAgent
                ])
                self?.prepare(AVPlayerItem(asset: asset))
            } catch {
                guard !Task.isCancelled else { return }
                self?.fail(error.localizedDescription)
            }
        }
    }

    private func prepare(_ item: AVPlayerItem) {
        streamTask = nil
        item.publisher(for: \.status)
            .receive(on: DispatchQueue.main)
            .sink { [weak self, weak item] _ in
                guard let self, let item, self.audio.currentItem === item else { return }
                if item.status == .failed {
                    self.fail(item.error?.localizedDescription ?? "This track cannot be played.")
                } else {
                    self.refreshState()
                }
            }
            .store(in: &itemSubscriptions)
        NotificationCenter.default.publisher(for: .AVPlayerItemDidPlayToEndTime, object: item)
            .receive(on: DispatchQueue.main)
            .sink { [weak self, weak item] _ in
                guard let self, let item, self.audio.currentItem === item else { return }
                self.advance(automatically: true)
            }
            .store(in: &itemSubscriptions)
        NotificationCenter.default.publisher(for: .AVPlayerItemFailedToPlayToEndTime, object: item)
            .receive(on: DispatchQueue.main)
            .sink { [weak self, weak item] event in
                guard let self, let item, self.audio.currentItem === item else { return }
                let failure = event.userInfo?[AVPlayerItemFailedToPlayToEndTimeErrorKey] as? Error
                self.fail(failure?.localizedDescription ?? "Playback stopped. Tap play to retry.")
            }
            .store(in: &itemSubscriptions)
        audio.replaceCurrentItem(with: item)
        if isPlaying { resume() }
    }

    func toggle() {
        isPlaying ? pause() : resume()
    }

    private func resume() {
        guard current != nil else { return }
        resumeAfterInterruption = false
        if audio.currentItem == nil && streamTask == nil {
            load(index) // Retry with a fresh stream URL after an error.
            return
        }
        do {
            try session.setCategory(.playback, mode: .default)
            try session.setActive(true)
            isPlaying = true
            if audio.currentItem != nil { audio.play() }
            refreshState()
        } catch {
            fail(error.localizedDescription)
        }
    }

    private func pause() {
        resumeAfterInterruption = false
        isPlaying = false
        audio.pause()
        refreshState()
    }

    func seek(to seconds: Double) {
        guard seconds.isFinite, let item = audio.currentItem, item.status == .readyToPlay else { return }
        position = max(0, duration > 0 ? min(seconds, duration) : seconds)
        audio.seek(to: CMTime(seconds: position, preferredTimescale: 600)) { [weak self] finished in
            if finished {
                Task { @MainActor [weak self] in self?.refreshState() }
            }
        }
    }

    func cycleRepeat() {
        switch repeatMode {
        case .off: repeatMode = .all
        case .all: repeatMode = .one
        case .one: repeatMode = .off
        }
    }

    private func resetShuffle() {
        history.removeAll()
        remaining = shuffle ? queue.indices.filter { $0 != index }.shuffled() : []
    }

    func next() {
        advance(automatically: false)
    }

    private func advance(automatically: Bool) {
        guard current != nil else { return }
        if automatically && repeatMode == .one {
            seek(to: 0)
            resume()
        } else if shuffle, let nextIndex = remaining.popLast() {
            history.append(index)
            load(nextIndex)
        } else if !shuffle && index + 1 < queue.count {
            load(index + 1)
        } else if repeatMode == .all || !automatically {
            resetShuffle()
            load(remaining.popLast() ?? 0)
        } else {
            pause()
            seek(to: 0)
            try? session.setActive(false, options: .notifyOthersOnDeactivation)
        }
    }

    func previous() {
        guard current != nil else { return }
        if position > 3 {
            seek(to: 0)
        } else if shuffle {
            if let last = history.popLast() {
                remaining.append(index)
                load(last)
            } else {
                seek(to: 0)
            }
        } else {
            load(index == 0 ? queue.count - 1 : index - 1)
        }
    }

    private func clearItem() {
        streamTask?.cancel()
        streamTask = nil
        artworkTask?.cancel()
        artwork = nil
        itemSubscriptions.removeAll()
        audio.pause()
        audio.replaceCurrentItem(with: nil)
        isPlaying = false
        isLoading = false
        resumeAfterInterruption = false
        position = 0
        duration = 0
    }

    func stop() {
        clearItem()
        current = nil
        queue = []
        index = 0
        resetShuffle()
        error = nil
        updateNowPlaying()
        try? session.setActive(false, options: .notifyOthersOnDeactivation)
    }

    private func fail(_ message: String) {
        clearItem()
        error = message
        updateNowPlaying()
        try? session.setActive(false, options: .notifyOthersOnDeactivation)
    }

    private func updateTime() {
        guard let item = audio.currentItem else { return }
        let seconds = item.currentTime().seconds
        if seconds.isFinite { position = max(0, seconds) }
        let length = item.duration.seconds
        if length.isFinite && length > 0 && length != duration {
            duration = length
            updateNowPlaying()
        }
    }

    private func refreshState() {
        isLoading = streamTask != nil || (isPlaying && audio.timeControlStatus == .waitingToPlayAtSpecifiedRate)
        updateTime()
        updateNowPlaying()
    }

    private func fetchArtwork(_ url: URL?) {
        guard let url else { return }
        artworkTask = Task { [weak self] in
            guard let (data, _) = try? await URLSession.shared.data(from: url),
                  !Task.isCancelled, let image = UIImage(data: data) else { return }
            self?.artwork = MPMediaItemArtwork(boundsSize: image.size) { _ in image }
            self?.updateNowPlaying()
        }
    }

    private func updateNowPlaying() {
        for (command, _) in commands { command.isEnabled = current != nil }
        guard let current else {
            info.nowPlayingInfo = nil
            return
        }
        var metadata: [String: Any] = [
            MPMediaItemPropertyTitle: current.title,
            MPMediaItemPropertyArtist: current.artist,
            MPNowPlayingInfoPropertyPlaybackQueueIndex: index,
            MPNowPlayingInfoPropertyPlaybackQueueCount: queue.count,
            MPNowPlayingInfoPropertyElapsedPlaybackTime: position,
            MPNowPlayingInfoPropertyPlaybackRate: audio.timeControlStatus == .playing ? 1.0 : 0.0
        ]
        if duration > 0 { metadata[MPMediaItemPropertyPlaybackDuration] = duration }
        if let artwork { metadata[MPMediaItemPropertyArtwork] = artwork }
        info.nowPlayingInfo = metadata
    }

    private func configureRemoteControls() {
        let center = MPRemoteCommandCenter.shared()
        bind(center.playCommand) { player, _ in player.resume() }
        bind(center.pauseCommand) { player, _ in player.pause() }
        bind(center.togglePlayPauseCommand) { player, _ in player.toggle() }
        bind(center.nextTrackCommand) { player, _ in player.next() }
        bind(center.previousTrackCommand) { player, _ in player.previous() }
        bind(center.changePlaybackPositionCommand) { player, event in
            if let change = event as? MPChangePlaybackPositionCommandEvent {
                player.seek(to: change.positionTime)
            }
        }
    }

    private func bind(_ command: MPRemoteCommand, action: @escaping @MainActor (Player, MPRemoteCommandEvent) -> Void) {
        command.isEnabled = false
        let token = command.addTarget { [weak self] event in
            Task { @MainActor [weak self] in
                if let self { action(self, event) }
            }
            return .success
        }
        commands.append((command, token))
    }

    private func observeAudioSession() {
        NotificationCenter.default.publisher(for: AVAudioSession.interruptionNotification, object: session)
            .receive(on: DispatchQueue.main)
            .sink { [weak self] event in
                guard let self, let raw = event.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt else { return }
                if raw == AVAudioSession.InterruptionType.began.rawValue {
                    let wasPlaying = self.isPlaying
                    self.pause()
                    self.resumeAfterInterruption = wasPlaying
                } else {
                    let options = event.userInfo?[AVAudioSessionInterruptionOptionKey] as? UInt ?? 0
                    if self.resumeAfterInterruption && AVAudioSession.InterruptionOptions(rawValue: options).contains(.shouldResume) {
                        self.resume()
                    }
                    self.resumeAfterInterruption = false
                }
            }
            .store(in: &subscriptions)
        NotificationCenter.default.publisher(for: AVAudioSession.routeChangeNotification, object: session)
            .receive(on: DispatchQueue.main)
            .sink { [weak self] event in
                if let raw = event.userInfo?[AVAudioSessionRouteChangeReasonKey] as? UInt,
                   raw == AVAudioSession.RouteChangeReason.oldDeviceUnavailable.rawValue {
                    self?.pause()
                }
            }
            .store(in: &subscriptions)
    }
}
