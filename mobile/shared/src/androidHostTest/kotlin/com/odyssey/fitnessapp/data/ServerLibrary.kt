package com.odyssey.fitnessapp.data

import com.odyssey.fitnessapp.db.Exercise
import com.odyssey.fitnessapp.data.local.LocalDatabase
import com.odyssey.fitnessapp.domain.PlanExercise
import java.io.File

/** The predefined exercises as the server's generated migration (V19) leaves them. */
object ServerLibrary {
    val exercises: List<PlanExercise> by lazy {
        val sql = File("../../src/main/resources/db/migration").listFiles()!!.single { it.name.startsWith("V19__") }.readText()
        parse(sql).also { check(it.size == 880) { "Parsed ${it.size} exercises; did the migration's format change?" } }
    }
    val byName: Map<String, PlanExercise> by lazy { exercises.associateBy { it.name } }

    fun seed(database: LocalDatabase) = database.db.transaction {
        database.db.muscleGroupQueries.insert("mg", "chest")
        exercises.forEach {
            database.db.exerciseQueries.upsertFromServer(Exercise(it.id, it.name, "mg", false, 0, it.equipment, "beginner", it.category,
                "compound", null, it.primaryMuscles, it.secondaryMuscles, emptyList(), emptyList(), null))
        }
    }

    private const val TEXT = "'((?:[^']|'')*)'"
    private const val ARRAY = """(?:ARRAY\[([^\]]*)\]::text\[\]|'\{\}')"""

    private fun parse(sql: String): List<PlanExercise> {
        val inserted = Regex(
            """VALUES \($TEXT, \(SELECT[^)]*\), $TEXT, FALSE, $TEXT, $TEXT, (NULL|$TEXT), (?:NULL|$TEXT), (?:NULL|$TEXT), (?:NULL|$TEXT), (?:NULL|$TEXT), $ARRAY, $ARRAY,"""
        ).findAll(sql).map { m ->
            val g = m.groupValues
            PlanExercise(g[1], text(g[2]), g[6].ifEmpty { null }, g[8].ifEmpty { null }, list(g[11]), list(g[12]))
        }
        val updated = sql.split("UPDATE exercises SET").drop(1).map { block ->
            fun column(name: String) = Regex("""\b$name = $TEXT""").find(block)?.groupValues?.get(1)
            fun array(name: String) = list(Regex("""\b$name = $ARRAY""").find(block)!!.groupValues[1])
            val name = text(Regex("""AND name = $TEXT;""").find(block)!!.groupValues[1])
            PlanExercise("v3-$name", name, column("equipment"), column("category"), array("primary_muscles"), array("secondary_muscles"))
        }
        return updated + inserted
    }

    private fun text(sql: String) = sql.replace("''", "'")
    private fun list(sql: String) = Regex(TEXT).findAll(sql).map { it.groupValues[1] }.toList()
}
