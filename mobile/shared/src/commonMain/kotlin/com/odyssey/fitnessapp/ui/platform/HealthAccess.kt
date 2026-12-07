package com.odyssey.fitnessapp.ui.platform

import androidx.compose.runtime.Composable

/**
 * Returns an action that asks the user for read access to the phone's health store;
 * [onResult] runs when the system dialog closes (true when access may now be granted).
 */
@Composable
expect fun rememberHealthAccessRequest(onResult: (Boolean) -> Unit): () -> Unit
