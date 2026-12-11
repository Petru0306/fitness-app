package com.odyssey.fitnessapp.data.local

import app.cash.sqldelight.ColumnAdapter
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** A list of strings stored as a JSON array (exercise content: muscles, steps, media paths). */
object StringListAdapter : ColumnAdapter<List<String>, String> {
    private val serializer = ListSerializer(String.serializer())

    override fun decode(databaseValue: String): List<String> = Json.decodeFromString(serializer, databaseValue)

    override fun encode(value: List<String>): String = Json.encodeToString(serializer, value)
}
