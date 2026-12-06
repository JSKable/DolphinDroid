package dev.dolphindroid

import java.io.File

/**
 * Reversible file operations. Each op knows how to undo itself.
 */
sealed interface UndoOp {
    val description: String

    fun undo()

    /** Deleted files: pairs of (original path, trash path). Undo = move back. */
    data class DeleteOp(
        val entries: List<Pair<File, File>>,
        override val description: String
    ) : UndoOp {
        override fun undo() {
            entries.forEach { (orig, trashed) ->
                if (!orig.exists() && trashed.exists()) {
                    orig.parentFile?.mkdirs()
                    trashed.renameTo(orig)
                }
            }
        }
    }

    /** Files moved from fromDir. Undo = move back. */
    data class MoveOp(
        val entries: List<File>,
        val fromDir: File,
        override val description: String
    ) : UndoOp {
        override fun undo() {
            entries.forEach { FileOps.move(it, fromDir) }
        }
    }

    /** Renamed file. Undo = rename back. */
    data class RenameOp(
        val from: File,
        val to: File,
        override val description: String
    ) : UndoOp {
        override fun undo() {
            to.renameTo(from)
        }
    }

    /** Files created by a copy. Undo = remove them. */
    data class CopyOp(
        val created: List<File>,
        override val description: String
    ) : UndoOp {
        override fun undo() {
            // deepest paths first so we don't delete a parent before its children
            created.sortedByDescending { it.absolutePath.length }.forEach { FileOps.delete(it) }
        }
    }
}
