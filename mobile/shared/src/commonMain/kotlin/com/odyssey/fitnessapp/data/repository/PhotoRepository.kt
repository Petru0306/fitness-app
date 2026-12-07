package com.odyssey.fitnessapp.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.odyssey.fitnessapp.core.newId
import com.odyssey.fitnessapp.core.nowMicros
import com.odyssey.fitnessapp.data.local.ImageProcessor
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.local.PhotoFiles
import com.odyssey.fitnessapp.data.remote.FitnessApi
import com.odyssey.fitnessapp.data.sync.EntityType
import com.odyssey.fitnessapp.data.sync.Operation
import com.odyssey.fitnessapp.db.Progress_photo
import com.odyssey.fitnessapp.domain.Pose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlin.time.Clock

data class ProgressPhotoItem(
    val id: String,
    val takenOn: LocalDate,
    val pose: Pose,
    /** Taken on this device and not uploaded yet. */
    val uploadPending: Boolean,
)

/**
 * Progress photos. The picture lives in [PhotoFiles] on the device that took it, and on the
 * server once uploaded (by the sync engine); other devices download it when it is first shown.
 */
class PhotoRepository(
    private val database: LocalDatabase,
    private val files: PhotoFiles,
    private val images: ImageProcessor,
    private val api: FitnessApi,
    private val clock: Clock = Clock.System,
) {
    private val db get() = database.db

    /** Newest first. */
    fun observePhotos(): Flow<List<ProgressPhotoItem>> =
        db.progressQueries.selectPhotos().asFlow().mapToList(database.io).map { rows -> rows.map { it.toItem() } }

    /** Stores a new photo (from the camera or gallery), offline. Returns its id. */
    suspend fun add(picture: ByteArray, takenOn: LocalDate, pose: Pose): String {
        val prepared = images.prepare(picture)
        val thumbnail = images.thumbnail(prepared)
        val id = newId()
        files.lock.withLock {
            withContext(database.io) {
                files.writeOriginal(id, prepared)
                files.writeThumbnail(id, thumbnail)
                val stamp = clock.nowMicros()
                db.transaction {
                    db.progressQueries.upsertPhoto(Progress_photo(id, takenOn.toString(), pose.wire, false, true, stamp))
                    db.outboxQueries.enqueue(EntityType.PHOTO.wire, id, Operation.UPSERT, null, stamp)
                }
            }
        }
        return id
    }

    suspend fun update(id: String, takenOn: LocalDate, pose: Pose) = withContext(database.io) {
        db.transaction {
            val photo = db.progressQueries.selectPhotoById(id).executeAsOneOrNull() ?: return@transaction
            val stamp = clock.nextStamp(photo.modified_at)
            db.progressQueries.upsertPhoto(photo.copy(taken_on = takenOn.toString(), pose = pose.wire, modified_at = stamp))
            db.outboxQueries.enqueue(EntityType.PHOTO.wire, id, Operation.UPSERT, null, stamp)
        }
    }

    suspend fun delete(id: String) = withContext(database.io) {
        val now = clock.nowMicros()
        db.transaction {
            db.progressQueries.deletePhotoById(id)
            db.outboxQueries.enqueue(EntityType.PHOTO.wire, id, Operation.DELETE, now, now)
        }
        files.delete(id)
    }

    suspend fun photo(id: String): ProgressPhotoItem? = withContext(database.io) {
        db.progressQueries.selectPhotoById(id).executeAsOneOrNull()?.toItem()
    }

    /**
     * The full picture: from this device, else downloaded once and kept. Null when the server
     * doesn't have it yet (the device that took it hasn't uploaded it).
     * Throws [com.odyssey.fitnessapp.data.remote.ApiException] when the download fails.
     */
    suspend fun original(id: String): ByteArray? {
        withContext(database.io) { files.readOriginal(id) }?.let { return it }
        val photo = withContext(database.io) { db.progressQueries.selectPhotoById(id).executeAsOneOrNull() }
        if (photo == null || !photo.has_content) return null
        val bytes = api.downloadPhoto(id)
        files.lock.withLock {
            withContext(database.io) {
                // Deleted while downloading: don't leave its files behind.
                if (db.progressQueries.selectPhotoById(id).executeAsOneOrNull() != null) files.writeOriginal(id, bytes)
            }
        }
        return bytes
    }

    /** The grid picture, made from the original the first time (which may download it). */
    suspend fun thumbnail(id: String): ByteArray? {
        withContext(database.io) { files.readThumbnail(id) }?.let { return it }
        val original = original(id) ?: return null
        val thumbnail = images.thumbnail(original)
        files.lock.withLock {
            withContext(database.io) {
                if (db.progressQueries.selectPhotoById(id).executeAsOneOrNull() != null) files.writeThumbnail(id, thumbnail)
            }
        }
        return thumbnail
    }

    private fun Progress_photo.toItem() = ProgressPhotoItem(id, LocalDate.parse(taken_on), Pose.fromWire(pose), upload_pending)
}
