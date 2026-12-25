package com.xnotes.core.model

import java.io.File

/**
 * The immutable source of an [ImageItem]: the encoded image [file] on disk plus its native pixel
 * size. The renderer decodes from the file on demand at the resolution each draw needs, so a large
 * photo never sits decoded in memory and the encoded bytes never all sit in the heap either (a note
 * with many big images stays flat). Shared freely between copies because the file is read-only; the
 * file lives in a temp dir owned by the platform layer (purged on launch).
 */
class ImageData(
    val file: File,
    val width: Int,
    val height: Int,
) {
    /** Efnotes: the sticky note this is a picture of, or null for any other picture. Read once, from the file's first bytes. */
    val note: com.xnotes.core.note.NoteLook? by lazy { com.xnotes.core.note.NotePng.read(file) }
}
