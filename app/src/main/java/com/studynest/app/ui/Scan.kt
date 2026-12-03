@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.studynest.app.ui
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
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
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.hypot
import kotlin.math.roundToInt

// Fully offline document scanner:
//   camera (live page outline, many pages in a row) -> review pages -> edit corners/filter -> import as one PDF.
// Nothing here uses the internet or Google services.

data class ScanPage(val file: File, val corners: List<Offset>, val filter: Int)  // filter: 0 original, 1 document, 2 grey, 3 black and white

private val defaultCorners = listOf(Offset(.08f, .08f), Offset(.92f, .08f), Offset(.92f, .92f), Offset(.08f, .92f))

private class Fit(val l: Float, val t: Float, val w: Float, val h: Float)

// Where an image of bw x bh pixels sits inside a canvas of cw x ch when scaled to fit and centred.
private fun fit(cw: Float, ch: Float, bw: Int, bh: Int): Fit {
  val s = minOf(cw / bw, ch / bh)
  val w = bw * s
  val h = bh * s
  return Fit((cw - w) / 2f, (ch - h) / 2f, w, h)
}

// Loads a picture, shrinks it so it fits in memory, and applies the camera's rotation.
private fun decode(ctx: Context, uri: Uri, maxDim: Int): Bitmap? {
  val cr = ctx.contentResolver
  val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
  cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
  var sample = 1
  while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxDim) sample *= 2
  val opts = BitmapFactory.Options().apply { inSampleSize = sample }
  val bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
  val orientation = try {
    cr.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) } ?: 1
  } catch (e: Exception) { 1 }
  val deg = when (orientation) { 6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f }
  if (deg == 0f) return bmp
  return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(deg) }, true)
}

// Cuts out the area inside the four corners, straightens it, and applies the chosen filter.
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
  if (filter == 1 || filter == 2) {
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
  return if (filter == 3) Cv.blackAndWhite(out) else out
}

// Finds the page edges automatically; falls back to a box just inside the picture.
private fun autoCorners(b: Bitmap): List<Offset> {
  val k = maxOf(1, maxOf(b.width, b.height) / 800)
  val s = Bitmap.createScaledBitmap(b, maxOf(1, b.width / k), maxOf(1, b.height / k), true)
  return Cv.findPage(s) ?: defaultCorners
}

// Looks at one live camera frame and returns the page outline (as fractions of the upright frame), or null.
private fun analyze(img: ImageProxy): List<Offset>? {
  val raw = img.toBitmap()
  val scale = 360f / maxOf(raw.width, raw.height)
  val m = Matrix()
  m.postScale(scale, scale)
  m.postRotate(img.imageInfo.rotationDegrees.toFloat())
  val up = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
  return Cv.findPage(up)
}

@Composable fun ScanFlow(onFinished: (File?) -> Unit) {
  val ctx = LocalContext.current
  val scope = rememberCoroutineScope()
  var pages by remember { mutableStateOf(listOf<ScanPage>()) }
  var step by remember { mutableStateOf(0) }   // 0 camera, 1 review, 2 edit
  var editing by remember { mutableStateOf(-1) }
  var busy by remember { mutableStateOf(false) }
  var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
  val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
  LaunchedEffect(Unit) { if (!granted) permission.launch(Manifest.permission.CAMERA) }

  fun addPhoto(file: File) {
    busy = true
    scope.launch {
      val corners = withContext(Dispatchers.Default) {
        val b = decode(ctx, Uri.fromFile(file), 800)
        if (b == null) defaultCorners else autoCorners(b)
      }
      pages = pages + ScanPage(file, corners, 1)
      busy = false
    }
  }
  val gallery = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
    if (u != null) {
      busy = true
      scope.launch {
        val f = withContext(Dispatchers.IO) {
          val out = File(ctx.cacheDir, "pick_" + System.currentTimeMillis() + ".jpg")
          ctx.contentResolver.openInputStream(u)?.use { ins -> out.outputStream().use { ins.copyTo(it) } }
          out
        }
        addPhoto(f)
      }
    }
  }
  fun finish() {
    busy = true
    val list = pages
    scope.launch {
      val pdf = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        list.forEachIndexed { i, p ->
          val b = decode(ctx, Uri.fromFile(p.file), 2400)
          if (b != null) {
            val out = process(b, p.corners, p.filter)
            val w = 595
            val h = (595f * out.height / out.width).toInt().coerceAtLeast(100)
            val pg = doc.startPage(PdfDocument.PageInfo.Builder(w, h, i + 1).create())
            pg.canvas.drawBitmap(out, null, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
            doc.finishPage(pg)
            out.recycle()
            b.recycle()
          }
        }
        val o = File(ctx.filesDir, "scan_" + System.currentTimeMillis() + ".pdf")
        o.outputStream().use { doc.writeTo(it) }
        doc.close()
        list.forEach { it.file.delete() }
        o
      }
      busy = false
      onFinished(pdf)
    }
  }

  BackHandler {
    when (step) {
      2 -> step = 1
      1 -> step = 0
      else -> onFinished(null)
    }
  }

  Box(Modifier.fillMaxSize()) {
    when (step) {
      0 -> if (granted) {
        CameraStep(pages.size, { addPhoto(it) }, { gallery.launch(arrayOf("image/*")) }, { step = 1 }, { onFinished(null) })
      } else {
        PermissionStep({ permission.launch(Manifest.permission.CAMERA) }, { gallery.launch(arrayOf("image/*")) }, { onFinished(null) })
      }
      1 -> ReviewStep(pages, { editing = it; step = 2 }, { i -> pages = pages.filterIndexed { j, _ -> j != i }; if (pages.isEmpty()) step = 0 },
        { step = 0 }, { finish() }, { onFinished(null) })
      else -> {
        val page = pages.getOrNull(editing)
        if (page != null) EditStep(page, { u -> pages = pages.mapIndexed { j, q -> if (j == editing) u else q }; step = 1 }, { step = 1 })
      }
    }
    if (busy) Box(Modifier.fillMaxSize().background(Color(0x66000000)), Alignment.Center) { CircularProgressIndicator() }
  }
}

