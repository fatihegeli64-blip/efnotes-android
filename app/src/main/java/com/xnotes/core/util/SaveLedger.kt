package com.xnotes.core.util

import java.lang.ref.WeakReference

/**
 * Efnotes: tells when a session written on pause no longer holds anything its file lacks.
 *
 * A pause within the autosave's idle time writes the session before the file, marked as holding
 * unsaved edits. The file takes the same edits a moment later, and every edit after the app comes
 * back, while the session stays as it was. Were the app to die then, the next launch would show the
 * session, and save it over the newer file. So the first save that lands with everything the session
 * holds settles it.
 *
 * Snapshots are numbered in the order they are taken, on the main thread. A save that was already on
 * its way when the session was written may lack its last edits, and settles nothing.
 */
class SaveLedger {
    private var taken = 0L
    private var owedSince = 0L
    private var owner: WeakReference<Any>? = null

    /** A snapshot was taken for a save; the number to hand [landed] with it. */
    fun snapshot(): Long = ++taken

    /** The session now holds [doc], with edits its file lacks when [dirty]. */
    fun sessionWritten(doc: Any, dirty: Boolean) {
        owedSince = ++taken
        owner = if (dirty) WeakReference(doc) else null
    }

    /** The session holds nothing any more. */
    fun sessionCleared() { owner = null }

    /** The save of [doc] numbered [snapshot] is in its file. True, once, when that settles the session. */
    fun landed(doc: Any, snapshot: Long): Boolean {
        if (owner?.get() !== doc || snapshot < owedSince) return false
        owner = null
        return true
    }
}
