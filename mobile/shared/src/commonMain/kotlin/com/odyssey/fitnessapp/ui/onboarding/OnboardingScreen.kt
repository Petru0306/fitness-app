package com.odyssey.fitnessapp.ui.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.GhostButton
import com.odyssey.fitnessapp.ui.components.MeanderBand
import com.odyssey.fitnessapp.ui.components.PrimaryButton
import com.odyssey.fitnessapp.ui.components.Wordmark
import com.odyssey.fitnessapp.ui.theme.LocalReducedMotion
import com.odyssey.fitnessapp.ui.theme.Motion
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Space
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

private class Page(val title: String, val text: String, val icon: ImageVector?)

private val pages = listOf(
    Page(Strings.onboardingTrainTitle, Strings.onboardingTrainText, null),
    Page(Strings.onboardingFuelTitle, Strings.onboardingFuelText, AppIcons.Amphora),
    Page(Strings.onboardingVoyageTitle, Strings.onboardingVoyageText, AppIcons.Sail),
)

/**
 * Three pages before the first sign-in: what the app does, in the voice of the voyage. Skippable
 * from the first page; seen once per device.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == pages.lastIndex
    val reducedMotion = LocalReducedMotion.current
    val goTo: (Int) -> Unit = { page ->
        scope.launch { if (reducedMotion) pager.scrollToPage(page) else pager.animateScrollToPage(page) }
    }
    // Back walks the pages backwards, as the swipe does; from the first page it leaves as usual.
    BackHandler(enabled = pager.currentPage > 0) { goTo(pager.currentPage - 1) }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            // "Sari peste" ends on the same Space.lg edge as the band and the button below: the
            // text button's own 12dp inset + Space.sm here = Space.lg.
            Row(Modifier.fillMaxWidth().padding(horizontal = Space.sm), horizontalArrangement = Arrangement.End) {
                if (!last) GhostButton(Strings.skip, onDone)
                else Spacer(Modifier.height(Space.xxl))
            }
            HorizontalPager(pager, modifier = Modifier.weight(1f)) { index ->
                val page = pages[index]
                // Pages slide and fade a little slower than the finger: depth without effects.
                val offset = (pager.currentPage - index + pager.currentPageOffsetFraction).absoluteValue
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxSize().padding(horizontal = Space.xl)
                        .graphicsLayer { alpha = 1f - offset.coerceIn(0f, 1f) * 0.6f },
                ) {
                    Box(Modifier.widthIn(max = 420.dp), contentAlignment = Alignment.Center) {
                        if (page.icon == null) {
                            Wordmark(helmetSize = 120.dp)
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(120.dp).clip(CircleShape).background(Palette.BronzeShadow),
                            ) {
                                Icon(page.icon, contentDescription = null, tint = Palette.Bronze, modifier = Modifier.size(56.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(Space.xl))
                    Text(page.title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(Space.sm))
                    Text(
                        page.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(max = 420.dp),
                    )
                }
            }
            // The band, the dots and the button share one edge (Space.lg), the bottom block's keyline.
            MeanderBand(Modifier.padding(horizontal = Space.lg), height = 8.dp)
            Spacer(Modifier.height(Space.lg))
            Row(
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
                // The dots are one fact for a screen reader: "Pagina 2 din 3".
                modifier = Modifier.align(Alignment.CenterHorizontally).clearAndSetSemantics {
                    contentDescription = Strings.onboardingPage(pager.currentPage + 1, pages.size)
                },
            ) {
                pages.indices.forEach { i ->
                    val selected = i == pager.currentPage
                    val width by animateDpAsState(if (selected) 24.dp else 8.dp, tween(Motion.MEDIUM, easing = Motion.Settle))
                    val color by animateColorAsState(if (selected) Palette.Bronze else Palette.Rope, tween(Motion.MEDIUM))
                    Box(Modifier.size(width = width, height = 8.dp).clip(CircleShape).background(color))
                }
            }
            Spacer(Modifier.height(Space.lg))
            PrimaryButton(
                text = if (last) Strings.beginJourney else Strings.next,
                onClick = { if (last) onDone() else goTo(pager.currentPage + 1) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = Space.lg),
            )
            Spacer(Modifier.height(Space.lg))
        }
    }
}