@Composable private fun PermissionStep(onAllow: () -> Unit, onGallery: () -> Unit, onClose: () -> Unit) {
  Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
    Icon(Icons.Default.DocumentScanner, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
    Spacer(Modifier.height(12.dp))
    Text("Camera access needed", style = MaterialTheme.typography.titleLarge)
    Text("StudyNest needs the camera to scan pages. Your photos never leave your phone. If the button does nothing, turn the camera on for StudyNest in your phone's app settings.",
      Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    Button(onClick = onAllow) { Text("Allow camera") }
    OutlinedButton(onClick = onGallery) { Text("Choose from gallery instead") }
    TextButton(onClick = onClose) { Text("Cancel") }
  }
}

@Composable private fun CameraStep(count: Int, onShot: (File) -> Unit, onGallery: () -> Unit, onReview: () -> Unit, onClose: () -> Unit) {
  val ctx = LocalContext.current
  val owner = ctx as LifecycleOwner
  var quad by remember { mutableStateOf<List<Offset>?>(null) }
  var capture by remember { mutableStateOf<ImageCapture?>(null) }
  val executor = remember { Executors.newSingleThreadExecutor() }
  DisposableEffect(Unit) { onDispose { executor.shutdown() } }
  val accent = MaterialTheme.colorScheme.primary

  fun shoot() {
    val ic = capture ?: return
    val f = File(ctx.cacheDir, "shot_" + System.currentTimeMillis() + ".jpg")
    ic.takePicture(ImageCapture.OutputFileOptions.Builder(f).build(), ContextCompat.getMainExecutor(ctx), object : ImageCapture.OnImageSavedCallback {
      override fun onImageSaved(output: ImageCapture.OutputFileResults) { onShot(f) }
      override fun onError(exc: ImageCaptureException) { Toast.makeText(ctx, "Could not take the photo", Toast.LENGTH_SHORT).show() }
    })
  }

  Column(Modifier.fillMaxSize().background(Color.Black)) {
    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
      IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close scanner", tint = Color.White) }
      Text(if (quad != null) "Page found. Hold steady and tap the button." else "Point the camera at a page", color = Color.White,
        style = MaterialTheme.typography.bodyMedium)
    }
    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
      Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f)) {
        AndroidView(modifier = Modifier.fillMaxSize(), factory = { c ->
          val pv = PreviewView(c)
          pv.scaleType = PreviewView.ScaleType.FIT_CENTER
          pv.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
          val future = ProcessCameraProvider.getInstance(c)
          future.addListener({
            val provider = future.get()
            val preview = Preview.Builder().setTargetAspectRatio(AspectRatio.RATIO_4_3).build()
            preview.setSurfaceProvider(pv.surfaceProvider)
            val ic = ImageCapture.Builder().setTargetAspectRatio(AspectRatio.RATIO_4_3)
              .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build()
            val analysis = ImageAnalysis.Builder().setTargetAspectRatio(AspectRatio.RATIO_4_3)
              .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
              .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888).build()
            analysis.setAnalyzer(executor) { img ->
              try { quad = analyze(img) } catch (e: Throwable) { } finally { img.close() }
            }
            provider.unbindAll()
            provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, ic, analysis)
            capture = ic
          }, ContextCompat.getMainExecutor(c))
          pv
        })
        Canvas(Modifier.fillMaxSize()) {
          val q = quad
          if (q != null) {
            val p = q.map { Offset(it.x * size.width, it.y * size.height) }
            val path = Path()
            path.moveTo(p[0].x, p[0].y)
            path.lineTo(p[1].x, p[1].y)
            path.lineTo(p[2].x, p[2].y)
            path.lineTo(p[3].x, p[3].y)
            path.close()
            drawPath(path, accent.copy(alpha = 0.22f))
            drawPath(path, accent, style = Stroke(width = 6f))
          }
        }
      }
    }
    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
      IconButton(onClick = onGallery) { Icon(Icons.Default.PhotoLibrary, "Choose from gallery", tint = Color.White) }
      Box(Modifier.size(76.dp).border(4.dp, Color.White, CircleShape).padding(8.dp).clip(CircleShape).background(Color.White)
        .clickable(onClickLabel = "Take photo", role = Role.Button) { shoot() })
      TextButton(onClick = onReview, enabled = count > 0) {
        Text(if (count > 0) "Review ($count)" else "Review", color = if (count > 0) Color.White else Color.Gray)
      }
    }
  }
}

