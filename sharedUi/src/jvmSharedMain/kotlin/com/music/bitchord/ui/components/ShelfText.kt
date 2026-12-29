package com.music.bitchord.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.albums
import com.music.bitchord.sharedui.resources.artists
import com.music.bitchord.sharedui.resources.card_plays_format
import com.music.bitchord.sharedui.resources.card_songs_format
import com.music.bitchord.sharedui.resources.card_views_format
import com.music.bitchord.sharedui.resources.playlist
import com.music.bitchord.sharedui.resources.playlists
import com.music.bitchord.sharedui.resources.shelf_artists_on_the_rise
import com.music.bitchord.sharedui.resources.shelf_chart
import com.music.bitchord.sharedui.resources.shelf_charts
import com.music.bitchord.sharedui.resources.shelf_concerts
import com.music.bitchord.sharedui.resources.shelf_featured_playlists_for_you
import com.music.bitchord.sharedui.resources.shelf_for_you
import com.music.bitchord.sharedui.resources.shelf_forgotten_favorites
import com.music.bitchord.sharedui.resources.shelf_from_the_community
import com.music.bitchord.sharedui.resources.shelf_from_your_library
import com.music.bitchord.sharedui.resources.shelf_hits_today
import com.music.bitchord.sharedui.resources.shelf_listen_again
import com.music.bitchord.sharedui.resources.shelf_mixed_for_you
import com.music.bitchord.sharedui.resources.shelf_new_releases
import com.music.bitchord.sharedui.resources.shelf_quick_picks
import com.music.bitchord.sharedui.resources.shelf_recents
import com.music.bitchord.sharedui.resources.shelf_recommended_music_videos
import com.music.bitchord.sharedui.resources.shelf_shorts
import com.music.bitchord.sharedui.resources.shelf_similar_to
import com.music.bitchord.sharedui.resources.shelf_single
import com.music.bitchord.sharedui.resources.shelf_song_item
import com.music.bitchord.sharedui.resources.shelf_top_music_videos
import com.music.bitchord.sharedui.resources.shelf_top_tunes_right_now
import com.music.bitchord.sharedui.resources.shelf_trending
import com.music.bitchord.sharedui.resources.shelf_trending_community_playlists
import com.music.bitchord.sharedui.resources.shelf_youtube_charts
import com.music.bitchord.sharedui.resources.subscriptions
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// YouTube answers in English whatever the app's language, and now and then in
// the language of the country it is asked from. What it says about its shelves
// and cards is matched here and said in the app's own language instead.

private fun table(vararg rows: Pair<StringResource, List<String>>): Map<String, StringResource> =
    rows.flatMap { (resource, names) -> names.map { it.lowercase() to resource } }.toMap()

