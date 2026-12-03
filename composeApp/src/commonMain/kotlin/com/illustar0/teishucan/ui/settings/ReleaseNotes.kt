package com.illustar0.teishucan.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextDecoration
import co.touchlab.kermit.Logger
import com.illustar0.teishucan.domain.isHttpsUrl
import com.illustar0.teishucan.ui.component.tryOpenUri
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.html.HtmlGenerator
import org.intellij.markdown.parser.CancellationToken
import org.intellij.markdown.parser.MarkdownParser
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val log = Logger.withTag("TeishuCan.Update")
private val ReleaseNotesFlavour = GFMFlavourDescriptor()

@Composable
internal fun ReleaseNotes(
    notes: String,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    val primaryColor = MiuixTheme.colorScheme.primary
    val linkStyles = remember(primaryColor) {
        TextLinkStyles(style = SpanStyle(color = primaryColor, textDecoration = TextDecoration.Underline))
    }
    val text = remember(notes, linkStyles, uriHandler) {
        AnnotatedString.fromHtml(
            htmlString = markdownToHtml(notes),
            linkStyles = linkStyles,
            linkInteractionListener = { link ->
                val url = (link as? LinkAnnotation.Url)?.url.orEmpty()
                if (isHttpsUrl(url)) {
                    uriHandler.tryOpenUri(url)
                } else {
                    log.w { "Ignored non-HTTPS link in release notes" }
                }
            },
        )
    }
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
    val tree = MarkdownParser(
        ReleaseNotesFlavour,
        assertionsEnabled = false,
        cancellationToken = CancellationToken.NonCancellable,
    ).buildMarkdownTreeFromString(normalized)
    return HtmlGenerator(normalized.toString(), tree, ReleaseNotesFlavour).generateHtml()
}
