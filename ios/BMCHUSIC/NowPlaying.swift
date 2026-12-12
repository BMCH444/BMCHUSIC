import SwiftUI

struct MiniPlayer: View {
    let track: Track
    let expand: () -> Void
    @EnvironmentObject private var player: Player

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 8) {
                Button(action: expand) {
                    HStack(spacing: 12) {
                        Cover(track: track).frame(width: 44, height: 44)
                        if let error = player.error {
                            Text(error).font(.caption).lineLimit(2).frame(maxWidth: .infinity, alignment: .leading)
                        } else {
                            TrackLabel(track: track)
                        }
                        if player.isLoading { ProgressView().controlSize(.small) }
                    }.contentShape(Rectangle())
                }.accessibilityHint("Show player")
                Button(action: player.toggle) {
                    Image(systemName: player.isPlaying ? "pause.fill" : "play.fill").frame(width: 44, height: 44)
                }.accessibilityLabel(player.isPlaying ? "Pause" : "Play")
                Button(action: player.next) {
                    Image(systemName: "forward.fill").frame(width: 44, height: 44)
                }.accessibilityLabel("Next song")
            }
            .padding(.leading, 12).padding(.trailing, 6).padding(.vertical, 9)
            .buttonStyle(.plain)
            ProgressView(value: min(player.position, player.duration), total: max(player.duration, 1))
                .accessibilityLabel("Playback progress")
        }
        .background(.thickMaterial, in: RoundedRectangle(cornerRadius: 14))
        .padding(.horizontal, 10).padding(.bottom, 6)
    }
}

struct NowPlaying: View {
    @EnvironmentObject private var player: Player
    @Environment(\.dismiss) private var dismiss
    @State private var scrub: Double?
    @State private var showQueue = false

    var body: some View {
        VStack {
            HStack {
                Button { dismiss() } label: {
                    Image(systemName: "chevron.down").frame(width: 44, height: 44)
                }.accessibilityLabel("Minimize")
                Spacer()
                Text(showQueue ? "Queue" : "Now Playing").font(.headline)
                Spacer()
                Button { showQueue.toggle() } label: {
                    Image(systemName: showQueue ? "waveform" : "list.bullet")
                        .frame(width: 44, height: 44)
                }.accessibilityLabel(showQueue ? "Show artwork" : "Show queue")
            }.padding(.horizontal, 10)
            if let track = player.current {
                if showQueue {
                    TrackList(tracks: player.queue)
                    controls.padding(.horizontal, 24).padding(.bottom)
                } else {
                    ScrollView {
                        VStack(spacing: 20) {
                            Cover(track: track)
                                .frame(maxWidth: 400)
                                .shadow(color: .black.opacity(0.5), radius: 12, y: 10)
                            HStack {
                                TrackLabel(track: track).font(.title2)
                                FavoriteButton(track: track).font(.title3)
                            }
                            if let error = player.error {
                                Text(error).font(.callout).foregroundColor(.secondary)
                                if track.localURL == nil,
                                   let url = URL(string: "https://music.youtube.com/watch?v=" + track.id) {
                                    Link("Open in YouTube Music", destination: url)
                                }
                            }
                            timeline
                            controls
                            if player.isLoading { ProgressView("Loading audio…") }
                        }.padding(.horizontal, 24).padding(.vertical, 12)
                    }
                }
            }
        }
        .background(LinearGradient(colors: [Color.pink.opacity(0.24), .black], startPoint: .topLeading, endPoint: .bottomTrailing).ignoresSafeArea())
        .onChange(of: player.current?.id) { _ in scrub = nil }
    }

    private var timeline: some View {
        let length = max(1, player.duration)
        return VStack(spacing: 0) {
            Slider(value: Binding(get: { min(scrub ?? player.position, length) }, set: { scrub = $0 }),
                   in: 0...length, onEditingChanged: { editing in
                if !editing, let value = scrub {
                    player.seek(to: value)
                    scrub = nil
                }
            })
            .accessibilityLabel("Playback position")
            .disabled(player.duration <= 0 || player.isLoading)
            HStack {
                Text(timestamp(scrub ?? player.position))
                Spacer()
                Text(player.duration > 0 ? timestamp(player.duration) : "–:––")
            }.font(.caption.monospacedDigit()).foregroundColor(.secondary)
        }
        .environment(\.layoutDirection, .leftToRight)
    }

    private func timestamp(_ time: Double) -> String {
        let seconds = Int(time)
        return String(format: "%d:%02d", seconds / 60, seconds % 60)
    }

    private var controls: some View {
        HStack(spacing: 0) {
            Button { player.shuffle.toggle() } label: {
                Image(systemName: "shuffle").foregroundColor(player.shuffle ? .pink : .secondary)
                    .frame(width: 44, height: 44)
            }.accessibilityLabel(player.shuffle ? "Turn shuffle off" : "Turn shuffle on")
            Spacer()
            Button(action: player.previous) {
                Image(systemName: "backward.fill").font(.title2).frame(width: 44, height: 44)
            }.accessibilityLabel("Previous song")
            Spacer()
            Button(action: player.toggle) {
                Image(systemName: player.isPlaying ? "pause.circle.fill" : "play.circle.fill")
                    .font(.system(size: 66))
            }.accessibilityLabel(player.isPlaying ? "Pause" : "Play")
            Spacer()
            Button(action: player.next) {
                Image(systemName: "forward.fill").font(.title2).frame(width: 44, height: 44)
            }.accessibilityLabel("Next song")
            Spacer()
            Button(action: player.cycleRepeat) {
                Image(systemName: player.repeatMode == .one ? "repeat.1" : "repeat")
                    .foregroundColor(player.repeatMode == .off ? .secondary : .pink)
                    .frame(width: 44, height: 44)
            }.accessibilityLabel("Repeat: " + String(describing: player.repeatMode))
        }
        .buttonStyle(.plain)
        .environment(\.layoutDirection, .leftToRight)
    }
}
