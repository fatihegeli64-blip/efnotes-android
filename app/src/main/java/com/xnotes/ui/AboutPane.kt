package com.xnotes.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.platform.AppIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor

/** What the app is: its icon, its version and the pages on what it keeps to itself and whose work it stands on. */
@Composable
internal fun AboutPage(s: PrefsState, onBack: (() -> Unit)?) {
    val palette = LocalPalette.current
    val context = LocalContext.current
    val icon = remember { AppIcons.current(context) }
    val version = remember { appVersion(context) }
    PrefPage(stringResource(R.string.about), onBack) {
        Column(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            AppIconImage(icon, 84.dp, "Efnotes")
            PanelText("Efnotes", Modifier.padding(top = 18.dp), size = 28f, weight = FontWeight.Bold)
            // Tap to copy, so a version is easy to paste into a report.
            if (version.isNotEmpty()) PanelText(
                stringResource(R.string.version_n, version.substringBefore(' ')),
                Modifier.clip(CircleShape).clickable(onClickLabel = stringResource(R.string.copy_version)) { copyVersion(context, version) }.padding(horizontal = 12.dp, vertical = 6.dp),
                color = palette.textDim.toComposeColor(),
            )
        }
        PrefGroups(aboutGroups(s))
        PrefFoot(stringResource(R.string.about_foot))
    }
}

private fun copyVersion(context: Context, version: String) {
    runCatching {
        val clip = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clip.setPrimaryClip(ClipData.newPlainText("Efnotes", "Efnotes $version"))
        Toast.makeText(context, context.getString(R.string.version_copied), Toast.LENGTH_SHORT).show()
    }
}
