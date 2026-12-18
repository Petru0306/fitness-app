package com.odyssey.fitnessapp.ui.progress

import com.odyssey.fitnessapp.ui.theme.Space
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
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
import com.odyssey.fitnessapp.ui.components.EmptyState
import com.odyssey.fitnessapp.ui.components.OdysseyFilterChip
import com.odyssey.fitnessapp.ui.components.GroupHeader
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
                title = { Text(if (comparing) Strings.compareHint else Strings.photos) },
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
        floatingActionButton = {
            if (comparing) {
                if (selected.size == 2) {
                    Button(onClick = {
                        val (a, b) = selected
                        comparing = false
                        selected = emptyList()
                        onCompare(a, b)
                    }) { Text(Strings.compare) }
                }
            } else {
                Box {
                    FloatingActionButton(onClick = { addMenu = true }) { Icon(AppIcons.Add, contentDescription = Strings.add) }
                    DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(Strings.takePhoto) },
                            leadingIcon = { Icon(AppIcons.PhotoCamera, contentDescription = null) },
                            onClick = {
                                addMenu = false
                                cameraAccess({ camera.launch() }, { cameraDenied = true })
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(Strings.pickPhoto) },
                            leadingIcon = { Icon(AppIcons.Image, contentDescription = null) },
                            onClick = { addMenu = false; gallery.launch() },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (viewModel.saving || viewModel.failed) {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        if (viewModel.saving) Strings.photoProcessing else Strings.photoFailed,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = Space.md, vertical = Space.xs),
                    )
                }
            }
            val all = photos.orEmpty()
            if (photos != null && all.isEmpty()) {
                EmptyState(Strings.noPhotos, title = Strings.noPhotosTitle, art = AppIcons.PhotoCamera)
                return@Column
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Space.md, vertical = Space.xs),
            ) {
                OdysseyFilterChip(selected = poseFilter == null, onClick = { poseFilter = null }, label = Strings.allPoses)
                Pose.entries.forEach { pose ->
                    OdysseyFilterChip(selected = poseFilter == pose, onClick = { poseFilter = pose }, label = Strings.poseName(pose.wire))
                }
            }
            val visible = all.filter { poseFilter == null || it.pose == poseFilter }
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(start = 2.dp, end = 2.dp, bottom = 88.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                visible.groupBy { it.takenOn }.forEach { (day, onDay) ->
                    item(key = "day-$day", span = { GridItemSpan(maxLineSpan) }) {
                        // A group of the grid: the grid's own 2dp inset brings it to the screen keyline.
                        GroupHeader(
                            day.dayLabel(today),
                            padding = PaddingValues(start = Space.screen - 2.dp, end = Space.screen, top = Space.sm, bottom = Space.xxs),
                        )
                    }
                    items(onDay, key = { it.id }) { photo ->
                        val isSelected = photo.id in selected
                        Box(
                            Modifier.aspectRatio(3f / 4f)
                                .clickable {
                                    if (!comparing) {
                                        onOpen(photo.id)
                                    } else {
                                        selected = when {
                                            isSelected -> selected - photo.id
                                            selected.size < 2 -> selected + photo.id
                                            else -> listOf(selected.last(), photo.id)
                                        }
                                    }
                                }
                                .then(if (isSelected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary) else Modifier),
                        ) {
                            PhotoImage(photo.id, viewModel::thumbnail, ContentScale.Crop, Modifier.fillMaxSize())
                            // A scrim keeps the label readable on any picture.
                            Surface(
                                color = Color.Black.copy(alpha = 0.55f),
                                contentColor = Color.White,
                                shape = RoundedCornerShape(4.dp),
                                modifier = Modifier.align(Alignment.BottomStart).padding(Space.xxs),
                            ) {
                                Text(
                                    Strings.poseName(photo.pose.wire) + if (photo.uploadPending) " · " + Strings.photoNotUploaded else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = Space.xxs, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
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
                    Text(Strings.day, modifier = Modifier.weight(1f))
                    DayStepper(day, today, onChange = { day = it })
                }
                Text(Strings.pose, modifier = Modifier.padding(top = Space.xs, bottom = Space.xxs))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.xs), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    Pose.entries.forEach { option ->
                        OdysseyFilterChip(selected = pose == option, onClick = { pose = option }, label = Strings.poseName(option.wire))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(day, pose) }) { Text(Strings.save) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Strings.cancel) } },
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
