package com.xnotes.platform.oldefnotes

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import com.xnotes.platform.sync.DriveConfig
import com.xnotes.platform.sync.GoogleAuth
import com.xnotes.platform.sync.GoogleException
import com.xnotes.platform.sync.SyncEngine
import java.io.IOException

/**
 * Efnotes: Google sign-in for reading the old app's Drive backup. When sync is already signed in its
 * access is used; otherwise Google's page opens in the browser, as sync's sign-in does, and the
 * access it gives lives only as long as the import.
 */
class OldDriveSignIn(private val context: Context) {

    /** This build carries a Google client (set from the GitHub secrets when the APK is built). */
    val available: Boolean get() = DriveConfig.configured

    @Volatile private var pending: GoogleAuth.Pending? = null

    /** Gives a token source for Drive, signing in first when needed; [open] shows Google's page. Blocks; IO. */
    fun tokens(open: (String) -> Unit): () -> String {
        if (SyncEngine.importToken() != null) return { SyncEngine.importToken() ?: throw IOException("Google oturumu kapandı") }
        if (!available) throw IOException("Bu sürümde Google Drive bağlantısı yok")
        val auth = GoogleAuth(DriveConfig.CLIENT_ID, DriveConfig.CLIENT_SECRET)
        val p = auth.begin()
        pending = p
        try {
            Handler(Looper.getMainLooper()).post { open(p.url) }
            val code = auth.awaitCode(p, { ok -> runCatching { SyncEngine.importSignInPage(ok) }.getOrElse { if (ok) "Giriş tamam, Efnotes'a dönebilirsin." else "Giriş yapılamadı." } }) { bringBack() }
            // The code is traded once the app is back on screen: Android keeps an app behind the browser off the network.
            val until = System.currentTimeMillis() + 15_000
            while (!SyncEngine.onScreen && System.currentTimeMillis() < until) Thread.sleep(200)
            var tries = 0
            var tokens: GoogleAuth.Tokens
            while (true) {
                try {
                    tokens = auth.exchange(p, code)
                    break
                } catch (e: IOException) {
                    if (e is GoogleException || e is GoogleAuth.Refused || ++tries >= 5) throw e
                    Thread.sleep(1_000L * tries)
                }
            }
            var current = tokens
            return {
                synchronized(this) {
                    if (current.expiresAt <= System.currentTimeMillis()) {
                        val refresh = current.refresh ?: throw IOException("Google oturumunun süresi doldu")
                        current = auth.refresh(refresh).let { t -> GoogleAuth.Tokens(t.access, t.refresh ?: refresh, t.expiresAt) }
                    }
                    current.access
                }
            }
        } finally {
            pending = null
        }
    }

    /** Gives up on a sign-in still waiting for the browser. */
    fun cancel() {
        pending?.cancel()
    }

    private fun bringBack() {
        Handler(Looper.getMainLooper()).post {
            runCatching {
                context.startActivity(
                    Intent().setComponent(ComponentName(context, "com.xnotes.EditorActivity"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                )
            }
        }
    }
}
