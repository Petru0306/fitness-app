package com.odyssey.fitnessapp.e2e

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.odyssey.fitnessapp.data.auth.AuthRepository
import com.odyssey.fitnessapp.data.auth.TokenStore
import com.odyssey.fitnessapp.data.local.ImageProcessor
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.remote.FitnessApi
import com.odyssey.fitnessapp.data.repository.MeasurementRepository
import com.odyssey.fitnessapp.data.repository.PhotoRepository
import com.odyssey.fitnessapp.data.repository.ProfileRepository
import com.odyssey.fitnessapp.data.sync.SyncEngine
import com.odyssey.fitnessapp.data.tempPhotoDirectory
import com.odyssey.fitnessapp.db.FitnessDatabase
import com.odyssey.fitnessapp.domain.MeasurementDisplay
import com.odyssey.fitnessapp.domain.MeasurementUnit
import com.odyssey.fitnessapp.domain.Pose
import com.odyssey.fitnessapp.domain.WeightUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

/**
 * Measurements and progress photos across two "phones" against a real backend: the picture is
 * uploaded by one and downloaded by the other. Runs only when FITNESS_E2E_URL is set; creates an
 * account `e2e-...@example.invalid`.
 */
class ProgressSyncEndToEndTest {

    private val baseUrl: String? = System.getenv("FITNESS_E2E_URL")

    /** The platform encoder isn't available on the JVM: pictures pass through unchanged. */
    private object PassThrough : ImageProcessor {
        override suspend fun prepare(bytes: ByteArray) = bytes
        override suspend fun thumbnail(bytes: ByteArray) = bytes
    }

    private class Phone(baseUrl: String) {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = FitnessDatabase.Schema)
        val database = LocalDatabase(driver, Dispatchers.IO, tempPhotoDirectory())
        val auth = AuthRepository(MemoryTokenStore(), database)
        val api = FitnessApi(baseUrl, tokenProvider = { auth.currentToken() }).also { auth.api = it }
        val sync = SyncEngine(database, api)
        val measurements = MeasurementRepository(database)
        val photos = PhotoRepository(database, database.photos, PassThrough, api)
        val profile = ProfileRepository(database, api)
    }

    private class MemoryTokenStore : TokenStore {
        private var token: String? = null
        override suspend fun read() = token
        override suspend fun write(token: String) {
            this.token = token
        }
        override suspend fun clear() {
            token = null
        }
    }

    @Test
    fun measurementsAndAPhotoTakenOnOnePhoneShowUpOnAnother() {
        val url = baseUrl ?: return println("FITNESS_E2E_URL not set: skipping end-to-end test")
        runBlocking {
            val email = "e2e-${Uuid.random().toString().take(8)}@example.invalid"
            val password = "e2e-password-1"
            val phoneA = Phone(url)
            val phoneB = Phone(url)
            try {
                phoneA.auth.register(email, password)
                phoneA.profile.setWeightUnit(WeightUnit.LBS)
                phoneA.sync.sync()
                val day = LocalDate(2026, 12, 1)
                val waist = phoneA.measurements.observeTypes().first().single { it.name == "waist" }
                val wrist = phoneA.measurements.saveType(null, "Încheietura", MeasurementUnit.LENGTH)
                // Typed in inches, as an lbs user would.
                phoneA.measurements.saveDay(day, mapOf(waist.id to MeasurementDisplay.INCH.toE4(33_27), wrist to MeasurementDisplay.INCH.toE4(6_90)))

                // A real JPEG (1x1 px) so the server's content check is exercised.
                val jpeg = TINY_JPEG
                val photoId = phoneA.photos.add(jpeg, day, Pose.FRONT)
                val report = phoneA.sync.sync()
                assertTrue(report.rejected.isEmpty(), "rejected: ${report.rejected}")
                assertEquals(0, phoneA.sync.pendingChanges())

                phoneB.auth.login(email, password)
                phoneB.sync.sync()

                val values = phoneB.measurements.observeDaily().first()
                assertEquals("33.27 in", MeasurementDisplay.INCH.format(values.getValue(waist.id).single().valueE4))
                assertEquals("6.9 in", MeasurementDisplay.INCH.format(values.getValue(wrist).single().valueE4))
                val photo = phoneB.photos.observePhotos().first().single()
                assertEquals(Pose.FRONT, photo.pose)
                assertContentEquals(jpeg, phoneB.photos.original(photoId))

                // Deleting on B removes the picture everywhere, including A's local file.
                phoneB.photos.delete(photoId)
                phoneB.measurements.deleteType(wrist)
                phoneB.sync.sync()
                phoneA.sync.sync()
                assertTrue(phoneA.photos.observePhotos().first().isEmpty())
                assertNull(phoneA.database.photos.readOriginal(photoId))
                assertNull(phoneA.measurements.observeDaily().first()[wrist])
                assertEquals(1, phoneA.measurements.observeDaily().first().getValue(waist.id).size)
            } finally {
                phoneA.driver.close()
                phoneB.driver.close()
            }
        }
    }

    private companion object {
        val TINY_JPEG: ByteArray = java.util.Base64.getDecoder().decode(
            "/9j/4AAQSkZJRgABAQEASABIAAD/2wBDAP//////////////////////////////////////////////////////////////////////////////////////" +
                "wgALCAABAAEBAREA/8QAFBABAAAAAAAAAAAAAAAAAAAAAP/aAAgBAQABPxA="
        )
    }
}
