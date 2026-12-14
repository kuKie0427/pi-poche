package com.pipocket.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val TABLE_SEP_RE = Regex("""^\s*\|?\s*:?-{3,}:?\s*(\|\s*:?-{3,}:?\s*)+\|?\s*$""")
private val ORDERED_LIST_RE = Regex("""^(\d+)\.\s+(.*)$""")
private val HR_RE = Regex("""^\s*(?:---+|___+|\*\*\*+)\s*$""")

private fun parseTableCells(line: String): List<String> {
    var s = line.trim()
    if (s.startsWith("|")) s = s.drop(1)
    if (s.endsWith("|")) s = s.dropLast(1)
    return s.split("|").map { it.trim() }
}

@Composable
fun MarkdownText(
    markdown: String,
    fontSize: TextUnit,
    codeWrap: Boolean,
    onClickFileRef: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val clipboard = LocalClipboardManager.current
    val lines = markdown.replace("\r\n", "\n").split("\n")

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()
            when {
                // Fenced code block
                trimmed.startsWith("```") -> {
                    val lang = trimmed.removePrefix("```").trim().ifEmpty { "code" }
                    val codeLines = mutableListOf<String>()
                    i++
                    while (i < lines.size && !lines[i].trim().startsWith("```")) {
                        codeLines.add(lines[i])
                        i++
                    }
                    if (i < lines.size) i++
                    val codeText = codeLines.joinToString("\n")
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(lang, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = FontFamily.Monospace)
                            TextButton(
                                onClick = { clipboard.setText(AnnotatedString(codeText)) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            ) {
                                Text("复制", fontSize = 10.5.sp)
                            }
                        }
                        val codeMod = if (codeWrap) {
                            Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 7.dp)
                        } else {
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 11.dp, vertical = 7.dp)
                        }
                        Text(
                            text = codeText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            modifier = codeMod,
                        )
                    }
                }

                // GFM Table: header row + separator row + body rows
                trimmed.contains("|") && i + 1 < lines.size && TABLE_SEP_RE.matches(lines[i + 1]) -> {
                    val headerCells = parseTableCells(line)
                    i += 2
                    val bodyRows = mutableListOf<List<String>>()
                    while (i < lines.size && lines[i].trim().contains("|") && lines[i].isNotBlank()) {
                        bodyRows.add(parseTableCells(lines[i]))
                        i++
                    }
                    val colCount = maxOf(headerCells.size, bodyRows.maxOfOrNull { it.size } ?: 0).coerceAtLeast(1)
                    val cellFont = (fontSize.value - 1f).coerceAtLeast(10.5f).sp
                    val colWidth = when (colCount) {
                        1 -> 260.dp
                        2 -> 165.dp
                        else -> 135.dp
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                            .horizontalScroll(rememberScrollState()),
                    ) {
                        Column {
                            // Header row
                            Row(
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                            ) {
                                for (c in 0 until colCount) {
                                    Box(
                                        modifier = Modifier
                                            .width(colWidth)
                                            .padding(horizontal = 9.dp, vertical = 6.dp),
                                    ) {
                                        InlineStyledText(
                                            text = headerCells.getOrElse(c) { "" },
                                            fontSize = cellFont,
                                            muted = false,
                                            defaultBold = true,
                                            onClickFileRef = onClickFileRef,
                                        )
                                    }
                                }
                            }
                            // Body rows
                            bodyRows.forEach { row ->
                                HorizontalDivider(thickness = 0.6.dp, color = MaterialTheme.colorScheme.outline)
                                Row {
                                    for (c in 0 until colCount) {
                                        Box(
                                            modifier = Modifier
                                                .width(colWidth)
                                                .padding(horizontal = 9.dp, vertical = 6.dp),
                                        ) {
                                            InlineStyledText(
                                                text = row.getOrElse(c) { "" },
                                                fontSize = cellFont,
                                                muted = false,
                                                onClickFileRef = onClickFileRef,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Horizontal rule
                HR_RE.matches(trimmed) -> {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        thickness = 0.75.dp,
                        color = MaterialTheme.colorScheme.outline,
                    )
                    i++
                }

                // Headings (# .. ####)
                trimmed.startsWith("#### ") || trimmed.startsWith("### ") || trimmed.startsWith("## ") || trimmed.startsWith("# ") -> {
                    val level = trimmed.takeWhile { it == '#' }.length
                    val text = trimmed.drop(level).trim()
                    val size = when (level) {
                        1 -> (fontSize.value + 2f).sp
                        2 -> (fontSize.value + 1f).sp
                        3 -> (fontSize.value + 0.5f).sp
                        else -> fontSize
                    }
                    InlineStyledText(
                        text = text,
                        fontSize = size,
                        muted = false,
                        defaultBold = true,
                        onClickFileRef = onClickFileRef,
                    )
                    i++
                }

                // Blockquote
                trimmed.startsWith("> ") -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp),
                    ) {
                        InlineStyledText(
                            text = trimmed.removePrefix("> "),
                            fontSize = fontSize,
                            muted = true,
                            onClickFileRef = onClickFileRef,
                        )
                    }
                    i++
                }

                // Unordered list
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("•", fontSize = fontSize, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        InlineStyledText(
                            text = trimmed.drop(2),
                            fontSize = fontSize,
                            muted = false,
                            onClickFileRef = onClickFileRef,
                        )
                    }
                    i++
                }

                // Ordered list
                ORDERED_LIST_RE.matches(trimmed) -> {
                    val m = ORDERED_LIST_RE.matchEntire(trimmed)!!
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${m.groupValues[1]}.", fontSize = fontSize, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        InlineStyledText(
                            text = m.groupValues[2],
                            fontSize = fontSize,
                            muted = false,
                            onClickFileRef = onClickFileRef,
                        )
                    }
                    i++
                }

                line.isBlank() -> i++

                else -> {
                    InlineStyledText(
                        text = line,
                        fontSize = fontSize,
                        muted = false,
                        onClickFileRef = onClickFileRef,
                    )
                    i++
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun InlineStyledText(
    text: String,
    fontSize: TextUnit,
    muted: Boolean,
    defaultBold: Boolean = false,
    onClickFileRef: (String) -> Unit,
) {
    val baseColor = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    val codeBg = MaterialTheme.colorScheme.surfaceVariant
    val tokenRe = Regex("""(\*\*[^*]+\*\*|~~[^~]+~~|\*[^*\n]+\*|`[^`]+`|\[[^\]]+\]\([^)]+\)|@[a-zA-Z0-9._/-]+)""")
    val filePathRe = Regex("""^[a-zA-Z0-9._-]+/[a-zA-Z0-9._/-]+\.[a-zA-Z0-9]+$""")

    val annotated = buildAnnotatedString {
        var last = 0
        for (m in tokenRe.findAll(text)) {
            if (m.range.first > last) {
                append(text.substring(last, m.range.first))
            }
            val tok = m.value
            when {
                tok.startsWith("**") && tok.endsWith("**") -> {
                    val boldInner = tok.drop(2).dropLast(2)
                    val codeRe = Regex("`[^`]+`")
                    var bLast = 0
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                        for (cm in codeRe.findAll(boldInner)) {
                            if (cm.range.first > bLast) append(boldInner.substring(bLast, cm.range.first))
                            val cInner = cm.value.drop(1).dropLast(1)
                            withStyle(
                                SpanStyle(
                                    fontFamily = FontFamily.Monospace,
                                    background = codeBg,
                                    fontSize = (fontSize.value - 1.2f).sp,
                                ),
                            ) {
                                append(" $cInner ")
                            }
                            bLast = cm.range.last + 1
                        }
                        if (bLast < boldInner.length) append(boldInner.substring(bLast))
                    }
                }
                tok.startsWith("~~") && tok.endsWith("~~") -> {
                    withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                        append(tok.drop(2).dropLast(2))
                    }
                }
                tok.startsWith("*") && tok.endsWith("*") && tok.length > 2 -> {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(tok.drop(1).dropLast(1))
                    }
                }
                tok.startsWith("[") && tok.contains("](") && tok.endsWith(")") -> {
                    val label = tok.substringAfter("[").substringBefore("](")
                    withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) {
                        append(label)
                    }
                }
                tok.startsWith("`") && tok.endsWith("`") -> {
                    val inner = tok.drop(1).dropLast(1)
                    val isFile = filePathRe.matches(inner)
                    if (isFile) pushStringAnnotation(tag = "FILE", annotation = inner)
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = codeBg,
                            fontSize = (fontSize.value - 1.2f).sp,
                            textDecoration = if (isFile) TextDecoration.Underline else TextDecoration.None,
                        ),
                    ) {
                        append(" $inner ")
                    }
                    if (isFile) pop()
                }
                tok.startsWith("@") -> {
                    val path = tok.drop(1)
                    pushStringAnnotation(tag = "FILE", annotation = path)
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = codeBg,
                            fontSize = (fontSize.value - 1.2f).sp,
                            textDecoration = TextDecoration.Underline,
                        ),
                    ) {
                        append(" $tok ")
                    }
                    pop()
                }
            }
            last = m.range.last + 1
        }
        if (last < text.length) append(text.substring(last))
    }

    ClickableText(
        text = annotated,
        style = MaterialTheme.typography.bodyMedium.copy(
            color = baseColor,
            fontSize = fontSize,
            fontWeight = if (defaultBold) FontWeight.SemiBold else FontWeight.Normal,
            lineHeight = (fontSize.value * 1.58f).sp,
        ),
        onClick = { offset ->
            annotated.getStringAnnotations(tag = "FILE", start = offset, end = offset)
                .firstOrNull()?.let { onClickFileRef(it.item) }
        },
    )
}
