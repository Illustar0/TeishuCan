package com.illustar0.teishucan.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import co.touchlab.kermit.Logger
import com.illustar0.teishucan.domain.isHttpsUrl
import com.illustar0.teishucan.ui.component.tryOpenUri
import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.findChildOfType
import org.intellij.markdown.ast.getTextInNode
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMTokenTypes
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
        markdownToAnnotatedString(notes, linkStyles) { link ->
            val url = (link as? LinkAnnotation.Url)?.url.orEmpty()
            if (isHttpsUrl(url)) {
                uriHandler.tryOpenUri(url)
            } else {
                log.w { "Ignored non-HTTPS link in release notes" }
            }
        }
    }
    Text(
        text = text,
        modifier = modifier,
        style = MiuixTheme.textStyles.body2,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
    )
}

/**
 * 把 GFM 格式的更新日志 [markdown] 直接排成富文本：标题加粗放大，列表项带项目符号，链接以 [linkStyles] 着色并交给
 * [linkInteractionListener] 处理。
 *
 * 不经 HTML 中转：`AnnotatedString.fromHtml` 只有 Android 实现，各平台共用这一份排版。
 */
internal fun markdownToAnnotatedString(
    markdown: String,
    linkStyles: TextLinkStyles? = null,
    linkInteractionListener: LinkInteractionListener? = null,
): AnnotatedString {
    if (markdown.isBlank()) return AnnotatedString("")
    val source: CharSequence = markdown.replace("\r\n", "\n").replace('\r', '\n')
    val tree = MarkdownParser(
        ReleaseNotesFlavour,
        assertionsEnabled = false,
        cancellationToken = CancellationToken.NonCancellable,
    ).buildMarkdownTreeFromString(source)
    return ReleaseNotesRenderer(source, linkStyles, linkInteractionListener).render(tree)
}

/** 一至六级标题相对正文的字号倍率，沿用 Android `Html.fromHtml` 中 `<h1>`–`<h6>` 的比例。 */
private val HeadingFontScales = mapOf(
    MarkdownElementTypes.ATX_1 to 1.5f,
    MarkdownElementTypes.SETEXT_1 to 1.5f,
    MarkdownElementTypes.ATX_2 to 1.4f,
    MarkdownElementTypes.SETEXT_2 to 1.4f,
    MarkdownElementTypes.ATX_3 to 1.3f,
    MarkdownElementTypes.ATX_4 to 1.2f,
    MarkdownElementTypes.ATX_5 to 1.1f,
    MarkdownElementTypes.ATX_6 to 1.0f,
)

private const val ListIndent = "  "
private const val BulletPrefix = "• "
private val BackslashEscape = Regex("""\\([!-/:-@\[-`{-~])""")

