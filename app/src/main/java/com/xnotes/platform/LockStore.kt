package com.xnotes.platform

import com.xnotes.core.util.DocKeys
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import org.json.JSONArray
import org.json.JSONObject

/**
 * Efnotes: the one passcode that guards notebooks and which ones it guards, by document identity like
 * [DocMetaStore]. It stands at the app's own door only: the files stay as they are. The passcode itself is
 * never kept, only what it hashes to, and after [TRIES] wrong ones in a row nothing is taken for [WAIT_MS].
 *
 * The locks outlive the folder being let go, or choosing it again would open them all.
 */
class LockStore(private val store: JsonStore, private val now: () -> Long = System::currentTimeMillis) {

    /** What [check] says of a passcode. */
    sealed interface Answer {
        data object Right : Answer
        data object Wrong : Answer

        /** Too many wrong ones: none is looked at for [ms] more. */
        data class Wait(val ms: Long) : Answer
    }

    private class Code(val salt: ByteArray, val hash: ByteArray, val rounds: Int)

    private var code: Code? = null
    private var finger = true
    private var wrong = 0
    private var until = 0L
    private var locked: Set<String> = emptySet()
    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "note-locks").apply { isDaemon = true } }

    init {
        val o = store.read()
        o.optJSONObject("code")?.let { c ->
            code = runCatching {
                Code(Base64.getDecoder().decode(c.getString("salt")), Base64.getDecoder().decode(c.getString("hash")), c.getInt("rounds"))
            }.getOrNull()
        }
        finger = o.optBoolean("fingerprint", true)
        wrong = o.optInt("wrong", 0)
        until = o.optLong("until", 0L)
        // Without a passcode nothing could ever open them again.
        if (code != null) o.optJSONArray("notes")?.let { a -> locked = (0 until a.length()).mapTo(LinkedHashSet()) { a.getString(it) } }
    }

    val hasCode: Boolean @Synchronized get() = code != null

    /** Whether a fingerprint may stand in for the passcode. */
    var fingerprint: Boolean
        @Synchronized get() = finger
        @Synchronized set(on) { if (finger != on) { finger = on; save() } }

    /** The notebooks under the passcode, in the order they came under it. */
    val keys: Set<String> @Synchronized get() = locked

    /** Takes [digits] for the passcode from now on; what it guards stays as it is. Slow, call off the main thread. */
    fun setCode(digits: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val made = Code(salt, hash(digits, salt, ROUNDS), ROUNDS)
        synchronized(this) {
            code = made
            wrong = 0
            until = 0L
            save()
        }
    }

    /** How long no passcode is looked at yet, in ms; 0 when one is. */
    @Synchronized
    fun waiting(): Long {
        val left = until - now()
        // A clock set back does not make the wait any longer.
        if (left > WAIT_MS) until = now() + WAIT_MS
        return left.coerceIn(0L, WAIT_MS)
    }

    /** Whether [digits] is the passcode. Slow, call off the main thread. */
    fun check(digits: String): Answer {
        waiting().let { if (it > 0) return Answer.Wait(it) }
        val c = synchronized(this) { code } ?: return Answer.Right
        val right = MessageDigest.isEqual(hash(digits, c.salt, c.rounds), c.hash)
        return synchronized(this) {
            if (right) {
                if (wrong > 0) { wrong = 0; save() }
                return@synchronized Answer.Right
            }
            wrong++
            if (wrong >= TRIES) { wrong = 0; until = now() + WAIT_MS }
            save()
            if (until > now()) Answer.Wait(WAIT_MS) else Answer.Wrong
        }
    }

    /** Puts [key] under the passcode, or takes it out from under it. */
    @Synchronized
    fun lock(key: String, on: Boolean) = take(if (on) locked + key else locked - key)

    /** Carries the locks across a rename or move, a folder's descendants included. */
    @Synchronized
    fun rekeyTree(from: String, to: String) = take(locked.mapTo(LinkedHashSet()) { DocKeys.moved(it, from, to) ?: it })

    /** A copy of something locked, made at [to], is locked as it is. */
    @Synchronized
    fun copied(from: String, to: String) = take(locked + locked.mapNotNull { DocKeys.moved(it, from, to) })

    /** What was at [key], and anything beneath it, is gone. */
    @Synchronized
    fun forget(key: String) = take(locked.filterNotTo(LinkedHashSet()) { DocKeys.within(it, key) })

    private fun take(next: Set<String>) {
        if (next == locked) return
        locked = next
        save()
    }

    /** Called with the lock held; the file is written on a thread of its own, in the order of the changes. */
    private fun save() {
        val o = JSONObject().put("fingerprint", finger).put("wrong", wrong).put("until", until).put("notes", JSONArray(locked.toList()))
        code?.let { c ->
            val b = Base64.getEncoder()
            o.put("code", JSONObject().put("salt", b.encodeToString(c.salt)).put("hash", b.encodeToString(c.hash)).put("rounds", c.rounds))
        }
        writer.execute { store.write(o) }
    }

    /** Waits for what is being written, for a test to read the file. */
    internal fun settle() {
        writer.submit {}.get(10, TimeUnit.SECONDS)
    }

    companion object {
        /** How many digits a passcode has. */
        const val DIGITS = 4
        const val TRIES = 5
        const val WAIT_MS = 30_000L
        private const val ROUNDS = 30_000

        private fun hash(digits: String, salt: ByteArray, rounds: Int): ByteArray =
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(digits.toCharArray(), salt, rounds, 256)).encoded
    }
}