@Composable private fun ReviewStep(pages: List<ScanPage>, onEdit: (Int) -> Unit, onDelete: (Int) -> Unit, onAdd: () -> Unit, onSave: () -> Unit, onClose: () -> Unit) {
  Column(Modifier.fillMaxSize()) {
    Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
      IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Cancel scan") }
      Text("${pages.size} page(s)", style = MaterialTheme.typography.titleLarge)
    }
    LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      itemsIndexed(pages) { i, p -> PageRow(i, p, { onEdit(i) }, { onDelete(i) }) }
    }
    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      OutlinedButton(onClick = onAdd) {
        Icon(Icons.Default.Add, null)
        Spacer(Modifier.width(6.dp))
        Text("Add page")
      }
      Button(onClick = onSave, modifier = Modifier.weight(1f), enabled = pages.isNotEmpty()) { Text("Import to folder") }
    }
  }
}

@Composable private fun PageRow(i: Int, p: ScanPage, onEdit: () -> Unit, onDelete: () -> Unit) {
  val ctx = LocalContext.current
  val thumb by produceState<Bitmap?>(null, p) {
    value = withContext(Dispatchers.Default) {
      try {
        val b = decode(ctx, Uri.fromFile(p.file), 700)
        if (b == null) null else process(b, p.corners, p.filter)
      } catch (e: Throwable) { null }
    }
  }
  Card(Modifier.fillMaxWidth()) {
    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
      Box(Modifier.size(width = 90.dp, height = 120.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        val t = thumb
        if (t != null) Image(t.asImageBitmap(), "Page ${i + 1} preview", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
      }
      Spacer(Modifier.width(16.dp))
      Text("Page ${i + 1}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
      IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, "Edit page ${i + 1}") }
      IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Delete page ${i + 1}") }
    }
  }
}

@Composable private fun EditStep(page: ScanPage, onDone: (ScanPage) -> Unit, onCancel: () -> Unit) {
  val ctx = LocalContext.current
  val scope = rememberCoroutineScope()
  val bmp by produceState<Bitmap?>(null, page.file) { value = withContext(Dispatchers.IO) { decode(ctx, Uri.fromFile(page.file), 2400) } }
  var corners by remember { mutableStateOf(page.corners) }
  var filter by remember { mutableStateOf(page.filter) }
  val b = bmp
  Column(Modifier.fillMaxSize()) {
    Text("Drag the dots onto the corners of the page", Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
    Box(Modifier.weight(1f).fillMaxWidth()) {
      if (b != null) CropView(b, corners) { corners = it } else CircularProgressIndicator(Modifier.align(Alignment.Center))
    }
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      FilterChip(filter == 0, { filter = 0 }, { Text("Original") })
      FilterChip(filter == 1, { filter = 1 }, { Text("Document") })
      FilterChip(filter == 3, { filter = 3 }, { Text("Black & white") })
      FilterChip(filter == 2, { filter = 2 }, { Text("Grayscale") })
      AssistChip({
        val bb = bmp
        if (bb != null) scope.launch { corners = withContext(Dispatchers.Default) { autoCorners(bb) } }
      }, { Text("Auto-detect") })
    }
    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      OutlinedButton(onClick = onCancel) { Text("Cancel") }
      Button(onClick = { onDone(page.copy(corners = corners, filter = filter)) }, Modifier.weight(1f)) { Text("Apply") }
    }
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