private class ReleaseNotesRenderer(
    private val source: CharSequence,
    private val linkStyles: TextLinkStyles?,
    private val linkInteractionListener: LinkInteractionListener?,
) {
    private val builder = AnnotatedString.Builder()

    fun render(root: ASTNode): AnnotatedString {
        appendBlocks(root, listDepth = 0)
        return builder.toAnnotatedString()
    }

    private fun appendBlocks(container: ASTNode, listDepth: Int) {
        for (child in container.children) appendBlock(child, listDepth)
    }

    private fun appendBlock(node: ASTNode, listDepth: Int) {
        val headingScale = HeadingFontScales[node.type]
        when {
            headingScale != null -> {
                startBlock()
                val content = node.findChildOfType(MarkdownTokenTypes.ATX_CONTENT)
                    ?: node.findChildOfType(MarkdownTokenTypes.SETEXT_CONTENT)
                    ?: return
                builder.withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = headingScale.em)) {
                    appendInlines(content.children.trimWhitespace())
                }
            }
            node.type == MarkdownElementTypes.PARAGRAPH -> {
                startBlock()
                appendInlines(node.children.trimWhitespace())
            }
            node.type == MarkdownElementTypes.UNORDERED_LIST || node.type == MarkdownElementTypes.ORDERED_LIST ->
                appendList(node, listDepth)
            node.type == MarkdownElementTypes.BLOCK_QUOTE -> appendBlocks(node, listDepth)
            node.type == MarkdownElementTypes.CODE_FENCE || node.type == MarkdownElementTypes.CODE_BLOCK -> {
                startBlock()
                builder.withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) { append(codeBlockText(node)) }
            }
            node.type in IgnoredBlockTypes -> Unit
            else -> {
                startBlock()
                builder.append(node.text().trim())
            }
        }
    }

    private fun appendList(list: ASTNode, listDepth: Int) {
        val isOrdered = list.type == MarkdownElementTypes.ORDERED_LIST
        for (item in list.children.filter { it.type == MarkdownElementTypes.LIST_ITEM }) {
            startBlock()
            builder.append(ListIndent.repeat(listDepth))
            val marker = item.findChildOfType(MarkdownTokenTypes.LIST_NUMBER)
            builder.append(if (isOrdered && marker != null) "${marker.text().trim()} " else BulletPrefix)
            var isFirstContent = true
            for (child in item.children) {
                when (child.type) {
                    MarkdownElementTypes.PARAGRAPH -> {
                        // 首段紧跟项目符号，之后的段落另起一行。
                        if (!isFirstContent) startBlock()
                        appendInlines(child.children.trimWhitespace())
                        isFirstContent = false
                    }
                    MarkdownElementTypes.UNORDERED_LIST, MarkdownElementTypes.ORDERED_LIST -> {
                        appendList(child, listDepth + 1)
                        isFirstContent = false
                    }
                    in ListMarkerTypes -> Unit
                    else -> appendBlock(child, listDepth + 1)
                }
            }
        }
    }

    private fun appendInlines(nodes: List<ASTNode>) {
        for (node in nodes) appendInline(node)
    }

    private fun appendInline(node: ASTNode) {
        when (node.type) {
            MarkdownTokenTypes.EOL -> builder.append(' ')
            MarkdownTokenTypes.HARD_LINE_BREAK -> builder.append('\n')
            MarkdownElementTypes.STRONG -> builder.withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                appendInlines(node.children.withoutDelimiters(MarkdownTokenTypes.EMPH))
            }
            MarkdownElementTypes.EMPH -> builder.withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                appendInlines(node.children.withoutDelimiters(MarkdownTokenTypes.EMPH))
            }
            GFMElementTypes.STRIKETHROUGH -> builder.withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                appendInlines(node.children.withoutDelimiters(GFMTokenTypes.TILDE))
            }
            MarkdownElementTypes.CODE_SPAN -> builder.withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) {
                append(node.children.withoutDelimiters(MarkdownTokenTypes.BACKTICK).joinToString("") { it.text() })
            }
            MarkdownElementTypes.INLINE_LINK -> {
                val label = node.findChildOfType(MarkdownElementTypes.LINK_TEXT)?.bracketedContent().orEmpty()
                val url = node.findChildOfType(MarkdownElementTypes.LINK_DESTINATION)?.text()?.trim()
                if (url.isNullOrEmpty()) appendInlines(label) else appendLink(url) { appendInlines(label) }
            }
            // git-cliff 的版本号标题写作 `[1.2.0]`，没有对应的链接定义，原样保留方括号。
            MarkdownElementTypes.FULL_REFERENCE_LINK, MarkdownElementTypes.SHORT_REFERENCE_LINK ->
                builder.append(node.text().replace(BackslashEscape, "$1"))
            MarkdownElementTypes.IMAGE -> {
                val altText = node.findChildOfType(MarkdownElementTypes.INLINE_LINK)
                    ?.findChildOfType(MarkdownElementTypes.LINK_TEXT)
                appendInlines(altText?.bracketedContent().orEmpty())
            }
            MarkdownElementTypes.AUTOLINK -> {
                val url = node.findChildOfType(MarkdownTokenTypes.AUTOLINK)?.text().orEmpty()
                appendLink(url) { builder.append(url) }
            }
            GFMTokenTypes.GFM_AUTOLINK -> {
                val url = node.text()
                appendLink(url) { builder.append(url) }
            }
            MarkdownTokenTypes.HTML_TAG -> Unit
            MarkdownTokenTypes.TEXT -> builder.append(node.text().replace(BackslashEscape, "$1"))
            else -> if (node.children.isEmpty()) builder.append(node.text()) else appendInlines(node.children)
        }
    }

    private inline fun appendLink(url: String, content: () -> Unit) {
        builder.withLink(LinkAnnotation.Url(url, linkStyles, linkInteractionListener)) { content() }
    }

    /** 块与块之间换一行，保持更新日志紧凑。 */
    private fun startBlock() {
        if (builder.length > 0) builder.append('\n')
    }

    private fun codeBlockText(node: ASTNode): String = node.children
        .filter { it.type == MarkdownTokenTypes.CODE_FENCE_CONTENT || it.type == MarkdownTokenTypes.CODE_LINE ||
            it.type == MarkdownTokenTypes.EOL }
        .joinToString("") { it.text() }
        .trim('\n')

    private fun ASTNode.text(): String = getTextInNode(source).toString()

    /** 去掉 `[` 与 `]`，只留链接文字本身的节点。 */
    private fun ASTNode.bracketedContent(): List<ASTNode> =
        children.filterNot { it.type == MarkdownTokenTypes.LBRACKET || it.type == MarkdownTokenTypes.RBRACKET }
}

private val ListMarkerTypes = setOf(MarkdownTokenTypes.LIST_BULLET, MarkdownTokenTypes.LIST_NUMBER)

private val IgnoredBlockTypes = setOf(
    MarkdownTokenTypes.EOL,
    MarkdownTokenTypes.WHITE_SPACE,
    MarkdownTokenTypes.HORIZONTAL_RULE,
    MarkdownElementTypes.LINK_DEFINITION,
    MarkdownElementTypes.HTML_BLOCK,
)

private fun List<ASTNode>.withoutDelimiters(delimiter: IElementType): List<ASTNode> = filterNot { it.type == delimiter }

private val WhitespaceTypes = setOf(MarkdownTokenTypes.WHITE_SPACE, MarkdownTokenTypes.EOL)

private fun List<ASTNode>.trimWhitespace(): List<ASTNode> =
    dropWhile { it.type in WhitespaceTypes }.dropLastWhile { it.type in WhitespaceTypes }
