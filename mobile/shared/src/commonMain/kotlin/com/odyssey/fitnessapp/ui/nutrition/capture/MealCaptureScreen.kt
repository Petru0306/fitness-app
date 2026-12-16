package com.odyssey.fitnessapp.ui.nutrition.capture

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.odyssey.fitnessapp.data.repository.BarcodeOutcome
import com.odyssey.fitnessapp.data.repository.FoodItem
import com.odyssey.fitnessapp.data.repository.MealScanAvailability
import com.odyssey.fitnessapp.data.repository.ScannedFood
import com.odyssey.fitnessapp.data.repository.isBarcode
import com.odyssey.fitnessapp.domain.Meal
import com.odyssey.fitnessapp.domain.Nutrients
import com.odyssey.fitnessapp.domain.NutritionRules
import com.odyssey.fitnessapp.domain.NutritionTotals
import com.odyssey.fitnessapp.domain.formatHundredths
import com.odyssey.fitnessapp.domain.formatWhole
import com.odyssey.fitnessapp.domain.parseHundredths
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.GhostButton
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import com.odyssey.fitnessapp.ui.components.PrimaryButton
import com.odyssey.fitnessapp.ui.components.SecondaryButton
import com.odyssey.fitnessapp.ui.components.SkeletonLine
import com.odyssey.fitnessapp.ui.components.rememberHaptics
import com.odyssey.fitnessapp.ui.nutrition.QuantityDialog
import com.odyssey.fitnessapp.ui.nutrition.formatGrams
import com.odyssey.fitnessapp.ui.platform.CameraController
import com.odyssey.fitnessapp.ui.platform.CameraMode
import com.odyssey.fitnessapp.ui.platform.CameraPreview
import com.odyssey.fitnessapp.ui.platform.CameraStatus
import com.odyssey.fitnessapp.ui.platform.rememberOpenAppSettings
import com.odyssey.fitnessapp.ui.theme.Motion
import com.odyssey.fitnessapp.ui.theme.Odyssey
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Radius
import com.odyssey.fitnessapp.ui.theme.Space
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.readBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

