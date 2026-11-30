package com.studynest.app.ui
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.studynest.app.data.Block

/** Notion-style block editor. Idea: DOUBT blocks carry a Solved toggle, so doubts live inside notes yet appear in the Doubt inbox. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Editor(blocks: List<Block>, onChange: (Block) -> Unit, onAdd: (String) -> Unit, onOpenFile: (Block) -> Unit) {
  Column {
    LazyColumn(Modifier.weight(1f).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      items(blocks, key = { it.id }) { b -> when (b.type) {
        "CHECK" -> Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(b.checked, { onChange(b.copy(checked = it)) }); BasicText(b, onChange) }
        "DOUBT" -> ElevatedCard { Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.HelpOutline, null); Spacer(Modifier.width(8.dp)); Box(Modifier.weight(1f)) { BasicText(b, onChange) }
          FilterChip(b.checked, { onChange(b.copy(checked = !b.checked)) }, { Text(if (b.checked) "Solved" else "Open") }) } }
        "IMAGE" -> AsyncImage(b.uri, null, Modifier.fillMaxWidth())
        "FILE" -> OutlinedCard(onClick = { onOpenFile(b) }) { Row(Modifier.padding(12.dp)) { Icon(Icons.Default.Description, null); Spacer(Modifier.width(8.dp)); Text(b.text.ifEmpty { "Attachment" }) } }
        else -> BasicText(b, onChange) } } }
    // Insert bar: tap to add a block (a "/" command menu can be layered on later)
    Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      listOf("TEXT" to "Text", "CHECK" to "To-do", "DOUBT" to "Doubt", "IMAGE" to "Image", "FILE" to "File").forEach { (t, l) -> AssistChip({ onAdd(t) }, { Text(l) }) } } }
}
@Composable private fun BasicText(b: Block, onChange: (Block) -> Unit) =
  TextField(b.text, { onChange(b.copy(text = it)) }, Modifier.fillMaxWidth(), colors = TextFieldDefaults.colors(focusedContainerColor = androidx.compose.ui.graphics.Color.Transparent, unfocusedContainerColor = androidx.compose.ui.graphics.Color.Transparent))
