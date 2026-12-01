package com.studynest.app.ui
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.studynest.app.data.Block

// Every unsolved doubt from every folder in one list. Tap a doubt to jump to its folder, or mark it solved right here.
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun DoubtInbox(doubts: List<Block>, onBack: () -> Unit, onOpen: (Block) -> Unit, onSolve: (Block) -> Unit) {
  Column(Modifier.fillMaxSize()) {
    Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
      IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
      Text("Doubt inbox", style = MaterialTheme.typography.titleLarge)
    }
    if (doubts.isEmpty()) Text("No unsolved doubts. Nice work!", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    LazyColumn(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      items(doubts, key = { it.id }) { b ->
        OutlinedCard(onClick = { onOpen(b) }, modifier = Modifier.fillMaxWidth()) {
          Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(b.text.ifBlank { "(empty doubt)" }, Modifier.weight(1f))
            FilterChip(false, { onSolve(b) }, { Text("Mark solved") }) } } } }
  }
}

@Composable fun NameDialog(onDone: (String?) -> Unit) {
  var t by remember { mutableStateOf("") }
  AlertDialog(onDismissRequest = { onDone(null) }, title = { Text("New folder") },
    text = { OutlinedTextField(t, { t = it }, singleLine = true, label = { Text("Folder name") }, placeholder = { Text("e.g. Physics") }) },
    confirmButton = { TextButton(onClick = { onDone(t.trim().ifEmpty { null }) }) { Text("Create") } },
    dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Cancel") } })
}

// Returns null when cancelled, otherwise the typed password (empty text means no password).
@Composable fun PasswordDialog(title: String, note: String, onDone: (String?) -> Unit) {
  var t by remember { mutableStateOf("") }
  AlertDialog(onDismissRequest = { onDone(null) }, title = { Text(title) },
    text = { Column { Text(note); Spacer(Modifier.height(12.dp))
      OutlinedTextField(t, { t = it }, singleLine = true, visualTransformation = PasswordVisualTransformation(), label = { Text("Password") }) } },
    confirmButton = { TextButton(onClick = { onDone(t) }) { Text("OK") } },
    dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Cancel") } })
}
