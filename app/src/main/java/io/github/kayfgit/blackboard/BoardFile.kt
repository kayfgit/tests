package io.github.kayfgit.blackboard

import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException

/**
 * The board, kept in the app's private storage (no permissions; never backed up or shared).
 * Writes are atomic: a crash or a full disk mid-save leaves the previous save intact.
 */
class BoardFile(private val file: File) {
    private val atomic = AtomicFile(file)

    /** The saved board, or null if nothing was saved yet. Throws [UnreadableBoardException]. */
    fun load(): Board.Snapshot? {
        val bytes = try {
            atomic.readFully()
        } catch (_: FileNotFoundException) {
            return null
        }
        return BoardStore.decode(bytes)
    }

    fun save(snapshot: Board.Snapshot) {
        val bytes = BoardStore.encode(snapshot)
        val out = atomic.startWrite()
        try {
            out.write(bytes)
            atomic.finishWrite(out)
        } catch (e: java.io.IOException) {
            atomic.failWrite(out)
            throw e
        }
    }

    /**
     * Moves a save that can't be read out of the way (next to it, with the time in its name), so
     * the next save doesn't overwrite it and nothing is thrown away.
     */
    fun setAside(): File {
        val kept = File(file.parentFile, "${file.nameWithoutExtension}-unreadable-${System.currentTimeMillis()}.bin")
        file.renameTo(kept)
        return kept
    }
}
