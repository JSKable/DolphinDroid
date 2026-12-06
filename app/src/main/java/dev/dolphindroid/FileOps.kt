package dev.dolphindroid

import java.io.File
import java.text.DecimalFormat
import java.util.Locale

object FileOps {
    private val df = DecimalFormat("#,##0")

    val TEXT_EXTENSIONS = setOf(
        "txt", "md", "log", "csv", "tsv", "json", "xml", "yml", "yaml",
        "ini", "conf", "cfg", "properties", "sh", "bat",
        "py", "js", "ts", "kt", "java", "c", "cpp", "h", "hpp",
        "html", "css", "sql", "gitignore"
    )
    val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp")

    private fun ext(f: File) = f.extension.lowercase(Locale.ROOT)

    fun isText(f: File) = ext(f) in TEXT_EXTENSIONS
    fun isImage(f: File) = ext(f) in IMAGE_EXTENSIONS
    fun isZip(f: File) = ext(f) == "zip"

    fun humanSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var value = bytes.toDouble() / 1024
        var i = 0
        while (value >= 1024 && i < units.lastIndex) {
            value /= 1024
            i++
        }
        return "${df.format(value)} ${units[i]}"
    }

    /** Copy a file or folder tree; returns every file/dir that was created. */
    fun copy(src: File, dstDir: File): List<File> {
        val created = mutableListOf<File>()
        fun rec(s: File, d: File) {
            if (s.isDirectory) {
                if (!d.exists()) {
                    d.mkdirs()
                    created.add(d)
                }
                s.listFiles()?.forEach { rec(it, File(d, it.name)) }
            } else {
                s.inputStream().use { input ->
                    d.outputStream().use { output -> input.copyTo(output) }
                }
                created.add(d)
            }
        }
        rec(src, File(dstDir, src.name))
        return created
    }

    fun move(src: File, dstDir: File): Boolean {
        val dst = File(dstDir, src.name)
        return try {
            src.renameTo(dst) || run {
                copy(src, dstDir)
                delete(src)
                true
            }
        } catch (e: Exception) {
            false
        }
    }

    fun delete(file: File) {
        if (file.isDirectory) file.listFiles()?.forEach { delete(it) }
        file.delete()
    }

    /** Staging area for undoable deletes (app cache). */
    fun trashDir(context: android.content.Context): File =
        File(context.cacheDir, "dolphindroid-trash").apply { mkdirs() }

    /** Move a file into the trash with a collision-safe name; returns trash path. */
    fun toTrash(file: File, trash: File): File {
        var dest = File(trash, file.name)
        var i = 1
        while (dest.exists()) {
            dest = File(trash, "${file.name}($i)")
            i++
        }
        return if (file.renameTo(dest)) dest
        else {
            copy(file, trash)
            delete(file)
            File(trash, file.name)
        }
    }

    // ---------- ZIP ----------

    /** Compress entries (files and/or folder trees) into one zip archive. */
    fun zipFiles(entries: List<File>, zipFile: File) {
        java.util.zip.ZipOutputStream(zipFile.outputStream().buffered()).use { zos ->
            entries.forEach { appendToZip(zos, it, "") }
        }
    }

    private fun appendToZip(zos: java.util.zip.ZipOutputStream, src: File, base: String) {
        val entryName = if (base.isEmpty()) src.name else "$base/${src.name}"
        if (src.isDirectory) {
            zos.putNextEntry(java.util.zip.ZipEntry("$entryName/"))
            zos.closeEntry()
            src.listFiles()?.forEach { appendToZip(zos, it, entryName) }
        } else {
            zos.putNextEntry(java.util.zip.ZipEntry(entryName))
            src.inputStream().use { it.copyTo(zos) }
            zos.closeEntry()
        }
    }

    /** List zip contents: (relative path, uncompressed size). */
    fun listZip(zipFile: File): List<Pair<String, Long>> {
        val result = mutableListOf<Pair<String, Long>>()
        java.util.zip.ZipFile(zipFile).use { zip ->
            zip.entries().asSequence()
                .filter { !it.isDirectory }
                .forEach { result.add(it.name to it.size) }
        }
        return result
    }

    /** Extract a zip into targetDir; returns number of extracted files. Zip-slip safe. */
    fun unzip(zipFile: File, targetDir: File): Int {
        var count = 0
        java.util.zip.ZipFile(zipFile).use { zip ->
            val targetRoot = targetDir.canonicalPath + File.separator
            zip.entries().asSequence().forEach { e ->
                val out = File(targetDir, e.name)
                if (!out.canonicalPath.startsWith(targetRoot)) return@forEach
                if (e.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    zip.getInputStream(e).use { input ->
                        out.outputStream().use { output -> input.copyTo(output) }
                    }
                    count++
                }
            }
        }
        return count
    }
}
