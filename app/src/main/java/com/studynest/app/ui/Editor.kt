package com.studynest.app.ui
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.studynest.app.data.Block

// Notion-style block editor. DOUBT blocks carry a Solved toggle, so doubts live inside notes yet appear in the Doubt inbox.
@Composable fun Editor(title: String, blocks: List<Block>, onChange: (Block) -> Unit, onAdd: (String) -> Unit,
                       onOpen: (Block) -> Unit, onDelete: (Block) -> Unit, onBack: () -> Unit) {
  Column(Modifier.fillMaxSize()) {
    Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
      IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
      Text(title, style = MaterialTheme.typography.headlineLarge.copy(fontSize = 24.sp), maxLines = 1)
    }
    LazyColumn(Modifier.weight(1f).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      items(blocks, key = { it.id }) { b ->
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(Modifier.weight(1f)) { BlockView(b, onChange, onOpen) }
          IconButton(onClick = { onDelete(b) }) { Icon(Icons.Default.Close, "Delete") } } } }
    // Insert bar: tap to add a block
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      listOf("TEXT" to "Text", "CHECK" to "To-do", "DOUBT" to "Doubt", "IMAGE" to "Image", "FILE" to "File").forEach { (t, l) -> AssistChip({ onAdd(t) }, { Text(l) }) } }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun BlockView(b: Block, onChange: (Block) -> Unit, onOpen: (Block) -> Unit) {
  when (b.type) {
    "CHECK" -> Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(b.checked, { onChange(b.copy(checked = it)) }); NoteField(b, onChange) }
    "DOUBT" -> ElevatedCard { Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
      Icon(Icons.Default.HelpOutline, null); Spacer(Modifier.width(8.dp)); Box(Modifier.weight(1f)) { NoteField(b, onChange) }
      FilterChip(b.checked, { onChange(b.copy(checked = !b.checked)) }, { Text(if (b.checked) "Solved" else "Open") }) } }
    "IMAGE" -> AsyncImage(b.uri, null, Modifier.fillMaxWidth().clickable { onOpen(b) })
    "FILE" -> OutlinedCard(onClick = { onOpen(b) }) { Row(Modifier.padding(12.dp)) { Icon(Icons.Default.Description, null); Spacer(Modifier.width(8.dp)); Text(b.text.ifEmpty { "Attachment" }) } }
    else -> NoteField(b, onChange)
  }
}

@Composable private fun NoteField(b: Block, onChange: (Block) -> Unit) =
  TextField(b.text, { onChange(b.copy(text = it)) }, Modifier.fillMaxWidth(), colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent))
