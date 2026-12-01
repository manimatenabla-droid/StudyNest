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
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.studynest.app.data.*
import com.studynest.app.share.Snote
import com.studynest.app.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File

private class Pending(val ids: Set<String>, val only: Set<String>?, val pw: String?)
private class ExportAsk(val ids: Set<String>, val only: Set<String>?, val name: String)

// The folder itself plus every folder nested inside it.
private fun withChildren(all: List<Folder>, root: String): Set<String> {
  val out = mutableSetOf(root)
  var grew = true
  while (grew) {
    grew = false
    for (x in all) {
      val pid = x.parentId
      if (pid != null && pid in out && x.id !in out) { out.add(x.id); grew = true }
    }
  }
  return out
}

class MainActivity : ComponentActivity() {

  private fun toast(m: String) = runOnUiThread { Toast.makeText(this, m, Toast.LENGTH_LONG).show() }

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

  // Opens Google's document scanner (edge detection, crop, clean-up, multi-page). It returns one PDF.
  private fun startScan(launch: (IntentSenderRequest) -> Unit) {
    val options = GmsDocumentScannerOptions.Builder()
      .setGalleryImportAllowed(true)
      .setPageLimit(30)
      .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
      .build()
    GmsDocumentScanning.getClient(options).getStartScanIntent(this)
      .addOnSuccessListener { sender -> launch(IntentSenderRequest.Builder(sender).build()) }
      .addOnFailureListener { toast("The scanner is not available on this phone right now") }
  }

  // The scanner keeps its output in temporary storage, so copy the PDF into the app before attaching it.
  private suspend fun saveScan(dao: NoteDao, f: Folder, src: Uri) {
    val stamp = java.text.SimpleDateFormat("d MMM yyyy HH.mm", java.util.Locale.getDefault()).format(java.util.Date())
    val out = File(filesDir, "scan_" + System.currentTimeMillis() + ".pdf")
    contentResolver.openInputStream(src)?.use { ins -> out.outputStream().use { ins.copyTo(it) } }
    val uri = Uri.fromFile(out)
    val idx = Extract.text(this, uri, "application/pdf").take(200_000)
    dao.put(Block(folderId = f.id, type = "FILE", text = "Scan $stamp.pdf", uri = uri.toString(), index = idx, position = dao.nextPos(f.id)))
    toast("Scan saved to " + f.name)
  }

  // Writes the chosen folders and blocks (plus their attachments) into a .snote file.
  private suspend fun exportSnote(dao: NoteDao, target: Uri, ids: Set<String>, only: Set<String>?, pw: String?) {
    val fs = dao.allFolders().filter { it.id in ids }
    val bs = dao.allBlocks().filter { it.folderId in ids && (only == null || it.id in only) }
    val files = HashMap<String, ByteArray>()
    bs.forEach { b ->
      val u = b.uri
      if (u != null) {
        try { contentResolver.openInputStream(Uri.parse(u))?.use { files[b.id] = it.readBytes() } } catch (e: Exception) { }
      }
    }
    contentResolver.openOutputStream(target)?.use { Snote.write(it, fs, bs, files, pw) }
  }

  // Reads a .snote file into the database. Attachments are copied into the app's private storage.
  private suspend fun importSnote(dao: NoteDao, bytes: ByteArray, pw: String?): String {
    val (fs, bs, files) = Snote.read(ByteArrayInputStream(bytes), pw)
    fs.forEach { dao.put(it) }
    bs.forEach { b ->
      val data = files[b.id]
      var uri: String? = null
      if (data != null) {
        val f = File(filesDir, (b.id + "_" + b.text).replace('/', '_'))
        f.writeBytes(data)
        uri = Uri.fromFile(f).toString()
      }
      dao.put(b.copy(uri = uri))
    }
    return "Imported " + fs.size + " folder(s)"
  }

