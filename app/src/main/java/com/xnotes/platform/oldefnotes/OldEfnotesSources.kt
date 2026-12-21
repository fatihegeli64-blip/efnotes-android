package com.xnotes.platform.oldefnotes

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.xnotes.platform.sync.Http
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.util.zip.GZIPInputStream

/**
 * Efnotes: the places notebooks of the old Efnotes web app can be read from.
 *
 * The old app wrote every notebook the same way to two places: its Google Drive backup (a folder
 * named "Efnotes") and a folder on the tablet (Documents/Efnotes/Defterler). Each notebook is a
 * `<id>.json` payload (gzipped on Drive), its `<id>.pdf` when it has one, and its pictures as
 * `img-<id>` files, listed by an index (`efnotes-index.json` on Drive, `efnotes-klasor.json` in the
 * folder). Its manual backups are single `.ajanda` files: one notebook, or an `efnotes-backup` of
 * many, with the PDF and pictures inside as data URLs.
 */

/** One old notebook a shelf can bring over. [folders] is the old library folder it sat in, outermost first. */
class OldNotebook(val id: String, val title: String, val folders: List<String>, val modified: Long, internal val ref: JSONObject)

/** Where a notebook's parts are put while it is converted; both are the app's own scratch folders. */
class OldScratch(val pdfDir: File, val imageDir: File)

/** A notebook's payload, with its PDF and pictures as files in the scratch folders. */
class OldFetched(val payload: JSONObject, val pdf: File?, val images: Map<String, File>) {
    /** Deletes what is left of the scratch files once the note is written. */
    fun cleanup() {
        pdf?.delete()
        images.values.forEach { it.delete() }
    }
}

/** A place holding old notebooks, listed by an index. */
interface OldShelf {
    /** The notebooks it holds, newest first. IO. */
    fun list(): List<OldNotebook>

    /** [nb]'s payload, PDF and pictures, fetched into [scratch]. IO. */
    fun fetch(nb: OldNotebook, scratch: OldScratch): OldFetched
}

internal object OldIndex {
    /** The old library folder path of the folder [id], outermost first, from the index's folder list. */
    fun pathOf(id: String?, folders: JSONArray?): List<String> {
        if (id.isNullOrEmpty() || folders == null) return emptyList()
        val byId = HashMap<String, JSONObject>()
        for (i in 0 until folders.length()) folders.optJSONObject(i)?.let { byId[it.optString("id")] = it }
        val out = ArrayList<String>()
        var at: String? = id
        var guard = 0
        while (at != null && guard++ < 32) {
            val f = byId[at] ?: break
            f.optString("name").trim().takeIf { it.isNotEmpty() }?.let { out.add(0, it) }
            at = f.optString("parent").takeIf { it.isNotEmpty() && it != "null" }
        }
        return out
    }

    /** The notebooks an index lists, the deleted ones left out. */
    fun notebooks(index: JSONObject): List<OldNotebook> {
        val docs = index.optJSONObject("docs") ?: return emptyList()
        val folders = index.optJSONArray("folders")
        val out = ArrayList<OldNotebook>()
        val keys = docs.keys()
        while (keys.hasNext()) {
            val id = keys.next()
            val x = docs.optJSONObject(id) ?: continue
            if (x.has("deleted") && !x.isNull("deleted")) continue
            out.add(OldNotebook(id, x.optString("title").ifBlank { "Defter" }, pathOf(x.optString("folder"), folders), x.optLong("modified"), x))
        }
        return out.sortedByDescending { it.modified }
    }

    /** The old app's file-name form of an id. */
    fun safeId(id: String) = id.replace(Regex("[^\\w.-]"), "_")

    /** A JSON payload, gzipped or not (the old Drive backup gzips them; old plain ones still read). */
    fun readJson(input: InputStream): JSONObject {
        val buf = java.io.BufferedInputStream(input)
        buf.mark(2)
        val a = buf.read()
        val b = buf.read()
        buf.reset()
        val src = if (a == 0x1f && b == 0x8b) GZIPInputStream(buf) else buf
        return JSONObject(InputStreamReader(src, Charsets.UTF_8).readText())
    }

    fun copy(input: InputStream, to: File) {
        FileOutputStream(to).use { out -> input.copyTo(out, 256 * 1024) }
    }
}

// --- the old app's folder on the tablet ---

/**
 * The folder the old app kept its notebooks in on the tablet, as the user picked it with the system
 * folder picker: Documents/Efnotes/Defterler, or Documents/Efnotes above it.
 */
