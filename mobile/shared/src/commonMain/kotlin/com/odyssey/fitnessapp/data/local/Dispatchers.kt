package com.odyssey.fitnessapp.data.local

import kotlinx.coroutines.CoroutineDispatcher

/** Dispatcher for blocking database and file work (Dispatchers.IO is not available in common code). */
expect val ioDispatcher: CoroutineDispatcher