/**
 * Adding a meal with the camera, in four steps that flow into one another: the camera (a meal or
 * a barcode), the photo with optional details (or a description alone), the analysis, and the
 * review of what was found. Back always goes one step back.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun MealCaptureScreen(
    viewModel: MealCaptureViewModel,
    onDone: () -> Unit,
    onClose: () -> Unit,
    onSearchInstead: (Meal) -> Unit,
    onCreateFood: (name: String?, brand: String?) -> Unit,
) {
    val step by viewModel.step.collectAsStateWithLifecycle()
    val photo by viewModel.photo.collectAsStateWithLifecycle()
    val bitmap = rememberBitmap(photo)

    BackHandler(enabled = step !is CaptureStep.Logged) {
        if (!viewModel.back()) onClose()
    }

    AnimatedContent(
        targetState = step,
        contentKey = { it::class },
        transitionSpec = {
            (fadeIn(tween(Motion.SLOW)) + slideInVertically(tween(Motion.SLOW, easing = Motion.Settle)) { it / 24 }) togetherWith
                fadeOut(tween(Motion.FAST))
        },
        label = "capture-step",
        modifier = Modifier.fillMaxSize().background(Palette.Abyss),
    ) { current ->
        when (current) {
            is CaptureStep.Camera -> CameraStep(viewModel, current.mode, onClose, onSearchInstead, onCreateFood)
            CaptureStep.Compose -> ComposeStep(viewModel, bitmap, onBack = { if (!viewModel.back()) onClose() }, onSearchInstead)
            CaptureStep.Analyzing -> AnalyzingStep(bitmap, viewModel.description.value, onCancel = { viewModel.back() })
            is CaptureStep.Review -> ReviewStep(viewModel, bitmap, onBack = { viewModel.back() })
            is CaptureStep.Logged -> LoggedStep(current.meal, onDone)
        }
    }
}

@Composable
private fun rememberBitmap(bytes: ByteArray?): ImageBitmap? {
    val state = produceState<ImageBitmap?>(null, bytes) {
        value = bytes?.let { b -> withContext(Dispatchers.Default) { runCatching { b.decodeToImageBitmap() }.getOrNull() } }
    }
    return state.value
}

// ---------------------------------------------------------------- camera

@Composable
private fun CameraStep(
    viewModel: MealCaptureViewModel,
    mode: CameraMode,
    onClose: () -> Unit,
    onSearchInstead: (Meal) -> Unit,
    onCreateFood: (String?, String?) -> Unit,
) {
    val meal by viewModel.meal.collectAsStateWithLifecycle()
    val availability by viewModel.availability.collectAsStateWithLifecycle()
    val preparing by viewModel.preparing.collectAsStateWithLifecycle()
    val barcode by viewModel.barcode.collectAsStateWithLifecycle()
    val controller = remember { CameraController() }
    var status by remember { mutableStateOf(CameraStatus.STARTING) }
    var typing by remember { mutableStateOf(false) }
    var quantityFor by remember { mutableStateOf<FoodItem?>(null) }
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val flash = remember { Animatable(0f) }
    val gallery = rememberFilePickerLauncher(type = FileKitType.Image) { file ->
        if (file != null) scope.launch { runCatching { file.readBytes() }.getOrNull()?.let(viewModel::onPicture) }
    }
    LaunchedEffect(barcode) {
        when (barcode) {
            is BarcodeState.Looking -> haptics.tick()
            is BarcodeState.Result -> if ((barcode as BarcodeState.Result).outcome is BarcodeOutcome.Found) haptics.confirm() else haptics.reject()
            BarcodeState.Idle -> Unit
        }
    }

    Box(Modifier.fillMaxSize().background(Palette.Abyss)) {
        CameraPreview(
            controller = controller,
            mode = mode,
            onBarcode = viewModel::onBarcode,
            onStatus = { status = it },
            modifier = Modifier.fillMaxSize(),
        )

        val blocked = status == CameraStatus.DENIED || status == CameraStatus.UNAVAILABLE
        if (!blocked) {
            when (mode) {
                CameraMode.MEAL -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ViewfinderCorners(Modifier.fillMaxWidth(0.8f).aspectRatio(1f).offset(y = -Space.xxl))
                }
                CameraMode.BARCODE -> if (barcode == BarcodeState.Idle) BarcodeWindow(Modifier.fillMaxSize())
            }
        } else {
            CameraBlocked(status, onGallery = { gallery.launch() }, onDescribe = viewModel::describe)
        }
        // The shutter's white flash.
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = flash.value }.background(Palette.Marble))

        // Top: close, meal, torch.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Space.xs, vertical = Space.xs),
        ) {
            RoundIconButton(AppIcons.Close, Strings.close, onClose)
            Spacer(Modifier.weight(1f))
            MealMenu(meal, viewModel::setMeal)
            Spacer(Modifier.weight(1f))
            if (controller.hasTorch) {
                RoundIconButton(
                    if (controller.torchOn) AppIcons.FlashOn else AppIcons.FlashOff,
                    if (controller.torchOn) Strings.torchOff else Strings.torchOn,
                    onClick = { controller.setTorch(!controller.torchOn) },
                    active = controller.torchOn,
                )
            } else {
                Spacer(Modifier.size(48.dp))
            }
        }

        // Bottom: hint, barcode result, modes, shutter row.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = Space.md),
        ) {
            AnimatedVisibility(
                visible = mode == CameraMode.BARCODE && barcode != BarcodeState.Idle,
                enter = slideInVertically(tween(Motion.SLOW, easing = Motion.Settle)) { it / 2 } + fadeIn(tween(Motion.MEDIUM)),
                exit = slideOutVertically(tween(Motion.MEDIUM, easing = Motion.Leave)) { it / 2 } + fadeOut(tween(Motion.FAST)),
            ) {
                BarcodePanel(
                    state = barcode,
                    onAdd = { quantityFor = it },
                    onAnother = viewModel::dismissBarcode,
                    onRetry = viewModel::retryBarcode,
                    onCreate = onCreateFood,
                    onSearch = { onSearchInstead(meal) },
                )
            }
            if (!blocked && (mode == CameraMode.MEAL || barcode == BarcodeState.Idle)) {
                Text(
                    if (mode == CameraMode.MEAL) Strings.frameMealHint else Strings.frameBarcodeHint,
                    style = MaterialTheme.typography.labelMedium,
                    color = Palette.Marble,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Palette.Abyss.copy(alpha = 0.55f))
                        .padding(horizontal = Space.sm, vertical = Space.xxs),
                )
                if (mode == CameraMode.MEAL) availability?.let { ScansLeft(it) }
            }
            Spacer(Modifier.height(Space.md))
            ModeSwitcher(
                options = listOf(
                    CameraMode.MEAL to Strings.modeMeal,
                    CameraMode.BARCODE to Strings.modeBarcode,
                    null to Strings.modeDescribe,
                ),
                selected = mode,
                onSelect = { chosen ->
                    haptics.tick()
                    if (chosen == null) viewModel.describe() else viewModel.setMode(chosen)
                },
            )
            Spacer(Modifier.height(Space.md))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Space.xl),
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    RoundIconButton(AppIcons.Image, Strings.fromGallery, onClick = { gallery.launch() })
                }
                when (mode) {
                    CameraMode.MEAL -> ShutterButton(
                        onClick = {
                            haptics.confirm()
                            scope.launch {
                                launch { flash.snapTo(0.85f); flash.animateTo(0f, tween(Motion.SLOW)) }
                                controller.capture()?.let(viewModel::onPicture)
                            }
                        },
                        contentDescription = Strings.takeMealPhoto,
                        enabled = status == CameraStatus.READY && !preparing,
                    )
                    CameraMode.BARCODE -> Spacer(Modifier.size(76.dp))
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    if (mode == CameraMode.BARCODE) RoundIconButton(AppIcons.Keyboard, Strings.typeBarcode, onClick = { typing = true })
                }
            }
        }
    }

    if (typing) {
        BarcodeEntryDialog(
            onConfirm = { code -> typing = false; viewModel.onBarcode(code) },
            onDismiss = { typing = false },
        )
    }
    quantityFor?.let { food ->
        QuantityDialog(
            title = food.name,
            subtitle = food.brand,
            nutrients = food.nutrients,
            servingGramsX100 = food.servingGramsX100,
            servingLabel = food.servingLabel,
            initialGramsX100 = food.servingGramsX100 ?: 100_00L,
            initialMeal = meal,
            confirmLabel = Strings.add,
            onConfirm = { m, grams ->
                quantityFor = null
                viewModel.logProduct(food, m, grams)
            },
            onDismiss = { quantityFor = null },
        )
    }
}

@Composable
private fun ScansLeft(availability: MealScanAvailability) {
    if (!availability.enabled) return
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = Space.xs)) {
        Icon(AppIcons.Sparkle, contentDescription = null, tint = Palette.BronzeLight, modifier = Modifier.size(14.dp))
        Spacer(Modifier.size(Space.xxs))
        Text(Strings.scansLeft(availability.remainingToday), style = MaterialTheme.typography.bodySmall, color = Palette.Mist)
    }
}

@Composable
private fun RoundIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    active: Boolean = false,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(48.dp).clip(CircleShape)
            .background(if (active) Palette.BronzeShadow else Palette.Abyss.copy(alpha = 0.55f)),
    ) {
        Icon(icon, contentDescription = description, tint = if (active) Palette.BronzeLight else Palette.Marble)
    }
}

@Composable
private fun MealMenu(meal: Meal, onPick: (Meal) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(Palette.Abyss.copy(alpha = 0.55f))
                .clickable { open = true }.padding(start = Space.md, end = Space.xs, top = Space.xs, bottom = Space.xs),
        ) {
            Text(Strings.mealName(meal), style = MaterialTheme.typography.labelLarge, color = Palette.Marble)
            Icon(AppIcons.ArrowDown, contentDescription = null, tint = Palette.Mist, modifier = Modifier.size(20.dp))
        }
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Meal.entries.forEach { m ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(Strings.mealName(m)) },
                    onClick = { onPick(m); open = false },
                )
            }
        }
    }
}

@Composable
private fun BoxScope.CameraBlocked(status: CameraStatus, onGallery: () -> Unit, onDescribe: () -> Unit) {
    val openSettings = rememberOpenAppSettings()
    val denied = status == CameraStatus.DENIED
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.align(Alignment.Center).padding(Space.xl).widthIn(max = 420.dp),
    ) {
        Icon(AppIcons.PhotoCamera, contentDescription = null, tint = Palette.Stone, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(Space.md))
        Text(
            if (denied) Strings.cameraDeniedTitle else Strings.cameraUnavailableTitle,
            style = MaterialTheme.typography.titleMedium,
            color = Palette.Marble,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Space.xs))
        Text(
            if (denied) Strings.cameraDeniedText else Strings.cameraUnavailableText,
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.Mist,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Space.lg))
        if (denied) {
            PrimaryButton(Strings.openSettings, openSettings, modifier = Modifier)
            Spacer(Modifier.height(Space.sm))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            SecondaryButton(Strings.fromGallery, onGallery, icon = AppIcons.Image)
            SecondaryButton(Strings.modeDescribe, onDescribe, icon = AppIcons.Notes)
        }
    }
}

@Composable
private fun BarcodePanel(
    state: BarcodeState,
    onAdd: (FoodItem) -> Unit,
    onAnother: () -> Unit,
    onRetry: () -> Unit,
    onCreate: (String?, String?) -> Unit,
    onSearch: () -> Unit,
) {
    OdysseyCard(
        Modifier.fillMaxWidth().padding(horizontal = Space.md).padding(bottom = Space.md).animateContentSize(tween(Motion.MEDIUM)),
        hero = true,
        contentPadding = PaddingValues(Space.lg),
    ) {
        when (state) {
            BarcodeState.Idle -> Unit
            is BarcodeState.Looking -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Barcode, contentDescription = null, tint = Palette.Bronze)
                    Spacer(Modifier.size(Space.sm))
                    Column {
                        Text(Strings.lookingUpProduct, style = MaterialTheme.typography.titleMedium)
                        Text(state.code, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(Space.md))
                SkeletonLine(0.8f, 16.dp)
                Spacer(Modifier.height(Space.xs))
                SkeletonLine(0.5f)
            }
            is BarcodeState.Result -> when (val outcome = state.outcome) {
                is BarcodeOutcome.Found -> {
                    val food = outcome.food
                    Text(food.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    food.brand?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(Space.sm))
                    Per100Line(food.nutrients)
                    Spacer(Modifier.height(Space.lg))
                    PrimaryButton(Strings.addProduct, { onAdd(food) }, icon = AppIcons.Add)
                    GhostButton(Strings.scanAnother, onAnother, modifier = Modifier.align(Alignment.CenterHorizontally))
                }
                is BarcodeOutcome.Incomplete, BarcodeOutcome.NotFound -> {
                    val incomplete = outcome as? BarcodeOutcome.Incomplete
                    Text(
                        if (incomplete != null) Strings.productIncompleteTitle else Strings.productNotFoundTitle,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(Space.xxs))
                    Text(
                        if (incomplete != null) Strings.productIncompleteText(incomplete.name) else Strings.productNotFoundText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(Space.lg))
                    PrimaryButton(Strings.createFood, { onCreate(incomplete?.name, incomplete?.brand) }, icon = AppIcons.Add)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        GhostButton(Strings.scanAnother, onAnother)
                        GhostButton(Strings.searchInstead, onSearch)
                    }
                }
                BarcodeOutcome.Offline, BarcodeOutcome.Unavailable -> {
                    Text(
                        if (outcome == BarcodeOutcome.Offline) Strings.productOffline else Strings.productUnavailable,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(Space.md))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        SecondaryButton(Strings.retry, onRetry, modifier = Modifier.weight(1f))
                        SecondaryButton(Strings.searchInstead, onSearch, modifier = Modifier.weight(1f))
                    }
                    GhostButton(Strings.scanAnother, onAnother, modifier = Modifier.align(Alignment.CenterHorizontally))
                }
            }
        }
    }
}

@Composable
private fun Per100Line(n: Nutrients) {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.md), verticalAlignment = Alignment.Bottom) {
        Column {
            Text("${formatWhole(n.kcalX100)} ${Strings.kcal}", style = MaterialTheme.typography.titleLarge, color = Palette.BronzeLight)
            Text(Strings.per100gValues, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            Strings.macroLine(formatHundredths(n.proteinX100), formatHundredths(n.carbsX100), formatHundredths(n.fatX100)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 2.dp),
        )
    }
}

@Composable
private fun BarcodeEntryDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var code by remember { mutableStateOf("") }
    val valid = isBarcode(code.trim())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Strings.barcodeDialogTitle) },
        text = {
            OutlinedTextField(
                value = code,
                onValueChange = { v -> code = v.filter { it.isDigit() }.take(14) },
                label = { Text(Strings.barcodeDialogHint) },
                isError = code.isNotEmpty() && !valid,
                supportingText = { if (code.length >= 8 && !valid) Text(Strings.barcodeInvalid) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(code.trim()) }, enabled = valid) { Text(Strings.lookUp) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Strings.cancel) } },
    )
}

// ---------------------------------------------------------------- compose: photo + details, or a description

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComposeStep(
    viewModel: MealCaptureViewModel,
    bitmap: ImageBitmap?,
    onBack: () -> Unit,
    onSearchInstead: (Meal) -> Unit,
) {
    val photo by viewModel.photo.collectAsStateWithLifecycle()
    val description by viewModel.description.collectAsStateWithLifecycle()
    val meal by viewModel.meal.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val availability by viewModel.availability.collectAsStateWithLifecycle()
    val hasPhoto = photo != null
    val canSend = (hasPhoto || description.isNotBlank()) && viewModel.canAnalyze

    Scaffold(
        containerColor = Palette.Abyss,
        topBar = {
            TopAppBar(
                title = { Text(if (hasPhoto) Strings.yourMeal else Strings.describeTitle) },
                navigationIcon = { BackButton(onBack) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Palette.Abyss),
            )
        },
        bottomBar = {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = Space.md, vertical = Space.sm)) {
                PrimaryButton(Strings.analyze, viewModel::analyze, enabled = canSend, icon = AppIcons.Sparkle)
            }
        },
    ) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(Space.md),
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = Space.md),
        ) {
            MealChips(meal, viewModel::setMeal)
            if (hasPhoto) {
                Box(Modifier.fillMaxWidth().heightIn(max = 380.dp).aspectRatio(4f / 3f).clip(RoundedCornerShape(Radius.xl)).background(Palette.Hull)) {
                    bitmap?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Space.xs),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(Space.sm),
                    ) {
                        PhotoChip(Strings.removePhoto, viewModel::removePhoto)
                        PhotoChip(Strings.retakePhoto, viewModel::retake)
                    }
                }
            }
            AnimatedVisibility(visible = error != null) {
                Surface(color = Palette.OchreShadow, shape = RoundedCornerShape(Radius.md), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(Space.md)) {
                        Text(error.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = Palette.Marble)
                        GhostButton(Strings.searchInstead, { onSearchInstead(meal) })
                    }
                }
            }
            OutlinedTextField(
                value = description,
                onValueChange = viewModel::setDescription,
                label = { Text(if (hasPhoto) Strings.photoDetailsLabel else Strings.describeLabel) },
                placeholder = { Text(if (hasPhoto) Strings.photoDetailsHint else Strings.describeHint) },
                minLines = if (hasPhoto) 2 else 4,
                maxLines = 8,
                supportingText = {
                    if (description.length > 800) Text("${description.length} / 1000")
                },
                modifier = Modifier.fillMaxWidth(),
            )
            if (!hasPhoto) {
                if (description.isBlank()) {
                    Text(Strings.describeExamplesTitle.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        Strings.describeExamples.forEach { example ->
                            Text(
                                example,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Palette.Mist,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.md))
                                    .border(1.dp, Odyssey.hairline, RoundedCornerShape(Radius.md))
                                    .clickable { viewModel.setDescription(example) }
                                    .padding(horizontal = Space.md, vertical = Space.sm),
                            )
                        }
                    }
                }
                SecondaryButton(Strings.addPhoto, viewModel::retake, icon = AppIcons.PhotoCamera)
            }
            availability?.let { a ->
                if (a.enabled) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Sparkle, contentDescription = null, tint = Palette.Bronze, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.size(Space.xxs))
                        Text(Strings.scansLeft(a.remainingToday), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    Text(Strings.scanDisabled, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
            Text(Strings.scanPrivacy, style = MaterialTheme.typography.bodySmall, color = Palette.Fog)
            Spacer(Modifier.height(Space.md))
        }
    }
}

@Composable
private fun PhotoChip(label: String, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.labelMedium,
        color = Palette.Marble,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Palette.Abyss.copy(alpha = 0.7f))
            .clickable(onClick = onClick).padding(horizontal = Space.sm, vertical = Space.xs),
    )
}

@Composable
private fun MealChips(meal: Meal, onPick: (Meal) -> Unit) {
    val haptics = rememberHaptics()
    Row(horizontalArrangement = Arrangement.spacedBy(Space.xs), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        Meal.entries.forEach { m ->
            FilterChip(
                selected = m == meal,
                onClick = { if (m != meal) haptics.tick(); onPick(m) },
                label = { Text(Strings.mealName(m)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Palette.BronzeShadow,
                    selectedLabelColor = Palette.BronzeLight,
                ),
            )
        }
    }
}

// ---------------------------------------------------------------- analyzing

@Composable
private fun AnalyzingStep(bitmap: ImageBitmap?, description: String, onCancel: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize().background(Palette.Abyss).statusBarsPadding().navigationBarsPadding().padding(Space.lg),
    ) {
        Spacer(Modifier.weight(0.6f))
        if (bitmap != null) {
            Box(
                Modifier.fillMaxWidth().widthIn(max = 420.dp).aspectRatio(1f).clip(RoundedCornerShape(Radius.xl))
                    .background(Palette.Hull),
            ) {
                Image(
                    bitmap, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.82f }.scanSweep(),
                )
                DetectionPins(Modifier.fillMaxSize())
                ViewfinderCorners(Modifier.fillMaxSize().padding(Space.sm))
            }
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp).heightIn(min = 180.dp).clip(RoundedCornerShape(Radius.xl))
                    .background(Odyssey.heroWash).border(1.dp, Palette.BronzeDeep.copy(alpha = 0.55f), RoundedCornerShape(Radius.xl))
                    .scanSweep(grid = true),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(Space.lg)) {
                    Icon(AppIcons.Sparkle, contentDescription = null, tint = Palette.BronzeLight, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.height(Space.sm))
                    Text(
                        "„${description.trim()}”",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Palette.Marble,
                        textAlign = TextAlign.Center,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(Space.xl))
        Text(Strings.analyzingTitle, style = MaterialTheme.typography.titleLarge, color = Palette.Marble)
        Spacer(Modifier.height(Space.md))
        AnalyzingSteps(Strings.analyzingSteps)
        Spacer(Modifier.weight(1f))
        GhostButton(Strings.cancel, onCancel)
    }
}

// ---------------------------------------------------------------- review

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewStep(viewModel: MealCaptureViewModel, bitmap: ImageBitmap?, onBack: () -> Unit) {
    val step by viewModel.step.collectAsStateWithLifecycle()
    val review = step as? CaptureStep.Review ?: return
    val meal by viewModel.meal.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Int?>(null) }
    val totals = review.totals
    val chosen = review.chosen
    val valid = chosen.isNotEmpty() && chosen.all(viewModel::isLoggable)

    Scaffold(
        containerColor = Palette.Abyss,
        topBar = {
            TopAppBar(
                title = { Text(Strings.foundFoods(review.items.size)) },
                navigationIcon = { BackButton(onBack) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Palette.Abyss),
            )
        },
        bottomBar = {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Space.md, vertical = Space.sm)) {
                PrimaryButton(
                    if (chosen.isEmpty()) Strings.nothingSelected else Strings.logToJournal(chosen.size, formatWhole(totals.kcalX100)),
                    viewModel::logSelected,
                    enabled = valid,
                    icon = AppIcons.Check,
                )
            }
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = Space.md, end = Space.md, bottom = Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            item(key = "totals") { TotalsCard(totals, bitmap) }
            review.note?.let { note ->
                item(key = "note") {
                    Row(
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.md)).background(Palette.AegeanShadow).padding(Space.md),
                    ) {
                        Icon(AppIcons.Sparkle, contentDescription = null, tint = Palette.Aegean, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(Space.sm))
                        Text(note, style = MaterialTheme.typography.bodyMedium, color = Palette.AegeanPale)
                    }
                }
            }
            item(key = "meal") { MealChips(meal, viewModel::setMeal) }
            item(key = "hint") {
                Text(Strings.reviewHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            itemsIndexed(review.items, key = { index, _ -> "item-$index" }) { index, item ->
                StaggeredEntrance(index) {
                    EstimateRow(item, onToggle = { viewModel.toggle(index) }, onEdit = { editing = index })
                }
            }
            item(key = "again") {
                GhostButton(Strings.reanalyze, onBack)
            }
        }
    }

    val index = editing
    if (index != null && index in review.items.indices) {
        EstimateSheet(
            food = review.items[index].food,
            isValid = viewModel::isLoggable,
            onSave = { viewModel.edit(index, it); editing = null },
            onDismiss = { editing = null },
        )
    }
}

/** Items arrive one after another, from slightly below. */
@Composable
private fun StaggeredEntrance(index: Int, content: @Composable () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(80L * index.coerceAtMost(8))
        progress.animateTo(1f, tween(Motion.SLOW + 100, easing = Motion.Settle))
    }
    Box(Modifier.graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 24.dp.toPx()
    }) { content() }
}