class FolderShelf(private val context: Context, treeUri: Uri) : OldShelf {
    private val tree = treeUri
    private val resolver = context.contentResolver

    /** The picked folder's files by name, or those of its "Defterler" when the index is there. */
    private val files: Map<String, Uri> by lazy {
        val top = children(DocumentsContract.getTreeDocumentId(tree))
        if (INDEX !in top.names) {
            top.dirs["Defterler"]?.let { inner -> return@lazy children(inner).files }
        }
        top.files
    }

    private class Listing(val files: Map<String, Uri>, val dirs: Map<String, String>) {
        val names get() = files.keys
    }

    private fun children(docId: String): Listing {
        val files = HashMap<String, Uri>()
        val dirs = HashMap<String, String>()
        resolver.query(
            DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId),
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_MIME_TYPE),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(0) ?: continue
                val id = c.getString(1) ?: continue
                if (c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) dirs[name] = id
                else files[name] = DocumentsContract.buildDocumentUriUsingTree(tree, id)
            }
        }
        return Listing(files, dirs)
    }

    private fun open(name: String): InputStream =
        files[name]?.let { resolver.openInputStream(it) } ?: throw IOException("$name bulunamadı")

    override fun list(): List<OldNotebook> {
        if (INDEX in files) return open(INDEX).use { OldIndex.notebooks(OldIndex.readJson(it)) }
        // No index: every notebook payload in the folder, titled from its first bytes.
        val out = ArrayList<OldNotebook>()
        for ((name, uri) in files) {
            if (!name.endsWith(".json") || name.endsWith(".yaziliyor")) continue
            val head = runCatching { resolver.openInputStream(uri)?.use { String(it.readNBytesCompat(4096), Charsets.UTF_8) } }.getOrNull() ?: continue
            if (!head.contains("\"ajanda-note\"")) continue
            val title = Regex("\"title\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(head)?.groupValues?.get(1)?.let { runCatching { JSONObject("{\"t\":\"$it\"}").getString("t") }.getOrNull() }
            val base = name.removeSuffix(".json")
            out.add(OldNotebook(base, title ?: base, emptyList(), 0L, JSONObject().put("file", base).put("pdf", "$base.pdf" in files)))
        }
        return out.sortedBy { it.title.lowercase() }
    }

    override fun fetch(nb: OldNotebook, scratch: OldScratch): OldFetched {
        val base = nb.ref.optString("file").ifEmpty { OldIndex.safeId(nb.id) }
        val payload = open("$base.json").use { OldIndex.readJson(it) }
        val pdf = if (nb.ref.optBoolean("pdf", false) && "$base.pdf" in files) {
            File.createTempFile("old", ".pdf", scratch.pdfDir).also { f -> open("$base.pdf").use { OldIndex.copy(it, f) } }
        } else null
        val images = HashMap<String, File>()
        for (iid in imageIds(payload, nb.ref)) {
            val name = "img-" + OldIndex.safeId(iid)
            if (name !in files) continue
            runCatching { File.createTempFile("old", null, scratch.imageDir).also { f -> open(name).use { OldIndex.copy(it, f) } } }
                .getOrNull()?.let { images[iid] = it }
        }
        return OldFetched(payload, pdf, images)
    }

    companion object {
        const val INDEX = "efnotes-klasor.json"

        /** Where the old app kept them, for the picker to open at. */
        const val INITIAL = "content://com.android.externalstorage.documents/document/primary%3ADocuments%2FEfnotes%2FDefterler"
    }
}

/** The pictures a payload uses: those it lists, the stickers and the cover. */
internal fun imageIds(payload: JSONObject, ref: JSONObject?): Set<String> {
    val out = LinkedHashSet<String>()
    payload.optJSONArray("imageIds")?.let { a -> for (i in 0 until a.length()) a.optString(i).takeIf { it.isNotEmpty() }?.let(out::add) }
    ref?.optJSONArray("imgs")?.let { a -> for (i in 0 until a.length()) a.optString(i).takeIf { it.isNotEmpty() }?.let(out::add) }
    OldEfnotesConverter.obj(payload.opt("objects"))?.let { o ->
        val keys = o.keys()
        while (keys.hasNext()) {
            val list = o.optJSONArray(keys.next()) ?: continue
            for (i in 0 until list.length()) list.optJSONObject(i)?.optString("imgId")?.takeIf { it.isNotEmpty() }?.let(out::add)
        }
    }
    OldEfnotesConverter.obj(payload.opt("pagemap"))?.optJSONObject("cover")?.optString("img")?.takeIf { it.isNotEmpty() }?.let(out::add)
    return out
}

