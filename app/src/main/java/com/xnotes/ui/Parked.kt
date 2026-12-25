package com.xnotes.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.xnotes.core.history.History
import com.xnotes.core.infinite.InfiniteDocument
import com.xnotes.core.model.AudioData
import com.xnotes.core.model.AudioItem
import com.xnotes.core.model.Document
import com.xnotes.core.tabs.Footprint

/**
 * What a tab keeps while it is off screen: its document and its undo, with every cache let go, so
 * showing it again is instant and undo still reaches back. A pane makes one with [Editor.park] and
 * takes it back with [Editor.unpark]; it belongs to no pane in between.
 */
sealed class Parked(
    internal val recorder: ParkedRecorder,
) {
    abstract val path: String?

    /** The file name, with its extension. */
    abstract val name: String?

    /** Whether it holds edits its file does not have yet. */
    abstract val dirty: Boolean

    /** Whether it autosaved to its file while on screen, so closing it never needs to ask. */
    abstract val autosaved: Boolean

    /** Efnotes: whether its last save could not be written: it stays set aside, whatever closes its tab, until one is. */
    internal var failed by mutableStateOf(false)

    /** Efnotes: the save that was going out as it was set aside; what it holds is only [dirty] again if that one fails. */
    internal var write: kotlinx.coroutines.Job? = null

    /** Efnotes: whether its file may still lack something of it that a save under way, or one tried again, is to put there. */
    internal val owed: Boolean get() = autosaved && path != null && (dirty || write?.isActive == true)

    /** Whether closing or unloading it would lose edits, so the user is asked first. */
    val needsSaving: Boolean get() = dirty && (failed || (!autosaved && this is ParkedNote))

    /** A rough count of the heap it holds, for the tab memory budget. */
    abstract val bytes: Long

    /** Whether its tab's session already holds it, so a pause need not write it again: nothing changes it while parked. */
    internal var inSession = false

    /** Whether it is [document] that waits here. */
    internal abstract fun holds(document: Any): Boolean

    /** Its file was deleted: nothing of it is left to save. */
    internal abstract fun forget()

    /** Its file is at [new] now, called [name] when that changed. */
    internal abstract fun moved(new: String, name: String?)

    /** Whether a recording still goes on in it. */
    val recording: Boolean get() = AudioRecording.session?.owner === recorder
}

/** A paged note set aside, with the view it was left at. */
class ParkedNote internal constructor(
    val document: Document,
    internal val undo: History.Stacks,
    internal val zoom: Double,
    internal val scrollX: Double,
    internal val scrollY: Double,
    internal val zoomLocked: Boolean,
    internal val overrides: com.xnotes.canvas.NoteViewOverrides,
    internal val readOnly: Boolean,
    internal val searchQuery: String,
    override val autosaved: Boolean,
    recorder: ParkedRecorder,
) : Parked(recorder) {
    override val path: String? get() = document.path
    override val name: String? get() = document.displayName
    override val dirty: Boolean get() = document.dirty
    override val bytes: Long = Footprint.of(document, undo.size)
    override fun holds(document: Any) = document === this.document
    override fun forget() { document.dirty = false; document.path = null }
    override fun moved(new: String, name: String?) { document.path = new; name?.let { document.displayName = it } }
}

/** An infinite canvas set aside; it carries its own last view. */
class ParkedCanvas internal constructor(
    val document: InfiniteDocument,
    internal val undo: History.Stacks,
    internal val zoomLocked: Boolean,
    override val autosaved: Boolean,
    recorder: ParkedRecorder,
) : Parked(recorder) {
    override val path: String? get() = document.path
    override val name: String? get() = document.displayName
    override val dirty: Boolean get() = document.dirty
    override val bytes: Long = Footprint.of(document.items, undo.size)
    override fun holds(document: Any) = document === this.document
    override fun forget() { document.dirty = false; document.path = null }
    override fun moved(new: String, name: String?) { document.path = new; name?.let { document.displayName = it } }
}

/**
 * Stands in for the pane while a recording goes on in a tab off screen. A recording that ends there
 * waits to be placed until the tab is back, where the pane places it as Stop would have.
 */
internal class ParkedRecorder(
    override val recordingDir: java.io.File,
    override val recordingTitle: String,
    override val recordingKey: String,
    private val say: (String, Pair<String, () -> Unit>?) -> Unit,
) : RecordOwner {
    class Finished(val audio: AudioData, val name: String, val rid: Int)

    val finished = ArrayList<Finished>()

    override fun freshRecordingId(): Int = 0

    override fun placeRecording(audio: AudioData, name: String, rid: Int): AudioItem? {
        finished += Finished(audio, name, rid)
        return null
    }

    override fun recordingMoved(item: AudioItem, audio: AudioData) = Unit

    override fun recordingMessage(text: String, action: Pair<String, () -> Unit>?) = say(text, action)
}