  private suspend fun runImport(dao: NoteDao, bytes: ByteArray, pw: String?, needPw: () -> Unit) {
    try {
      toast(importSnote(dao, bytes, pw))
    } catch (e: IllegalArgumentException) {
      if (e.message == "Password required") runOnUiThread { needPw() } else toast("This is not a StudyNest file")
    } catch (e: Exception) {
      toast(if (pw != null) "Wrong password" else "Could not import this file")
    }
  }

  override fun onCreate(s: Bundle?) { super.onCreate(s)
    enableEdgeToEdge()  // makes status and navigation bar icons readable in both light and dark mode
    val dao = Db.get(this).dao()
    val palette = listOf(0xFF5B52F0, 0xFF1E9E8A, 0xFFE07B00, 0xFFD1457A, 0xFF3B82F6)
    setContent { NestTheme(isSystemInDarkTheme()) {
      val scope = rememberCoroutineScope()
      val snack = remember { SnackbarHostState() }
      var folder by remember { mutableStateOf<Folder?>(null) }
      var viewing by remember { mutableStateOf<Block?>(null) }
      var inbox by remember { mutableStateOf(false) }
      var query by remember { mutableStateOf("") }
      var naming by remember { mutableStateOf(false) }
      var namingParent by remember { mutableStateOf<String?>(null) }
      var selecting by remember { mutableStateOf(false) }
      var selected by remember { mutableStateOf(setOf<String>()) }
      var exportAsk by remember { mutableStateOf<ExportAsk?>(null) }
      var pending by remember { mutableStateOf<Pending?>(null) }
      var importBytes by remember { mutableStateOf<ByteArray?>(null) }
      var scanTarget by remember { mutableStateOf<Folder?>(null) }
      // Flows are remembered so Compose does not restart the database listeners on every redraw.
      val foldersFlow = remember { dao.folders(null) }
      val doubtsFlow = remember { dao.openDoubts() }
      val totalFlow = remember { dao.totalBlocks() }
      val folders by foldersFlow.collectAsState(emptyList())
      val doubts by doubtsFlow.collectAsState(emptyList())
      val total by totalFlow.collectAsState(0)
      val resultsFlow = remember(query) { if (query.isBlank()) flowOf(emptyList<Block>()) else dao.search(query) }
      val results by resultsFlow.collectAsState(emptyList())

      val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val f = folder
        if (uri != null && f != null) scope.launch(Dispatchers.IO) { attach(dao, f, uri) }
      }
      val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
          val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
          if (bytes != null) runImport(dao, bytes, null) { importBytes = bytes }
        }
      }
      val scanLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val t = scanTarget
        if (res.resultCode == android.app.Activity.RESULT_OK && t != null) {
          val pdf = GmsDocumentScanningResult.fromActivityResultIntent(res.data)?.pdf
          if (pdf != null) scope.launch(Dispatchers.IO) { saveScan(dao, t, pdf.uri) }
        }
      }
      val createDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-snote")) { uri ->
        val p = pending
        pending = null
        if (uri != null && p != null) scope.launch(Dispatchers.IO) {
          try {
            exportSnote(dao, uri, p.ids, p.only, p.pw)
            runOnUiThread {
              val send = Intent(Intent.ACTION_SEND).setType("application/x-snote").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
              startActivity(Intent.createChooser(send, "Share notes"))
            }
          } catch (e: Exception) { toast("Could not save the file") }
        }
      }

      // A .snote file opened from another app (a chat, Files, email) is imported right away.
      LaunchedEffect(Unit) {
        val d = intent?.data
        if (intent?.action == Intent.ACTION_VIEW && d != null) withContext(Dispatchers.IO) {
          val bytes = contentResolver.openInputStream(d)?.use { it.readBytes() }
          if (bytes != null) runImport(dao, bytes, null) { importBytes = bytes }
        }
      }

      val goUp: () -> Unit = {
        val cur = folder
        if (selecting) {
          selecting = false
          selected = emptySet()
        } else if (cur != null) {
          val p = cur.parentId
          if (p == null) { folder = null } else { scope.launch { folder = dao.folder(p) } }
        } else {
          folder = null
        }
      }
      BackHandler(enabled = viewing != null || inbox || folder != null || query.isNotBlank()) {
        when {
          viewing != null -> viewing = null
          inbox -> inbox = false
          folder != null -> goUp()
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
            val subsFlow = remember(f.id) { dao.folders(f.id) }
            val subs by subsFlow.collectAsState(emptyList())
            Editor(f.name, blocks, subs, selecting, selected,
              { b -> scope.launch { dao.put(b) } },
              { t ->
                when (t) {
                  "IMAGE" -> picker.launch(arrayOf("image/*"))
                  "FILE" -> picker.launch(arrayOf("*/*"))
                  "SCAN" -> {
                    scanTarget = f
                    startScan { scanLauncher.launch(it) }
                  }
                  else -> scope.launch { dao.put(Block(folderId = f.id, type = t, position = dao.nextPos(f.id))) }
                }
              },
              { b -> viewing = b },
              { b ->
                // Deleting is reversible: a snackbar offers Undo for a few seconds.
                scope.launch {
                  dao.del(b)
                  val r = snack.showSnackbar("Item deleted", actionLabel = "Undo", duration = SnackbarDuration.Short)
                  if (r == SnackbarResult.ActionPerformed) dao.put(b)
                }
              },
              goUp,
              { s -> folder = s },
              { namingParent = f.id; naming = true },
              { b -> selected = if (b.id in selected) selected - b.id else selected + b.id },
              { selecting = true; selected = emptySet() },
              { selecting = false; selected = emptySet() },
              { scope.launch { val all = dao.allFolders(); exportAsk = ExportAsk(withChildren(all, f.id), null, f.name) } },
              { exportAsk = ExportAsk(setOf(f.id), selected, f.name) })
          }
          else -> Home(dao, folders, doubts.size, total, query, results,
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
            { namingParent = null; naming = true },
            { what ->
              when (what) {
                "Note", "Doubt" -> scope.launch {
                  val q = folders.firstOrNull { it.name == "Quick notes" } ?: Folder(name = "Quick notes", color = 0xFFE07B00).also { dao.put(it) }
                  dao.put(Block(folderId = q.id, type = if (what == "Doubt") "DOUBT" else "TEXT", position = dao.nextPos(q.id)))
                  folder = q
                }
                "Scan" -> scope.launch {
                  val q = folders.firstOrNull { it.name == "Quick notes" } ?: Folder(name = "Quick notes", color = 0xFFE07B00).also { dao.put(it) }
                  scanTarget = q
                  startScan { scanLauncher.launch(it) }
                }
                "Import" -> importPicker.launch(arrayOf("*/*"))
                else -> toast("Not available yet")
              }
            })
        }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).padding(bottom = 72.dp))
      }

      if (naming) NameDialog { n ->
        naming = false
        if (n != null) scope.launch { dao.put(Folder(name = n, parentId = namingParent, color = palette[folders.size % palette.size])) }
      }
      val ask = exportAsk
      if (ask != null) PasswordDialog("Protect with a password?", "Optional. Leave it empty for no password. Whoever opens the file will need it.") { pw ->
        exportAsk = null
        if (pw != null) {
          pending = Pending(ask.ids, ask.only, pw.ifEmpty { null })
          selecting = false
          selected = emptySet()
          createDoc.launch(ask.name.replace(' ', '_') + ".snote")
        }
      }
      val ib = importBytes
      if (ib != null) PasswordDialog("Password needed", "This shared file is protected.") { pw ->
        importBytes = null
        if (!pw.isNullOrEmpty()) scope.launch(Dispatchers.IO) { runImport(dao, ib, pw) { importBytes = ib } }
      }
    } }
  }
}