private fun InputStream.readNBytesCompat(n: Int): ByteArray {
    val buf = ByteArray(n)
    var at = 0
    while (at < n) {
        val k = read(buf, at, n - at)
        if (k <= 0) break
        at += k
    }
    return buf.copyOf(at)
}

// --- the old app's Google Drive backup ---

/**
 * The old app's Google Drive backup: the "Efnotes" folder it made, read with [token]. The app sees
 * it only when it signs in with a Google client of the same Google Cloud project the old app used,
 * since Drive lets an app see just the files that project made.
 */
class DriveShelf(private val token: () -> String) : OldShelf {
    private val api = "https://www.googleapis.com/drive/v3"
    private var index: JSONObject? = null

    private fun files(q: String): List<JSONObject> {
        val out = ArrayList<JSONObject>()
        var page: String? = null
        do {
            val url = "$api/files?q=${Http.encode(q)}&spaces=drive&pageSize=1000&fields=${Http.encode("nextPageToken,files(id,name,createdTime)")}" +
                (page?.let { "&pageToken=${Http.encode(it)}" } ?: "")
            val o = Http.json("GET", url, token())
            o.optJSONArray("files")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let(out::add) }
            page = o.optString("nextPageToken").ifEmpty { null }
        } while (page != null)
        return out
    }

    private fun download(id: String, out: OutputStream) = Http.download("$api/files/${Http.encode(id)}?alt=media", token(), out)

    /** The backup's index, from whichever "Efnotes" folder holds one (the earliest made, when several do). */
    private fun index(): JSONObject {
        index?.let { return it }
        val folders = files("name = 'Efnotes' and mimeType = 'application/vnd.google-apps.folder' and trashed = false")
            .sortedBy { it.optString("createdTime") }
        for (f in folders) {
            val idx = files("name = '$INDEX' and '${f.optString("id")}' in parents and trashed = false").firstOrNull() ?: continue
            val bytes = java.io.ByteArrayOutputStream().also { download(idx.optString("id"), it) }.toByteArray()
            return OldIndex.readJson(bytes.inputStream()).also { index = it }
        }
        throw NoBackup()
    }

    /** Drive shows this app no "Efnotes" backup folder. */
    class NoBackup : IOException("Drive'da Efnotes yedeği görünmüyor")

    override fun list(): List<OldNotebook> = OldIndex.notebooks(index()).filter { it.ref.optString("json").isNotEmpty() }

    override fun fetch(nb: OldNotebook, scratch: OldScratch): OldFetched {
        val idx = index()
        val raw = File.createTempFile("old", ".json", scratch.pdfDir)
        val payload = try {
            FileOutputStream(raw).use { download(nb.ref.getString("json"), it) }
            raw.inputStream().use { OldIndex.readJson(it) }
        } finally {
            raw.delete()
        }
        val pdfId = nb.ref.optString("pdf").takeIf { it.isNotEmpty() && it != "null" }
        val pdf = pdfId?.let { id -> File.createTempFile("old", ".pdf", scratch.pdfDir).also { f -> FileOutputStream(f).use { download(id, it) } } }
        val pictures = idx.optJSONObject("images") ?: JSONObject()
        val images = HashMap<String, File>()
        for (iid in imageIds(payload, nb.ref)) {
            val fid = pictures.optString(iid).takeIf { it.isNotEmpty() } ?: continue
            runCatching { File.createTempFile("old", null, scratch.imageDir).also { f -> FileOutputStream(f).use { download(fid, it) } } }
                .getOrNull()?.let { images[iid] = it }
        }
        return OldFetched(payload, pdf, images)
    }

    companion object {
        const val INDEX = "efnotes-index.json"
    }
}

// --- the old app's backup files ---

/**
 * A `.ajanda` file of the old app: one notebook (`ajanda-note`) or a backup of many
 * (`efnotes-backup`), each with its PDF and pictures inside as data URLs. Read as a stream, so a
 * picture or PDF goes straight to a file as it is met and the file never sits in memory whole
 * beside its decoded copy.
 */
