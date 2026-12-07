package com.odyssey.fitnessapp.data.local

import kotlinx.coroutines.sync.Mutex
import kotlinx.io.buffered
import kotlinx.io.files.FileSystem
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray

/**
 * Progress photos on this device, in the app's private storage: `<id>.jpg` (the picture as
 * uploaded) and `<id>.thumb.jpg` (for grids). Blocking: call from the IO dispatcher.
 *
 * [lock] is held while a photo's files and its database row are created together, and while
 * orphaned files are removed, so cleanup never deletes the files of a photo being added.
 */
class PhotoFiles(directory: String, private val fs: FileSystem = SystemFileSystem) {
    private val root = Path(directory)
    val lock = Mutex()

    fun readOriginal(id: String): ByteArray? = read(original(id))

    fun readThumbnail(id: String): ByteArray? = read(thumbnail(id))

    fun hasOriginal(id: String): Boolean = fs.exists(original(id))

    fun writeOriginal(id: String, bytes: ByteArray) = write(original(id), bytes)

    fun writeThumbnail(id: String, bytes: ByteArray) = write(thumbnail(id), bytes)

    fun delete(id: String) {
        fs.delete(original(id), mustExist = false)
        fs.delete(thumbnail(id), mustExist = false)
    }

    /** Deletes the files of every photo not in [ids] (deleted, or never saved because of a crash). */
    fun retainOnly(ids: Set<String>) {
        if (!fs.exists(root)) return
        fs.list(root)
            .filter { it.name.substringBefore('.') !in ids }
            .forEach { fs.delete(it, mustExist = false) }
    }

    fun deleteAll() = retainOnly(emptySet())

    private fun original(id: String) = Path(root, "$id.jpg")

    private fun thumbnail(id: String) = Path(root, "$id.thumb.jpg")

    private fun read(path: Path): ByteArray? =
        if (fs.exists(path)) fs.source(path).buffered().use { it.readByteArray() } else null

    /** Written to a temporary file first: a crash never leaves a truncated picture behind. */
    private fun write(path: Path, bytes: ByteArray) {
        fs.createDirectories(root)
        val temp = Path(root, path.name + ".part")
        fs.sink(temp).buffered().use { it.write(bytes) }
        fs.atomicMove(temp, path)
    }
}
