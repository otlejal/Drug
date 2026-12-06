package com.example.hellocompose.ui

import android.text.method.LinkMovementMethod
import android.util.TypedValue
import android.view.View
import android.widget.TextView
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.Markwon
import io.noties.markwon.core.MarkwonTheme
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin
import io.noties.markwon.ext.tables.TablePlugin

/**
 * Markdown-текст сообщения: заголовки, списки, ссылки, таблицы, инлайн-код
 * и блоки кода с отдельным фоном.
 */
@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val textColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val accent = MaterialTheme.colorScheme.primary.toArgb()
    val codeBackground = MaterialTheme.colorScheme.surface.toArgb()
    val textView = remember {
        TextView(context).apply {
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            setTextColor(textColor)
            setLinkTextColor(accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setLineSpacing(0f, 1.15f)
            movementMethod = LinkMovementMethod.getInstance()
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }
    }
    val markwon = remember(dark, textColor, accent, codeBackground) {
        Markwon.builder(context)
            .usePlugin(TablePlugin.create(context))
            .usePlugin(StrikethroughPlugin.create())
            .usePlugin(object : AbstractMarkwonPlugin() {
                override fun configureTheme(builder: MarkwonTheme.Builder) {
                    builder.codeBlockBackgroundColor(codeBackground)
                    builder.codeBackgroundColor(codeBackground)
                    builder.codeTextColor(accent)
                    builder.codeBlockTextColor(textColor)
                    builder.linkColor(accent)
                    builder.blockQuoteColor(accent)
                }
            })
            .build()
    }

    val renderKey = "$dark|$textColor|$accent|$codeBackground|$markdown"
    AndroidView(
        factory = { textView },
        update = { view ->
            view.setTextColor(textColor)
            view.setLinkTextColor(accent)
            if (view.tag != renderKey) {
                view.tag = renderKey
                markwon.setMarkdown(view, markdown)
            }
        },
        modifier = modifier
    )
}
