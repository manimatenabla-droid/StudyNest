package com.studynest.app.ui
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.studynest.app.data.Block
import com.studynest.app.data.Folder

// Notion-style block editor. DOUBT blocks carry a Solved toggle, so doubts live inside notes yet appear in the Doubt inbox.
// Sharing: tap the share icon, then share the whole folder (with its sub-folders) or tick just the items you want.
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Editor(title: String, blocks: List<Block>, subs: List<Folder>, selecting: Boolean, selected: Set<String>,
                       onChange: (Block) -> Unit, onAdd: (String) -> Unit, onOpen: (Block) -> Unit, onDelete: (Block) -> Unit,
                       onBack: () -> Unit, onOpenSub: (Folder) -> Unit, onNewSub: () -> Unit, onToggle: (Block) -> Unit,
                       onStartShare: () -> Unit, onCancelShare: () -> Unit, onShareAll: () -> Unit, onShareSelected: () -> Unit) {
  Column(Modifier.fillMaxSize()) {
    Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
      IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
      Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1)
      if (!selecting) IconButton(onClick = onStartShare) { Icon(Icons.Default.Share, "Share this folder") }
    }
    if (selecting) {
      Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onCancelShare) { Text("Cancel") }
        OutlinedButton(onClick = onShareAll) { Text("Share whole folder") }
        Button(onClick = onShareSelected, enabled = selected.isNotEmpty()) { Text("Share selected (${selected.size})") }
      }
    } else {
      Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        subs.forEach { s -> AssistChip({ onOpenSub(s) }, { Text(s.name) }, leadingIcon = { Icon(Icons.Default.Folder, null) }) }
        AssistChip({ onNewSub() }, { Text("+ Folder") })
      }
    }
    LazyColumn(Modifier.weight(1f).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      if (blocks.isEmpty()) item {
        Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(Icons.Default.EditNote, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
          Spacer(Modifier.height(12.dp))
          Text("Nothing here yet", style = MaterialTheme.typography.titleMedium)
          Text("Add a note, a doubt, a scan or a file with the buttons below.", Modifier.padding(top = 4.dp), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
      items(blocks, key = { it.id }) { b ->
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (selecting) Checkbox(b.id in selected, { onToggle(b) })
          Box(Modifier.weight(1f)) { BlockView(b, onChange, onOpen) }
          if (!selecting) IconButton(onClick = { onDelete(b) }) { Icon(Icons.Default.Close, "Delete") } } } }
    if (!selecting) {
      Row(Modifier.horizontalScroll(rememberScrollState()).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(Triple("TEXT", "Text", Icons.Default.TextFields), Triple("CHECK", "To-do", Icons.Default.CheckBox), Triple("DOUBT", "Doubt", Icons.Default.HelpOutline),
          Triple("SCAN", "Scan", Icons.Default.DocumentScanner), Triple("IMAGE", "Image", Icons.Default.Image), Triple("FILE", "File", Icons.Default.AttachFile))
          .forEach { (t, l, i) -> AssistChip({ onAdd(t) }, { Text(l) }, leadingIcon = { Icon(i, null) }) } }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun BlockView(b: Block, onChange: (Block) -> Unit, onOpen: (Block) -> Unit) {
  when (b.type) {
    "CHECK" -> Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(b.checked, { onChange(b.copy(checked = it)) }); NoteField(b, onChange) }
    "DOUBT" -> {
      val bg by animateColorAsState(if (b.checked) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.tertiaryContainer, label = "doubt")
      ElevatedCard(colors = CardDefaults.elevatedCardColors(containerColor = bg)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
          Icon(if (b.checked) Icons.Default.CheckCircle else Icons.Default.HelpOutline, null, tint = MaterialTheme.colorScheme.tertiary)
          Spacer(Modifier.width(8.dp)); Box(Modifier.weight(1f)) { NoteField(b, onChange) }
          FilterChip(b.checked, { onChange(b.copy(checked = !b.checked)) }, { Text(if (b.checked) "Solved" else "Mark solved") }) } }
    }
    "IMAGE" -> AsyncImage(b.uri, "Attached image", Modifier.fillMaxWidth().clickable { onOpen(b) })
    "FILE" -> {
      val pdf = b.text.substringAfterLast('.', "").lowercase() == "pdf"
      OutlinedCard(onClick = { onOpen(b) }, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
          Icon(if (pdf) Icons.Default.PictureAsPdf else Icons.Default.Description, null, tint = MaterialTheme.colorScheme.primary)
          Spacer(Modifier.width(12.dp))
          Column {
            Text(b.text.ifEmpty { "Attachment" }, maxLines = 1)
            Text("Tap to open", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) } } }
    }
    else -> NoteField(b, onChange)
  }
}

@Composable private fun NoteField(b: Block, onChange: (Block) -> Unit) =
  TextField(b.text, { onChange(b.copy(text = it)) }, Modifier.fillMaxWidth(), colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent))
