package com.mishkat.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * شاشة «اسأل جوه الكتاب».
 * مفيش تأليف: النص المعروض هو المتن بالحرف. لو الدرجة ضعيفة، مفيش جواب قاطع.
 */
data class Hit(
    val book: String,
    val chapterTitle: String,
    val sectionNo: Int,
    val text: String,
    val strong: Boolean,
)

@Composable
fun AskInBookScreen(
    hits: List<Hit>,
    chapters: List<String>,
    onOpen: (Hit) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
        item {
            Text("أقرب أبواب", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            chapters.forEach { ch ->
                Text("• $ch", style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 2.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text("أقرب نصوص", style = MaterialTheme.typography.titleMedium)
        }
        if (hits.isNotEmpty() && !hits.first().strong) {
            item {
                Card(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Text(
                        "مفيش نص قاطع. دي أقرب المواضع، مش جواب.",
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        items(hits) { h ->
            Card(Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable { onOpen(h) }) {
                Column(Modifier.padding(12.dp)) {
                    Text(h.text, style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${h.book} · ${h.chapterTitle} · قسم ${h.sectionNo}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Normal,
                    )
                }
            }
        }
    }
}
