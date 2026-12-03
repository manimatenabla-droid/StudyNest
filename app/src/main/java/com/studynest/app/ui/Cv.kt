package com.studynest.app.ui
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs

// On-device image processing for the scanner (OpenCV). Everything runs on the phone, with no internet.
object Cv {
  private var ready = false

  fun init(): Boolean {
    if (!ready) ready = try { OpenCVLoader.initLocal() } catch (e: Throwable) { false }
    return ready
  }

  // Finds the biggest four-cornered shape in the picture (the page).
  // Returns the corners as fractions of the picture: top-left, top-right, bottom-right, bottom-left. Null if no page is found.
  fun findPage(bmp: Bitmap): List<Offset>? {
    if (!init()) return null
    val src = Mat()
    val gray = Mat()
    val edges = Mat()
    val hier = Mat()
    val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0))
    val contours = ArrayList<MatOfPoint>()
    try {
      Utils.bitmapToMat(bmp, src)
      Imgproc.cvtColor(src, gray, Imgproc.COLOR_RGBA2GRAY)
      Imgproc.GaussianBlur(gray, gray, Size(5.0, 5.0), 0.0)
      Imgproc.Canny(gray, edges, 50.0, 150.0)
      Imgproc.dilate(edges, edges, kernel)
      Imgproc.findContours(edges, contours, hier, Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)
      val minArea = 0.12 * bmp.width * bmp.height
      var bestArea = 0.0
      var best: Array<Point>? = null
      for (c in contours) {
        val c2 = MatOfPoint2f(*c.toArray())
        val peri = Imgproc.arcLength(c2, true)
        val approx = MatOfPoint2f()
        Imgproc.approxPolyDP(c2, approx, 0.02 * peri, true)
        val pts = approx.toArray()
        if (pts.size == 4) {
          val area = abs(Imgproc.contourArea(approx))
          if (area > minArea && area > bestArea && Imgproc.isContourConvex(MatOfPoint(*pts))) {
            bestArea = area
            best = pts
          }
        }
        c2.release()
        approx.release()
      }
      val b = best ?: return null
      val tl = b.minByOrNull { it.x + it.y }!!
      val br = b.maxByOrNull { it.x + it.y }!!
      val tr = b.minByOrNull { it.y - it.x }!!
      val bl = b.maxByOrNull { it.y - it.x }!!
      val w = bmp.width.toDouble()
      val h = bmp.height.toDouble()
      return listOf(tl, tr, br, bl).map { Offset((it.x / w).toFloat().coerceIn(0f, 1f), (it.y / h).toFloat().coerceIn(0f, 1f)) }
    } catch (e: Throwable) {
      return null
    } finally {
      src.release(); gray.release(); edges.release(); hier.release(); kernel.release()
      contours.forEach { it.release() }
    }
  }

  // Crisp black-and-white "photocopy" look that keeps text sharp even in uneven light.
  fun blackAndWhite(bmp: Bitmap): Bitmap {
    if (!init()) return bmp
    val src = Mat()
    val gray = Mat()
    val out = Mat()
    try {
      Utils.bitmapToMat(bmp, src)
      Imgproc.cvtColor(src, gray, Imgproc.COLOR_RGBA2GRAY)
      Imgproc.adaptiveThreshold(gray, out, 255.0, Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, Imgproc.THRESH_BINARY, 31, 14.0)
      val res = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
      Utils.matToBitmap(out, res)
      return res
    } catch (e: Throwable) {
      return bmp
    } finally {
      src.release(); gray.release(); out.release()
    }
  }
}
