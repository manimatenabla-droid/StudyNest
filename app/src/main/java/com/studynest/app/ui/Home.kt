package com.studynest.app.ui
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.studynest.app.data.*

private fun typeLabel(t: String) = when (t) {
  "TEXT" -> "Note"
  "CHECK" -> "To-do"
  "DOUBT" -> "Doubt"
  "IMAGE" -> "Image"
  else -> "File"
}

// Home = "the Shelf". Folders are tinted cards with live counts and a doubt badge, a Doubt Inbox card collects every unsolved
// doubt, Quick Capture offers Note / Doubt / Scan / Import in one thumb reach, and search covers notes and attachment text.
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Home(dao: NoteDao, folders: List<Folder>, openDoubts: Int, totalItems: Int, query: String, results: List<Block>,
                     onQuery: (String) -> Unit, onResult: (Block) -> Unit, onFolder: (Folder) -> Unit, onDoubts: () -> Unit,
                     onNewFolder: () -> Unit, onCapture: (String) -> Unit) {
  var fab by remember { mutableStateOf(false) }
  val hour = remember { java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) }
  val greeting = if (hour < 12) "Good morning" else if (hour < 18) "Good afternoon" else "Good evening"
  val muted = MaterialTheme.colorScheme.onSurfaceVariant
  Scaffold(containerColor = Color.Transparent, floatingActionButton = {
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
      AnimatedVisibility(fab, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf("Note" to Icons.Default.EditNote, "Doubt" to Icons.Default.HelpOutline, "Scan" to Icons.Default.DocumentScanner, "Import" to Icons.Default.FileOpen)
            .forEach { (l, i) -> ExtendedFloatingActionButton(onClick = { fab = false; onCapture(l) }, icon = { Icon(i, null) }, text = { Text(l) }) } } }
      FloatingActionButton(onClick = { fab = !fab }) { Icon(if (fab) Icons.Default.Close else Icons.Default.Add, if (fab) "Close menu" else "Quick add") } } }) { pad ->
    LazyVerticalGrid(columns = GridCells.Fixed(2), modifier = Modifier.padding(pad).padding(horizontal = 20.dp),
      contentPadding = PaddingValues(bottom = 96.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      item(span = { GridItemSpan(2) }) { Column(Modifier.padding(top = 24.dp)) {
        Text(greeting, style = MaterialTheme.typography.bodyMedium, color = muted)
        Text("Your shelf", style = MaterialTheme.typography.headlineLarge)
        Text("$totalItems items in ${folders.size} folders", style = MaterialTheme.typography.bodyMedium, color = muted)
        OutlinedTextField(query, onQuery, Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp), placeholder = { Text("Search notes, PDFs, doubts\u2026") },
          leadingIcon = { Icon(Icons.Default.Search, null) },
          trailingIcon = { if (query.isNotBlank()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Default.Close, "Clear search") } },
          shape = RoundedCornerShape(16.dp), singleLine = true) } }
      if (query.isNotBlank()) {
        if (results.isEmpty()) item(span = { GridItemSpan(2) }) { Text("Nothing found yet. Try a different word.", color = muted) }
        items(results, span = { GridItemSpan(2) }) { b ->
          OutlinedCard(onClick = { onResult(b) }, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
              Text(typeLabel(b.type), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
              Text(b.text.ifBlank { "(no title)" }, maxLines = 3) } } }
      } else {
        if (folders.isEmpty()) item(span = { GridItemSpan(2) }) {
          Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
            Column(Modifier.padding(20.dp)) {
              Text("Start with your first subject", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
              Text("Make a folder for a subject, then fill it with notes, PDFs and doubts.", Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.onPrimaryContainer)
              Button(onClick = onNewFolder) { Text("Create a folder") } } } }
        item(span = { GridItemSpan(2) }) {
          Card(onClick = onDoubts, shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
            Row(Modifier.padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.HelpOutline, null, tint = MaterialTheme.colorScheme.tertiary); Spacer(Modifier.width(12.dp))
              Column {
                Text("Doubt inbox", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onTertiaryContainer)
                Text(if (openDoubts == 0) "All clear" else "$openDoubts unsolved", color = MaterialTheme.colorScheme.onTertiaryContainer) } } } }
        items(folders) { f ->
          val countFlow = remember(f.id) { dao.count(f.id) }
          val n by countFlow.collectAsState(0)
          val doubtFlow = remember(f.id) { dao.openDoubtCount(f.id) }
          val d by doubtFlow.collectAsState(0)
          val c = Color(f.color)
          Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(24.dp))
            .background(Brush.verticalGradient(listOf(c.copy(alpha = .26f), c.copy(alpha = .08f))))
            .clickable(onClickLabel = "Open " + f.name, role = Role.Button) { onFolder(f) }.padding(16.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(c.copy(alpha = .3f)), Alignment.Center) { Icon(Icons.Default.Folder, null, tint = c) }
            if (d > 0) Box(Modifier.align(Alignment.TopEnd).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.tertiaryContainer).padding(horizontal = 10.dp, vertical = 4.dp)) {
              Text("$d doubt" + (if (d > 1) "s" else ""), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onTertiaryContainer) }
            Column(Modifier.align(Alignment.BottomStart)) {
              Text(f.name, style = MaterialTheme.typography.titleMedium, maxLines = 2)
              Text("$n items", style = MaterialTheme.typography.bodyMedium, color = muted) } } }
        item { OutlinedCard(onClick = onNewFolder, shape = RoundedCornerShape(24.dp), modifier = Modifier.aspectRatio(1f)) {
          Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(Icons.Default.CreateNewFolder, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.height(8.dp))
            Text("New folder", style = MaterialTheme.typography.labelLarge) } } }
      }
    } }
}
