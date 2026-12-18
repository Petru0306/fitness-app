package com.odyssey.fitnessapp.ui.progress

import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Radius
import com.odyssey.fitnessapp.ui.theme.Space
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.auth.AuthRepository
import com.odyssey.fitnessapp.data.remote.ApiException
import com.odyssey.fitnessapp.data.repository.PhotoRepository
import com.odyssey.fitnessapp.data.repository.ProgressPhotoItem
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.domain.Pose
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.ConfirmDialog
import com.odyssey.fitnessapp.ui.components.DayStepper
import com.odyssey.fitnessapp.ui.components.EditDialogButtons
import com.odyssey.fitnessapp.ui.components.EmptyState
import com.odyssey.fitnessapp.ui.components.FieldCaption
import com.odyssey.fitnessapp.ui.components.GroupHeader
import com.odyssey.fitnessapp.ui.components.GroupedRow
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.OdysseyFilterChip
import com.odyssey.fitnessapp.ui.components.OdysseySegmented
import com.odyssey.fitnessapp.ui.components.PrimaryButton
import com.odyssey.fitnessapp.ui.components.SectionLabel
import com.odyssey.fitnessapp.ui.components.StatusStrip
import com.odyssey.fitnessapp.ui.components.dayLabel
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.delete
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberCameraPickerLauncher
import com.odyssey.fitnessapp.ui.platform.rememberCameraAccess
import com.odyssey.fitnessapp.ui.platform.rememberOpenAppSettings
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.readBytes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.decodeToImageBitmap

class PhotosViewModel(
    private val photos: PhotoRepository,
    private val auth: AuthRepository,
    private val sync: SyncCoordinator,
    val today: () -> LocalDate,
) : ViewModel() {
    val all: StateFlow<List<ProgressPhotoItem>?> = photos.observePhotos()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** A picture being prepared (resized, re-encoded) and saved. */
    var saving by mutableStateOf(false)
        private set

    var failed by mutableStateOf(false)
        private set

    fun add(picture: ByteArray, takenOn: LocalDate, pose: Pose) {
        viewModelScope.launch {
            saving = true
            failed = false
            try {
                photos.add(picture, takenOn, pose)
                sync.requestSync()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Not a decodable image (or storage failed): nothing was saved.
                failed = true
            } finally {
                saving = false
            }
        }
    }

    fun update(id: String, takenOn: LocalDate, pose: Pose) {
        viewModelScope.launch {
            photos.update(id, takenOn, pose)
            sync.requestSync()
        }
    }

    fun delete(id: String, onDone: () -> Unit) {
        viewModelScope.launch {
            photos.delete(id)
            sync.requestSync()
            onDone()
        }
    }

    suspend fun thumbnail(id: String): PhotoLoad = load { photos.thumbnail(id) }

    suspend fun original(id: String): PhotoLoad = load { photos.original(id) }

    private suspend fun load(block: suspend () -> ByteArray?): PhotoLoad = try {
        val bytes = block()
        if (bytes == null) PhotoLoad.NotUploaded else withContext(Dispatchers.Default) { PhotoLoad.Loaded(bytes.decodeToImageBitmap()) }
    } catch (e: ApiException.Unauthorized) {
        auth.onUnauthorized()
        PhotoLoad.Offline
    } catch (e: ApiException) {
        PhotoLoad.Offline
    }
}

sealed interface PhotoLoad {
    data object Loading : PhotoLoad
    data class Loaded(val bitmap: ImageBitmap) : PhotoLoad
    /** Taken on another device that hasn't uploaded it yet. */
    data object NotUploaded : PhotoLoad
    data object Offline : PhotoLoad
}

