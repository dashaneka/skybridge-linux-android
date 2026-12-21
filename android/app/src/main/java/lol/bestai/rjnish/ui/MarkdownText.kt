package lol.bestai.rjnish.ui

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.LruCache
import android.webkit.WebView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import lol.bestai.rjnish.data.CacheStore
import lol.bestai.rjnish.data.MediaRef
import lol.bestai.rjnish.data.RjnishClient

private sealed class MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock()
    data class Bullet(val marker: String, val text: String) : MdBlock()
    data class CheckItem(val checked: Boolean, val text: String) : MdBlock()
    data class Blockquote(val text: String) : MdBlock()
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MdBlock()
    data class CodeBlock(val language: String, val code: String) : MdBlock()
    data class InlineImage(val alt: String, val source: String) : MdBlock()
    data class Paragraph(val text: String) : MdBlock()
    data object Divider : MdBlock()
}

private val INLINE_IMG_REGEX = Regex("""!\[([^\]]*)\]\(([^)\s]+)\)""")
private val TABLE_SEP_REGEX = Regex("""^\|?\s*:?-{2,}:?\s*(\|\s*:?-{2,}:?\s*)+\|?$""")
private val HEADING_REGEX = Regex("^(#{1,4})\\s+(.+)$")
private val CHECK_REGEX = Regex("^[-*]\\s+\\[([ xX])\\]\\s+(.+)$")
private val DURATION_PREFIX = Regex("""^(?:\*\*)?(\d{1,3}\s+min(?:utes?)?)(?:\*\*)?\s*[:–—-]\s+(.+)$""", RegexOption.IGNORE_CASE)
private val BULLET_REGEX = Regex("^[-*•]\\s+(.+)$")
private val NUM_REGEX = Regex("^(\\d+\\.)\\s+(.+)$")
private val TABLE_MD_STRIP_REGEX = Regex("""[*_`\[\]]|\((?:https?|file)://[^)]+\)""")
private val markdownBlocksCache = LruCache<String, List<MdBlock>>(256)

private fun parseBlocksCached(raw: String): List<MdBlock> {
    if (raw.length > 24_000) return parseBlocks(raw)
    markdownBlocksCache.get(raw)?.let { return it }
    return parseBlocks(raw).also { markdownBlocksCache.put(raw, it) }
}

private fun splitTableRow(line: String): List<String> {
    return line.trim()
        .removePrefix("|")
        .removeSuffix("|")
        .split("|")
        .map { it.trim() }
}

