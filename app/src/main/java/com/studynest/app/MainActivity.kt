package com.studynest.app
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.studynest.app.data.*
import com.studynest.app.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

  // Saves a picked file as an attachment block and indexes its text for search.
  private suspend fun attach(dao: NoteDao, f: Folder, uri: Uri) {
    try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (e: Exception) { }
    val mime = contentResolver.getType(uri) ?: ""
    var name = "Attachment"
    contentResolver.query(uri, null, null, null, null)?.use { c ->
      val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
      if (i >= 0 && c.moveToFirst()) name = c.getString(i) ?: name
    }
    val idx = Extract.text(this, uri, mime).take(200_000)
    dao.put(Block(folderId = f.id, type = if (mime.startsWith("image/")) "IMAGE" else "FILE", text = name,
      uri = uri.toString(), index = idx, position = dao.nextPos(f.id)))
  }

  override fun onCreate(s: Bundle?) { super.onCreate(s)
    val dao = Db.get(this).dao()
    val palette = listOf(0xFF5B52F0, 0xFF1E9E8A, 0xFFE07B00, 0xFFD1457A, 0xFF3B82F6)
    setContent { NestTheme(isSystemInDarkTheme()) {
      val scope = rememberCoroutineScope()
      var folder by remember { mutableStateOf<Folder?>(null) }
      var viewing by remember { mutableStateOf<Block?>(null) }
      var inbox by remember { mutableStateOf(false) }
      var query by remember { mutableStateOf("") }
      var naming by remember { mutableStateOf(false) }
      // Flows are remembered so Compose does not restart the database listeners on every redraw.
      val foldersFlow = remember { dao.folders(null) }
      val doubtsFlow = remember { dao.openDoubts() }
      val folders by foldersFlow.collectAsState(emptyList())
      val doubts by doubtsFlow.collectAsState(emptyList())
      val resultsFlow = remember(query) { if (query.isBlank()) flowOf(emptyList<Block>()) else dao.search(query) }
      val results by resultsFlow.collectAsState(emptyList())

      val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val f = folder
        if (uri != null && f != null) scope.launch(Dispatchers.IO) { attach(dao, f, uri) }
      }
      BackHandler(enabled = viewing != null || inbox || folder != null || query.isNotBlank()) {
        when {
          viewing != null -> viewing = null
          inbox -> inbox = false
          folder != null -> folder = null
          else -> query = ""
        }
      }

      Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
        val v = viewing
        val f = folder
        when {
          v != null -> Viewer(v.text, Uri.parse(v.uri ?: ""), { viewing = null })
          inbox -> DoubtInbox(doubts, { inbox = false },
            { b -> scope.launch { dao.folder(b.folderId)?.let { folder = it; inbox = false } } },
            { b -> scope.launch { dao.put(b.copy(checked = true)) } })
          f != null -> {
            val blocksFlow = remember(f.id) { dao.blocks(f.id) }
            val blocks by blocksFlow.collectAsState(emptyList())
            Editor(f.name, blocks,
              { b -> scope.launch { dao.put(b) } },
              { t ->
                when (t) {
                  "IMAGE" -> picker.launch(arrayOf("image/*"))
                  "FILE" -> picker.launch(arrayOf("*/*"))
                  else -> scope.launch { dao.put(Block(folderId = f.id, type = t, position = dao.nextPos(f.id))) }
                }
              },
              { b -> viewing = b },
              { b -> scope.launch { dao.del(b) } },
              { folder = null })
          }
          else -> Home(dao, folders, doubts.size, query, results,
            { query = it },
            { b ->
              if (b.type == "FILE" || b.type == "IMAGE") {
                viewing = b
              } else {
                scope.launch { dao.folder(b.folderId)?.let { folder = it; query = "" } }
              }
            },
            { folder = it },
            { inbox = true },
            { naming = true },
            { what ->
              when (what) {
                "Note", "Doubt" -> scope.launch {
                  val q = folders.firstOrNull { it.name == "Quick notes" } ?: Folder(name = "Quick notes", color = 0xFFE07B00).also { dao.put(it) }
                  dao.put(Block(folderId = q.id, type = if (what == "Doubt") "DOUBT" else "TEXT", position = dao.nextPos(q.id)))
                  folder = q
                }
                else -> Toast.makeText(this@MainActivity, "$what is coming in the next update", Toast.LENGTH_SHORT).show()
              }
            })
        }
      }

      if (naming) NameDialog { n ->
        naming = false
        if (n != null) scope.launch { dao.put(Folder(name = n, color = palette[folders.size % palette.size])) }
      }
    } }
  }
}
