package com.illustar0.teishucan.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.fromHtml
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.html.HtmlGenerator
import org.intellij.markdown.parser.CancellationToken
import org.intellij.markdown.parser.MarkdownParser
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val NoOpCancellationToken = object : CancellationToken {
    override fun checkCancelled() = Unit
}

@Composable
internal fun ReleaseNotes(
    notes: String,
    modifier: Modifier = Modifier,
) {
    val text = remember(notes) { AnnotatedString.fromHtml(markdownToHtml(notes)) }
    Text(
        text = text,
        modifier = modifier,
        style = MiuixTheme.textStyles.body2,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
    )
}

internal fun markdownToHtml(markdown: String): String {
    if (markdown.isBlank()) return ""
    val normalized: CharSequence = markdown.replace("\r\n", "\n").replace('\r', '\n')
    val flavour = GFMFlavourDescriptor()
    val tree = MarkdownParser(flavour, cancellationToken = NoOpCancellationToken)
        .buildMarkdownTreeFromString(normalized)
    return HtmlGenerator(normalized.toString(), tree, flavour).generateHtml()
}
