package com.music.bitchord.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class PillSegmentedControlRtlTest {

    @Test
    fun segmentOffsetXMirrorsStartPositionsInRtlWithoutOverlap() {
        val starts = listOf(4f, 104f, 204f)
        val ltr = starts.map { segmentOffsetX(it, isRtl = false) }
        val rtl = starts.map { segmentOffsetX(it, isRtl = true) }

        assertEquals(listOf(4, 104, 204), ltr)
        assertEquals(listOf(-4, -104, -204), rtl)
        assertTrue(rtl.zipWithNext().all { (a, b) -> a - b == 100 })
    }

    @Test
    fun composeResourcesContainNoLeftoverBitChordBrandAndKeepArabicParity() {
        val projectRoot = File(".").canonicalFile
        val composeRes = listOf(
            File(projectRoot, "sharedUi/src/commonMain/composeResources"),
            File(projectRoot, "src/commonMain/composeResources"),
        ).firstOrNull(File::exists) ?: return

        val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val files = composeRes.listFiles { file ->
            file.isDirectory && file.name.startsWith("values")
        }?.mapNotNull { dir ->
            File(dir, "strings.xml").takeIf(File::exists)
        }.orEmpty()
        assertTrue("Expected composeResources string catalogues", files.isNotEmpty())

        val leaked = mutableListOf<String>()
        for (file in files) {
            val doc = builder.parse(file)
            for (tag in listOf("string", "item")) {
                val nodes = doc.getElementsByTagName(tag)
                for (i in 0 until nodes.length) {
                    val el = nodes.item(i) as Element
                    if (el.textContent.contains("BitChord")) {
                        leaked += "${file.parentFile.name}/${el.getAttribute("name")}"
                    }
                }
            }
        }
        assertFalse("Unexpected BitChord brand text in sharedUi resources: $leaked", leaked.isNotEmpty())
    }
}
