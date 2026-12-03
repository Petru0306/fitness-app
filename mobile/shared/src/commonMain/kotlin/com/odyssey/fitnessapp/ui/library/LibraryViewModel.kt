package com.odyssey.fitnessapp.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.auth.AuthRepository
import com.odyssey.fitnessapp.data.repository.ExerciseRepository
import com.odyssey.fitnessapp.data.repository.MuscleGroupSection
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.data.sync.SyncStatus
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LibraryViewModel(
    exercises: ExerciseRepository,
    private val sync: SyncCoordinator,
    private val auth: AuthRepository,
) : ViewModel() {

    /** Always from the local database, so the screen works offline. */
    val sections: StateFlow<List<MuscleGroupSection>?> = exercises.observeLibrary()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val syncStatus: StateFlow<SyncStatus> = sync.status

    init {
        sync.requestSync()
    }

    fun refresh() = sync.requestSync()

    /** Keeps this device's data: signing back in with the same account restores the session as it was. */
    fun signOut() {
        viewModelScope.launch { auth.signOut(discardLocalData = false) }
    }
}