object AjandaFile {
    /** Calls [onNotebook] for every notebook in the file, with its folder path in the old library. IO. */
    fun read(input: InputStream, scratch: OldScratch, onNotebook: (OldFetched, List<String>) -> Unit) {
        val r = android.util.JsonReader(InputStreamReader(input, Charsets.UTF_8))
        r.isLenient = true
        r.beginObject()
        // A backup lists its folders and where each notebook sat before its notebooks; a single
        // notebook's fields are read as they come.
        var folders: JSONArray? = null
        var where: JSONObject? = null
        var single: Single? = null
        while (r.hasNext()) {
            when (val name = r.nextName()) {
                "folders" -> folders = readValue(r) as? JSONArray
                "where" -> where = readValue(r) as? JSONObject
                "docs" -> if (r.peek() == android.util.JsonToken.BEGIN_ARRAY) {
                    r.beginArray()
                    while (r.hasNext()) {
                        if (r.peek() != android.util.JsonToken.BEGIN_OBJECT) {
                            r.skipValue()
                            continue
                        }
                        val one = Single(scratch)
                        r.beginObject()
                        while (r.hasNext()) one.field(r.nextName(), r)
                        r.endObject()
                        val fetched = one.done()
                        if (OldEfnotesConverter.isNotebook(fetched.payload)) {
                            val folder = where?.optString(fetched.payload.optString("id"))
                            onNotebook(fetched, OldIndex.pathOf(folder, folders))
                        } else fetched.cleanup()
                    }
                    r.endArray()
                } else r.skipValue()
                else -> (single ?: Single(scratch).also { single = it }).field(name, r)
            }
        }
        r.endObject()
        single?.done()?.let { fetched ->
            if (OldEfnotesConverter.isNotebook(fetched.payload)) onNotebook(fetched, emptyList()) else fetched.cleanup()
        }
    }

    /** One notebook being read: its plain fields into [payload], its PDF and pictures into files. */
    private class Single(private val scratch: OldScratch) {
        val payload = JSONObject()
        private var pdf: File? = null
        private val images = HashMap<String, File>()

        fun field(name: String, r: android.util.JsonReader) {
            when (name) {
                "pdf" -> if (r.peek() == android.util.JsonToken.STRING) {
                    pdf = dataUrlToFile(r.nextString(), File.createTempFile("old", ".pdf", scratch.pdfDir))
                } else r.skipValue()
                "images" -> if (r.peek() == android.util.JsonToken.BEGIN_OBJECT) {
                    r.beginObject()
                    while (r.hasNext()) {
                        val id = r.nextName()
                        if (r.peek() != android.util.JsonToken.STRING) { r.skipValue(); continue }
                        dataUrlToFile(r.nextString(), File.createTempFile("old", null, scratch.imageDir))?.let { images[id] = it }
                    }
                    r.endObject()
                } else r.skipValue()
                else -> payload.put(name, readValue(r) ?: JSONObject.NULL)
            }
        }

        fun done() = OldFetched(payload, pdf, images)
    }

    /** A `data:` URL's bytes written to [to]; null (and [to] deleted) when it is not one. */
    private fun dataUrlToFile(url: String, to: File): File? {
        val comma = url.indexOf(',')
        if (!url.startsWith("data:") || comma < 0 || !url.substring(0, comma).endsWith(";base64")) {
            to.delete()
            return null
        }
        return runCatching {
            val chars = object : InputStream() {
                var at = comma + 1
                override fun read(): Int = if (at < url.length) url[at++].code else -1
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    if (at >= url.length) return -1
                    val n = minOf(len, url.length - at)
                    for (i in 0 until n) b[off + i] = url[at + i].code.toByte()
                    at += n
                    return n
                }
            }
            FileOutputStream(to).use { out -> java.util.Base64.getMimeDecoder().wrap(chars).copyTo(out, 256 * 1024) }
            to
        }.getOrElse {
            to.delete()
            null
        }
    }

    /** Any JSON value as org.json holds it. */
    private fun readValue(r: android.util.JsonReader): Any? = when (r.peek()) {
        android.util.JsonToken.BEGIN_OBJECT -> {
            val o = JSONObject()
            r.beginObject()
            while (r.hasNext()) o.put(r.nextName(), readValue(r) ?: JSONObject.NULL)
            r.endObject()
            o
        }
        android.util.JsonToken.BEGIN_ARRAY -> {
            val a = JSONArray()
            r.beginArray()
            while (r.hasNext()) a.put(readValue(r) ?: JSONObject.NULL)
            r.endArray()
            a
        }
        android.util.JsonToken.STRING -> r.nextString()
        android.util.JsonToken.NUMBER -> {
            val s = r.nextString()
            s.toLongOrNull() ?: s.toDoubleOrNull() ?: s
        }
        android.util.JsonToken.BOOLEAN -> r.nextBoolean()
        android.util.JsonToken.NULL -> {
            r.nextNull()
            null
        }
        else -> {
            r.skipValue()
            null
        }
    }
}
