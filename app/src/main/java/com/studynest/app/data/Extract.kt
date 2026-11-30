package com.studynest.app.data
import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.util.zip.ZipInputStream

// Pulls readable text out of attachments so they can be searched and previewed in the app.
object Extract {
  fun text(ctx: Context, uri: Uri, mime: String): String = try {
    when {
      mime == "application/pdf" -> pdf(ctx, uri)
      mime.startsWith("text/") -> ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: ""
      else -> office(ctx, uri)
    }
  } catch (e: Throwable) { "" }

  private fun pdf(ctx: Context, uri: Uri): String {
    PDFBoxResourceLoader.init(ctx)
    val ins = ctx.contentResolver.openInputStream(uri) ?: return ""
    val doc = PDDocument.load(ins)
    try { return PDFTextStripper().getText(doc) } finally { doc.close(); ins.close() }
  }

  // DOCX, PPTX and XLSX are zip files holding XML; pull the text runs out of the right parts.
  fun office(ctx: Context, uri: Uri): String {
    val sb = StringBuilder()
    val ins = ctx.contentResolver.openInputStream(uri) ?: return ""
    val z = ZipInputStream(ins)
    try {
      var e = z.nextEntry
      while (e != null) {
        val n = e.name
        val isDoc = n == "word/document.xml"
        val isSlide = n.startsWith("ppt/slides/slide") && n.endsWith(".xml")
        val isSheet = n == "xl/sharedStrings.xml"
        if (isDoc || isSlide || isSheet) {
          val xml = z.readBytes().decodeToString()
          val re = when {
            isDoc -> Regex("<w:t[^>]*>([^<]*)</w:t>|</w:p>")
            isSlide -> Regex("<a:t>([^<]*)</a:t>|</a:p>")
            else -> Regex("<t[^>]*>([^<]*)</t>|</si>")
          }
          re.findAll(xml).forEach { m -> if (m.groupValues[1].isNotEmpty()) sb.append(m.groupValues[1]) else sb.append('\n') }
          sb.append("\n\n")
        }
        e = z.nextEntry
      }
    } finally { z.close() }
    return sb.toString().replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'")
  }
}
