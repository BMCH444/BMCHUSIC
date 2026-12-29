package com.music.bitchord

import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.settings.LibrarySort
import com.music.bitchord.ui.icons.AppIcons
import com.music.bitchord.ui.screens.LibraryKind
import com.music.bitchord.ui.screens.LibraryLink
import com.music.bitchord.ui.screens.libraryEntries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class LibraryShelfOrderingTest {
    private fun item(id: String, title: String = id) =
        ShelfItem(title = title, subtitle = "Playlist", thumbnailUrl = null, videoId = null, browseId = id)

    private val downloads = LibraryLink(item("local:downloads", "Downloads"), AppIcons.Download)
    private val shelves = listOf(
        HomeShelf("Artists", listOf(item("UC1", "Khaled"))),
        HomeShelf("Playlists", listOf(item("VL1", "Rai"), item("VL2", "chill"), item("VL3", "Morning"))),
        HomeShelf("Subscriptions", listOf(item("UC1", "Khaled"), item("UC2", "Indila"))),
    )

    private fun entries(vararg pinned: String, sort: LibrarySort = LibrarySort.DEFAULT, shelves: List<HomeShelf> = this.shelves) =
        libraryEntries(listOf(downloads), listOf(item("local:album", "Album")), shelves, pinned.toList(), sort)

    private fun order(vararg pinned: String, sort: LibrarySort = LibrarySort.DEFAULT) = entries(*pinned, sort = sort).map { it.item.browseId }

    @Test
    fun `the folders lead, then playlists, artists and what is on the phone`() {
        assertEquals(listOf("local:downloads", "VL1", "VL2", "VL3", "UC1", "UC2", "local:album"), order())
    }

    @Test
    fun `pinned playlists come next, in the order they were pinned`() {
        assertEquals(listOf("local:downloads", "VL3", "VL2", "VL1", "UC1", "UC2", "local:album"), order("VL3", "VL2"))
    }

    @Test
    fun `a pin for a playlist that is gone leaves the order alone`() {
        assertEquals(order(), order("VL9"))
    }

    @Test
    fun `the liked songs stand over the rest, under what is pinned`() {
        val liked = listOf(HomeShelf("Playlists", listOf(item("VL1"), item("VLLM"), item("VL2"))))
        val shown = entries("VL2", shelves = liked)
        assertEquals(listOf("local:downloads", "VL2", "VLLM", "VL1", "local:album"), shown.map { it.item.browseId })
        assertNotNull(shown[2].icon)
    }

    @Test
    fun `a title order goes by title alone, whatever the case, with the folders still first`() {
        val byTitle = listOf("local:album", "VL2", "UC2", "UC1", "VL3", "VL1")
        assertEquals(listOf("local:downloads") + byTitle, order("VL1", sort = LibrarySort.TITLE_ASC))
        assertEquals(listOf("local:downloads") + byTitle.reversed(), order("VL1", sort = LibrarySort.TITLE_DESC))
    }

    @Test
    fun `an artist both followed and played is one row`() {
        assertEquals(1, entries().count { it.item.browseId == "UC1" })
        assertEquals(setOf("UC1", "UC2"), entries().filter { it.kind == LibraryKind.ARTISTS }.map { it.item.browseId }.toSet())
    }
}
