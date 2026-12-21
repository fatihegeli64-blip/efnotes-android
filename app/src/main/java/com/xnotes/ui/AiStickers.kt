package com.xnotes.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Efnotes: stickers drawn by Cloudflare Workers AI (FLUX.1 schnell) from a few words. The account ID
 * and API token the person enters stay on this device only, in a preferences file of their own that
 * is left out of backups and settings exports.
 */
internal object AiStickers {
    private const val FILE = "efnotes_ai"
    private const val KEY_ACCOUNT = "cf_account_id"
    private const val KEY_TOKEN = "cf_api_token"
    private const val MODEL = "@cf/black-forest-labs/flux-1-schnell"

    class Keys(val account: String, val token: String) {
        val complete: Boolean get() = account.isNotBlank() && token.isNotBlank()
    }

    fun keys(ctx: Context): Keys {
        val sp = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        return Keys(sp.getString(KEY_ACCOUNT, "").orEmpty(), sp.getString(KEY_TOKEN, "").orEmpty())
    }

    fun save(ctx: Context, account: String, token: String) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString(KEY_ACCOUNT, account.trim())
            .putString(KEY_TOKEN, token.trim())
            .apply()
    }

    sealed class Outcome {
        class Image(val bytes: ByteArray) : Outcome()
        object Quota : Outcome()
        object Unauthorized : Outcome()
        object Refused : Outcome()
        class Failed(val detail: String) : Outcome()
    }

    /** The words sent to the model: what the person asked for, drawn as a sticker on a plain ground the cutter can clear. */
    private fun stickerPrompt(words: String): String =
        "$words, cute die-cut sticker illustration, bold clean outline, flat colors, single subject centered, " +
            "plain solid white background, no text"

    /** Draws [words] as a sticker picture (JPEG). Runs the request off the main thread. */
    suspend fun generate(keys: Keys, words: String): Outcome = withContext(Dispatchers.IO) {
        val url = java.net.URL("https://api.cloudflare.com/client/v4/accounts/${keys.account.trim()}/ai/run/$MODEL")
        val conn = url.openConnection() as java.net.HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 20_000
            conn.readTimeout = 90_000
            conn.doOutput = true
            conn.setRequestProperty("Authorization", "Bearer ${keys.token.trim()}")
            conn.setRequestProperty("Content-Type", "application/json")
            val body = org.json.JSONObject()
                .put("prompt", stickerPrompt(words.trim()).take(2048))
                .put("steps", 6)
                .put("seed", (1..Int.MAX_VALUE).random())
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
            val json = runCatching { org.json.JSONObject(text) }.getOrNull()
            val errors = json?.optJSONArray("errors")
            val message = buildString {
                if (errors != null) for (i in 0 until errors.length()) errors.optJSONObject(i)?.let { append(it.optString("message")).append(' ') }
            }.lowercase()
            val errorCodes = buildList { if (errors != null) for (i in 0 until errors.length()) errors.optJSONObject(i)?.optInt("code")?.let { add(it) } }
            when {
                code == 429 || 3036 in errorCodes || "neuron" in message || "allocation" in message || "quota" in message -> Outcome.Quota
                code == 401 || code == 403 || 10000 in errorCodes || "auth" in message -> Outcome.Unauthorized
                code in 200..299 -> {
                    val b64 = json?.optJSONObject("result")?.optString("image")?.takeIf { it.isNotBlank() }
                        ?: json?.optString("image")?.takeIf { it.isNotBlank() }
                    val bytes = b64?.let { runCatching { android.util.Base64.decode(it, android.util.Base64.DEFAULT) }.getOrNull() }
                    if (bytes != null && bytes.isNotEmpty()) Outcome.Image(bytes) else Outcome.Failed("no image")
                }
                "nsfw" in message || "safety" in message || "flagged" in message -> Outcome.Refused
                else -> Outcome.Failed(if (message.isNotBlank()) message.trim() else "HTTP $code")
            }
        } catch (e: java.io.IOException) {
            Outcome.Failed(e.message ?: e.javaClass.simpleName)
        } finally {
            conn.disconnect()
        }
    }
}

/** The account ID and API token fields, with a short note on where they come from. */
@Composable
internal fun AiKeyFields(account: String, token: String, onAccount: (String) -> Unit, onToken: (String) -> Unit) {
    val palette = LocalPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            account, onAccount, singleLine = true,
            label = { Text(stringResource(R.string.ai_account_id)) },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            token, onToken, singleLine = true,
            label = { Text(stringResource(R.string.ai_api_token)) },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(stringResource(R.string.ai_keys_hint), color = palette.textDim.toComposeColor(), fontSize = 12.sp, lineHeight = 16.sp)
    }
}

/** Settings > Notes: the Cloudflare keys, kept on this device. */
@Composable
internal fun AiKeysSettingsRow() {
    val ctx = LocalContext.current
    val saved = remember { AiStickers.keys(ctx) }
    var account by remember { mutableStateOf(saved.account) }
    var token by remember { mutableStateOf(saved.token) }
    var done by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AiKeyFields(account, token, { account = it; done = false }, { token = it; done = false })
        TextButton(onClick = { AiStickers.save(ctx, account, token); done = true }) {
            Text(stringResource(if (done) R.string.ai_saved else R.string.ai_save))
        }
    }
}

/**
 * The AI sticker dialog: a few words, Oluştur, then the picture opens in the sticker maker with its
 * background already cleared, to be trimmed and saved among the person's own stickers.
 */
@Composable
internal fun AiStickerDialog(onDismiss: () -> Unit, onPicture: (ByteArray) -> Unit) {
    val ctx = LocalContext.current
    val palette = LocalPalette.current
    val scope = rememberCoroutineScope()
    val saved = remember { AiStickers.keys(ctx) }
    var account by remember { mutableStateOf(saved.account) }
    var token by remember { mutableStateOf(saved.token) }
    val askKeys = remember { !saved.complete }
    var words by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val quota = stringResource(R.string.ai_quota)
    val unauthorized = stringResource(R.string.ai_unauthorized)
    val refused = stringResource(R.string.ai_refused)
    val failed = stringResource(R.string.ai_failed)
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.ai_sticker_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    words, { words = it; error = null },
                    label = { Text(stringResource(R.string.ai_prompt_label)) },
                    placeholder = { Text(stringResource(R.string.ai_prompt_example)) },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (askKeys) AiKeyFields(account, token, { account = it; error = null }, { token = it; error = null })
                if (busy) {
                    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(stringResource(R.string.ai_working), color = palette.textDim.toComposeColor(), fontSize = 13.sp)
                    }
                }
                error?.let { Text(it, color = palette.danger.toComposeColor(), fontSize = 13.sp) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && words.isNotBlank() && account.isNotBlank() && token.isNotBlank(),
                onClick = {
                    if (askKeys) AiStickers.save(ctx, account, token)
                    busy = true
                    error = null
                    scope.launch {
                        val out = AiStickers.generate(AiStickers.Keys(account, token), words)
                        busy = false
                        when (out) {
                            is AiStickers.Outcome.Image -> onPicture(out.bytes)
                            AiStickers.Outcome.Quota -> error = quota
                            AiStickers.Outcome.Unauthorized -> error = unauthorized
                            AiStickers.Outcome.Refused -> error = refused
                            is AiStickers.Outcome.Failed -> error = failed + " (" + out.detail.take(120) + ")"
                        }
                    }
                },
            ) { Text(stringResource(R.string.ai_generate)) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