private fun parseBlocks(raw: String, streaming: Boolean = false): List<MdBlock> {
    val lines = raw.replace("\r\n", "\n").lines()
    val blocks = mutableListOf<MdBlock>()
    var i = 0
    val paraBuf = mutableListOf<String>()

    fun flushPara() {
        if (paraBuf.isNotEmpty()) {
            val joined = paraBuf.joinToString("\n").trim()
            if (joined.isNotEmpty()) blocks.add(MdBlock.Paragraph(joined))
            paraBuf.clear()
        }
    }

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        // Fenced code block with optional language tag
        if (trimmed.startsWith("```")) {
            flushPara()
            val lang = trimmed.removePrefix("```").trim().lowercase()
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                codeLines.add(lines[i])
                i++
            }
            if (streaming && i >= lines.size && lang in setOf("html", "visual", "html-visual", "svg", "rjnish-widget")) {
                blocks.add(MdBlock.Paragraph("Preparing preview…"))
            } else blocks.add(MdBlock.CodeBlock(language = lang, code = codeLines.joinToString("\n")))
            i++
            continue
        }

        if (trimmed.isEmpty()) {
            flushPara()
            i++
            continue
        }

        if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
            flushPara()
            blocks.add(MdBlock.Divider)
            i++
            continue
        }

        // Markdown Table detection: header row + |---| separator row
        if (trimmed.contains("|") && i + 1 < lines.size && TABLE_SEP_REGEX.matches(lines[i + 1].trim())) {
            flushPara()
            val headers = splitTableRow(trimmed)
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size) {
                val rTrim = lines[i].trim()
                if (rTrim.isEmpty() || !rTrim.contains("|")) break
                rows.add(splitTableRow(rTrim))
                i++
            }
            if (headers.isNotEmpty()) {
                blocks.add(MdBlock.Table(headers = headers, rows = rows))
            }
            continue
        }

        // Blockquote (> ...)
        if (trimmed.startsWith(">")) {
            flushPara()
            val quoteLines = mutableListOf<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                quoteLines.add(lines[i].trim().removePrefix(">").trim())
                i++
            }
            val joined = quoteLines.joinToString("\n").trim()
            if (joined.isNotEmpty()) blocks.add(MdBlock.Blockquote(joined))
            continue
        }

        // Inline Markdown images ![alt](url_or_path)
        if (INLINE_IMG_REGEX.containsMatchIn(trimmed)) {
            flushPara()
            var rest = trimmed
            INLINE_IMG_REGEX.findAll(trimmed).forEach { m ->
                blocks.add(
                    MdBlock.InlineImage(
                        alt = m.groupValues[1].trim(),
                        source = m.groupValues[2].trim().removePrefix("file://")
                    )
                )
                rest = rest.replace(m.value, "").trim()
            }
            if (rest.isNotEmpty()) {
                blocks.add(MdBlock.Paragraph(rest))
            }
            i++
            continue
        }

        val headingMatch = HEADING_REGEX.matchEntire(trimmed)
        if (headingMatch != null) {
            flushPara()
            blocks.add(MdBlock.Heading(headingMatch.groupValues[1].length, headingMatch.groupValues[2].trim()))
            i++
            continue
        }

        // Task checklist (- [x] / - [ ])
        val checkMatch = CHECK_REGEX.matchEntire(trimmed)
        if (checkMatch != null) {
            flushPara()
            val isChecked = checkMatch.groupValues[1].equals("x", ignoreCase = true)
            blocks.add(MdBlock.CheckItem(isChecked, checkMatch.groupValues[2].trim()))
            i++
            continue
        }

        val bulletMatch = BULLET_REGEX.matchEntire(trimmed)
        if (bulletMatch != null) {
            flushPara()
            blocks.add(MdBlock.Bullet("•", bulletMatch.groupValues[1].trim()))
            i++
            continue
        }

        val numMatch = NUM_REGEX.matchEntire(trimmed)
        if (numMatch != null) {
            flushPara()
            blocks.add(MdBlock.Bullet(numMatch.groupValues[1], numMatch.groupValues[2].trim()))
            i++
            continue
        }

        paraBuf.add(line)
        i++
    }
    flushPara()
    return blocks
}

private fun fileUrlToMediaRef(rawUrl: String, label: String): MediaRef {
    val clean = rawUrl.removePrefix("file://").substringBefore("#").substringBefore("?").trimEnd('/')
    val baseName = clean.substringAfterLast('/')
    val ext = if (baseName.contains('.') && !baseName.startsWith('.')) {
        baseName.substringAfterLast('.').lowercase()
    } else {
        ""
    }
    val name = cleanAttachmentLabel(label).ifBlank { baseName.ifBlank { clean } }
    val isImg = ext in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic", "heif", "avif")
    return MediaRef(displayName = name, source = clean, isImage = isImg, ext = ext)
}

private val INLINE_TOKEN_REGEX = Regex(
    """(\[([^\]]+)\]\(((?:https?|file)://[^\s)]+)\))|(`([^`]+)`)|(\*\*([^\n]+?)\*\*)|(__([^\n]+?)__)|(\*([^*\n]+?)\*)|(https?://[^\s)\]>]+)"""
)

