package com.music.bitchord

import androidx.media3.common.Player
import com.music.bitchord.playback.MAX_QUEUE_HISTORY
import com.music.bitchord.playback.LastPlayed
import com.music.bitchord.playback.queueHistoryTrimCount
import com.music.bitchord.playback.rotateExpiredHistory
import org.junit.Assert.assertEquals
import org.junit.Test
import java.lang.reflect.Proxy

class QueueHistoryTest {

    @Test
    fun `history retains at most twenty five songs`() {
        assertEquals(0, queueHistoryTrimCount(MAX_QUEUE_HISTORY))
        assertEquals(1, queueHistoryTrimCount(MAX_QUEUE_HISTORY + 1))
        assertEquals(75, queueHistoryTrimCount(100))
    }

    @Test
    fun `persisted queue window is bounded independently of live queue size`() {
        val window = LastPlayed.window(size = 10_000, index = 5_000)

        assertEquals(4_975, window.first)
        assertEquals(76, window.count())
    }

    @Test
    fun `persisted queue never restores more than twenty five history rows`() {
        val window = LastPlayed.window(size = 10_000, index = 9_999)

        assertEquals(9_974, window.first)
        assertEquals(26, window.count())
    }

    @Test
    fun `rotating expired history is one queue edit and keeps the order`() {
        val queue = (0 until 754).toMutableList()
        var edits = 0
        val player = Proxy.newProxyInstance(
            Player::class.java.classLoader,
            arrayOf(Player::class.java),
        ) { _, method, args ->
            when (method.name) {
                "getMediaItemCount" -> queue.size
                "moveMediaItems" -> {
                    edits++
                    val moved = queue.subList(args[0] as Int, args[1] as Int).toList()
                    queue.removeAll(moved)
                    queue.addAll(args[2] as Int, moved)
                    null
                }
                "moveMediaItem" -> {
                    edits++
                    queue.add(args[1] as Int, queue.removeAt(args[0] as Int))
                    null
                }
                else -> null
            }
        } as Player

        player.rotateExpiredHistory(375)

        assertEquals(1, edits)
        assertEquals((375 until 754) + (0 until 375), queue)
    }

    @Test
    fun `nothing expired leaves the queue alone`() {
        val player = Proxy.newProxyInstance(
            Player::class.java.classLoader,
            arrayOf(Player::class.java),
        ) { _, method, _ ->
            if (method.name.startsWith("move")) throw AssertionError("moved nothing")
            if (method.name == "getMediaItemCount") 10 else null
        } as Player

        player.rotateExpiredHistory(0)
    }
}