private val SHELF_NAMES by lazy {
    table(
        Res.string.shelf_recents to listOf("Recents", "Recently played", "Gần đây", "最近"),
        Res.string.playlists to listOf("Playlists", "Danh sách phát", "再生リスト"),
        Res.string.albums to listOf("Albums", "Album", "アルバム"),
        Res.string.artists to listOf("Artists", "Nghệ sĩ", "アーティスト"),
        Res.string.subscriptions to listOf("Subscriptions", "Đã đăng ký", "登録チャンネル"),
        Res.string.shelf_trending_community_playlists to listOf(
            "Trending community playlists",
            "Danh sách phát cộng đồng thịnh hành",
            "Danh sách phát thịnh hành trong cộng đồng người dùng",
            "急上昇のコミュニティ再生リスト",
        ),
        Res.string.shelf_featured_playlists_for_you to listOf(
            "Featured playlists for you",
            "Danh sách phát đề xuất cho bạn",
            "Danh sách phát nổi bật dành cho bạn",
            "おすすめの再生リスト",
        ),
        Res.string.shelf_quick_picks to listOf("Quick picks", "Lựa chọn nhanh", "Chọn nhanh đài phát", "クイック ミックス"),
        Res.string.shelf_listen_again to listOf("Listen again", "Nghe lại", "もう一度聴く"),
        Res.string.shelf_mixed_for_you to listOf("Mixed for you", "Dành riêng cho bạn", "ミックス"),
        Res.string.shelf_forgotten_favorites to listOf("Forgotten favorites", "Giai điệu quen thuộc", "よく聴いたお気に入りの曲"),
        Res.string.shelf_recommended_music_videos to listOf("Recommended music videos", "Video âm nhạc đề xuất", "おすすめのミュージック ビデオ"),
        Res.string.shelf_from_your_library to listOf("From your library", "Từ thư viện của bạn", "ライブラリから"),
        Res.string.shelf_charts to listOf("Charts", "Bảng xếp hạng", "チャート"),
        Res.string.shelf_new_releases to listOf("New releases", "Bản phát hành mới", "最新リリース"),
        Res.string.shelf_top_music_videos to listOf("Top music videos", "Video âm nhạc hàng đầu", "人気のミュージック ビデオ"),
        Res.string.shelf_for_you to listOf("For you", "Dành cho bạn", "あなたへのおすすめ"),
        Res.string.shelf_hits_today to listOf("Hits today", "Today's Hits", "Bản hit hôm nay", "今日のヒット曲"),
        Res.string.shelf_artists_on_the_rise to listOf("Artists on the rise", "Nghệ sĩ đang lên"),
        Res.string.shelf_concerts to listOf("Concerts", "Buổi hòa nhạc", "コンサート"),
        Res.string.shelf_shorts to listOf("Shorts", "Shorts nổi bật", "ショート"),
        Res.string.shelf_trending to listOf("Trending", "Thịnh hành", "急上昇"),
        Res.string.shelf_top_tunes_right_now to listOf("Top tunes right now", "Giai điệu hàng đầu hiện nay", "注目の曲"),
        Res.string.shelf_from_the_community to listOf("From the community", "Từ cộng đồng", "コミュニティより"),
        Res.string.shelf_youtube_charts to listOf("YouTube Charts", "Bảng xếp hạng YouTube", "YouTube チャート"),
    )
}

private val SIMILAR_TO = listOf("Similar to", "Tương tự như")

/** A shelf's heading, or the line under it. */
@Composable
fun shelfText(text: String): String {
    val said = text.trim()
    SHELF_NAMES[said.lowercase()]?.let { return stringResource(it) }
    val similar = SIMILAR_TO.firstOrNull { said.length > it.length && said.startsWith(it, ignoreCase = true) } ?: return text
    return stringResource(Res.string.shelf_similar_to, said.substring(similar.length).trim())
}

private val CARD_KINDS by lazy {
    table(
        Res.string.shelf_song_item to listOf("Song", "Titre", "Bài hát", "曲"),
        Res.string.shelf_single to listOf("Single", "Đĩa đơn", "シングル"),
        Res.string.shelf_chart to listOf("Chart", "Bảng xếp hạng", "チャート"),
        Res.string.playlist to listOf("Playlist", "Danh sách phát", "再生リスト"),
    )
}

private val CARD_COUNTS by lazy {
    listOf(
        Res.string.card_views_format to listOf(" views", " view", " lượt xem", "回視聴"),
        Res.string.card_plays_format to listOf(" plays", " play", " lượt phát", "回再生"),
        Res.string.card_songs_format to listOf(" songs", " song", " bài hát", "曲"),
    )
}

/** The line under a card's title: its kind, its artist and its counts, between dots. */
@Composable
fun cardText(text: String): String {
    if (text.isBlank()) return text
    return dotted(text.split(" • ").map { cardPart(it) }, rtl = LocalLayoutDirection.current == LayoutDirection.Rtl)
}

/**
 * Joins [parts] with dots that read the way the page does. A plain dot after a
 * Latin name would carry on left to right, and take the number of an Arabic count with it.
 */
internal fun dotted(parts: List<String>, rtl: Boolean): String {
    val mark = if (rtl) '\u200F' else '\u200E'
    return parts.joinToString("$mark • $mark")
}

@Composable
private fun cardPart(part: String): String {
    val said = part.trim().lowercase()
    CARD_KINDS[said]?.let { return stringResource(it) }
    for ((resource, endings) in CARD_COUNTS) {
        val ending = endings.firstOrNull { said.endsWith(it) } ?: continue
        val count = part.trim().dropLast(ending.length).trim()
        if (count.any(Char::isDigit)) return stringResource(resource, count)
    }
    return part
}
