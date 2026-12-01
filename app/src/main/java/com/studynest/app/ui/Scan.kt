package com.studynest.app.ui
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.media.ExifInterface
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.hypot
import kotlin.math.roundToInt

// Fully offline document scanner: system camera (or gallery) -> drag four corners -> perspective straightening -> filter -> PDF.
// Nothing here uses the internet or Google services.

private class Fit(val l: Float, val t: Float, val w: Float, val h: Float)

// Where an image of bw x bh pixels sits inside a canvas of cw x ch when scaled to fit and centred.
private fun fit(cw: Float, ch: Float, bw: Int, bh: Int): Fit {
  val s = minOf(cw / bw, ch / bh)
  val w = bw * s
  val h = bh * s
  return Fit((cw - w) / 2f, (ch - h) / 2f, w, h)
}

// Loads a picture, shrinks it so it fits in memory, and applies the camera's rotation.
private fun decode(ctx: Context, uri: Uri): Bitmap? {
  val cr = ctx.contentResolver
  val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
  cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
  var sample = 1
  while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2400) sample *= 2
  val opts = BitmapFactory.Options().apply { inSampleSize = sample }
  val bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
  val orientation = try {
    cr.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) } ?: 1
  } catch (e: Exception) { 1 }
  val deg = when (orientation) { 6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f }
  if (deg == 0f) return bmp
  return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(deg) }, true)
}

// Cuts out the area inside the four corners, straightens it, and applies the chosen filter (0 original, 1 document, 2 grey).
private fun process(src: Bitmap, c: List<Offset>, filter: Int): Bitmap {
  val q = c.map { PointF(it.x * src.width, it.y * src.height) }
  fun d(a: PointF, b: PointF) = hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble()).toFloat()
  var w = maxOf(d(q[0], q[1]), d(q[3], q[2]))
  var h = maxOf(d(q[0], q[3]), d(q[1], q[2]))
  val k = minOf(1f, 2000f / maxOf(w, h, 1f))
  w *= k
  h *= k
  val out = Bitmap.createBitmap(w.toInt().coerceAtLeast(50), h.toInt().coerceAtLeast(50), Bitmap.Config.ARGB_8888)
  val ow = out.width.toFloat()
  val oh = out.height.toFloat()
  val m = Matrix()
  m.setPolyToPoly(floatArrayOf(q[0].x, q[0].y, q[1].x, q[1].y, q[2].x, q[2].y, q[3].x, q[3].y), 0,
    floatArrayOf(0f, 0f, ow, 0f, ow, oh, 0f, oh), 0, 4)
  val paint = Paint(Paint.FILTER_BITMAP_FLAG)
  if (filter != 0) {
    val cm = ColorMatrix()
    cm.setSaturation(0f)
    if (filter == 1) {
      val k2 = 1.7f
      val t = (-0.5f * k2 + 0.5f) * 255f + 20f
      cm.postConcat(ColorMatrix(floatArrayOf(k2, 0f, 0f, 0f, t, 0f, k2, 0f, 0f, t, 0f, 0f, k2, 0f, t, 0f, 0f, 0f, 1f, 0f)))
    }
    paint.colorFilter = ColorMatrixColorFilter(cm)
  }
  val canvas = android.graphics.Canvas(out)
  canvas.drawColor(android.graphics.Color.WHITE)
  canvas.drawBitmap(src, m, paint)
  return out
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun ScanFlow(onFinished: (File?) -> Unit) {
  val ctx = LocalContext.current
  val scope = rememberCoroutineScope()
  val startCorners = listOf(Offset(.08f, .08f), Offset(.92f, .08f), Offset(.92f, .92f), Offset(.08f, .92f))
  var pages by remember { mutableStateOf(listOf<File>()) }
  var current by remember { mutableStateOf<Bitmap?>(null) }
  var corners by remember { mutableStateOf(startCorners) }
  var filter by remember { mutableStateOf(1) }
  var busy by remember { mutableStateOf(false) }
  var photoUri by remember { mutableStateOf<Uri?>(null) }

  fun load(uri: Uri) {
    busy = true
    scope.launch {
      val b = withContext(Dispatchers.IO) { decode(ctx, uri) }
      busy = false
      if (b == null) {
        Toast.makeText(ctx, "Could not read that picture", Toast.LENGTH_SHORT).show()
      } else {
        corners = startCorners
        current = b
      }
    }
  }
  val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
    val u = photoUri
    if (ok && u != null) load(u)
  }
  val gallery = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) load(u) }
  fun shoot() {
    val f = File(ctx.cacheDir, "shot_" + System.currentTimeMillis() + ".jpg")
    val u = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    photoUri = u
    camera.launch(u)
  }
  fun usePage() {
    val b = current ?: return
    busy = true
    scope.launch {
      val file = withContext(Dispatchers.Default) {
        val out = process(b, corners, filter)
        val f = File(ctx.cacheDir, "page_" + System.currentTimeMillis() + ".jpg")
        f.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        f
      }
      pages = pages + file
      current = null
      busy = false
    }
  }
  fun finish() {
    busy = true
    val list = pages
    scope.launch {
      val result = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        list.forEachIndexed { i, f ->
          val bmp = BitmapFactory.decodeFile(f.path)
          if (bmp != null) {
            val w = 595
            val h = (595f * bmp.height / bmp.width).toInt().coerceAtLeast(100)
            val pg = doc.startPage(PdfDocument.PageInfo.Builder(w, h, i + 1).create())
            pg.canvas.drawBitmap(bmp, null, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
            doc.finishPage(pg)
          }
        }
        val o = File(ctx.filesDir, "scan_" + System.currentTimeMillis() + ".pdf")
        o.outputStream().use { doc.writeTo(it) }
        doc.close()
        list.forEach { it.delete() }
        o
      }
      busy = false
      onFinished(result)
    }
  }

  Box(Modifier.fillMaxSize()) {
    val cur = current
    if (cur != null) {
      Column(Modifier.fillMaxSize()) {
        Text("Drag the four dots onto the corners of the page", Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
        Box(Modifier.weight(1f).fillMaxWidth()) { CropView(cur, corners) { corners = it } }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(filter == 0, { filter = 0 }, { Text("Original") })
          FilterChip(filter == 1, { filter = 1 }, { Text("Document") })
          FilterChip(filter == 2, { filter = 2 }, { Text("Grayscale") })
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          OutlinedButton(onClick = { current = null }) { Text("Discard") }
          Button(onClick = { usePage() }, Modifier.weight(1f)) { Text("Use this page") }
        }
      }
    } else {
      Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Icon(Icons.Default.DocumentScanner, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(12.dp))
        Text(if (pages.isEmpty()) "Scan a document" else "${pages.size} page(s) ready", style = MaterialTheme.typography.titleLarge)
        Text("Works fully offline", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        Button(onClick = { shoot() }) {
          Icon(Icons.Default.PhotoCamera, null)
          Spacer(Modifier.width(8.dp))
          Text(if (pages.isEmpty()) "Take a photo" else "Add another page")
        }
        OutlinedButton(onClick = { gallery.launch(arrayOf("image/*")) }) { Text("Choose from gallery") }
        if (pages.isNotEmpty()) {
          Button(onClick = { finish() }) { Text("Save as PDF") }
          TextButton(onClick = { pages.lastOrNull()?.delete(); pages = pages.dropLast(1) }) { Text("Remove last page") }
        }
        TextButton(onClick = { onFinished(null) }) { Text("Cancel") }
      }
    }
    if (busy) Box(Modifier.fillMaxSize().background(Color(0x66000000)), Alignment.Center) { CircularProgressIndicator() }
  }
}

