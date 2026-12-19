package com.odyssey.fitnessapp.ui.components

import com.odyssey.fitnessapp.ui.theme.Space
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Radius
import androidx.compose.foundation.border
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Spacer
import com.odyssey.fitnessapp.ui.theme.TabularNumbers
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.SingletonImageLoader
import com.odyssey.fitnessapp.data.repository.ExerciseGuide
import com.odyssey.fitnessapp.domain.ExerciseProfile
import com.odyssey.fitnessapp.domain.TrainingGuidance
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.theme.Odyssey
import com.odyssey.fitnessapp.domain.BodyArea
import kotlinx.coroutines.delay

/** The library's photos are 3:2 (850 x 567). */
private const val FRAME_ASPECT = 3f / 2f
private const val HOLD_MILLIS = 900L
private const val FADE_MILLIS = 450
private const val SLOW_LOAD_MILLIS = 6_000L
/** About 70 characters of body text: the longest comfortable line on a tablet. */
private val READABLE_WIDTH = 560.dp

/** How far one picture of the exercise got. */
private enum class FrameLoad { LOADING, READY, FAILED }

private fun AsyncImagePainter.State.toFrameLoad(): FrameLoad = when (this) {
    is AsyncImagePainter.State.Success -> FrameLoad.READY
    is AsyncImagePainter.State.Error -> FrameLoad.FAILED
    else -> FrameLoad.LOADING
}

/**
 * The exercise "animation": its start and end photos (same camera, same framing) shown one after
 * the other with a crossfade, in a loop. Both frames stay composed and only the second one's alpha
 * changes, so nothing is reloaded or re-laid out per cycle. Tap to pause / resume.
 *
 * It only counts as an animation (tap target + pause button) once both frames are actually on
 * screen. Underneath lies the small [thumbnailUrl]: when the frames can't load (offline, never
 * downloaded) but the list already cached it, it stays as a still picture. With neither, the box
 * says so with the exercise glyph instead of staying an empty grey card. One frame is shown still;
 * no frames (custom exercise) shows the glyph alone.
 */
@Composable
fun ExerciseAnimation(
    frameUrls: List<String>,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    thumbnailUrl: String? = null,
) {
    var playing by rememberSaveable { mutableStateOf(true) }
    var first by remember(frameUrls) { mutableStateOf(FrameLoad.LOADING) }
    var last by remember(frameUrls) { mutableStateOf(FrameLoad.LOADING) }
    var thumbnail by remember(thumbnailUrl) {
        mutableStateOf(if (thumbnailUrl == null) FrameLoad.FAILED else FrameLoad.LOADING)
    }
    val second = remember(frameUrls) { Animatable(0f) }
    val animated = frameUrls.size > 1 && first == FrameLoad.READY && last == FrameLoad.READY
    // A network that hangs instead of failing (Wi-Fi without internet) would otherwise leave an empty box.
    var slow by remember(frameUrls) { mutableStateOf(false) }
    LaunchedEffect(frameUrls) {
        delay(SLOW_LOAD_MILLIS)
        slow = true
    }
    // Nothing to look at: the frames failed (or are stuck) and there is no cached still on screen either.
    val unavailable = frameUrls.isNotEmpty() && first != FrameLoad.READY && thumbnail != FrameLoad.READY &&
        (first == FrameLoad.FAILED || slow)

    LaunchedEffect(frameUrls, playing, animated) {
        if (!animated || !playing) return@LaunchedEffect
        while (true) {
            delay(HOLD_MILLIS)
            second.animateTo(1f, tween(FADE_MILLIS, easing = FastOutSlowInEasing))
            delay(HOLD_MILLIS)
            second.animateTo(0f, tween(FADE_MILLIS, easing = FastOutSlowInEasing))
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(FRAME_ASPECT)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(
                if (animated) {
                    Modifier.clickable(
                        role = Role.Button,
                        onClickLabel = if (playing) Strings.pauseAnimation else Strings.playAnimation,
                    ) { playing = !playing }
                } else {
                    Modifier
                },
            ),
    ) {
        if (frameUrls.isEmpty()) {
            Icon(AppIcons.Fitness, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(48.dp))
            return@Box
        }
        // The cached still goes first, so the frames cover it as soon as they arrive (same 3:2 framing).
        if (thumbnailUrl != null && first != FrameLoad.READY) {
            AsyncImage(
                model = thumbnailUrl,
                contentDescription = if (first == FrameLoad.FAILED) contentDescription else null,
                contentScale = ContentScale.Fit,
                onState = { thumbnail = it.toFrameLoad() },
                modifier = Modifier.fillMaxSize(),
            )
        }
        AsyncImage(
            model = frameUrls[0],
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            onState = { first = it.toFrameLoad() },
            modifier = Modifier.fillMaxSize(),
        )
        if (frameUrls.size > 1) {
            AsyncImage(
                model = frameUrls[1],
                contentDescription = null,
                contentScale = ContentScale.Fit,
                onState = { last = it.toFrameLoad() },
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (animated) second.value else 0f },
            )
        }
        if (unavailable) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Space.xs),
                modifier = Modifier.padding(Space.lg),
            ) {
                Icon(AppIcons.Fitness, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(40.dp))
                Text(Strings.mediaUnavailable, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else if (animated) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                modifier = Modifier.align(Alignment.BottomEnd).padding(Space.xs),
            ) {
                Icon(
                    if (playing) AppIcons.Pause else AppIcons.Play,
                    contentDescription = null,
                    modifier = Modifier.padding(6.dp).size(18.dp),
                )
            }
        }
    }
}

