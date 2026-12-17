package com.odyssey.fitnessapp.ui.nutrition.capture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.auth.AuthRepository
import com.odyssey.fitnessapp.data.remote.ApiException
import com.odyssey.fitnessapp.data.repository.BarcodeOutcome
import com.odyssey.fitnessapp.data.repository.FoodItem
import com.odyssey.fitnessapp.data.repository.FoodRepository
import com.odyssey.fitnessapp.data.repository.MealScanAvailability
import com.odyssey.fitnessapp.data.repository.MealScanRepository
import com.odyssey.fitnessapp.data.repository.NutritionRepository
import com.odyssey.fitnessapp.data.repository.ScanOutcome
import com.odyssey.fitnessapp.data.repository.ScannedFood
import com.odyssey.fitnessapp.data.repository.isBarcode
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.domain.Meal
import com.odyssey.fitnessapp.domain.NutritionRules
import com.odyssey.fitnessapp.domain.NutritionTotals
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.platform.CameraMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** Where the flow opens: the camera on a meal, the camera on barcodes, or the description. */
enum class CaptureStart(val wire: String) {
    CAMERA("camera"), BARCODE("barcode"), DESCRIBE("describe");

    companion object {
        fun fromWire(value: String) = entries.firstOrNull { it.wire == value } ?: CAMERA
    }
}

/** One estimate on the review list. */
data class ScanItem(val food: ScannedFood, val selected: Boolean = true)

sealed interface CaptureStep {
    data class Camera(val mode: CameraMode) : CaptureStep
    /** The photo taken (or none, when describing): add details or a description, then analyse. */
    data object Compose : CaptureStep
    data object Analyzing : CaptureStep
    data class Review(val items: List<ScanItem>, val note: String?) : CaptureStep {
        val chosen: List<ScannedFood> get() = items.filter { it.selected }.map { it.food }
        val totals: NutritionTotals get() = chosen.fold(NutritionTotals.ZERO) { sum, f ->
            val p = NutritionRules.portion(f.gramsX100, f.nutrients)
            NutritionTotals(sum.kcalX100 + p.kcalX100, sum.proteinX100 + p.proteinX100, sum.carbsX100 + p.carbsX100, sum.fatX100 + p.fatX100)
        }
    }
    /** Saved: a moment of confirmation before leaving. */
    data class Logged(val meal: Meal) : CaptureStep
}

sealed interface BarcodeState {
    data object Idle : BarcodeState
    data class Looking(val code: String) : BarcodeState
    data class Result(val code: String, val outcome: BarcodeOutcome) : BarcodeState
}

/**
 * Adding a meal from the camera: a photo (with optional details), a description, or a barcode.
 * The photo lives only in memory, for as long as this screen does; it is never written to disk.
 */
