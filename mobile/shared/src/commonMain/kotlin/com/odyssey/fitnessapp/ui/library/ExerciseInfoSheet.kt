package com.odyssey.fitnessapp.ui.library

import com.odyssey.fitnessapp.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AreaWarning
import com.odyssey.fitnessapp.ui.components.ExerciseGuideContent
import com.odyssey.fitnessapp.ui.components.exerciseOverline
import androidx.compose.foundation.layout.Column
import com.odyssey.fitnessapp.ui.components.RecommendationCard
import com.odyssey.fitnessapp.ui.components.Loading

/**
 * The exercise's how-to over the active workout: the workout (and its rest timer) stays where it
 * is underneath, so a quick look costs one tap in and one swipe out. Records and full history are
 * one more tap away on the exercise's page.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseInfoSheet(viewModel: ExerciseDetailViewModel, onDismiss: () -> Unit, onOpenDetails: () -> Unit) {
    val detail by viewModel.detail.collectAsStateWithLifecycle()
    val strained by viewModel.strainedAreas.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState()) {
        val d = detail
        if (d == null) {
            Loading()
            return@ModalBottomSheet
        }
        LazyColumn(
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, bottom = Space.section),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            item(key = "title") {
                // Stacked (a lazy item lays its children over one another otherwise).
                Column {
                    Text(d.name, style = MaterialTheme.typography.titleLarge)
                    // The same line as under the name on the exercise's page: "Spate · Strongman".
                    exerciseOverline(d.muscleGroupName, d.guide?.category)?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item(key = "guide") {
                val guide = d.guide
                if (guide != null) ExerciseGuideContent(d.name, guide)
                else Text(Strings.noGuide, style = MaterialTheme.typography.bodyMedium)
            }
            if (strained.isNotEmpty()) item(key = "areas") { AreaWarning(strained) }
            item(key = "recommendation") { RecommendationCard(d.profile) }
            item(key = "details") {
                OutlinedButton(onClick = onOpenDetails, modifier = Modifier.fillMaxWidth()) { Text(Strings.recordsAndHistory) }
            }
        }
    }
}