/**
 * Small square preview for exercise lists. Without a picture (your own exercises) it is a designed
 * tile, not a missing image: a dark Hull tile with a fine bronze edge and, in bronze, the initial of
 * [label] (the exercise's name) — or the dumbbell glyph when there is no label.
 */
@Composable
fun ExerciseThumbnail(url: String?, modifier: Modifier = Modifier, size: Dp = 48.dp, label: String? = null) {
    val shape = RoundedCornerShape(Radius.sm)
    if (url == null) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(Palette.Hull)
                .border(1.dp, Palette.BronzeDeep.copy(alpha = 0.6f), shape),
        ) {
            val initial = label?.trim()?.firstOrNull()?.uppercaseChar()
            if (initial != null) {
                Text(initial.toString(), style = MaterialTheme.typography.titleMedium, color = Palette.BronzeLight)
            } else {
                Icon(AppIcons.Fitness, contentDescription = null, tint = Palette.Bronze, modifier = Modifier.size(size / 2))
            }
        }
        return
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

/**
 * Downloads [urls] into the image disk cache while there is a connection, so the exercises of a
 * workout can still be looked up in a gym without signal. Kept out of the memory cache.
 */
@Composable
fun PrefetchImages(urls: List<String>) {
    val context = LocalPlatformContext.current
    LaunchedEffect(urls) {
        val loader = SingletonImageLoader.get(context)
        urls.forEach { url ->
            loader.enqueue(ImageRequest.Builder(context).data(url).memoryCachePolicy(CachePolicy.DISABLED).build())
        }
    }
}

/**
 * The line under an exercise's name: what it works and what kind of training it is —
 * "Spate · Strongman". Null when neither is known (an exercise of your own without a group).
 */
fun exerciseOverline(muscleGroupName: String?, category: String?): String? =
    listOfNotNull(muscleGroupName?.let(Strings::muscleGroup), category?.let(Strings::category))
        .joinToString(" · ")
        .ifEmpty { null }

/**
 * The exercise's facts, each with its name — "Echipament: Altele", "Nivel: Intermediar" — instead
 * of a row of look-alike tags that mixed kinds. The category is not here: it is in [exerciseOverline].
 */
fun exerciseFacts(guide: ExerciseGuide): List<Pair<String, String>> = listOfNotNull(
    guide.equipment?.let { Strings.guideEquipment to Strings.equipment(it) },
    guide.level?.let { Strings.guideLevel to Strings.level(it) },
    guide.mechanic?.let { Strings.guideMechanic to Strings.mechanic(it) },
    guide.force?.let { Strings.guideForce to Strings.force(it) },
)