private fun AnnotatedString.Builder.appendInlineMarkdown(
    text: String,
    linkStyles: TextLinkStyles,
    onFileClick: (String, String) -> Unit,
    onUrlClick: (String) -> Unit,
    depth: Int = 0
) {
    if (depth > 3 || text.isEmpty()) {
        append(text)
        return
    }
    var cursor = 0
    for (m in INLINE_TOKEN_REGEX.findAll(text)) {
        if (m.range.first > cursor) {
            append(text.substring(cursor, m.range.first))
        }
        when {
            // [label](https://... or file:///...)
            m.groupValues[1].isNotEmpty() -> {
                val label = m.groupValues[2]
                val target = m.groupValues[3]
                val start = length
                appendInlineMarkdown(label, linkStyles, onFileClick, onUrlClick, depth + 1)
                val isFile = target.startsWith("file://")
                addLink(
                    LinkAnnotation.Clickable(
                        tag = if (isFile) "FILE" else "URL",
                        styles = linkStyles,
                        linkInteractionListener = {
                            if (isFile) onFileClick(target, label) else onUrlClick(target)
                        }
                    ),
                    start,
                    length
                )
            }
            // `inline code` — soft translucent pill that blends cleanly inside iMessage bubbles
            m.groupValues[4].isNotEmpty() -> {
                val code = m.groupValues[5]
                val start = length
                append("\u2009$code\u2009")
                addStyle(
                    SpanStyle(
                        fontFamily = AnthropicMono,
                        fontSize = 13.sp,
                        background = DuetInk.copy(alpha = if (DuetIsDark) 0.11f else 0.07f),
                        color = DuetInk
                    ),
                    start,
                    length
                )
            }
            // **bold** (recursively parses nested `code`, *italic*, and links inside bold!)
            m.groupValues[6].isNotEmpty() -> {
                val boldText = m.groupValues[7]
                val start = length
                appendInlineMarkdown(boldText, linkStyles, onFileClick, onUrlClick, depth + 1)
                addStyle(
                    SpanStyle(
                        fontWeight = if (boldText.length > 55) FontWeight.SemiBold else FontWeight.Bold,
                        color = DuetInk
                    ),
                    start,
                    length
                )
            }
            // __bold__
            m.groupValues[8].isNotEmpty() -> {
                val boldText = m.groupValues[9]
                val start = length
                appendInlineMarkdown(boldText, linkStyles, onFileClick, onUrlClick, depth + 1)
                addStyle(
                    SpanStyle(
                        fontWeight = if (boldText.length > 55) FontWeight.SemiBold else FontWeight.Bold,
                        color = DuetInk
                    ),
                    start,
                    length
                )
            }
            // *italic* (recursively parses nested `code` and links inside italics!)
            m.groupValues[10].isNotEmpty() -> {
                val emphasisText = m.groupValues[11]
                val start = length
                appendInlineMarkdown(emphasisText, linkStyles, onFileClick, onUrlClick, depth + 1)
                addStyle(
                    SpanStyle(
                        fontWeight = FontWeight.Bold,
                        color = DuetInkSecondary
                    ),
                    start,
                    length
                )
            }
            // Bare https:// URL
            m.groupValues[12].isNotEmpty() -> {
                val url = m.groupValues[12]
                val start = length
                append(url)
                addLink(
                    LinkAnnotation.Clickable(
                        tag = "URL",
                        styles = linkStyles,
                        linkInteractionListener = { onUrlClick(url) }
                    ),
                    start,
                    length
                )
            }
        }
        cursor = m.range.last + 1
    }
    if (cursor < text.length) {
        append(text.substring(cursor))
    }
}

private fun parseInlineMarkdown(
    text: String,
    onFileClick: (String, String) -> Unit,
    onUrlClick: (String) -> Unit
): AnnotatedString {
    val linkStyles = TextLinkStyles(
        style = SpanStyle(
            color = GlassAction,
            textDecoration = TextDecoration.Underline
        )
    )
    return buildAnnotatedString {
        appendInlineMarkdown(text, linkStyles, onFileClick, onUrlClick, depth = 0)
    }
}