class MealCaptureViewModel(
    val day: LocalDate,
    initialMeal: Meal,
    private val start: CaptureStart,
    private val scans: MealScanRepository,
    private val foods: FoodRepository,
    private val nutrition: NutritionRepository,
    private val auth: AuthRepository,
    private val sync: SyncCoordinator,
) : ViewModel() {
    private val _step = MutableStateFlow(
        when (start) {
            CaptureStart.CAMERA -> CaptureStep.Camera(CameraMode.MEAL)
            CaptureStart.BARCODE -> CaptureStep.Camera(CameraMode.BARCODE)
            CaptureStart.DESCRIBE -> CaptureStep.Compose
        }
    )
    val step: StateFlow<CaptureStep> = _step.asStateFlow()

    private val _photo = MutableStateFlow<ByteArray?>(null)
    /** The prepared JPEG (upright, ≤1600 px, no metadata): what is shown and what is sent. */
    val photo: StateFlow<ByteArray?> = _photo.asStateFlow()

    private val _preparing = MutableStateFlow(false)
    val preparing: StateFlow<Boolean> = _preparing.asStateFlow()

    private val _description = MutableStateFlow("")
    val description: StateFlow<String> = _description.asStateFlow()

    private val _meal = MutableStateFlow(initialMeal)
    val meal: StateFlow<Meal> = _meal.asStateFlow()

    /** Null until known (or when offline). */
    private val _availability = MutableStateFlow<MealScanAvailability?>(null)
    val availability: StateFlow<MealScanAvailability?> = _availability.asStateFlow()

    /** Why the last analysis gave nothing to review; shown on the compose step. */
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _barcode = MutableStateFlow<BarcodeState>(BarcodeState.Idle)
    val barcode: StateFlow<BarcodeState> = _barcode.asStateFlow()

    /**
     * What the last analysis answer said is left today (0 after a "limit reached"). The status
     * request from [init] and an analysis run concurrently, and either may answer first: this keeps
     * the newer knowledge from being lost — the status may arrive after a 429 and still say "5 left",
     * or a 429 may arrive while the status is still unknown, with no availability to write 0 into.
     */
    private val _remainingFromScan = MutableStateFlow<Int?>(null)

    private var analysis: Job? = null

    init {
        viewModelScope.launch {
            try {
                val fetched = scans.availability()
                // The allowance only shrinks within a day: an analysis answered meanwhile is at least as new.
                _availability.update { _ ->
                    val seen = _remainingFromScan.value
                    if (fetched == null || seen == null) fetched
                    else fetched.copy(remainingToday = minOf(fetched.remainingToday, seen))
                }
            } catch (e: ApiException.Unauthorized) {
                auth.onUnauthorized()
            }
        }
    }

    /** False when today's allowance is known to be used up or the server has no model. */
    val canAnalyze: Boolean
        get() = _remainingFromScan.value.let { it == null || it > 0 } &&
            _availability.value.let { it == null || (it.enabled && it.remainingToday > 0) }

    fun setMeal(meal: Meal) {
        _meal.value = meal
    }

    fun setMode(mode: CameraMode) {
        _barcode.value = BarcodeState.Idle
        _step.value = CaptureStep.Camera(mode)
    }

    /** From the camera to the description, keeping any photo already taken. */
    fun describe() {
        _barcode.value = BarcodeState.Idle
        _step.value = CaptureStep.Compose
    }

    fun setDescription(text: String) {
        _description.value = text.take(MealScanRepository.MAX_DESCRIPTION_LENGTH)
        _error.value = null
    }

    /** A picture from the camera or the gallery. */
    fun onPicture(raw: ByteArray) {
        if (_preparing.value) return
        _preparing.value = true
        viewModelScope.launch {
            val prepared = scans.preparePhoto(raw)
            _preparing.value = false
            if (prepared == null) {
                _error.value = Strings.photoUnreadable
            } else {
                _photo.value = prepared
                _error.value = null
            }
            _step.value = CaptureStep.Compose
        }
    }

    fun retake() {
        _photo.value = null
        _error.value = null
        _step.value = CaptureStep.Camera(CameraMode.MEAL)
    }

    fun removePhoto() {
        _photo.value = null
    }

    fun analyze() {
        val photo = _photo.value
        val text = _description.value.trim().ifEmpty { null }
        if ((photo == null && text == null) || _step.value == CaptureStep.Analyzing) return
        _error.value = null
        _step.value = CaptureStep.Analyzing
        analysis = viewModelScope.launch {
            val outcome = try {
                scans.estimate(photo, text)
            } catch (e: ApiException.Unauthorized) {
                auth.onUnauthorized()
                return@launch
            }
            when (outcome) {
                // Recorded before the step changes, so whoever sees the new step sees the allowance too.
                is ScanOutcome.Estimated -> {
                    _remainingFromScan.value = outcome.remainingToday
                    _availability.update { it?.copy(remainingToday = outcome.remainingToday) }
                    if (outcome.foods.isEmpty()) fail(outcome.note ?: Strings.scanNothing)
                    else _step.value = CaptureStep.Review(outcome.foods.map { ScanItem(it) }, outcome.note)
                }
                ScanOutcome.LimitReached -> {
                    _remainingFromScan.value = 0
                    _availability.update { it?.copy(remainingToday = 0) }
                    fail(Strings.scanLimitReached)
                }
                ScanOutcome.Unavailable -> fail(Strings.scanUnavailable)
                ScanOutcome.Offline -> fail(Strings.scanOffline)
                ScanOutcome.Rejected -> fail(Strings.scanRejected)
            }
        }
    }

    private fun fail(message: String) {
        _error.value = message
        _step.value = CaptureStep.Compose
    }

    fun toggle(index: Int) = updateItems { items -> items.mapIndexed { i, it -> if (i == index) it.copy(selected = !it.selected) else it } }

    fun edit(index: Int, food: ScannedFood) = updateItems { items -> items.mapIndexed { i, it -> if (i == index) it.copy(food = food) else it } }

    fun isLoggable(food: ScannedFood) = scans.isLoggable(food)

    fun logSelected() {
        val review = _step.value as? CaptureStep.Review ?: return
        val chosen = review.chosen
        if (chosen.isEmpty() || !chosen.all(scans::isLoggable)) return
        val meal = _meal.value
        viewModelScope.launch {
            nutrition.logScanned(day, meal, chosen)
            sync.requestSync()
            _step.value = CaptureStep.Logged(meal)
        }
    }

    // ------------------------------------------------------------ barcodes

    /** A code read by the camera (repeatedly while in view) or typed: looked up once. */
    fun onBarcode(raw: String) {
        val code = raw.trim()
        if (_barcode.value != BarcodeState.Idle || !isBarcode(code)) return
        _barcode.value = BarcodeState.Looking(code)
        viewModelScope.launch {
            val outcome = try {
                foods.lookupBarcode(code)
            } catch (e: ApiException.Unauthorized) {
                auth.onUnauthorized()
                return@launch
            }
            if (_barcode.value == BarcodeState.Looking(code)) _barcode.value = BarcodeState.Result(code, outcome)
        }
    }

    fun retryBarcode() {
        val code = (_barcode.value as? BarcodeState.Result)?.code ?: return
        _barcode.value = BarcodeState.Idle
        onBarcode(code)
    }

    fun dismissBarcode() {
        _barcode.value = BarcodeState.Idle
    }

    fun logProduct(food: FoodItem, meal: Meal, gramsX100: Long) {
        viewModelScope.launch {
            foods.remember(food)
            nutrition.log(day, meal, food, gramsX100)
            sync.requestSync()
            _meal.value = meal
            _step.value = CaptureStep.Logged(meal)
        }
    }

    /**
     * One step back inside the flow. False when there is nothing to go back to here and the
     * screen should close.
     */
    fun back(): Boolean {
        when (val s = _step.value) {
            is CaptureStep.Camera -> {
                if (s.mode == CameraMode.BARCODE && _barcode.value != BarcodeState.Idle) {
                    _barcode.value = BarcodeState.Idle
                    return true
                }
                // Opened on the description, the camera was only a detour to add a photo.
                if (start == CaptureStart.DESCRIBE) {
                    _step.value = CaptureStep.Compose
                    return true
                }
                return false
            }
            CaptureStep.Compose -> {
                if (start == CaptureStart.DESCRIBE) {
                    if (_photo.value == null) return false
                    _photo.value = null
                    return true
                }
                _photo.value = null
                _error.value = null
                _step.value = CaptureStep.Camera(CameraMode.MEAL)
                return true
            }
            CaptureStep.Analyzing -> {
                analysis?.cancel()
                _step.value = CaptureStep.Compose
                return true
            }
            is CaptureStep.Review -> {
                _step.value = CaptureStep.Compose
                return true
            }
            is CaptureStep.Logged -> return false
        }
    }

    private fun updateItems(change: (List<ScanItem>) -> List<ScanItem>) {
        _step.update { s -> if (s is CaptureStep.Review) s.copy(items = change(s.items)) else s }
    }
}
