package com.music.bitchord

import androidx.compose.runtime.MonotonicFrameClock
import com.music.bitchord.ui.player.PlayerSheetState
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerSheetTest {
    private val fling = 700f

    /** Frames as fast as they are asked for. */
    private object Frames : MonotonicFrameClock {
        private var now = 0L
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
            now += 16_000_000
            return onFrame(now)
        }
    }

    private fun sheet(open: Boolean, pull: Float, velocity: Float = 0f) = PlayerSheetState(open).also {
        it.height = 1000
        runBlocking { withContext(Frames) { it.dragBy(pull); it.letGo(velocity, fling) } }
    }

    @Test
    fun `a long pull on the mini player opens it, a short one springs back`() {
        assertTrue(sheet(open = false, pull = -300f).isOpen)
        val short = sheet(open = false, pull = -80f)
        assertFalse(short.isOpen)
        assertFalse(short.isVisible)
    }

    @Test
    fun `a throw is enough by itself, either way`() {
        assertTrue(sheet(open = false, pull = -40f, velocity = -1500f).isOpen)
        assertFalse(sheet(open = true, pull = 40f, velocity = 1500f).isOpen)
    }

    @Test
    fun `the open player stays up under a small pull`() {
        val state = sheet(open = true, pull = 90f)
        assertTrue(state.isOpen)
        assertEquals(1f, state.cover)
    }

    @Test
    fun `a pull never goes past the window`() {
        assertEquals(1f, sheet(open = true, pull = -500f).cover)
    }
}