@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    textColor: Color = DuetInk,
    client: RjnishClient? = null,
    cache: CacheStore? = null,
    baseUrl: String = "",
    authToken: String = "",
    streaming: Boolean = false,
    onOpenMedia: ((MediaRef) -> Unit)? = null
) {
    val context = LocalContext.current
    val blocks = remember(markdown, streaming) { if (streaming) parseBlocks(markdown, true) else parseBlocksCached(markdown) }

    val openFile: (String, String) -> Unit = { rawUrl, label ->
        onOpenMedia?.invoke(fileUrlToMediaRef(rawUrl, label))
    }
    val openUrl: (String) -> Unit = { url ->
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
        }
    }

    // Reserve the display face for headings, including during streaming.
    val isEditorial = IsEditorialFont
    val bodyStyle = TextStyle(
        fontFamily = AnthropicSans,
        fontWeight = FontWeight.Normal,
        color = textColor,
        fontSize = 14.5.sp,
        lineHeight = 21.5.sp
    )

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(if (markdown.length > 300) 12.dp else 8.dp)
    ) {
        blocks.forEachIndexed { idx, block ->
            when (block) {
                is MdBlock.Heading -> {
                    if (idx > 0) Spacer(Modifier.height(6.dp))
                    val styled = remember(block.text, DuetIsDark, activeFontPreset) {
                        parseInlineMarkdown(block.text.removePrefix("🔴").removePrefix("🟠").removePrefix("🟢").trimStart(), openFile, openUrl)
                    }
                    val useInstrument = isEditorial && block.level <= 3
                    Text(
                        text = styled,
                        fontFamily = if (useInstrument) RjnishEditorialDisplay else AnthropicSans,
                        fontStyle = FontStyle.Normal,
                        fontWeight = FontWeight.Bold,
                        color = DuetInk,
                        fontSize = when (block.level) {
                            1 -> if (isEditorial) 22.sp else 21.5.sp
                            2 -> if (isEditorial) 21.sp else 19.sp
                            else -> if (isEditorial) 18.5.sp else 17.5.sp
                        },
                        lineHeight = if (useInstrument) 26.sp else 24.sp,
                        letterSpacing = if (useInstrument) (-0.4).sp else (-0.25).sp
                    )
                }

                is MdBlock.InlineImage -> {
                    val ref = remember(block.source) {
                        val clean = block.source.substringBefore("#").substringBefore("?")
                        val ext = clean.substringAfterLast('.', "jpg").lowercase()
                        MediaRef(
                            displayName = block.alt.ifBlank { clean.substringAfterLast('/') },
                            source = block.source,
                            isImage = true,
                            ext = ext
                        )
                    }
                    if (client != null && cache != null) {
                        InlineCachedImageCard(
                            ref = ref,
                            client = client,
                            cache = cache,
                            baseUrl = baseUrl,
                            token = authToken,
                            fullWidth = true,
                            onClick = { onOpenMedia?.invoke(ref) }
                        )
                    }
                }

                is MdBlock.CheckItem -> {
                    val styled = remember(block.text, DuetIsDark, activeFontPreset) { parseInlineMarkdown(block.text, openFile, openUrl) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Surface(
                            color = if (block.checked) DuetTerracotta else Color.Transparent,
                            border = BorderStroke(1.3.dp, if (block.checked) DuetTerracotta else DuetInkMuted),
                            shape = RoundedCornerShape(5.dp),
                            modifier = Modifier
                                .padding(top = 5.dp)
                                .size(17.dp)
                        ) {
                            if (block.checked) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                }
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = styled,
                            style = bodyStyle.copy(
                                color = if (block.checked) DuetInkSecondary else textColor,
                                textDecoration = if (block.checked) TextDecoration.LineThrough else TextDecoration.None
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MdBlock.Bullet -> {
                    val timed = remember(block.text, block.marker) {
                        if (block.marker == "•") DURATION_PREFIX.matchEntire(block.text) else null
                    }
                    val detail = timed?.groupValues?.get(2) ?: block.text
                    val styled = remember(detail, DuetIsDark, activeFontPreset) { parseInlineMarkdown(detail, openFile, openUrl) }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        if (timed == null && block.marker == "•" && detail.startsWith("**")) {
                            val tint = listOf(GlassAction,DuetSage,DuetTerracotta)[idx % 3]
                            Icon(Icons.Rounded.AutoAwesome,null,Modifier.padding(top=2.dp).size(19.dp)
                                .background(tint.copy(alpha=.12f),RoundedCornerShape(6.dp)).padding(3.dp),tint=tint)
                        } else Text(
                            text = timed?.groupValues?.get(1) ?: block.marker,
                            fontFamily = AnthropicSans,
                            fontWeight = if (timed != null) FontWeight.SemiBold else FontWeight.Normal,
                            color = GlassAction,
                            fontSize = 14.5.sp,
                            lineHeight = 20.sp
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = styled,
                            style = bodyStyle,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MdBlock.Blockquote -> {
                    val styled = remember(block.text, DuetIsDark, activeFontPreset) { parseInlineMarkdown(block.text, openFile, openUrl) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .padding(vertical = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(2.dp))
                                .background(DuetTerracotta.copy(alpha = 0.72f))
                        )
                        Spacer(Modifier.width(13.dp))
                        Text(
                            text = styled,
                            style = bodyStyle.copy(
                                fontWeight = FontWeight.Bold,
                                color = DuetInkSecondary
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MdBlock.Table -> {
                    MarkdownTableCard(
                        headers = block.headers,
                        rows = block.rows,
                        openFile = openFile,
                        openUrl = openUrl
                    )
                }

                is MdBlock.CodeBlock -> {
                    if (block.language == "rjnish-widget") {
                        lol.bestai.rjnish.widgets.WidgetOffer(draft = block.code)
                    } else if (isRenderableVisualBlock(block.language, block.code)) {
                        InlineHtmlVisualCard(language = block.language, htmlCode = block.code)
                    } else {
                        CopyableCodeBlock(language = block.language, code = block.code)
                    }
                }

                is MdBlock.Divider -> {
                    HorizontalDivider(
                        color = DuetBorder,
                        thickness = 0.8.dp,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }

                is MdBlock.Paragraph -> {
                    val styled = remember(block.text, DuetIsDark, activeFontPreset) { parseInlineMarkdown(block.text, openFile, openUrl) }
                    if (Regex("""\[[^\]]+]\(file:///home/[^)\s]+\)""").matches(block.text)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.FileDownload, null, tint = GlassAction, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(7.dp))
                            Text(text = styled, style = bodyStyle.copy(fontSize = 13.sp))
                        }
                    } else {
                        Text(text = styled, style = bodyStyle)
                    }
                }
            }
        }
    }
}

private fun isRenderableVisualBlock(language: String, code: String): Boolean {
    val lang = language.trim().lowercase()
    if (lang !in setOf("html", "svg", "html-visual", "visual")) return false
    val trimmed = code.trim()
    if (trimmed.length < 40 || !trimmed.contains("<") || !trimmed.contains(">")) return false
    val low = trimmed.lowercase()
    return lang == "svg" ||
        lang == "visual" ||
        lang == "html-visual" ||
        low.contains("<!doctype") ||
        low.contains("<html") ||
        low.contains("<style") ||
        low.contains("<svg") ||
        low.contains("<canvas") ||
        low.contains("<script") ||
        (low.contains("<div") && (low.contains("style=") || low.contains("class=")))
}

private fun wrapHtmlForInlineCard(language: String, raw: String): String {
    val trimmed = raw.trim()
    val low = trimmed.lowercase()
    if (low.contains("<!doctype") || low.contains("<html")) {
        return trimmed
    }
    val bodyContent = if (language.lowercase() == "svg" && !low.contains("<body")) {
        "<div style=\"display:flex;justify-content:center;align-items:center;min-height:100%;\">$trimmed</div>"
    } else {
        trimmed
    }
    return """
        <!doctype html>
        <html>
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1.0" />
          <style>
            * { box-sizing: border-box; }
            html, body {
              margin: 0;
              padding: 12px;
              background: #FAF9F5;
              color: #1F1E1C;
              font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
            }
            svg, img, canvas { max-width: 100%; height: auto; }
          </style>
        </head>
        <body>$bodyContent</body>
        </html>
    """.trimIndent()
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun InlineHtmlVisualCard(language: String, htmlCode: String) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var showCode by remember(htmlCode) { mutableStateOf(false) }
    var fullscreen by remember(htmlCode) { mutableStateOf(false) }
    var copied by remember(htmlCode) { mutableStateOf(false) }
    val document = remember(language, htmlCode) { wrapHtmlForInlineCard(language, htmlCode) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    Surface(
        color = DuetCard,
        border = BorderStroke(1.dp, DuetBorder),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DuetSurfaceMuted)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = DuetTerracotta,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (language.lowercase() == "svg") "SVG Visual" else "Visual Preview",
                    fontFamily = AnthropicSans,
                    fontWeight = FontWeight.SemiBold,
                    color = DuetInk,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showCode = !showCode
                        }
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (showCode) Icons.Rounded.Visibility else Icons.Rounded.Code,
                        contentDescription = if (showCode) "Show preview" else "Show code",
                        tint = DuetInkSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (showCode) "Preview" else "Code",
                        fontFamily = AnthropicSans,
                        color = DuetInkSecondary,
                        fontSize = 11.5.sp
                    )
                }
                Spacer(Modifier.width(4.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("html", htmlCode))
                            copied = true
                        }
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = "Copy",
                        tint = if (copied) DuetSage else DuetInkSecondary,
                        modifier = Modifier.size(13.dp)
                    )
                }
                Spacer(Modifier.width(2.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            fullscreen = true
                        }
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Fullscreen,
                        contentDescription = "Expand visual",
                        tint = DuetTerracotta,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            HorizontalDivider(color = DuetBorder, thickness = 0.8.dp)
            if (showCode) {
                Text(
                    text = htmlCode,
                    fontFamily = AnthropicMono,
                    color = DuetInk,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                )
            } else {
                val sandboxClient = remember {
                    object : android.webkit.WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: android.webkit.WebResourceRequest?): Boolean = true
                        override fun shouldInterceptRequest(view: WebView?, request: android.webkit.WebResourceRequest?): android.webkit.WebResourceResponse? {
                            val host = request?.url?.host?.lowercase()
                            return if (host == "rjnish.local") null
                            else android.webkit.WebResourceResponse("text/plain", "utf-8", java.io.ByteArrayInputStream(ByteArray(0)))
                        }
                    }
                }
                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(310.dp),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            setBackgroundColor(android.graphics.Color.parseColor("#FAF9F5"))
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = false
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            webViewClient = sandboxClient
                            tag = document
                            loadDataWithBaseURL("https://rjnish.local/", document, "text/html", "utf-8", null)
                        }
                    },
                    update = { wv ->
                        if (wv.tag != document) {
                            wv.tag = document
                            wv.loadDataWithBaseURL("https://rjnish.local/", document, "text/html", "utf-8", null)
                        }
                    },
                    onRelease = { wv ->
                        wv.stopLoading()
                        wv.destroy()
                    }
                )
            }
        }
    }

    if (fullscreen) {
        Dialog(
            onDismissRequest = { fullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(DuetCanvas)
                    .statusBarsPadding()
            ) {
                Surface(color = DuetCard) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { fullscreen = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = DuetInk)
                        }
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = DuetTerracotta, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Visual Preview",
                            fontFamily = AnthropicSans,
                            fontWeight = FontWeight.SemiBold,
                            color = DuetInk,
                            fontSize = 15.5.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                HorizontalDivider(color = DuetBorder, thickness = 0.8.dp)
                AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            setBackgroundColor(android.graphics.Color.parseColor("#FAF9F5"))
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = false
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            webViewClient = object : android.webkit.WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView?, request: android.webkit.WebResourceRequest?): Boolean = true
                                override fun shouldInterceptRequest(view: WebView?, request: android.webkit.WebResourceRequest?): android.webkit.WebResourceResponse? {
                                    val host = request?.url?.host?.lowercase()
                                    return if (host == "rjnish.local") null
                                    else android.webkit.WebResourceResponse("text/plain", "utf-8", java.io.ByteArrayInputStream(ByteArray(0)))
                                }
                            }
                            loadDataWithBaseURL("https://rjnish.local/", document, "text/html", "utf-8", null)
                        }
                    },
                    onRelease = { wv ->
                        wv.stopLoading()
                        wv.destroy()
                    }
                )
            }
        }
    }
}

