package com.odyssey.fitnessapp.core

import kotlin.uuid.Uuid

/** Entities are created offline, so their ids are generated on the device (see the sync contract). */
fun newId(): String = Uuid.random().toString()
