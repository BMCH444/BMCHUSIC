package com.music.bitchord

import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.ui.screens.pinnedFirst
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryShelfOrderingTest {
    private fun item(id: String) = ShelfItem(title = id, subtitle = "Playlist", thumbnailUrl = null, videoId = null, browseId = id)
    private val shelf = HomeShelf("Playlists", listOf(item("VL1"), item("VL2"), item("VL3")))

    private fun order(vararg pinned: String) = shelf.pinnedFirst(pinned.toList()).items.map { it.browseId }

    @Test
    fun `pinned playlists lead, in the order they were pinned`() {
        assertEquals(listOf("VL3", "VL1", "VL2"), order("VL3"))
        assertEquals(listOf("VL3", "VL2", "VL1"), order("VL3", "VL2"))
    }

    @Test
    fun `nothing pinned, or a pin for a playlist that is gone, leaves the order alone`() {
        assertEquals(listOf("VL1", "VL2", "VL3"), order())
        assertEquals(listOf("VL1", "VL2", "VL3"), order("VL9"))
    }
}
