package com.odyssey.fitnessapp.data.sync

/** Synced aggregate roots, with their names in the API and in the local outbox. */
enum class EntityType(val wire: String) {
    EXERCISE("exercise"),
    ROUTINE("routine"),
    SESSION("session");

    companion object {
        fun fromWire(value: String?): EntityType? = entries.firstOrNull { it.wire == value }
    }
}

internal object Operation {
    const val UPSERT = "upsert"
    const val DELETE = "delete"
}
