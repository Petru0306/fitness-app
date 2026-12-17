package com.odyssey.fitnessapp.ui

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.odyssey.fitnessapp.data.MutableClock
import com.odyssey.fitnessapp.data.auth.AuthRepository
import com.odyssey.fitnessapp.data.auth.TokenStore
import com.odyssey.fitnessapp.data.inMemoryDatabase
import com.odyssey.fitnessapp.data.local.ImageProcessor
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.data.remote.ApiJson
import com.odyssey.fitnessapp.data.remote.BarcodeLookupDto
import com.odyssey.fitnessapp.data.remote.FitnessApi
import com.odyssey.fitnessapp.data.remote.MealScanResponseDto
import com.odyssey.fitnessapp.data.remote.MealScanStatusDto
import com.odyssey.fitnessapp.data.remote.ScannedFoodDto
import com.odyssey.fitnessapp.data.repository.BarcodeOutcome
import com.odyssey.fitnessapp.data.repository.FoodRepository
import com.odyssey.fitnessapp.data.repository.MealScanRepository
import com.odyssey.fitnessapp.data.repository.NutritionRepository
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.data.sync.SyncEngine
import com.odyssey.fitnessapp.domain.Meal
import com.odyssey.fitnessapp.ui.nutrition.capture.BarcodeState
import com.odyssey.fitnessapp.ui.nutrition.capture.CaptureStart
import com.odyssey.fitnessapp.ui.nutrition.capture.CaptureStep
import com.odyssey.fitnessapp.ui.nutrition.capture.MealCaptureViewModel
import com.odyssey.fitnessapp.ui.platform.CameraMode
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import androidx.lifecycle.ViewModelStore
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The capture flow's steps, back navigation and barcode lock, against a scripted server. */
@OptIn(ExperimentalCoroutinesApi::class)
class MealCaptureViewModelTest {
    private val main = UnconfinedTestDispatcher()
    private var driver: JdbcSqliteDriver? = null
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    /** Cleared after each test, so no request of the view model outlives Dispatchers.setMain. */
    private val viewModels = ViewModelStore()

    /** Answers to the scan POST and the barcode GET. */
    private var scanAnswer: Any = HttpStatusCode.ServiceUnavailable
    private var barcodeAnswer: Any = HttpStatusCode.ServiceUnavailable
    private var barcodeRequests = 0

    /** When set, the allowance status (requested when the view model opens) is held until completed. */
    private var statusGate: CompletableDeferred<Unit>? = null