@Composable
private fun CopyableCodeBlock(language: String, code: String) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var copied by remember(code) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    Surface(
        color = DuetCodeBg,
        border = BorderStroke(1.dp, DuetBorder),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            // Sleek Code Header with Language Tag + 1-Tap Copy
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DuetSurfaceMuted)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = language.ifBlank { "code" },
                    fontFamily = AnthropicMono,
                    color = DuetInkSecondary,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("code", code))
                            copied = true
                        }
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = "Copy code",
                        tint = if (copied) DuetSage else DuetInkSecondary,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (copied) "Copied" else "Copy",
                        fontFamily = AnthropicSans,
                        color = if (copied) DuetSage else DuetInkSecondary,
                        fontSize = 11.5.sp
                    )
                }
            }
            HorizontalDivider(color = DuetBorder, thickness = 0.8.dp)
            Text(
                text = code,
                fontFamily = AnthropicMono,
                color = DuetInk,
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            )
        }
    }
}

@Composable
private fun MarkdownTableCard(
    headers: List<String>,
    rows: List<List<String>>,
    openFile: (String, String) -> Unit,
    openUrl: (String) -> Unit
) {
    val colCount = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0)
    if (colCount == 0) return

    // Compute natural column widths from stripped text length so every row aligns pixel-perfectly
    val rawColWidths = remember(headers, rows, colCount) {
        (0 until colCount).map { c ->
            var maxChars = headers.getOrElse(c) { "" }.replace(TABLE_MD_STRIP_REGEX, "").trim().length
            rows.forEach { r ->
                val len = r.getOrElse(c) { "" }.replace(TABLE_MD_STRIP_REGEX, "").trim().length
                if (len > maxChars) maxChars = len
            }
            // Roughly 8.2dp per character + 24dp horizontal padding, clamped nicely
            (maxChars * 8.2f + 26f).coerceIn(68f, 196f)
        }
    }

    Surface(
        color = DuetCard,
        border = BorderStroke(1.dp, DuetBorder),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val containerWidthDp = maxWidth.value.coerceAtLeast(200f)
            val naturalTotal = rawColWidths.sum()
            val finalColWidths = if (naturalTotal < containerWidthDp) {
                val scale = containerWidthDp / naturalTotal
                rawColWidths.map { (it * scale).dp }
            } else {
                rawColWidths.map { it.dp }
            }
            val totalTableWidth = finalColWidths.fold(0.dp) { acc, w -> acc + w }

            Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                // Full-width Header Row
                Row(
                    modifier = Modifier
                        .width(totalTableWidth)
                        .background(DuetSurfaceMuted),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (c in 0 until colCount) {
                        val cell = headers.getOrElse(c) { "" }
                        val styledHeader = remember(cell, DuetIsDark) { parseInlineMarkdown(cell, openFile, openUrl) }
                        Text(
                            text = styledHeader,
                            fontFamily = AnthropicSans,
                            fontWeight = FontWeight.Bold,
                            color = DuetInk,
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier
                                .width(finalColWidths[c])
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
                rows.forEachIndexed { rIdx, row ->
                    HorizontalDivider(
                        color = DuetBorder,
                        thickness = 0.8.dp,
                        modifier = Modifier.width(totalTableWidth)
                    )
                    Row(
                        modifier = Modifier
                            .width(totalTableWidth)
                            .background(if (rIdx % 2 == 1) DuetCanvas else DuetCard),
                        verticalAlignment = Alignment.Top
                    ) {
                        for (c in 0 until colCount) {
                            val cell = row.getOrElse(c) { "" }
                            val styledCell = remember(cell, DuetIsDark) { parseInlineMarkdown(cell, openFile, openUrl) }
                            Text(
                                text = styledCell,
                                fontFamily = AnthropicSerif,
                                color = DuetInk,
                                fontSize = 13.5.sp,
                                lineHeight = 20.sp,
                                modifier = Modifier
                                    .width(finalColWidths[c])
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