/** Animation, facts, muscles and steps of a library exercise: shared by its page and the workout sheet. */
@Composable
fun ExerciseGuideContent(name: String, guide: ExerciseGuide, modifier: Modifier = Modifier) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm), modifier = modifier.fillMaxWidth()) {
        ExerciseAnimation(guide.frameUrls, contentDescription = name, thumbnailUrl = guide.thumbnailUrl)

        // A small two-column table of named facts, in the same caption-over-value form as the
        // muscles under it — one way of labelling things on the whole page.
        exerciseFacts(guide).chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.md), modifier = Modifier.fillMaxWidth()) {
                pair.forEach { (label, value) -> LabeledLine(label, value, Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        if (guide.primaryMuscles.isNotEmpty()) {
            LabeledLine(Strings.primaryMuscles, guide.primaryMuscles.joinToString(", ", transform = Strings::muscle))
        }
        if (guide.secondaryMuscles.isNotEmpty()) {
            LabeledLine(Strings.secondaryMuscles, guide.secondaryMuscles.joinToString(", ", transform = Strings::muscle))
        }

        if (guide.instructions.isNotEmpty()) {
            // A section of the page, labelled like the others on it ("RECORDURI PERSONALE", "ISTORIC RECENT").
            SectionHeader(Strings.howTo, Modifier.padding(top = Space.xs))
            // Reading text: body size with a roomy line height, a clear gap between steps (more than
            // between the lines of one step), and on wide screens a cap on the line length.
            val step = MaterialTheme.typography.bodyMedium.copy(lineHeight = MaterialTheme.typography.bodyLarge.lineHeight)
            Column(verticalArrangement = Arrangement.spacedBy(Space.md), modifier = Modifier.widthIn(max = READABLE_WIDTH)) {
                guide.instructions.forEachIndexed { index, text ->
                    Row {
                        Text(
                            "${index + 1}.",
                            style = step.merge(TabularNumbers),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.width(28.dp),
                        )
                        Text(text, style = step, modifier = Modifier.weight(1f))
                    }
                }
            }
            Text(Strings.instructionsInEnglish, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * An exercise's name as the way into its info: the whole title is the touch target, and the icon
 * tells that it opens something. The icon sits at the end of the title area — the same x on every
 * card, right before the card's own actions — instead of trailing names of different lengths.
 * Used on the cards of the routine editor and the active workout.
 *
 * A long name wraps; the icon stays on its first line (as the card's other controls do, see
 * [exerciseTitleFirstLineOffset]) instead of floating in the middle of the block.
 */
@Composable
fun ExerciseTitle(name: String, onInfo: () -> Unit, modifier: Modifier = Modifier, subtitle: String? = null) {
    val line = with(LocalDensity.current) { MaterialTheme.typography.titleMedium.lineHeight.toDp() }
    Row(
        verticalAlignment = Alignment.Top,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClickLabel = Strings.exerciseInfo, onClick = onInfo)
            .padding(vertical = Space.xs),
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(start = Space.xs).height(line)) {
            Icon(
                AppIcons.Info,
                contentDescription = Strings.exerciseInfo,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * How far down to place an [ExerciseTitle] in a top-aligned row of 48dp controls so that its first
 * line is centred on theirs: half a control, minus half a line, minus the title's own padding.
 * Follows the system font size (a bigger line needs less offset; never negative).
 */
@Composable
fun exerciseTitleFirstLineOffset(control: Dp = 48.dp): Dp {
    val line = with(LocalDensity.current) { MaterialTheme.typography.titleMedium.lineHeight.toDp() }
    return ((control - line) / 2 - Space.xs).coerceAtLeast(0.dp)
}

/** The exercise loads areas the user marked as sensitive: a word of caution, not a ban. */
@Composable
fun AreaWarning(areas: List<BodyArea>, modifier: Modifier = Modifier) {
    Surface(color = Odyssey.warningContainer, shape = MaterialTheme.shapes.medium, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.md), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
            Text(Strings.areaWarningTitle(areas), style = MaterialTheme.typography.titleSmall, color = Odyssey.warning)
            Text(Strings.areaWarningText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** The recommended sets × reps and rest for this kind of exercise (custom ones: from the muscle group). */
@Composable
fun RecommendationCard(profile: ExerciseProfile, modifier: Modifier = Modifier) {
    val recommendation = TrainingGuidance.recommendation(profile) ?: return
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium, modifier = modifier.fillMaxWidth()) {
        // Same Space.md inset as every card, so its text lines up with the content of the other cards.
        Column(Modifier.padding(Space.md), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
            Text(Strings.recommendedTitle, style = MaterialTheme.typography.labelMedium)
            Text(Strings.recommended(recommendation), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(Strings.recommendedExplanation, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun LabeledLine(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        FieldCaption(label)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