@Composable
private fun TotalsCard(totals: NutritionTotals, bitmap: ImageBitmap?) {
    OdysseyCard(Modifier.fillMaxWidth(), hero = true, contentPadding = PaddingValues()) {
        if (bitmap != null) {
            Box(Modifier.fillMaxWidth().height(150.dp)) {
                Image(bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Palette.Plank))))
            }
        }
        Column(Modifier.padding(Space.lg)) {
            Row(verticalAlignment = Alignment.Bottom) {
                CountingNumber(
                    formatWhole(totals.kcalX100).toInt(), // same rounding as the button and the day
                    style = MaterialTheme.typography.displaySmall,
                    color = Palette.BronzeLight,
                )
                Text(
                    " ${Strings.kcal}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = Space.xxs),
                )
            }
            Spacer(Modifier.height(Space.md))
            // Each ring: the share of the meal's calories that comes from that macro.
            val p = totals.proteinX100 * 4
            val c = totals.carbsX100 * 4
            val f = totals.fatX100 * 9
            val energy = (p + c + f).coerceAtLeast(1)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                MacroRing(p.toFloat() / energy, "${formatWhole(totals.proteinX100)} g", Strings.protein, Palette.Aegean)
                MacroRing(c.toFloat() / energy, "${formatWhole(totals.carbsX100)} g", Strings.carbs, Palette.AegeanPale)
                MacroRing(f.toFloat() / energy, "${formatWhole(totals.fatX100)} g", Strings.fat, Palette.Mist)
            }
        }
    }
}

