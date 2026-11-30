package com.studynest.app.share
import com.studynest.app.data.*
import org.json.*
import java.io.*
import java.security.SecureRandom
import java.util.zip.*
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.*

// .snote file layout: "SNOTE1" + flag (0 = plain, 1 = AES-GCM with PBKDF2 password) + zip (data.json plus attached files). Only StudyNest reads it.
// Attachments are stored in the zip under their block id; on import they get fresh ids so nothing collides with existing notes.
object Snote {
  private val MAGIC = "SNOTE1".toByteArray()
  private fun cipher(mode: Int, pw: String, salt: ByteArray, iv: ByteArray): Cipher {
    val k = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pw.toCharArray(), salt, 120_000, 256)).encoded
    return Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, SecretKeySpec(k, "AES"), GCMParameterSpec(128, iv)) }
  }
  fun write(out: OutputStream, folders: List<Folder>, blocks: List<Block>, files: Map<String, ByteArray>, pw: String?) {
    val json = JSONObject().put("folders", JSONArray(folders.map { JSONObject().put("id", it.id).put("p", it.parentId ?: "").put("n", it.name).put("c", it.color) }))
      .put("blocks", JSONArray(blocks.map { JSONObject().put("id", it.id).put("f", it.folderId).put("t", it.type).put("x", it.text).put("k", it.checked).put("i", it.index).put("o", it.position) }))
    val zip = ByteArrayOutputStream().also { b -> ZipOutputStream(b).use { z ->
      z.putNextEntry(ZipEntry("data.json")); z.write(json.toString().toByteArray()); z.closeEntry()
      files.forEach { (n, d) -> z.putNextEntry(ZipEntry("files/$n")); z.write(d); z.closeEntry() } } }.toByteArray()
    out.write(MAGIC)
    if (pw.isNullOrEmpty()) { out.write(0); out.write(zip); return }
    val r = SecureRandom(); val salt = ByteArray(16).also(r::nextBytes); val iv = ByteArray(12).also(r::nextBytes)
    out.write(1); out.write(salt); out.write(iv); out.write(cipher(Cipher.ENCRYPT_MODE, pw, salt, iv).doFinal(zip))
  }
  // Returns (folders, blocks, files). Files are keyed by the NEW block id. A missing or wrong password throws.
  fun read(inp: InputStream, pw: String?): Triple<List<Folder>, List<Block>, Map<String, ByteArray>> {
    val all = inp.readBytes(); require(all.size > 7 && all.copyOfRange(0, 6).contentEquals(MAGIC)) { "Not a StudyNest file" }
    val zip = if (all[6].toInt() == 0) all.copyOfRange(7, all.size) else {
      requireNotNull(pw) { "Password required" }
      cipher(Cipher.DECRYPT_MODE, pw, all.copyOfRange(7, 23), all.copyOfRange(23, 35)).doFinal(all, 35, all.size - 35) }
    var data = ""; val files = mutableMapOf<String, ByteArray>()
    ZipInputStream(ByteArrayInputStream(zip)).use { z -> generateSequence { z.nextEntry }.forEach { e ->
      if (e.name == "data.json") data = z.readBytes().decodeToString() else files[e.name.removePrefix("files/")] = z.readBytes() } }
    val j = JSONObject(data); val map = mutableMapOf<String, String>()
    val fs = j.getJSONArray("folders").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
    fs.forEach { map[it.getString("id")] = java.util.UUID.randomUUID().toString() }
    val folders = fs.map { Folder(map[it.getString("id")]!!, map[it.getString("p")], it.getString("n"), it.getLong("c")) }
    val bs = j.getJSONArray("blocks").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
    val bid = mutableMapOf<String, String>()
    val blocks = bs.mapNotNull { o ->
      val fid = map[o.getString("f")]
      if (fid == null) null else {
        val nid = java.util.UUID.randomUUID().toString()
        bid[o.getString("id")] = nid
        Block(id = nid, folderId = fid, type = o.getString("t"), text = o.getString("x"), checked = o.getBoolean("k"),
          index = o.getString("i"), position = o.getInt("o"))
      }
    }
    return Triple(folders, blocks, files.mapKeys { bid[it.key] ?: it.key })
  }
}
