package com.odyssey.fitnessapp.data.sync

/** Synced aggregate roots, with their names in the API and in the local outbox. */
enum class EntityType(val wire: String) {
    EXERCISE("exercise"),
    ROUTINE("routine"),
    SESSION("session"),
    FOOD("food"),
    FOOD_ENTRY("food_entry"),
    BODY_WEIGHT("body_weight"),
    MEASUREMENT_TYPE("measurement_type"),
    MEASUREMENT("measurement"),
    PHOTO("photo"),

    /** One per account; its id is the account's. Only ever edited, never deleted. */
    TRAINING_PROFILE("training_profile"),
    SPLIT("split");

    companion object {
        fun fromWire(value: String?): EntityType? = entries.firstOrNull { it.wire == value }
    }
}

internal object Operation {
    const val UPSERT = "upsert"
    const val DELETE = "delete"
}