@Composable
private fun EstimateRow(item: ScanItem, onToggle: () -> Unit, onEdit: () -> Unit) {
    val portion = NutritionRules.portion(item.food.gramsX100, item.food.nutrients)
    val haptics = rememberHaptics()
    OdysseyCard(
        Modifier.fillMaxWidth().graphicsLayer { alpha = if (item.selected) 1f else 0.55f },
        onClick = onEdit,
        contentPadding = PaddingValues(start = Space.xs, end = Space.md, top = Space.sm, bottom = Space.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { haptics.tick(); onToggle() }) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(26.dp).clip(CircleShape)
                        .then(
                            if (item.selected) Modifier.background(Odyssey.bronzeGradient)
                            else Modifier.border(1.5.dp, Palette.Stone, CircleShape)
                        ),
                ) {
                    if (item.selected) Icon(AppIcons.Check, contentDescription = null, tint = Palette.BronzeInk, modifier = Modifier.size(18.dp))
                }
            }
            Column(Modifier.weight(1f)) {
                Text(item.food.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    "${formatGrams(item.food.gramsX100)} g · " +
                        Strings.macroLine(formatWhole(portion.proteinX100), formatWhole(portion.carbsX100), formatWhole(portion.fatX100)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(formatWhole(portion.kcalX100), style = MaterialTheme.typography.titleMedium)
                Text(Strings.kcal, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Correcting one estimate: the portion first (with quick steps), the values per 100 g on request. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EstimateSheet(
    food: ScannedFood,
    isValid: (ScannedFood) -> Boolean,
    onSave: (ScannedFood) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(food.name) }
    var grams by remember { mutableStateOf(formatHundredths(food.gramsX100)) }
    var kcal by remember { mutableStateOf(formatHundredths(food.nutrients.kcalX100)) }
    var protein by remember { mutableStateOf(formatHundredths(food.nutrients.proteinX100)) }
    var carbs by remember { mutableStateOf(formatHundredths(food.nutrients.carbsX100)) }
    var fat by remember { mutableStateOf(formatHundredths(food.nutrients.fatX100)) }
    var advanced by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()

    val parsed = run {
        val g = parseHundredths(grams)
        val k = parseHundredths(kcal)
        val p = parseHundredths(protein)
        val c = parseHundredths(carbs)
        val f = parseHundredths(fat)
        if (g == null || k == null || p == null || c == null || f == null) null
        else ScannedFood(name.trim(), g, Nutrients(k, p, c, f))
    }
    val valid = parsed != null && isValid(parsed)
    val currentOnSave by rememberUpdatedState(onSave)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Palette.Hull,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(Space.md),
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding()
                .padding(start = Space.lg, end = Space.lg, bottom = Space.xl),
        ) {
            OutlinedTextField(name, { name = it }, label = { Text(Strings.foodName) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text(Strings.portion.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                StepButton(AppIcons.Remove) {
                    parseHundredths(grams)?.let { g -> grams = formatHundredths((g - 10_00).coerceAtLeast(1_00)); haptics.tick() }
                }
                OutlinedTextField(
                    value = grams,
                    onValueChange = { grams = it },
                    suffix = { Text(Strings.grams) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleLarge.copy(textAlign = TextAlign.Center),
                    modifier = Modifier.weight(1f),
                )
                StepButton(AppIcons.Add) {
                    parseHundredths(grams)?.let { g -> grams = formatHundredths((g + 10_00).coerceAtMost(NutritionRules.MAX_GRAMS_X100)); haptics.tick() }
                }
            }
            parsed?.takeIf { it.gramsX100 > 0 }?.let { f ->
                val p = NutritionRules.portion(f.gramsX100, f.nutrients)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${formatWhole(p.kcalX100)} ${Strings.kcal}", style = MaterialTheme.typography.titleLarge, color = Palette.BronzeLight)
                    Spacer(Modifier.size(Space.sm))
                    Text(
                        Strings.macroLine(formatWhole(p.proteinX100), formatWhole(p.carbsX100), formatWhole(p.fatX100)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
            }
            if (!advanced) {
                GhostButton(Strings.showPer100, { advanced = true })
            } else {
                Text(Strings.per100gValues.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    NumberField(kcal, { kcal = it }, Strings.kcal, Modifier.weight(1f))
                    NumberField(protein, { protein = it }, Strings.protein, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    NumberField(carbs, { carbs = it }, Strings.carbs, Modifier.weight(1f))
                    NumberField(fat, { fat = it }, Strings.fat, Modifier.weight(1f))
                }
            }
            if (!valid) {
                Text(Strings.estimateInvalid, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            PrimaryButton(Strings.save, { parsed?.let(currentOnSave) }, enabled = valid)
        }
    }
}

@Composable
private fun StepButton(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(52.dp).clip(CircleShape).border(1.dp, Palette.Stone, CircleShape),
    ) { Icon(icon, contentDescription = null) }
}

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = modifier,
    )
}

// ---------------------------------------------------------------- logged

@Composable
private fun LoggedStep(meal: Meal, onDone: () -> Unit) {
    val haptics = rememberHaptics()
    LaunchedEffect(Unit) {
        haptics.confirm()
        delay(1_100)
        onDone()
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxSize().background(Palette.Abyss),
    ) {
        SuccessMark()
        Spacer(Modifier.height(Space.lg))
        Text(Strings.addedTo(meal), style = MaterialTheme.typography.titleLarge, color = Palette.Marble)
    }
}
