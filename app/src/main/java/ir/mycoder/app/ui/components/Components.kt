package ir.mycoder.app.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import ir.mycoder.app.domain.model.ChatMessage
import ir.mycoder.app.domain.model.Role
import java.io.ByteArrayOutputStream

@Composable
fun MessageBubble(message: ChatMessage, onSpeak: (String) -> Unit = {}) {
    val isUser = message.role == Role.USER
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        Surface(
            color = if (isUser) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
            else MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(0.95f),
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                if (message.toolName != null) {
                    Text(
                        text = "🛠 ${message.toolName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                val blocks = splitCode(message.content)
                blocks.forEach { block ->
                    if (block.isCode) {
                        CodeBlock(block.text, block.language)
                    } else if (block.text.isNotBlank()) {
                        Text(text = block.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (message.images.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 6.dp),
                    ) {
                        message.images.take(3).forEach { uri ->
                            DataUriImage(uri, Modifier.size(130.dp))
                        }
                    }
                }
                if (!isUser && message.content.isNotBlank()) {
                    Text(
                        text = "پخش",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .clickable { onSpeak(message.content) },
                    )
                }
            }
        }
    }
}

@Composable
fun CodeBlock(code: String, language: String?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.background)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(10.dp)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = language?.takeIf { it.isNotBlank() } ?: "code",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(text = "کپی", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
        }
        Text(
            text = code,
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp).heightIn(max = 460.dp),
        )
    }
}

data class TextBlock(val text: String, val isCode: Boolean, val language: String? = null)

/** Splits a reply into prose and fenced code so the UI can style them differently. */
fun splitCode(content: String): List<TextBlock> {
    if (!content.contains("```")) return listOf(TextBlock(content.trim(), false))
    val out = mutableListOf<TextBlock>()
    val parts = content.split("```")
    parts.forEachIndexed { index, part ->
        if (part.isBlank()) return@forEachIndexed
        if (index % 2 == 1) {
            val firstLine = part.substringBefore('\n').trim()
            val body = part.substringAfter('\n', part).trimEnd()
            val language = firstLine.takeIf { it.isNotBlank() && !it.contains(' ') && it.length < 20 }
            out += TextBlock(if (language != null) body else part.trim(), true, language)
        } else {
            out += TextBlock(part.trim(), false)
        }
    }
    return out
}

@Composable
fun DataUriImage(dataUri: String, modifier: Modifier = Modifier) {
    val bitmap = rememberBitmap(dataUri)
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = modifier.clip(RoundedCornerShape(8.dp)),
        )
    } else {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) { Text("تصویر", style = MaterialTheme.typography.labelSmall) }
    }
}

@Composable
private fun rememberBitmap(dataUri: String): android.graphics.Bitmap? {
    val key = dataUri.takeLast(24)
    return androidx.compose.runtime.remember(key) { decodeDataUri(dataUri) }
}

fun decodeDataUri(dataUri: String): android.graphics.Bitmap? =
    runCatching {
        val base64 = dataUri.substringAfter("base64,", "")
        if (base64.isBlank()) return null
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()

/** Reads a content Uri into a `data:` URI so it can be sent to the gateway. */
fun uriToDataUri(context: Context, uri: Uri, maxBytes: Int = 900_000): String? = runCatching {
    val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
    val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
    val trimmed = if (raw.size <= maxBytes) raw else raw.copyOf(maxBytes)
    "data:$mime;base64," + Base64.encodeToString(trimmed, Base64.NO_WRAP)
}.getOrNull()

/** Same conversion for raw bytes (used by tests and export). */
fun bytesToDataUri(bytes: ByteArray, mime: String = "image/png"): String =
    "data:$mime;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)

fun ByteArrayOutputStream.toDataUri(mime: String = "image/png"): String = bytesToDataUri(toByteArray(), mime)
