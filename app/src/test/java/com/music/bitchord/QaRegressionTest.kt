package com.music.bitchord

import com.music.bitchord.data.stats.Backup
import com.music.bitchord.ui.components.floatingBarDragDelta
import com.music.bitchord.ui.components.floatingBarPillTranslationX
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class QaRegressionTest {

    private val resDir: File by lazy {
        val projectRoot = File(".").canonicalFile
        if (File(projectRoot, "app/src/main/res").exists()) {
            File(projectRoot, "app/src/main/res")
        } else {
            File(projectRoot, "src/main/res")
        }
    }

    @Test
    fun `floating bottom bar pill translation and drag delta respect RTL`() {
        assertEquals(120f, floatingBarPillTranslationX(120f, isRtl = false), 0.001f)
        assertEquals(-120f, floatingBarPillTranslationX(120f, isRtl = true), 0.001f)

        // Swiping physically left (negative delta) moves start->end (positive tab progress) in RTL.
        assertEquals(24f, floatingBarDragDelta(24f, isRtl = false), 0.001f)
        assertEquals(24f, floatingBarDragDelta(-24f, isRtl = true), 0.001f)
    }

    @Test
    fun `backup suggested filename uses BMCHUSIC prefix`() {
        val name = Backup.suggestedName()
        assertTrue("Expected bmchusic-backup- prefix, got $name", name.startsWith("bmchusic-backup-"))
        assertTrue("Expected .json extension, got $name", name.endsWith(".json"))
    }

    @Test
    fun `all locale string values contain no leftover BitChord branding`() {
        val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val files = resDir.listFiles { file ->
            file.isDirectory && file.name.startsWith("values")
        }?.mapNotNull { dir ->
            File(dir, "strings.xml").takeIf(File::exists)
        }.orEmpty()
        assertTrue("Expected app locale string files", files.isNotEmpty())

        val leaked = mutableListOf<String>()
        for (file in files) {
            val doc = builder.parse(file)
            for (tag in listOf("string", "item")) {
                val nodes = doc.getElementsByTagName(tag)
                for (i in 0 until nodes.length) {
                    val el = nodes.item(i) as Element
                    if (el.getAttribute("translatable") == "false") continue
                    if (el.textContent.contains("BitChord")) {
                        leaked += "${file.parentFile.name}/${el.getAttribute("name")}"
                    }
                }
            }
        }
        assertFalse("Unexpected BitChord brand string in values: $leaked", leaked.isNotEmpty())
    }

    @Test
    fun `widget layouts force LTR transport order and support bidirectional titles`() {
        val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val layoutDir = File(resDir, "layout")
        val widgets = listOf(
            "widget_media_compact.xml",
            "widget_media_compact_preview.xml",
            "widget_media_pill.xml",
            "widget_media_pill_preview.xml",
            "widget_media_wide.xml",
            "widget_media_wide_preview.xml",
        )
        for (name in widgets) {
            val file = File(layoutDir, name)
            assertTrue("Missing widget layout $name", file.exists())
            val doc = builder.parse(file)
            val rows = doc.getElementsByTagName("LinearLayout")
            var hasLtrHorizontalRow = false
            for (i in 0 until rows.length) {
                val el = rows.item(i) as Element
                if (el.getAttribute("android:orientation") == "horizontal" &&
                    el.getAttribute("android:layoutDirection") == "ltr"
                ) {
                    hasLtrHorizontalRow = true
                }
            }
            assertTrue("$name must lock its horizontal transport row to LTR", hasLtrHorizontalRow)
        }

        for (name in listOf("widget_media_wide.xml", "widget_media_pill.xml")) {
            val doc = builder.parse(File(layoutDir, name))
            val titles = doc.getElementsByTagName("TextView")
            var hasAnyRtlTitle = false
            for (i in 0 until titles.length) {
                val el = titles.item(i) as Element
                if (el.getAttribute("android:id") == "@+id/widget_title" &&
                    el.getAttribute("android:textDirection") == "anyRtl"
                ) {
                    hasAnyRtlTitle = true
                }
            }
            assertTrue("$name must set android:textDirection=\"anyRtl\" on widget_title", hasAnyRtlTitle)
        }
    }
}