@Composable
private fun PhotoImage(
    id: String,
    load: suspend (String) -> PhotoLoad,
    contentScale: ContentScale,
    modifier: Modifier = Modifier,
    showReasons: Boolean = false,
) {
    val state by produceState<PhotoLoad>(PhotoLoad.Loading, id) { value = load(id) }
    Box(modifier, contentAlignment = Alignment.Center) {
        when (val s = state) {
            PhotoLoad.Loading -> CircularProgressIndicator(Modifier.size(24.dp))
            is PhotoLoad.Loaded -> Image(s.bitmap, contentDescription = null, contentScale = contentScale, modifier = Modifier.fillMaxSize())
            PhotoLoad.NotUploaded, PhotoLoad.Offline -> {
                if (showReasons) {
                    Text(
                        if (s == PhotoLoad.NotUploaded) Strings.photoUnavailable else Strings.photoOffline,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(Space.lg),
                    )
                } else {
                    Icon(AppIcons.Image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ grid

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotosScreen(
    viewModel: PhotosViewModel,
    onOpen: (String) -> Unit,
    onCompare: (String, String) -> Unit,
    onBack: () -> Unit,
) {
    val photos by viewModel.all.collectAsStateWithLifecycle()
    var poseFilter by remember { mutableStateOf<Pose?>(null) }
    var comparing by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(listOf<String>()) }
    var addMenu by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<ByteArray?>(null) }
    val scope = rememberCoroutineScope()
    val today = viewModel.today()

    fun receive(file: PlatformFile?, temporary: Boolean) {
        if (file == null) return
        scope.launch {
            picked = runCatching { file.readBytes() }.getOrNull()
            // The camera writes a full-size copy to the cache; only the prepared one is kept.
            if (temporary) runCatching { file.delete(mustExist = false) }
        }
    }
    val camera = rememberCameraPickerLauncher { receive(it, temporary = true) }
    val gallery = rememberFilePickerLauncher(type = FileKitType.Image) { receive(it, temporary = false) }
    // The app declares the camera permission (for its own camera); Android then refuses to open the
    // system camera for it until that permission is granted.
    val cameraAccess = rememberCameraAccess()
    val openSettings = rememberOpenAppSettings()
    var cameraDenied by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (comparing) Strings.compare else Strings.photos) },
                navigationIcon = {
                    if (comparing) {
                        IconButton(onClick = { comparing = false; selected = emptyList() }) {
                            Icon(AppIcons.Close, contentDescription = Strings.cancel)
                        }
                    } else {
                        BackButton(onBack)
                    }
                },
                actions = {
                    if (!comparing && (photos?.size ?: 0) >= 2) {
                        IconButton(onClick = { comparing = true }) { Icon(AppIcons.Compare, contentDescription = Strings.compare) }
                    }
                },
            )
        },
        bottomBar = {
            // While comparing, the screen's one action is at the bottom, waiting for the second photo.
            if (comparing) {
                PrimaryButton(
                    Strings.compare,
                    {
                        val (a, b) = selected
                        comparing = false
                        selected = emptyList()
                        onCompare(a, b)
                    },
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Space.screen, vertical = Space.sm),
                    enabled = selected.size == 2,
                    icon = AppIcons.Compare,
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (viewModel.saving) {
                StatusStrip(Strings.photoProcessing, AppIcons.Image)
            } else if (viewModel.failed) {
                StatusStrip(Strings.photoFailed, AppIcons.Warning, warning = true)
            }
            val all = photos
            if (all == null) {
                Loading()
                return@Column
            }
            if (all.isEmpty()) {
                EmptyState(
                    Strings.noPhotos,
                    title = Strings.noPhotosTitle,
                    actionLabel = Strings.addPhoto,
                    onAction = { addMenu = true },
                    art = AppIcons.PhotoCamera,
                )
                return@Column
            }
            val visible = all.filter { poseFilter == null || it.pose == poseFilter }
            val wholeLine: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
            // On the screen keyline like every list: the button, the angles, then the days with their photos.
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(start = Space.screen, end = Space.screen, top = Space.xs, bottom = Space.section),
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "add", span = wholeLine) {
                    if (comparing) {
                        Text(
                            Strings.compareHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        PrimaryButton(Strings.addPhoto, { addMenu = true }, loading = viewModel.saving, icon = AppIcons.Add)
                    }
                }
                item(key = "poses", span = wholeLine) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Space.xs),
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    ) {
                        OdysseyFilterChip(selected = poseFilter == null, onClick = { poseFilter = null }, label = Strings.allPoses)
                        Pose.entries.forEach { pose ->
                            OdysseyFilterChip(selected = poseFilter == pose, onClick = { poseFilter = pose }, label = Strings.poseName(pose.wire))
                        }
                    }
                }
                if (visible.isEmpty()) {
                    item(key = "none", span = wholeLine) { EmptyState(Strings.noPhotosForPose, art = AppIcons.PhotoCamera) }
                }
                visible.groupBy { it.takenOn }.forEach { (day, onDay) ->
                    item(key = "day-$day", span = wholeLine) {
                        GroupHeader(day.dayLabel(today), padding = PaddingValues(top = Space.xs))
                    }
                    items(onDay, key = { it.id }) { photo ->
                        val isSelected = photo.id in selected
                        PhotoTile(
                            photo = photo,
                            load = viewModel::thumbnail,
                            selected = isSelected.takeIf { comparing },
                            onClick = {
                                if (!comparing) {
                                    onOpen(photo.id)
                                } else {
                                    selected = when {
                                        isSelected -> selected - photo.id
                                        selected.size < 2 -> selected + photo.id
                                        else -> listOf(selected.last(), photo.id)
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    if (addMenu) {
        AddPhotoSheet(
            onCamera = {
                addMenu = false
                cameraAccess({ camera.launch() }, { cameraDenied = true })
            },
            onGallery = {
                addMenu = false
                gallery.launch()
            },
            onDismiss = { addMenu = false },
        )
    }
    if (cameraDenied) {
        ConfirmDialog(
            title = Strings.cameraDeniedTitle,
            text = Strings.cameraDeniedText,
            confirmLabel = Strings.openSettings,
            onConfirm = { cameraDenied = false; openSettings() },
            onDismiss = { cameraDenied = false },
            destructive = false,
        )
    }
    picked?.let { picture ->
        PhotoDetailsDialog(
            initialDay = today,
            initialPose = Pose.FRONT,
            today = today,
            onSave = { day, pose ->
                picked = null
                viewModel.add(picture, day, pose)
            },
            onDismiss = { picked = null },
        )
    }
}

/**
 * One photo of the grid, named by its angle. [selected] is null outside comparing; while comparing,
 * a chosen photo gets a bronze edge and a check, so the choice isn't told by colour alone.
 */
@Composable
private fun PhotoTile(photo: ProgressPhotoItem, load: suspend (String) -> PhotoLoad, selected: Boolean?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Radius.md)
    Box(
        Modifier.aspectRatio(3f / 4f)
            .clip(shape)
            .background(Palette.Hull)
            .then(
                if (selected == null) Modifier.clickable(onClick = onClick)
                else Modifier.toggleable(value = selected, role = Role.Checkbox, onValueChange = { onClick() }),
            ),
    ) {
        PhotoImage(photo.id, load, ContentScale.Crop, Modifier.fillMaxSize())
        // A scrim keeps the label readable on any picture.
        Surface(
            color = Palette.Abyss.copy(alpha = 0.7f),
            contentColor = Palette.Marble,
            shape = RoundedCornerShape(Radius.sm),
            modifier = Modifier.align(Alignment.BottomStart).padding(Space.xxs),
        ) {
            Text(
                Strings.poseName(photo.pose.wire) + if (photo.uploadPending) " · " + Strings.photoNotUploaded else "",
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = Space.xs, vertical = 2.dp),
            )
        }
        if (selected == true) {
            Box(Modifier.matchParentSize().border(3.dp, Palette.Bronze, shape))
            Icon(
                AppIcons.Check,
                contentDescription = null,
                tint = Palette.BronzeInk,
                modifier = Modifier.align(Alignment.TopEnd).padding(Space.xs).size(24.dp)
                    .background(Palette.Bronze, CircleShape).padding(Space.xxs),
            )
        }
    }
}

/** Where a new photo comes from: the camera or the gallery. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddPhotoSheet(onCamera: () -> Unit, onGallery: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState()) {
        Column(Modifier.padding(start = Space.screen, end = Space.screen, bottom = Space.section)) {
            SectionLabel(Strings.addPhoto, Modifier.padding(bottom = Space.xs))
            SourceRow(AppIcons.PhotoCamera, Strings.takePhoto, first = true, last = false, onClick = onCamera)
            SourceRow(AppIcons.Image, Strings.pickPhoto, first = false, last = true, onClick = onGallery)
        }
    }
}

@Composable
private fun SourceRow(icon: ImageVector, label: String, first: Boolean, last: Boolean, onClick: () -> Unit) {
    GroupedRow(first, last, onClick = onClick) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = Space.sm))
    }
}

@Composable
private fun PhotoDetailsDialog(
    initialDay: LocalDate,
    initialPose: Pose,
    today: LocalDate,
    onSave: (LocalDate, Pose) -> Unit,
    onDismiss: () -> Unit,
) {
    var day by remember { mutableStateOf(initialDay) }
    var pose by remember { mutableStateOf(initialPose) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Strings.photoDetails) },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FieldCaption(Strings.day, Modifier.weight(1f))
                    DayStepper(day, today, onChange = { day = it })
                }
                FieldCaption(Strings.pose, Modifier.padding(top = Space.xs, bottom = Space.xxs))
                OdysseySegmented(
                    options = Pose.entries.map { Strings.poseName(it.wire) },
                    selectedIndex = pose.ordinal,
                    onSelect = { pose = Pose.entries[it] },
                )
            }
        },
        confirmButton = { EditDialogButtons(onSave = { onSave(day, pose) }, onDismiss = onDismiss) },
    )
}

// ------------------------------------------------------------------ one photo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoViewScreen(viewModel: PhotosViewModel, photoId: String, onBack: () -> Unit) {
    val all by viewModel.all.collectAsStateWithLifecycle()
    val photo = all?.firstOrNull { it.id == photoId }
    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val today = viewModel.today()

    LaunchedEffect(all, photo) { if (all != null && photo == null) onBack() }
    if (photo == null) return

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("${photo.takenOn.dayLabel(today)} · ${Strings.poseName(photo.pose.wire)}") },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    IconButton(onClick = { editing = true }) { Icon(AppIcons.Edit, contentDescription = Strings.edit) }
                    IconButton(onClick = { deleting = true }) { Icon(AppIcons.Delete, contentDescription = Strings.delete) }
                },
            )
        },
    ) { padding ->
        PhotoImage(photo.id, viewModel::original, ContentScale.Fit, Modifier.fillMaxSize().padding(padding), showReasons = true)
    }

    if (editing) {
        PhotoDetailsDialog(
            initialDay = photo.takenOn,
            initialPose = photo.pose,
            today = today,
            onSave = { day, pose ->
                editing = false
                viewModel.update(photo.id, day, pose)
            },
            onDismiss = { editing = false },
        )
    }
    if (deleting) {
        ConfirmDialog(
            title = Strings.deletePhotoTitle,
            text = Strings.deletePhotoText,
            confirmLabel = Strings.delete,
            onConfirm = {
                deleting = false
                viewModel.delete(photo.id, onBack)
            },
            onDismiss = { deleting = false },
        )
    }
}

// ------------------------------------------------------------------ side by side

/** Two photos next to each other, the older one on the left. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoCompareScreen(viewModel: PhotosViewModel, firstId: String, secondId: String, onBack: () -> Unit) {
    val all by viewModel.all.collectAsStateWithLifecycle()
    val pair = listOfNotNull(all?.firstOrNull { it.id == firstId }, all?.firstOrNull { it.id == secondId })
        .sortedBy { it.takenOn }
    val today = viewModel.today()

    LaunchedEffect(all, pair.size) { if (all != null && pair.size < 2) onBack() }
    if (pair.size < 2) return
    val (older, newer) = pair

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(Strings.daysApart(newer.takenOn.toEpochDays().minus(older.takenOn.toEpochDays()).toInt())) },
                navigationIcon = { BackButton(onBack) },
            )
        },
    ) { padding ->
        Row(Modifier.fillMaxSize().padding(padding), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            listOf(older, newer).forEach { photo ->
                Column(Modifier.weight(1f).fillMaxSize()) {
                    Text(
                        photo.takenOn.dayLabel(today),
                        style = MaterialTheme.typography.titleSmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = Space.xs),
                    )
                    PhotoImage(photo.id, viewModel::original, ContentScale.Fit, Modifier.fillMaxWidth().weight(1f), showReasons = true)
                    Text(
                        Strings.poseName(photo.pose.wire),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = Space.xs),
                    )
                }
            }
        }
    }
}