    private val day = LocalDate(2026, 12, 16)

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(main)
    }

    @AfterTest
    fun tearDown() {
        viewModels.clear()
        background.cancel()
        driver?.close()
        Dispatchers.resetMain()
    }

    private fun json(body: String) = headersOf(HttpHeaders.ContentType, "application/json") to body

    private fun viewModel(start: CaptureStart): Pair<MealCaptureViewModel, LocalDatabase> {
        val (d, database) = inMemoryDatabase(main)
        driver = d
        val api = FitnessApi("http://test", tokenProvider = { "token" }, engine = MockEngine { request ->
            val path = request.url.encodedPath
            val answer: Any = when {
                path == "/api/meals/scan" && request.method == HttpMethod.Get -> {
                    statusGate?.await()
                    MealScanStatusDto(enabled = true, dailyLimit = 20, remainingToday = 5, resetsAt = "2026-12-17T00:00:00Z")
                }
                path == "/api/meals/scan" -> scanAnswer
                path.startsWith("/api/foods/barcode/") -> { barcodeRequests++; barcodeAnswer }
                else -> HttpStatusCode.NotFound
            }
            when (answer) {
                is MealScanStatusDto -> json(ApiJson.encodeToString(answer)).let { (h, b) -> respond(b, HttpStatusCode.OK, h) }
                is MealScanResponseDto -> json(ApiJson.encodeToString(answer)).let { (h, b) -> respond(b, HttpStatusCode.OK, h) }
                is BarcodeLookupDto -> json(ApiJson.encodeToString(answer)).let { (h, b) -> respond(b, HttpStatusCode.OK, h) }
                is HttpStatusCode -> respondError(answer)
                else -> error("unexpected answer")
            }
        })
        val images = object : ImageProcessor {
            override suspend fun prepare(bytes: ByteArray) = if (bytes.isEmpty()) error("unreadable") else bytes
            override suspend fun thumbnail(bytes: ByteArray) = bytes
        }
        val auth = AuthRepository(MemoryTokenStore(), database)
        val sync = SyncCoordinator(background, SyncEngine(database, api), auth)
        val nutrition = NutritionRepository(database, api, MutableClock(), timeZone = { TimeZone.UTC })
        val vm = MealCaptureViewModel(day, Meal.LUNCH, start, MealScanRepository(api, images), FoodRepository(database, api),
            nutrition, auth, sync)
        viewModels.put("capture-${start.name}", vm)
        return vm to database
    }

    @Test
    fun photoThenDetailsThenReviewThenLogged() = runTest(main) {
        val (vm, database) = viewModel(CaptureStart.CAMERA)
        assertEquals(CaptureStep.Camera(CameraMode.MEAL), vm.step.value)
        assertEquals(5, vm.availability.first { it != null }?.remainingToday)

        vm.picture(byteArrayOf(1, 2, 3))
        assertEquals(CaptureStep.Compose, vm.step.value)
        vm.setDescription("fără sos")

        scanAnswer = MealScanResponseDto(
            listOf(ScannedFoodDto("orez alb fiert", 180.0, 130.0, 2.7, 28.2, 0.3), ScannedFoodDto("pui la grătar", 150.0, 165.0, 31.0, 0.0, 3.6)),
            note = "Porția de orez e aproximativă.",
            remainingToday = 4,
        )
        vm.analyze()
        val review = assertIs<CaptureStep.Review>(vm.settled())
        assertEquals(2, review.items.size)
        assertEquals(481_50, review.totals.kcalX100)
        assertEquals(4, vm.availability.value?.remainingToday)

        vm.toggle(1) // only the rice
        assertEquals(234_00, assertIs<CaptureStep.Review>(vm.step.value).totals.kcalX100)
        vm.setMeal(Meal.DINNER)
        vm.logSelected()
        assertEquals(CaptureStep.Logged(Meal.DINNER), vm.step.first { it is CaptureStep.Logged })

        val dinner = NutritionRepository(database, FitnessApi("http://unused", { null }), MutableClock(), timeZone = { TimeZone.UTC })
            .observeDay(day).first().meals.getValue(Meal.DINNER)
        assertEquals(listOf("orez alb fiert"), dinner.map { it.name })
    }

    @Test
    fun aFailedAnalysisKeepsWhatWasEnteredAndExplains() = runTest(main) {
        val (vm, _) = viewModel(CaptureStart.DESCRIBE)
        assertEquals(CaptureStep.Compose, vm.step.value)
        vm.analyze() // nothing entered yet: nothing happens
        assertEquals(CaptureStep.Compose, vm.step.value)

        vm.setDescription("2 ouă ochiuri")
        scanAnswer = HttpStatusCode.TooManyRequests
        vm.analyze()
        assertEquals(CaptureStep.Compose, vm.settled())
        assertEquals(Strings.scanLimitReached, vm.error.value)
        assertEquals("2 ouă ochiuri", vm.description.value)
        assertFalse(vm.canAnalyze)

        // Opened on the description: a detour to the camera comes back to it, a photo added is dropped
        // first, and only then does back leave the screen.
        vm.retake()
        assertEquals(CaptureStep.Camera(CameraMode.MEAL), vm.step.value)
        assertTrue(vm.back())
        assertEquals(CaptureStep.Compose, vm.step.value)
        vm.picture(byteArrayOf(7))
        assertTrue(vm.back())
        assertNull(vm.photo.value)
        assertEquals("2 ouă ochiuri", vm.description.value)
        assertFalse(vm.back())
    }

    /**
     * The allowance status and an analysis race (the status is requested when the screen opens).
     * Forced here into the order that made the test above flaky: the 429 first, while the status is
     * still unknown, then a status that was computed before it and still says 5 left.
     */
    @Test
    fun aLimitReachedOutlivesAStatusThatAnswersLater() = runTest(main) {
        statusGate = CompletableDeferred()
        val (vm, _) = viewModel(CaptureStart.DESCRIBE)
        vm.setDescription("o banană")
        scanAnswer = HttpStatusCode.TooManyRequests
        vm.analyze()
        assertEquals(CaptureStep.Compose, vm.settled())
        assertNull(vm.availability.value, "the status hasn't answered yet")
        assertFalse(vm.canAnalyze, "the 429 alone says the allowance is used up")

        statusGate!!.complete(Unit)
        assertEquals(0, vm.availability.first { it != null }?.remainingToday)
        assertFalse(vm.canAnalyze)
    }

    @Test
    fun backGoesOneStepBack() = runTest(main) {
        val (vm, _) = viewModel(CaptureStart.CAMERA)
        vm.picture(byteArrayOf(1))
        scanAnswer = MealScanResponseDto(listOf(ScannedFoodDto("măr", 150.0, 52.0, 0.3, 14.0, 0.2)), remainingToday = 4)
        vm.analyze()
        assertIs<CaptureStep.Review>(vm.settled())

        assertTrue(vm.back())
        assertEquals(CaptureStep.Compose, vm.step.value)
        assertTrue(vm.photo.value != null, "the photo stays to re-analyse with other details")
        assertTrue(vm.back())
        assertEquals(CaptureStep.Camera(CameraMode.MEAL), vm.step.value)
        assertNull(vm.photo.value, "back to the camera drops the photo")
        assertFalse(vm.back())
    }

    @Test
    fun anUnreadablePictureStaysOnTheComposeStepWithAMessage() = runTest(main) {
        val (vm, _) = viewModel(CaptureStart.CAMERA)
        vm.picture(ByteArray(0))
        assertEquals(CaptureStep.Compose, vm.step.value)
        assertNull(vm.photo.value)
        assertEquals(Strings.photoUnreadable, vm.error.value)
    }

    @Test
    fun aBarcodeIsLookedUpOnceUntilDismissed() = runTest(main) {
        val (vm, _) = viewModel(CaptureStart.BARCODE)
        assertEquals(CaptureStep.Camera(CameraMode.BARCODE), vm.step.value)
        barcodeAnswer = BarcodeLookupDto("not_found")

        vm.onBarcode("5940000000001")
        vm.onBarcode("5940000000001") // still in view
        vm.onBarcode("5940000000002") // another one behind it
        assertEquals(BarcodeState.Result("5940000000001", BarcodeOutcome.NotFound), vm.barcode.first { it !is BarcodeState.Looking })
        vm.onBarcode("5940000000002") // a result is showing: still locked
        assertEquals(1, barcodeRequests)

        assertTrue(vm.back(), "back first closes the result")
        assertEquals(BarcodeState.Idle, vm.barcode.value)
        vm.onBarcode("12345") // not a barcode
        assertEquals(BarcodeState.Idle, vm.barcode.value)
        assertFalse(vm.back())
    }

    /** A picture is prepared off the caller's frame: wait until it is in. */
    private suspend fun MealCaptureViewModel.picture(raw: ByteArray) {
        onPicture(raw)
        preparing.first { !it }
    }

    /** The network answers on the mock engine's own thread: wait for the analysis to finish. */
    private suspend fun MealCaptureViewModel.settled() = step.first { it !is CaptureStep.Analyzing }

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
}
