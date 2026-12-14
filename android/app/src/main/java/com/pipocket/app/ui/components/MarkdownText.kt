package com.pipocket.app.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            when {
                line.trim().startsWith("```") -> {
                    val lang = line.trim().removePrefix("```").trim().ifEmpty { "code" }
                    val codeLines = mutableListOf<String>()
                    i++
                    while (i < lines.size && !lines[i].trim().startsWith("```")) {
                        codeLines.add(lines[i])
                        i++
                    }
                    i++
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
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(lang, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = FontFamily.Monospace)
                            TextButton(
                                onClick = { clipboard.setText(AnnotatedString(codeText)) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            ) {
                                Text("复制", fontSize = 11.sp)
                            }
                        }
                        val codeMod = if (codeWrap) {
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                        } else {
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)
                        }
                        Text(
                            text = codeText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            modifier = codeMod,
                        )
                    }
                }
                line.startsWith("### ") || line.startsWith("## ") || line.startsWith("# ") -> {
                    val level = line.takeWhile { it == '#' }.length
                    val text = line.drop(level).trim()
                    val size = when (level) {
                        1 -> (fontSize.value + 2f).sp
                        2 -> (fontSize.value + 1f).sp
                        else -> fontSize
                    }
                    Text(text, fontSize = size, fontWeight = FontWeight.SemiBold)
                    i++
                }
                line.trim().startsWith("> ") -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp),
                    ) {
                        InlineStyledText(
                            text = line.trim().removePrefix("> "),
                            fontSize = fontSize,
                            muted = true,
                            onClickFileRef = onClickFileRef,
                        )
                    }
                    i++
                }
                line.trim().startsWith("- ") || line.trim().startsWith("* ") -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("•", fontSize = fontSize, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        InlineStyledText(
                            text = line.trim().drop(2),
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
    onClickFileRef: (String) -> Unit,
) {
    val baseColor = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    val codeBg = MaterialTheme.colorScheme.surfaceVariant
    val tokenRe = Regex("""(\*\*[^*]+\*\*|`[^`]+`|@[a-zA-Z0-9._/-]+)""")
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
                                    fontSize = (fontSize.value - 1.5f).sp,
                                ),
                            ) {
                                append(" $cInner ")
                            }
                            bLast = cm.range.last + 1
                        }
                        if (bLast < boldInner.length) append(boldInner.substring(bLast))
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
                            fontSize = (fontSize.value - 1.5f).sp,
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
                            fontSize = (fontSize.value - 1.5f).sp,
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
            lineHeight = (fontSize.value * 1.6f).sp,
        ),
        onClick = { offset ->
            annotated.getStringAnnotations(tag = "FILE", start = offset, end = offset)
                .firstOrNull()?.let { onClickFileRef(it.item) }
        },
    )
}
