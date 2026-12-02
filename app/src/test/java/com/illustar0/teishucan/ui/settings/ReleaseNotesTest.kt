package com.illustar0.teishucan.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseNotesTest {
    @Test
    fun markdownToHtml_blankInput_returnsEmptyString() {
        assertEquals("", markdownToHtml(""))
        assertEquals("", markdownToHtml("   \r\n  "))
    }

    @Test
    fun markdownToHtml_gfmReleaseNotes_rendersHeadingsAndListItems() {
        val html = markdownToHtml("## Features\r\n- Add **update** check\r\n- Support proxy")

        assertTrue(html.contains("<h2>Features</h2>"))
        assertTrue(html.contains("<li>Add <strong>update</strong> check</li>"))
        assertTrue(html.contains("<li>Support proxy</li>"))
    }
}
