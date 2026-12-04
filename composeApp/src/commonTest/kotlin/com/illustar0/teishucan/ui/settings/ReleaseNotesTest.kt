package com.illustar0.teishucan.ui.settings

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.font.FontWeight
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReleaseNotesTest {
    @Test
    fun markdownToAnnotatedString_blankInput_returnsEmptyText() {
        assertEquals("", markdownToAnnotatedString("").text)
        assertEquals("", markdownToAnnotatedString("   \r\n  ").text)
    }

    @Test
    fun markdownToAnnotatedString_gitCliffNotes_rendersHeadingsAndBulletedItems() {
        val notes = markdownToAnnotatedString(
            """
            ## [1.2.0] - 2026-12-03

            ### Features

            - Add **update** check
            - Support proxy

            """.trimIndent().replace("\n", "\r\n"),
        )

        assertEquals(
            """
            [1.2.0] - 2026-12-03
            Features
            • Add update check
            • Support proxy
            """.trimIndent(),
            notes.text,
        )
        assertTrue(notes.isBold("Features"))
        assertTrue(notes.isBold("update"))
        assertTrue(!notes.isBold("Support proxy"))
    }

    @Test
    fun markdownToAnnotatedString_nestedList_indentsChildItems() {
        val notes = markdownToAnnotatedString("- Parent\n  - Child")

        assertEquals("• Parent\n  • Child", notes.text)
    }

    @Test
    fun markdownToAnnotatedString_inlineAndBareLinks_annotateUrlsOverVisibleText() {
        val notes = markdownToAnnotatedString("See [the docs](https://example.com/docs) or https://example.com/faq")

        assertEquals("See the docs or https://example.com/faq", notes.text)
        val links = notes.getLinkAnnotations(0, notes.length).map { range ->
            notes.text.substring(range.start, range.end) to (range.item as LinkAnnotation.Url).url
        }
        assertEquals(
            listOf("the docs" to "https://example.com/docs", "https://example.com/faq" to "https://example.com/faq"),
            links,
        )
    }

    @Test
    fun markdownToAnnotatedString_escapedPunctuation_dropsBackslashes() {
        assertEquals("Use *stars* literally", markdownToAnnotatedString("""Use \*stars\* literally""").text)
    }
}

private fun AnnotatedString.isBold(fragment: String): Boolean {
    val start = text.indexOf(fragment)
    val end = start + fragment.length
    return spanStyles.any { it.item.fontWeight == FontWeight.Bold && it.start <= start && it.end >= end }
}