// Shows the photo with four draggable corner dots and a tinted outline of the area that will be cut out.
@Composable private fun CropView(bmp: Bitmap, corners: List<Offset>, onChange: (List<Offset>) -> Unit) {
  val img = remember(bmp) { bmp.asImageBitmap() }
  val now by rememberUpdatedState(corners)
  val accent = MaterialTheme.colorScheme.primary
  Canvas(Modifier.fillMaxSize().pointerInput(bmp) {
    var active = -1
    detectDragGestures(
      onDragStart = { pos ->
        val r = fit(size.width.toFloat(), size.height.toFloat(), bmp.width, bmp.height)
        var best = -1
        var bd = 90f
        for (i in 0..3) {
          val p = Offset(r.l + now[i].x * r.w, r.t + now[i].y * r.h)
          val d = (p - pos).getDistance()
          if (d < bd) { bd = d; best = i }
        }
        active = best
      },
      onDrag = { change, delta ->
        if (active >= 0) {
          change.consume()
          val r = fit(size.width.toFloat(), size.height.toFloat(), bmp.width, bmp.height)
          val c = now.toMutableList()
          val o = c[active]
          c[active] = Offset((o.x + delta.x / r.w).coerceIn(0f, 1f), (o.y + delta.y / r.h).coerceIn(0f, 1f))
          onChange(c)
        }
      },
      onDragEnd = { active = -1 },
      onDragCancel = { active = -1 })
  }) {
    val r = fit(size.width, size.height, bmp.width, bmp.height)
    drawImage(img, dstOffset = IntOffset(r.l.roundToInt(), r.t.roundToInt()), dstSize = IntSize(r.w.roundToInt(), r.h.roundToInt()))
    val p = corners.map { Offset(r.l + it.x * r.w, r.t + it.y * r.h) }
    val path = Path()
    path.moveTo(p[0].x, p[0].y)
    path.lineTo(p[1].x, p[1].y)
    path.lineTo(p[2].x, p[2].y)
    path.lineTo(p[3].x, p[3].y)
    path.close()
    drawPath(path, accent.copy(alpha = 0.18f))
    drawPath(path, accent, style = Stroke(width = 4f))
    p.forEach {
      drawCircle(Color.White, 24f, it)
      drawCircle(accent, 17f, it)
    }
  }
}
