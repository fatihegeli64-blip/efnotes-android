package com.xnotes.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * Efnotes: what the app does with what it is given, and whose work it is built on. Both read without a
 * network, so nothing here opens a browser.
 */

private val LEGAL_MAX = 720.dp

/** "0.9.14 (75)": the version installed, or nothing where it cannot be asked. */
internal fun appVersion(context: Context): String = runCatching {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    @Suppress("DEPRECATION")
    "${info.versionName} (${info.versionCode})"
}.getOrDefault("")

@Composable
internal fun PrivacyPage(onBack: () -> Unit) {
    val palette = LocalPalette.current
    val parts = listOf(
        null to stringResource(R.string.privacy_lead),
        stringResource(R.string.privacy_notes_title) to stringResource(R.string.privacy_notes),
        stringResource(R.string.privacy_drive_title) to stringResource(R.string.privacy_drive) + "\n\n" + stringResource(R.string.privacy_drive_limits),
        stringResource(R.string.privacy_mic_title) to stringResource(R.string.privacy_mic),
        stringResource(R.string.privacy_cut_title) to stringResource(R.string.privacy_cut),
        stringResource(R.string.privacy_backup_title) to stringResource(R.string.privacy_backup),
    )
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.widthIn(max = LEGAL_MAX)) { PrefPageTitle(stringResource(R.string.privacy), onBack) }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            Box(Modifier.widthIn(max = LEGAL_MAX).padding(top = 8.dp, bottom = 24.dp)) {
                PanelCard(padding = PaddingValues(18.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        for ((title, body) in parts) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (title != null) Text(title, color = palette.text.toComposeColor(), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text(body, color = (if (title == null) palette.text else palette.textDim).toComposeColor(), fontSize = 14.sp, lineHeight = 21.sp)
                        }
                    }
                }
            }
        }
    }
}

/** One work the app is built on: its [name], the [licence] it comes under, and the asset its words are in. */
private class Work(val name: String, val licence: String, val file: String)

/** Every work in the app and its licence; one tapped shows the licence's own words. */
@Composable
internal fun LicencesPage(onBack: () -> Unit) {
    val palette = LocalPalette.current
    val context = LocalContext.current
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val works by produceState(emptyList<Work>()) {
        value = withContext(Dispatchers.IO) {
            readAsset(context, "licenses/index.tsv").lines().mapNotNull { l -> l.split('\t').takeIf { it.size == 3 }?.let { Work(it[0], it[1], it[2]) } }
        }
    }
    val work = open?.let { name -> works.find { it.name == name } }
    BackHandler(enabled = open != null) { open = null }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.widthIn(max = LEGAL_MAX)) {
            PrefPageTitle(work?.name ?: stringResource(R.string.licences), if (work != null) ({ open = null }) else onBack)
        }
        if (work == null) Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            Box(Modifier.widthIn(max = LEGAL_MAX).padding(top = 8.dp, bottom = 24.dp)) {
                PrefCard(remember(works) { works.map { w -> navItem(w.name, w.licence) { open = w.name } } })
            }
        } else {
            // A paragraph at a time: PDFium's alone are thousands of lines.
            val words by produceState(emptyList<String>(), work.file) {
                value = withContext(Dispatchers.IO) { readAsset(context, work.file).split(Regex("\n\\s*\n")).map { it.trimEnd() }.filter { it.isNotBlank() } }
            }
            SelectionContainer(Modifier.weight(1f)) {
                LazyColumn(Modifier.widthIn(max = LEGAL_MAX).fillMaxSize(), contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(words) { Text(it, color = palette.textDim.toComposeColor(), fontSize = 12.sp, lineHeight = 17.sp) }
                }
            }
        }
    }
}

private fun readAsset(context: Context, path: String): String =
    runCatching { context.assets.open(path).use { String(it.readBytes(), Charsets.UTF_8) } }.getOrDefault("")
