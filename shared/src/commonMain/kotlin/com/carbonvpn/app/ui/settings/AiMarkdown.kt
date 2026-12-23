package com.carbonvpn.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** The part of Markdown that assistants write in chat. */
internal sealed interface MdBlock {
    data class Text(val text: String) : MdBlock
    data class Heading(val text: String) : MdBlock
    data class Item(val mark: String, val depth: Int, val text: String) : MdBlock
    data class Code(val text: String) : MdBlock
}

private val HEADING = Regex("^#{1,6}\\s+(.*?)\\s*#*$")
private val BULLET = Regex("^(\\s*)[-*•+]\\s+(.*)$")
private val NUMBER = Regex("^(\\s*)([0-9۰-۹]{1,3}[.)])\\s+(.*)$")
private val RULE = Regex("^\\s*([-*_])(\\s*\\1){2,}\\s*$")
private val TABLE_RULE = Regex("^\\s*\\|?[\\s:|-]*-[\\s:|-]*\\|[\\s:|-]*$")

internal fun markdown(source: String): List<MdBlock> {
    val out = ArrayList<MdBlock>()
    val paragraph = ArrayList<String>()
    var code: ArrayList<String>? = null
    fun close() {
        if (paragraph.isNotEmpty()) out += MdBlock.Text(paragraph.joinToString("\n"))
        paragraph.clear()
    }
    source.replace("\r\n", "\n").split('\n').forEach { line ->
        val inCode = code
        if (line.trimStart().startsWith("```")) {
            if (inCode != null) { out += MdBlock.Code(inCode.joinToString("\n")); code = null } else { close(); code = ArrayList() }
            return@forEach
        }
        if (inCode != null) { inCode += line; return@forEach }
        val heading = HEADING.find(line.trim())
        val bullet = BULLET.find(line)
        val number = NUMBER.find(line)
        when {
            line.isBlank() || RULE.matches(line) || TABLE_RULE.matches(line) -> close()
            heading != null -> { close(); out += MdBlock.Heading(heading.groupValues[1]) }
            bullet != null -> { close(); out += MdBlock.Item("•", bullet.groupValues[1].length / 2, bullet.groupValues[2]) }
            number != null -> { close(); out += MdBlock.Item(number.groupValues[2], number.groupValues[1].length / 2, number.groupValues[3]) }
            // A table does not fit a phone: each row becomes a line of its cells.
            line.trim().let { it.startsWith("|") && it.endsWith("|") && it.length > 2 } -> {
                close()
                out += MdBlock.Text(line.trim().trim('|').split('|').map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" · "))
            }
            else -> paragraph += line.trim()
        }
    }
    code?.let { out += MdBlock.Code(it.joinToString("\n")) }
    close()
    return out
}

private val INLINE = Regex("`([^`\n]+)`|\\*\\*(.+?)\\*\\*|__(.+?)__|\\[([^\\]\n]+)]\\((https?://[^\\s)]+)\\)|(?<![*\\w])\\*([^*\\s][^*\n]*?)\\*(?![*\\w])")

internal fun inline(text: String, accent: Color, codeFill: Color, onLink: ((String) -> Unit)? = null): AnnotatedString = buildAnnotatedString {
    var at = 0
    INLINE.findAll(text).forEach { m ->
        append(text.substring(at, m.range.first))
        at = m.range.last + 1
        val (code, bold, bold2, label, url, light) = m.destructured
        when {
            // Marked left to right, so a path or setting name keeps its order inside Persian.
            code.isNotEmpty() -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeFill)) { append("\u2068$code\u2069") }
            bold.isNotEmpty() || bold2.isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(inline(bold + bold2, accent, codeFill, onLink)) }
            label.isNotEmpty() -> withLink(
                LinkAnnotation.Clickable(url, TextLinkStyles(SpanStyle(color = accent, textDecoration = TextDecoration.Underline))) { onLink?.invoke(url) },
            ) { append(label) }
            else -> withStyle(SpanStyle(fontWeight = FontWeight.Medium)) { append(light) }
        }
    }
    append(text.substring(at))
}

/** Persian with an English first word is still Persian: the whole text decides, not how it begins. */
internal fun directionOf(text: String): TextDirection {
    val letters = text.count { it.isLetter() }
    val rtl = text.count { it.isLetter() && (it in '\u0590'..'\u08FF' || it in '\uFB1D'..'\uFEFC') }
    return when {
        letters == 0 -> TextDirection.Content
        rtl * 4 >= letters -> TextDirection.Rtl
        else -> TextDirection.Ltr
    }
}

@Composable
internal fun MarkdownText(source: String, style: TextStyle, color: Color, accent: Color, codeFill: Color, onLink: (String) -> Unit, modifier: Modifier = Modifier) {
    val blocks = remember(source) { markdown(source) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        blocks.forEach { b ->
            when (b) {
                is MdBlock.Text -> Text(remember(b, accent) { inline(b.text, accent, codeFill, onLink) }, style = style.copy(textDirection = directionOf(b.text)), color = color, modifier = Modifier.fillMaxWidth())
                is MdBlock.Heading -> Text(
                    remember(b, accent) { inline(b.text, accent, codeFill, onLink) },
                    style = style.copy(fontWeight = FontWeight.Bold, fontSize = style.fontSize * 1.12f, textDirection = directionOf(b.text)), color = color, modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                )
                is MdBlock.Item -> {
                    val direction = directionOf(b.text)
                    val rtl = if (direction == TextDirection.Content) LocalLayoutDirection.current == LayoutDirection.Rtl else direction == TextDirection.Rtl
                    CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                        Row(Modifier.fillMaxWidth().padding(start = (14 * b.depth.coerceAtMost(3)).dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(b.mark, style = style, color = color.copy(alpha = 0.6f), modifier = Modifier.widthIn(min = 12.dp))
                            Text(remember(b, accent) { inline(b.text, accent, codeFill, onLink) }, style = style.copy(textDirection = direction), color = color, modifier = Modifier.weight(1f))
                        }
                    }
                }
                is MdBlock.Code -> CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        b.text,
                        style = style.copy(fontFamily = FontFamily.Monospace, fontSize = style.fontSize * 0.86f, textDirection = TextDirection.Ltr),
                        color = color,
                        softWrap = false,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(codeFill).horizontalScroll(rememberScrollState()).padding(14.dp),
                    )
                }
            }
        }
    }
}
