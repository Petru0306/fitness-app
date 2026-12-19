package com.odyssey.fitnessapp.data.sync

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.odyssey.fitnessapp.core.toEpochMicros
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.tempPhotoDirectory
import com.odyssey.fitnessapp.data.remote.ApiJson
import com.odyssey.fitnessapp.data.remote.ApiException
import com.odyssey.fitnessapp.data.remote.ExerciseContentDto
import com.odyssey.fitnessapp.data.remote.ExerciseMedia
import com.odyssey.fitnessapp.data.remote.SyncExerciseDto
import com.odyssey.fitnessapp.data.remote.FitnessApi
import com.odyssey.fitnessapp.data.remote.MuscleGroupDto
import com.odyssey.fitnessapp.data.remote.NutritionGoalDto
import com.odyssey.fitnessapp.data.remote.SyncBodyWeightDto
import com.odyssey.fitnessapp.data.remote.SyncDeletionDto
import com.odyssey.fitnessapp.data.remote.SyncFoodDto
import com.odyssey.fitnessapp.data.remote.SyncFoodEntryDto
import com.odyssey.fitnessapp.data.remote.SyncItemResultDto
import com.odyssey.fitnessapp.data.remote.SyncPullResponseDto
import com.odyssey.fitnessapp.data.remote.SyncPushRequestDto
import com.odyssey.fitnessapp.data.remote.SyncPushResponseDto
import com.odyssey.fitnessapp.data.remote.SyncSessionDto
import com.odyssey.fitnessapp.data.remote.SyncSetDto
import com.odyssey.fitnessapp.data.remote.SyncSplitDto
import com.odyssey.fitnessapp.data.remote.SyncTrainingProfileDto
import com.odyssey.fitnessapp.data.repository.RoutineRepository
import com.odyssey.fitnessapp.data.repository.SplitRepository
import com.odyssey.fitnessapp.data.repository.TrainingProfileRepository
import com.odyssey.fitnessapp.domain.TrainingFocus
import com.odyssey.fitnessapp.data.remote.UserDto
import com.odyssey.fitnessapp.data.local.ImageProcessor
import com.odyssey.fitnessapp.data.remote.SyncMeasurementDto
import com.odyssey.fitnessapp.data.remote.SyncMeasurementTypeDto
import com.odyssey.fitnessapp.data.remote.SyncPhotoDto
import com.odyssey.fitnessapp.data.repository.ExerciseRepository
import com.odyssey.fitnessapp.data.repository.MeasurementRepository
import com.odyssey.fitnessapp.data.repository.PhotoRepository
import com.odyssey.fitnessapp.domain.Pose
import kotlinx.datetime.LocalDate
import kotlin.test.assertContentEquals
import kotlin.test.assertTrue
import com.odyssey.fitnessapp.db.FitnessDatabase
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Instant

