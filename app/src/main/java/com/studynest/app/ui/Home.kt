package com.studynest.app.ui
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.studynest.app.data.*

/**
 * Home = "the Shelf". Ideas: (1) folders are tinted cards with a live item count, (2) a Doubt Inbox card shows every
 * unsolved doubt across all folders, (3) Quick Capture speed-dial: Note / Doubt / Scan / Import in one thumb reach,
 * (4) one search bar over notes AND text extracted from PDFs/Office files.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Home(dao: NoteDao, folders: List<Folder>, openDoubts: Int, onFolder: (Folder) -> Unit, onDoubts: () -> Unit,
                     onSearch: (String) -> Unit, onNewFolder: () -> Unit, onCapture: (String) -> Unit) {
  var fab by remember { mutableStateOf(false) }
  Scaffold(containerColor = MaterialTheme.colorScheme.background, floatingActionButton = {
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
      AnimatedVisibility(fab, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf("Note" to Icons.Default.EditNote, "Doubt" to Icons.Default.HelpOutline, "Scan" to Icons.Default.DocumentScanner, "Import" to Icons.Default.FileOpen)
            .forEach { (l, i) -> ExtendedFloatingActionButton(onClick = { fab = false; onCapture(l) }, icon = { Icon(i, l) }, text = { Text(l) }) } } }
      FloatingActionButton(onClick = { fab = !fab }) { Icon(if (fab) Icons.Default.Close else Icons.Default.Add, "Capture") } } }) { pad ->
    LazyVerticalGrid(GridCells.Fixed(2), Modifier.padding(pad).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      item(span = { GridItemSpan(2) }) { Column(Modifier.padding(top = 24.dp)) {
        Text("Your shelf", style = MaterialTheme.typography.headlineLarge)
        var q by remember { mutableStateOf("") }
        OutlinedTextField(q, { q = it; onSearch(it) }, Modifier.fillMaxWidth().padding(vertical = 12.dp), placeholder = { Text("Search notes, PDFs, doubts…") },
          leadingIcon = { Icon(Icons.Default.Search, null) }, shape = RoundedCornerShape(16.dp), singleLine = true) } }
      item(span = { GridItemSpan(2) }) { Card(onClick = onDoubts, shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(Color(0xFFFFF1E0))) {
        Row(Modifier.padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.HelpOutline, null, tint = Color(0xFFE07B00)); Spacer(Modifier.width(12.dp))
          Column { Text("Doubt inbox", style = MaterialTheme.typography.titleMedium, color = Color.Black); Text("$openDoubts unsolved", color = Color.DarkGray) } } } }
      items(folders) { f -> val n by dao.count(f.id).collectAsState(0)
        Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(22.dp)).background(Color(f.color).copy(alpha = .16f)).clickable { onFolder(f) }.padding(16.dp)) {
          Icon(Icons.Default.Folder, null, tint = Color(f.color), modifier = Modifier.size(32.dp))
          Column(Modifier.align(Alignment.BottomStart)) { Text(f.name, style = MaterialTheme.typography.titleMedium); Text("$n items", style = MaterialTheme.typography.bodyMedium) } } }
      item { OutlinedCard(onClick = onNewFolder, shape = RoundedCornerShape(22.dp), modifier = Modifier.aspectRatio(1f)) { Box(Modifier.fillMaxSize(), Alignment.Center) { Icon(Icons.Default.CreateNewFolder, "New folder") } } }
    } }
}
