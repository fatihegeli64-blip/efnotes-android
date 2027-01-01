package com.xnotes.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.xnotes.core.sync.Answer
import com.xnotes.core.util.DocKeys
import com.xnotes.core.util.DocumentKind
import com.xnotes.platform.JsonStore
import com.xnotes.platform.LockStore
import com.xnotes.platform.PdfExports

/**
 * Efnotes: what stands between a tap and a notebook under the passcode, one for the whole app. Whoever is about
 * to show or hand out what is in a file asks [pass] first; one let in stays open only while it is on screen.
 */
internal class NoteLock(private val store: LockStore) {

    /** What the passcode is being asked for; [then] is done once it is given, [closed] when it is not. */
    class Ask(
        val want: Want,
        /** The files it is about, as their stores' keys, and the one whose cover stands over the keys, when it is one. */
        val keys: Set<String>,
        val uri: String?,
        var closed: () -> Unit,
        var then: () -> Unit,
    )

    enum class Want {
        /** The passcode there is. */
        ENTER,

        /** A first one. */
        MAKE,

        /** The passcode there is, then another in its place. */
        CHANGE,
    }

    /** The notebooks under the passcode. */
    var keys by mutableStateOf(store.keys)
        private set
    var hasCode by mutableStateOf(store.hasCode)
        private set
    private var finger by mutableStateOf(store.fingerprint)
    var fingerprint: Boolean
        get() = finger
        set(on) { finger = on; store.fingerprint = on }

    /** What is being asked now, in the window the app puts up for it. */
    var asking by mutableStateOf<Ask?>(null)
        private set

    /** The app was away for a while with a locked notebook on screen: it stays covered until the passcode is given again. */
    var covered by mutableStateOf(false)
        private set

    /** What was let in and is on screen, or on its way there. */
    private var let = emptySet<String>()

    fun isLocked(uri: String): Boolean = keys.isNotEmpty() && PdfExports.keyOf(uri) in keys

    /** Whether [uri], or anything in it when it is a folder, would have to be let in first. */
    fun shut(uri: String): Boolean {
        if (keys.isEmpty()) return false
        val key = PdfExports.keyOf(uri)
        return keys.any { it !in let && DocKeys.within(it, key) }
    }

    /**
     * Does [then] at once when nothing of [uris] is locked, or once the passcode is given. [stay] lets them in until
     * [keepOnly] says otherwise, for what is to be shown.
     */
    fun pass(uris: List<String>, stay: Boolean = false, closed: () -> Unit = {}, then: () -> Unit) {
        val shut = uris.filter(::shut)
        if (shut.isEmpty()) return then()
        val about = shut.mapTo(HashSet()) { PdfExports.keyOf(it) }
        ask(Want.ENTER, about, shut.singleOrNull()?.takeIf(::isLocked), closed) {
            if (stay) let = let + about
            then()
        }
    }

    /** Does [then] once the passcode is given for the file [key] stands for, whether or not it is let in. */
    fun passKey(key: String, then: () -> Unit) = ask(Want.ENTER, setOf(key), null, {}, then)

    /** Asks for a passcode where there is none yet, then does [then]. */
    fun withCode(then: () -> Unit) = if (hasCode) then() else ask(Want.MAKE, emptySet(), null, {}, then)

    fun changeCode() = ask(Want.CHANGE, emptySet(), null, {}) {}

    private fun ask(want: Want, about: Set<String>, uri: String?, closed: () -> Unit, then: () -> Unit) {
        val up = asking
        // Asked for the same again while its window is up, what is typed there stays.
        if (up != null && up.want == want && up.keys == about && about.isNotEmpty()) {
            up.closed = closed
            up.then = then
        } else asking = Ask(want, about, uri, closed, then)
    }

    /** The window's answer to [ask]. */
    fun answer(ask: Ask, passed: Boolean) {
        if (asking !== ask) return
        asking = null
        if (passed) ask.then() else ask.closed()
    }

    fun setLocked(uri: String, on: Boolean) = setLockedKey(PdfExports.keyOf(uri), on)

    fun setLockedKey(key: String, on: Boolean) {
        store.lock(key, on)
        keys = store.keys
    }

    /** Only [uris] are on screen now: anything else let in is shut again. */
    fun keepOnly(uris: Collection<String>) {
        if (let.isNotEmpty()) let = let intersect uris.mapTo(HashSet()) { PdfExports.keyOf(it) }
    }

    /** Covers [uris], on screen since before the app was away, until the passcode is given; then [again] brings the rest in line. [leave] is for when it is not. */
    fun cover(uris: List<String>, again: () -> Unit, leave: () -> Unit) {
        let = emptySet()
        if (uris.none(::shut)) return
        covered = true
        pass(uris, stay = true, closed = { covered = false; leave() }) { covered = false; again() }
    }

    // --- the passcode itself, slow: off the main thread ---

    fun check(digits: String): LockStore.Answer = store.check(digits)

    fun make(digits: String) {
        store.setCode(digits)
        hasCode = true
    }

    fun waiting(): Long = store.waiting()

    // --- files that go elsewhere, from any thread ---

    fun moved(from: String, to: String) { store.rekeyTree(from, to); keys = store.keys }

    fun copied(from: String, to: String) { store.copied(from, to); keys = store.keys }

    fun gone(key: String) { store.forget(key); keys = store.keys }

    companion object {
        /** How long the app may be away with a locked notebook on screen before the passcode is asked for again. */
        const val AWAY_MS = 60_000L

        @Volatile private var one: NoteLock? = null

        fun of(context: Context): NoteLock =
            one ?: synchronized(this) { one ?: NoteLock(LockStore(JsonStore.locks(context.applicationContext))).also { one = it } }

        /** The file [key] stands for. */
        fun fileOf(key: String): String = key.substringAfterLast('|').substringAfterLast('/').substringAfterLast(':')

        /** What that is called. */
        fun nameOf(key: String): String = DocumentKind.stripSuffix(fileOf(key))

        /** Whether [key] is in a hidden folder: the trash. */
        fun hidden(key: String): Boolean = "/." in key.substringAfterLast('|')
    }
}
