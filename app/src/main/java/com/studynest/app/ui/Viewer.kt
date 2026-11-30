package com.studynest.app.ui
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.studynest.app.data.Extract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Full-screen viewer: PDF pages, images, and a readable text preview for Word, PowerPoint, Excel and text files.
// The file type comes from the system, or from the file name for attachments that arrived inside a shared .snote file.
@Composable fun Viewer(title: String, uri: Uri, onBack: () -> Unit) {
  val ctx = LocalContext.current
  val mime = remember(uri) {
    ctx.contentResolver.getType(uri)
      ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(title.substringAfterLast('.', "").lowercase())
      ?: ""
  }
  Column(Modifier.fillMaxSize()) {
    Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
      IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
      Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1)
      TextButton(onClick = { openOutside(ctx, uri, mime) }) { Text("Open with\u2026") }
    }
    when {
      mime.startsWith("image/") -> AsyncImage(uri, null, Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), contentScale = ContentScale.FillWidth)
      mime == "application/pdf" -> PdfPages(uri)
      else -> TextPreview(uri, mime)
    }
  }
}

private fun openOutside(ctx: Context, uri: Uri, mime: String) {
  try {
    val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime.ifEmpty { "*/*" }).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(i, null))
  } catch (e: Exception) { Toast.makeText(ctx, "No app found to open this file", Toast.LENGTH_SHORT).show() }
}

@Composable private fun PdfPages(uri: Uri) {
  val ctx = LocalContext.current
  var pages by remember(uri) { mutableStateOf<List<Bitmap>>(emptyList()) }
  var failed by remember(uri) { mutableStateOf(false) }
  LaunchedEffect(uri) {
    withContext(Dispatchers.IO) {
      try {
        val pfd = ctx.contentResolver.openFileDescriptor(uri, "r")
        if (pfd == null) { failed = true } else {
          val r = PdfRenderer(pfd)
          try {
            val out = ArrayList<Bitmap>()
            for (i in 0 until minOf(r.pageCount, 80)) {
              val p = r.openPage(i)
              try {
                val w = 1080; val h = w * p.height / p.width
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(android.graphics.Color.WHITE)
                p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                out.add(bmp)
              } finally { p.close() }
            }
            pages = out
          } finally { r.close(); pfd.close() }
        }
      } catch (e: Exception) { failed = true }
    }
  }
  when {
    failed -> Text("Could not open this PDF. Try Open with\u2026", Modifier.padding(20.dp))
    pages.isEmpty() -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
    else -> LazyColumn(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      items(pages) { b -> Image(b.asImageBitmap(), null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth) } }
  }
}

@Composable private fun TextPreview(uri: Uri, mime: String) {
  val ctx = LocalContext.current
  var text by remember(uri) { mutableStateOf<String?>(null) }
  LaunchedEffect(uri) { text = withContext(Dispatchers.IO) { Extract.text(ctx, uri, mime) } }
  val t = text
  when {
    t == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
    t.isBlank() -> Text("No readable text found here. Use Open with\u2026 for the full file.", Modifier.padding(20.dp))
    else -> Text(t, Modifier.verticalScroll(rememberScrollState()).padding(20.dp), style = MaterialTheme.typography.bodyLarge, fontSize = 16.sp)
  }
}
