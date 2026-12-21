package com.xnotes.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.xnotes.platform.oldefnotes.AjandaFile
import com.xnotes.platform.oldefnotes.DriveShelf
import com.xnotes.platform.oldefnotes.FolderShelf
import com.xnotes.platform.oldefnotes.OldDriveSignIn
import com.xnotes.platform.oldefnotes.OldEfnotesConverter
import com.xnotes.platform.oldefnotes.OldFetched
import com.xnotes.platform.oldefnotes.OldNotebook
import com.xnotes.platform.oldefnotes.OldShelf
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Efnotes: bringing the notebooks of the old Efnotes web app into this one. They can come from the
 * old app's folder on the tablet (Documents/Efnotes/Defterler), from its Google Drive backup, or
 * from its `.ajanda` backup files. Each becomes a note in the folder open in the library, inside
 * the same folders it sat in there.
 */
@Composable
internal fun OldEfnotesImportDialog(
    editor: Editor,
    root: String,
    parentDocId: String,
    onDismiss: () -> Unit,
    onImported: () -> Unit,
) {
    val context = LocalContext.current
    val palette = LocalPalette.current
    val scope = rememberCoroutineScope()
    val signIn = remember { OldDriveSignIn(context.applicationContext) }

    var step by remember { mutableStateOf(Step.CHOOSE) }
    var shelf by remember { mutableStateOf<OldShelf?>(null) }
    val books = remember { mutableStateListOf<OldNotebook>() }
    val picked = remember { mutableStateListOf<String>() }
    var status by remember { mutableStateOf("") }
    var progress by remember { mutableStateOf(0f) }
    val report = remember { mutableStateListOf<String>() }
    var error by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) { onDispose { signIn.cancel() } }

    fun fail(message: String) {
        error = message
        step = Step.CHOOSE
    }

    fun listFrom(s: OldShelf, waiting: String) {
        step = Step.LOADING
        status = waiting
        error = null
        scope.launch {
            val list = withContext(Dispatchers.IO) { runCatching { s.list() } }
            list.onSuccess {
                if (it.isEmpty()) {
                    fail("Burada eski Efnotes defteri bulunamadı.")
                } else {
                    shelf = s
                    books.clear()
                    books.addAll(it)
                    picked.clear()
                    picked.addAll(it.map { b -> b.id })
                    step = Step.PICK
                }
            }.onFailure {
                fail(
                    if (it is DriveShelf.NoBackup) {
                        "Google Drive'da eski Efnotes yedeği görünmüyor. Drive bu uygulamaya yalnızca aynı Google Cloud projesinin oluşturduğu dosyaları gösterir; Drive bağlantısı eski uygulamanın projesinde oluşturulmuş olmalı."
                    } else "Okunamadı: ${it.message ?: it.javaClass.simpleName}",
                )
            }
        }
    }

    /** Converts and writes one fetched notebook; a line for the summary. */
    fun writeOne(fetched: OldFetched, folders: List<String>, fallbackTitle: String): String {
        try {
            var dest = parentDocId
            for (name in folders) dest = editor.folderFor(root, dest, name.take(80)) ?: break
            val sizes = fetched.pdf?.let { f ->
                runCatching {
                    val src = com.xnotes.platform.PdfSource.open(f)
                    try { src.allPageSizePoints() } finally { src.close() }
                }.getOrNull()
            }
            val title = fetched.payload.optString("title").ifBlank { fallbackTitle }
            val made = editor.createOldEfnotesNote(root, dest, title) { measurer, probe ->
                OldEfnotesConverter.convert(fetched.payload, OldEfnotesConverter.Parts(fetched.pdf, sizes) { fetched.images[it] }, measurer, probe)
            } ?: return "✗ $title: kaydedilemedi"
            val r = made.second
            val extra = buildList {
                if (r.missingPictures > 0) add("${r.missingPictures} resim gelmedi")
                if (r.plannerPages > 0) add("${r.plannerPages} ajanda sayfasının çizelgesi boş kâğıt olarak geldi")
            }
            return "✓ $title · ${r.pages} sayfa" + if (extra.isEmpty()) "" else " (${extra.joinToString(", ")})"
        } catch (t: Throwable) {
            android.util.Log.w("Efnotes", "old notebook", t)
            return "✗ $fallbackTitle: ${t.message ?: t.javaClass.simpleName}"
        } finally {
            fetched.cleanup()
        }
    }

    fun importPicked() {
        val s = shelf ?: return
        val chosen = books.filter { it.id in picked }
        if (chosen.isEmpty()) return
        step = Step.WORKING
        report.clear()
        scope.launch {
            withContext(Dispatchers.IO) {
                chosen.forEachIndexed { i, nb ->
                    status = "${i + 1}/${chosen.size} · ${nb.title}"
                    progress = i.toFloat() / chosen.size
                    val line = runCatching { s.fetch(nb, editor.oldImportScratch()) }.fold(
                        { writeOne(it, nb.folders, nb.title) },
                        { "✗ ${nb.title}: ${it.message ?: it.javaClass.simpleName}" },
                    )
                    report.add(line)
                }
            }
            progress = 1f
            step = Step.DONE
            onImported()
        }
    }

    fun importFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        step = Step.WORKING
        report.clear()
        scope.launch {
            withContext(Dispatchers.IO) {
                uris.forEachIndexed { i, uri ->
                    val name = uri.lastPathSegment?.substringAfterLast('/') ?: "Yedek"
                    status = "${i + 1}/${uris.size} · $name"
                    progress = i.toFloat() / uris.size
                    var found = 0
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            AjandaFile.read(java.io.BufferedInputStream(input, 256 * 1024), editor.oldImportScratch()) { fetched, folders ->
                                found++
                                status = "${i + 1}/${uris.size} · ${fetched.payload.optString("title")}"
                                report.add(writeOne(fetched, folders, name))
                            }
                        } ?: throw java.io.IOException("açılamadı")
                    }.onFailure { report.add("✗ $name: ${it.message ?: it.javaClass.simpleName}") }
                        .onSuccess { if (found == 0) report.add("✗ $name: içinde Efnotes defteri yok") }
                }
            }
            progress = 1f
            step = Step.DONE
            onImported()
        }
    }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            listFrom(FolderShelf(context.applicationContext, uri), "Klasör okunuyor…")
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> importFiles(uris) }

    fun fromDrive() {
        step = Step.LOADING
        status = "Google'a bağlanılıyor… Tarayıcıda hesabını seçip izin ver."
        error = null
        scope.launch {
            val tokens = withContext(Dispatchers.IO) {
                runCatching {
                    signIn.tokens { url ->
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                }
            }
            tokens.onSuccess { listFrom(DriveShelf(it), "Drive'daki yedek okunuyor…") }
                .onFailure { fail("Google'a bağlanılamadı: ${it.message ?: it.javaClass.simpleName}") }
        }
    }

    val busy = step == Step.WORKING || step == Step.LOADING
    Dialog(onDismissRequest = { if (!busy) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 28.dp), contentAlignment = Alignment.Center) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(palette.bg.toComposeColor())) {
                Row(Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (step == Step.DONE) "Kapat" else "Vazgeç", color = palette.textDim.toComposeColor(), fontSize = 15.sp,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = step != Step.WORKING) {
                            signIn.cancel()
                            onDismiss()
                        }.padding(6.dp),
                    )
                    Text(
                        "Eski Efnotes'tan aktar", color = palette.text.toComposeColor(), fontSize = 16.sp, fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(60.dp))
                }
                Column(Modifier.weight(1f, fill = false).padding(start = 16.dp, end = 16.dp, bottom = 18.dp)) {
                    when (step) {
                        Step.CHOOSE -> Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "Defterler, yazıları, stickerları ve sayfalarıyla bu uygulamaya gelir. Kütüphanede açık olan klasöre, eski klasör düzeniyle eklenir.",
                                color = palette.textDim.toComposeColor(), fontSize = 14.sp,
                            )
                            error?.let { Text(it, color = Color(0xFFC2414B), fontSize = 14.sp) }
                            Source(
                                XnotesIcons.thisDevice, "Tabletteki Efnotes klasöründen",
                                "Belgeler › Efnotes › Defterler klasörünü seç. Eski uygulama defterlerini kendiliğinden buraya kaydeder.",
                            ) { folderPicker.launch(Uri.parse(FolderShelf.INITIAL)) }
                            Source(
                                XnotesIcons.fromDrive, "Google Drive yedeğinden",
                                if (signIn.available) "Eski uygulamanın Drive'a aldığı yedek (Efnotes klasörü). Google girişi tarayıcıda açılır."
                                else "Bu sürümde Google Drive bağlantısı yok. Önce Drive istemcisi eklenmiş bir APK gerekir.",
                                enabled = signIn.available,
                            ) { fromDrive() }
                            Source(
                                XnotesIcons.importDoc, "Yedek dosyasından (.ajanda)",
                                "Eski uygulamanın \"Yedekle\" ile kaydettiği dosyaları seç. Drive'daki dosyalar da seçilebilir.",
                            ) { filePicker.launch(arrayOf("*/*")) }
                        }
                        Step.LOADING -> Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = palette.accent.toComposeColor())
                            Spacer(Modifier.height(16.dp))
                            Text(status, color = palette.textDim.toComposeColor(), fontSize = 14.sp, textAlign = TextAlign.Center)
                        }
                        Step.PICK -> Column {
                            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("${books.size} defter bulundu", color = palette.textDim.toComposeColor(), fontSize = 14.sp, modifier = Modifier.weight(1f))
                                val all = picked.size == books.size
                                Text(
                                    if (all) "Hiçbirini seçme" else "Hepsini seç", color = palette.accent.toComposeColor(), fontSize = 14.sp,
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                                        picked.clear()
                                        if (!all) picked.addAll(books.map { it.id })
                                    }.padding(6.dp),
                                )
                            }
                            val fmt = remember { SimpleDateFormat("d MMM yyyy", Locale("tr")) }
                            LazyColumn(
                                Modifier.fillMaxWidth().heightIn(max = 420.dp).clip(RoundedCornerShape(16.dp)).background(palette.surface.toComposeColor()),
                            ) {
                                items(books, key = { it.id }) { b ->
                                    val on = b.id in picked
                                    Row(
                                        Modifier.fillMaxWidth().clickable { if (on) picked.remove(b.id) else picked.add(b.id) }.padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Checkbox(on, { if (on) picked.remove(b.id) else picked.add(b.id) }, colors = CheckboxDefaults.colors(checkedColor = palette.accent.toComposeColor()))
                                        Column(Modifier.weight(1f)) {
                                            Text(b.title, color = palette.text.toComposeColor(), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            val sub = listOfNotNull(
                                                b.folders.takeIf { it.isNotEmpty() }?.joinToString(" › "),
                                                b.modified.takeIf { it > 0 }?.let { fmt.format(Date(it)) },
                                            ).joinToString(" · ")
                                            if (sub.isNotEmpty()) Text(sub, color = palette.textDim.toComposeColor(), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            Action("${picked.size} defteri aktar", enabled = picked.isNotEmpty()) { importPicked() }
                        }
                        Step.WORKING -> Column(Modifier.fillMaxWidth().padding(vertical = 24.dp)) {
                            Text("Aktarılıyor", color = palette.text.toComposeColor(), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(10.dp))
                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = palette.accent.toComposeColor())
                            Spacer(Modifier.height(10.dp))
                            Text(status, color = palette.textDim.toComposeColor(), fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Step.DONE -> Column {
                            val ok = report.count { it.startsWith("✓") }
                            Text(
                                if (ok == report.size) "$ok defter aktarıldı." else "$ok / ${report.size} defter aktarıldı.",
                                color = palette.text.toComposeColor(), fontSize = 16.sp, fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.height(8.dp))
                            Column(
                                Modifier.fillMaxWidth().heightIn(max = 360.dp).clip(RoundedCornerShape(16.dp)).background(palette.surface.toComposeColor())
                                    .verticalScroll(rememberScrollState()).padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                report.forEach { Text(it, color = palette.text.toComposeColor(), fontSize = 13.sp) }
                            }
                            Spacer(Modifier.height(14.dp))
                            Action("Tamam") { onDismiss() }
                        }
                    }
                }
            }
        }
    }
}

private enum class Step { CHOOSE, LOADING, PICK, WORKING, DONE }

@Composable
private fun Source(icon: ImageVector, title: String, body: String, enabled: Boolean = true, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(palette.surface.toComposeColor())
            .clickable(enabled = enabled) { onClick() }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(palette.accent.toComposeColor().copy(alpha = if (enabled) 0.14f else 0.06f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = palette.accent.toComposeColor().copy(alpha = if (enabled) 1f else 0.4f), modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = palette.text.toComposeColor().copy(alpha = if (enabled) 1f else 0.5f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(body, color = palette.textDim.toComposeColor(), fontSize = 12.5.sp)
        }
    }
}

@Composable
private fun Action(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Box(
        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp))
            .background(palette.accent.toComposeColor().copy(alpha = if (enabled) 1f else 0.35f))
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = palette.onAccent.toComposeColor(), fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}