class SyncEngineTest {

    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = FitnessDatabase.Schema)
    private val user = UserDto("u-1", "a@b.c", "kg")
    private val chest = MuscleGroupDto("mg-chest", "chest")
    private val t0 = Instant.parse("2026-12-01T10:00:00Z")

    /** What the fake server answers; tests replace these. */
    private var onPush: (SyncPushRequestDto) -> SyncPushResponseDto = { request -> appliedAll(request) }
    private var nextPull = pullResponse()
    private val pushes = mutableListOf<SyncPushRequestDto>()
    private val pullSinces = mutableListOf<String?>()
    private val uploads = mutableListOf<Pair<String, ByteArray>>()
    private var uploadStatus = HttpStatusCode.NoContent

    @AfterTest
    fun close() = driver.close()

    private fun TestScope.fixture(): Triple<LocalDatabase, SyncEngine, ExerciseRepository> {
        val database = LocalDatabase(driver, UnconfinedTestDispatcher(testScheduler), tempPhotoDirectory())
        val engine = MockEngine { request -> route(request) }
        val api = FitnessApi("http://test", tokenProvider = { "token" }, engine = engine)
        val clock = object : Clock {
            override fun now() = t0.plusSeconds(60)
        }
        return Triple(database, SyncEngine(database, api), ExerciseRepository(database, ExerciseMedia("https://api.test"), clock))
    }

    private fun MockRequestHandleScope.route(request: HttpRequestData): HttpResponseData = when (request.url.encodedPath) {
        "/api/sync/push" -> {
            val body = ApiJson.decodeFromString<SyncPushRequestDto>(request.bodyText())
            pushes += body
            json(ApiJson.encodeToString(onPush(body)))
        }
        "/api/sync/pull" -> {
            pullSinces += request.url.parameters["since"]
            json(ApiJson.encodeToString(nextPull))
        }
        else -> if (request.url.encodedPath.startsWith("/api/photos/")) {
            uploads += request.url.encodedPath.split('/')[3] to (request.body as OutgoingContent.ByteArrayContent).bytes()
            if (uploadStatus.value < 300) respond("", uploadStatus) else respondError(uploadStatus)
        } else {
            respondError(HttpStatusCode.NotFound)
        }
    }

    // ------------------------------------------------------------------ progress (Stage 3)

    /** Pictures pass through unchanged: the platform encoder isn't available in host tests. */
    private val identityImages = object : ImageProcessor {
        override suspend fun prepare(bytes: ByteArray) = bytes
        override suspend fun thumbnail(bytes: ByteArray) = bytes.copyOf(4)
    }

    private fun photos(database: LocalDatabase, api: FitnessApi? = null) = PhotoRepository(
        database, database.photos, identityImages,
        api ?: FitnessApi("http://test", tokenProvider = { "token" }, engine = MockEngine { respondError(HttpStatusCode.NotFound) }),
    )

    @Test
    fun aPhotosMetadataIsPushedFirstThenItsPictureUploadedOnce() = runTest {
        val (database, engine) = fixture()
        val picture = byteArrayOf(-1, -40, -1, 1, 2, 3)
        val id = photos(database).add(picture, LocalDate(2026, 12, 1), Pose.SIDE)
        assertEquals(2, engine.pendingChanges()) // the metadata and the picture

        engine.sync()

        assertEquals(SyncPhotoDto(id, "2026-12-01", "side", pushes.single().photos.single().modifiedAt), pushes.single().photos.single())
        assertEquals(id, uploads.single().first)
        assertContentEquals(picture, uploads.single().second)
        assertEquals(0, engine.pendingChanges())
        assertTrue(database.db.progressQueries.selectPhotoById(id).executeAsOne().has_content)

        engine.sync()
        assertEquals(1, uploads.size)
    }

    @Test
    fun aRefusedUploadStopsBeingRetriedButAServerErrorIsRetried() = runTest {
        val (database, engine) = fixture()
        val repo = photos(database)
        val first = repo.add(byteArrayOf(-1, -40, -1, 1), LocalDate(2026, 12, 1), Pose.FRONT)

        uploadStatus = HttpStatusCode.ServiceUnavailable
        assertFailsWith<ApiException.Server> { engine.sync() }
        assertEquals(1, engine.pendingChanges())

        uploadStatus = HttpStatusCode.NotFound // the metadata never made it (rejected)
        val report = engine.sync()
        assertEquals(listOf(EntityType.PHOTO to first), report.rejected.map { it.entityType to it.id })
        assertEquals(0, engine.pendingChanges())
        engine.sync()
        assertEquals(2, uploads.size)
    }

    @Test
    fun aPulledPhotoKeepsItsPendingUploadAndADeletedOneLosesItsFiles() = runTest {
        val (database, engine) = fixture()
        val repo = photos(database)
        val id = repo.add(byteArrayOf(-1, -40, -1, 9), LocalDate(2026, 12, 1), Pose.BACK)
        // Pushed, but the upload hasn't happened yet when the metadata comes back in a pull.
        database.db.outboxQueries.remove(EntityType.PHOTO.wire, id)
        uploadStatus = HttpStatusCode.ServiceUnavailable
        nextPull = pullResponse().copy(photos = listOf(SyncPhotoDto(id, "2026-12-01", "back", t0.plusSeconds(60), false)))
        assertFailsWith<ApiException.Server> { engine.sync() }
        assertTrue(database.db.progressQueries.selectPhotoById(id).executeAsOne().upload_pending)

        uploadStatus = HttpStatusCode.NoContent
        nextPull = pullResponse().copy(deletions = listOf(SyncDeletionDto("photo", id, t0.plusSeconds(120))))
        engine.sync()

        assertNull(database.db.progressQueries.selectPhotoById(id).executeAsOneOrNull())
        assertNull(database.photos.readOriginal(id))
        assertNull(database.photos.readThumbnail(id))
    }

    @Test
    fun measurementsRoundTripAndAPulledTypeDeletionTakesItsValues() = runTest {
        val (database, engine) = fixture()
        nextPull = pullResponse().copy(
            measurementTypes = listOf(
                SyncMeasurementTypeDto("t-waist", "waist", "length", false, t0),
                SyncMeasurementTypeDto("t-wrist", "Încheietura", "length", true, t0),
            ),
            measurements = listOf(
                SyncMeasurementDto("m-1", "t-waist", "2026-12-01", 84.5058, t0),
                SyncMeasurementDto("m-2", "t-wrist", "2026-12-01", 17.5, t0),
            ),
        )
        engine.sync()
        assertEquals(84_5058L, database.db.progressQueries.selectMeasurementById("m-1").executeAsOne().value_e4)

        val measurements = MeasurementRepository(database)
        measurements.saveDay(LocalDate(2026, 12, 1), mapOf("t-waist" to 84_0000L))
        onPush = { request ->
            assertEquals(84.0, request.measurements.single().value)
            appliedAll(request)
        }
        nextPull = pullResponse().copy(deletions = listOf(SyncDeletionDto("measurement_type", "t-wrist", t0.plusSeconds(1))))
        engine.sync()

        assertNull(database.db.progressQueries.selectTypeById("t-wrist").executeAsOneOrNull())
        assertNull(database.db.progressQueries.selectMeasurementById("m-2").executeAsOneOrNull())
        assertEquals(84_0000L, database.db.progressQueries.selectMeasurementById("m-1").executeAsOne().value_e4)
    }

    @Test
    fun firstSyncStoresTheLibraryAndTheNextPullIsIncremental() = runTest {
        val (database, engine) = fixture()
        nextPull = pullResponse(exercises = listOf(predefined("ex-bench", "Bench Press")), cursor = t0)

        engine.sync()
        engine.sync()

        assertEquals(listOf(null, t0.toString()), pullSinces)
        assertEquals("Bench Press", database.db.exerciseQueries.selectById("ex-bench").executeAsOne().name)
        assertEquals(user.id, database.profile()?.id)
    }

    @Test
    fun anOfflineChangeIsPushedAndLeavesTheOutboxOnceApplied() = runTest {
        val (_, engine, exercises) = fixture()
        engine.sync() // muscle groups
        val id = exercises.createCustomExercise("  Cable Fly ", chest.id)
        assertEquals(1, engine.pendingChanges())

        val report = engine.sync()

        val pushed = pushes.single().exercises.single()
        assertEquals(id, pushed.id)
        assertEquals("Cable Fly", pushed.name)
        assertEquals(t0.plusSeconds(60), pushed.modifiedAt)
        assertEquals(1, report.pushed)
        assertEquals(0, engine.pendingChanges())
    }

    @Test
    fun aChangeMadeWhileItsPushIsInFlightStaysQueued() = runTest {
        val (database, engine, exercises) = fixture()
        engine.sync()
        val id = exercises.createCustomExercise("Cable Fly", chest.id)
        onPush = { request ->
            // The user renames the exercise while the request is on the wire.
            database.db.exerciseQueries.upsert(id, "Cable Crossover", chest.id, true, t0.plusSeconds(90).toEpochMicros())
            appliedAll(request)
        }

        engine.sync()

        assertEquals(1, engine.pendingChanges())
    }

    @Test
    fun libraryContentArrivesWithThePullAndResolvesToServerUrls() = runTest {
        val (_, engine, exercises) = fixture()
        val guideContent = ExerciseContentDto(
            equipment = "barbell",
            level = "beginner",
            force = "push",
            primaryMuscles = listOf("chest"),
            secondaryMuscles = listOf("shoulders", "triceps"),
            // Stored as JSON, so any text survives, line breaks and commas included.
            instructions = listOf("Lie back, feet flat.", "Lower the bar,\nthen press."),
            mediaFrames = listOf("free-exercise-db/Bench/0.jpg", "free-exercise-db/Bench/1.jpg"),
            mediaThumbnail = "free-exercise-db/Bench/thumb.jpg",
        )
        nextPull = pullResponse(
            exercises = listOf(
                predefined("ex-bench", "Bench Press").copy(content = guideContent),
                custom("ex-mine", "My Fly", t0),
            ),
        )

        engine.sync()

        val guide = exercises.observeDetail("ex-bench").first()!!.guide!!
        assertEquals("barbell", guide.equipment)
        assertEquals(listOf("shoulders", "triceps"), guide.secondaryMuscles)
        assertEquals(listOf("Lie back, feet flat.", "Lower the bar,\nthen press."), guide.instructions)
        assertEquals(
            listOf("https://api.test/api/exercise-media/free-exercise-db/Bench/0.jpg",
                "https://api.test/api/exercise-media/free-exercise-db/Bench/1.jpg"),
            guide.frameUrls,
        )
        assertNull(exercises.observeDetail("ex-mine").first()!!.guide, "custom exercises have nothing to show")

        val row = exercises.observeLibrary().first().flatMap { it.exercises }.single { it.id == "ex-bench" }
        assertEquals("https://api.test/api/exercise-media/free-exercise-db/Bench/thumb.jpg", row.thumbnailUrl)
        assertEquals(
            setOf("0.jpg", "1.jpg", "thumb.jpg"),
            exercises.mediaUrls(listOf("ex-bench", "ex-mine")).map { it.substringAfterLast('/') }.toSet(),
        )

        // The server is the source of the content: a pull without it (content removed there) clears it here.
        nextPull = pullResponse(exercises = listOf(predefined("ex-bench", "Bench Press")), cursor = t0.plusSeconds(60))
        engine.sync()
        assertNull(exercises.observeDetail("ex-bench").first()!!.guide)
    }

    @Test
    fun theServersExerciseJsonParses() {
        // Exactly as the backend writes a pulled library exercise (ExerciseLibraryIntegrationTest).
        val json = """{"id":"e1","name":"Squat","muscleGroupId":"mg","custom":false,"modifiedAt":"2026-12-11T01:00:00.123456Z",
            "content":{"equipment":"barbell","level":"beginner","category":"strength","mechanic":"compound","force":"push",
            "primaryMuscles":["quadriceps"],"secondaryMuscles":[],"instructions":["Step"],
            "mediaFrames":["a/0.jpg","a/1.jpg"],"mediaThumbnail":"a/thumb.jpg"}}"""
        val dto = ApiJson.decodeFromString<SyncExerciseDto>(json)
        assertEquals(listOf("a/0.jpg", "a/1.jpg"), dto.content!!.mediaFrames)
        assertEquals("compound", dto.content.mechanic)

        val customJson = """{"id":"e2","name":"Mine","muscleGroupId":"mg","custom":true,"modifiedAt":"2026-12-11T01:00:00Z","content":null}"""
        assertNull(ApiJson.decodeFromString<SyncExerciseDto>(customJson).content)
    }

    @Test
    fun rejectedChangesAreReportedAndDropped() = runTest {
        val (_, engine, exercises) = fixture()
        engine.sync()
        val id = exercises.createCustomExercise("Cable Fly", chest.id)
        onPush = { SyncPushResponseDto(listOf(SyncItemResultDto("exercise", id, "REJECTED", "Unknown muscle group"))) }

        val report = engine.sync()

        assertEquals(listOf(RejectedChange(EntityType.EXERCISE, id, "Unknown muscle group")), report.rejected)
        assertEquals(0, engine.pendingChanges())
    }

    @Test
    fun aPulledVersionNeverOverwritesANewerPendingLocalChange() = runTest {
        val (database, engine, exercises) = fixture()
        engine.sync()
        val id = exercises.createCustomExercise("Local name", chest.id) // modified at t0 + 60 s
        onPush = { throw IllegalStateException("server down") }
        nextPull = pullResponse(exercises = listOf(custom(id, "Older server name", t0)))

        assertFailsWith<ApiException> { engine.sync() }
        onPush = { SyncPushResponseDto(emptyList()) } // push "succeeds" without results: the entry stays
        engine.sync()

        assertEquals("Local name", database.db.exerciseQueries.selectById(id).executeAsOne().name)
        assertEquals(1, engine.pendingChanges())
    }

    @Test
    fun aNewerPulledVersionWinsAndDropsTheOlderPendingChange() = runTest {
        val (database, engine, exercises) = fixture()
        engine.sync()
        val id = exercises.createCustomExercise("Local name", chest.id)
        onPush = { SyncPushResponseDto(emptyList()) }
        nextPull = pullResponse(exercises = listOf(custom(id, "Newer server name", t0.plusSeconds(120))))

        engine.sync()

        assertEquals("Newer server name", database.db.exerciseQueries.selectById(id).executeAsOne().name)
        assertEquals(0, engine.pendingChanges())
    }

    @Test
    fun setWeightsRoundTripExactlyInKilograms() = runTest {
        val (database, engine) = fixture()
        val session = SyncSessionDto(
            id = "s-1", routineId = null, startedAt = t0, endedAt = null, modifiedAt = t0,
            sets = listOf(SyncSetDto("set-1", "ex-bench", 1, 102.058, 5, false, rir = 2)),
        )
        nextPull = pullResponse(exercises = listOf(predefined("ex-bench", "Bench Press")), sessions = listOf(session))
        engine.sync()
        assertEquals(102_058, database.db.workoutSessionQueries.selectSets("s-1").executeAsOne().weight_grams)

        database.db.outboxQueries.enqueue("session", "s-1", "upsert", null, 0)
        engine.sync()

        assertEquals(102.058, pushes.last().sessions.single().sets.single().weightKg)
        assertEquals(2, pushes.last().sessions.single().sets.single().rir)
    }

    @Test
    fun theTrainingProfileIsPushedAndAnOlderPulledCopyDoesNotUndoANewerEdit() = runTest {
        val (database, engine) = fixture()
        val repo = TrainingProfileRepository(database, object : Clock { override fun now() = t0.plusSeconds(60) })
        nextPull = pullResponse().copy(trainingProfile = SyncTrainingProfileDto(
            "u-1", focus = "STRENGTH", daysPerWeek = 4, equipment = listOf("barbell"), birthDate = "1995-04-12", heightCm = 181.5, modifiedAt = t0))
        engine.sync()
        val pulled = repo.current()!!
        assertEquals(TrainingFocus.STRENGTH, pulled.focus)
        assertEquals(LocalDate(1995, 4, 12), pulled.birthDate)
        assertEquals(0, engine.pendingChanges())

        // The server still answers with the old copy while the push is not applied yet.
        repo.update { it.copy(daysPerWeek = 3) }
        onPush = { SyncPushResponseDto(emptyList()) }
        engine.sync()
        assertEquals(3, repo.current()?.daysPerWeek)
        assertEquals(1, engine.pendingChanges())

        onPush = { appliedAll(it) }
        engine.sync()
        val pushed = pushes.last().trainingProfiles.single()
        assertEquals(SyncTrainingProfileDto("u-1", focus = "STRENGTH", daysPerWeek = 3, equipment = listOf("barbell"),
            birthDate = "1995-04-12", heightCm = 181.5, modifiedAt = t0.plusSeconds(60)), pushed)
        assertEquals(0, engine.pendingChanges())
    }

    @Test
    fun splitsArePushedPulledAndDeletedLikeTheOtherEntities() = runTest {
        val (database, engine) = fixture()
        nextPull = pullResponse().copy(splits = listOf(SyncSplitDto("sp-1", "Upper / Lower", "upper_lower", listOf("r-1", "r-2"), t0, t0)))
        engine.sync()
        val repo = SplitRepository(database, RoutineRepository(database), TrainingProfileRepository(database),
            object : Clock { override fun now() = t0.plusSeconds(60) })
        assertEquals(listOf("r-1", "r-2"), database.db.splitQueries.selectById("sp-1").executeAsOne().routine_ids)
        assertEquals(true, repo.observeSplits().first().single().active)

        repo.rename("sp-1", "Al meu")
        onPush = { appliedAll(it) }
        nextPull = pullResponse()
        engine.sync()
        assertEquals(SyncSplitDto("sp-1", "Al meu", "upper_lower", listOf("r-1", "r-2"), t0, t0.plusSeconds(60)), pushes.last().splits.single())
        assertEquals(0, engine.pendingChanges())

        nextPull = pullResponse(deletions = listOf(SyncDeletionDto("split", "sp-1", t0.plusSeconds(90))))
        engine.sync()
        assertEquals(emptyList(), repo.observeSplits().first())
    }

    @Test
    fun aPulledRoutineDeletionDetachesItsSessions() = runTest {
        val (database, engine) = fixture()
        database.db.routineQueries.upsert("r-1", "Push", t0.toEpochMicros())
        database.db.workoutSessionQueries.upsert("s-1", "r-1", t0.toEpochMicros(), null, t0.toEpochMicros())
        nextPull = pullResponse(deletions = listOf(SyncDeletionDto("routine", "r-1", t0.plusSeconds(5))))

        engine.sync()

        assertNull(database.db.routineQueries.selectById("r-1").executeAsOneOrNull())
        assertNull(database.db.workoutSessionQueries.selectById("s-1").executeAsOne().routine_id)
    }

    @Test
    fun nutritionRoundTripsExactlyAndPulledFoodDeletionKeepsTheLoggedValues() = runTest {
        val (database, engine) = fixture()
        nextPull = SyncPullResponseDto(
            cursor = t0, user = user, muscleGroups = listOf(chest), exercises = emptyList(), routines = emptyList(),
            sessions = emptyList(), personalRecords = emptyList(),
            foods = listOf(SyncFoodDto("f-1", "Ciorbă", null, 62.5, 5.1, 3.2, 3.45, 350.0, "1 bol", t0)),
            foodEntries = listOf(SyncFoodEntryDto("e-1", "2026-12-01", "lunch", "f-1", "Ciorbă", null, 412.35, 62.5, 5.1, 3.2, 3.45, t0)),
            bodyWeights = listOf(SyncBodyWeightDto("w-1", "2026-12-01", 81.647, t0)),
            nutritionGoals = listOf(NutritionGoalDto("2026-11-01", 2500, 180, 250, 80)),
            deletions = emptyList(),
        )
        engine.sync()

        val entry = database.db.foodLogQueries.selectById("e-1").executeAsOne()
        assertEquals(41_235, entry.quantity_grams_x100)
        assertEquals(345, entry.fat_x100)
        assertEquals(81_647, database.db.bodyWeightQueries.selectById("w-1").executeAsOne().weight_grams)
        assertEquals(2500, database.db.foodLogQueries.selectGoals().executeAsOne().kcal)

        listOf("food" to "f-1", "food_entry" to "e-1", "body_weight" to "w-1").forEach { (type, id) ->
            database.db.outboxQueries.enqueue(type, id, "upsert", null, 0)
        }
        engine.sync()
        val pushed = pushes.last()
        assertEquals(3.45, pushed.foods.single().fatPer100g)
        assertEquals(350.0, pushed.foods.single().servingGrams)
        assertEquals(412.35, pushed.foodEntries.single().quantityGrams)
        assertEquals("2026-12-01", pushed.foodEntries.single().loggedOn)
        assertEquals(81.647, pushed.bodyWeights.single().weightKg)

        nextPull = pullResponse(deletions = listOf(SyncDeletionDto("food", "f-1", t0.plusSeconds(5))))
        engine.sync()
        assertNull(database.db.foodQueries.selectById("f-1").executeAsOneOrNull())
        val kept = database.db.foodLogQueries.selectById("e-1").executeAsOne()
        assertNull(kept.food_id)
        assertEquals("Ciorbă", kept.food_name)
        // Goals are replaced wholesale: an empty list means none are left.
        assertEquals(0, database.db.foodLogQueries.selectGoals().executeAsList().size)
    }

    // ------------------------------------------------------------------ helpers

    private fun pullResponse(
        exercises: List<SyncExerciseDto> = emptyList(),
        sessions: List<SyncSessionDto> = emptyList(),
        deletions: List<SyncDeletionDto> = emptyList(),
        cursor: Instant = t0,
    ) = SyncPullResponseDto(cursor, user, listOf(chest), exercises, emptyList(), sessions, emptyList(), deletions = deletions)

    private fun predefined(id: String, name: String) = SyncExerciseDto(id, name, chest.id, false, t0)

    private fun custom(id: String, name: String, modifiedAt: Instant) = SyncExerciseDto(id, name, chest.id, true, modifiedAt)

    private fun appliedAll(request: SyncPushRequestDto) = SyncPushResponseDto(
        request.exercises.map { SyncItemResultDto("exercise", it.id, "APPLIED") } +
            request.routines.map { SyncItemResultDto("routine", it.id, "APPLIED") } +
            request.sessions.map { SyncItemResultDto("session", it.id, "APPLIED") } +
            request.foods.map { SyncItemResultDto("food", it.id, "APPLIED") } +
            request.foodEntries.map { SyncItemResultDto("food_entry", it.id, "APPLIED") } +
            request.bodyWeights.map { SyncItemResultDto("body_weight", it.id, "APPLIED") } +
            request.measurementTypes.map { SyncItemResultDto("measurement_type", it.id, "APPLIED") } +
            request.measurements.map { SyncItemResultDto("measurement", it.id, "APPLIED") } +
            request.photos.map { SyncItemResultDto("photo", it.id, "APPLIED") } +
            request.trainingProfiles.map { SyncItemResultDto("training_profile", it.id, "APPLIED") } +
            request.splits.map { SyncItemResultDto("split", it.id, "APPLIED") } +
            request.deletions.map { SyncItemResultDto(it.entityType, it.id, "APPLIED") }
    )

    private fun MockRequestHandleScope.json(body: String) =
        respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))

    private fun HttpRequestData.bodyText(): String =
        (body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
}

private fun Instant.plusSeconds(seconds: Long) = this + kotlin.time.Duration.parse("${seconds}s")
