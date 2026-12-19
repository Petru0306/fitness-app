package com.odyssey.fitnessapp.domain

import com.odyssey.fitnessapp.ui.Strings
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

class WorkoutEnergyTest {
    @Test
    fun anHourAtAnOrdinaryPaceIsARange() = assertEquals(200..300, WorkoutEnergy.estimate(80_000, 60.minutes, 16))

    @Test
    fun denserWorkAndHeavierPeopleBurnMore() {
        assertEquals(240..360, WorkoutEnergy.estimate(80_000, 60.minutes, 24))
        assertEquals(250..380, WorkoutEnergy.estimate(100_000, 60.minutes, 16))
    }

    @Test
    fun aWorkoutLeftOpenDoesNotKeepBurning() =
        assertEquals(WorkoutEnergy.estimate(80_000, 60.minutes, 10), WorkoutEnergy.estimate(80_000, 600.minutes, 10))

    @Test
    fun nothingWithoutSetsOrTime() {
        assertNull(WorkoutEnergy.estimate(80_000, 60.minutes, 0))
        assertNull(WorkoutEnergy.estimate(80_000, 0.minutes, 5))
    }
}

class VolumeTaleTest {
    @Test
    fun theComparisonIsAboutRightAtEveryUsualVolume() {
        for (kg in 100L..40_000L step 37) {
            val tale = assertIs<Tale.Volume>(VolumeTale.pick(kg, 100, emptyList(), kg.toInt()))
            assertTrue(abs(tale.count * tale.thing.kg - kg) <= kg * 0.121, "$kg kg ~ ${tale.count} x ${tale.thing}")
        }
    }

    @Test
    fun noneOfTheLastTenComesBack() {
        val told = mutableListOf<String>()
        repeat(60) { i ->
            val tale = assertNotNull(VolumeTale.pick(6_000L + i * 40, 200, told, i * 31))
            assertTrue(tale.key !in told.takeLast(10), "${tale.key} again at $i")
            told += tale.key
        }
    }

    @Test
    fun bodyweightWorkoutsCompareRepetitions() {
        assertEquals(120, assertIs<Tale.Reps>(VolumeTale.pick(0, 120, emptyList(), 5)).count)
        assertNull(VolumeTale.pick(0, 0, emptyList(), 5))
    }

    @Test
    fun theWordsAgreeWithTheNumber() {
        assertEquals("Cam cât Calul Troian, cu greci cu tot.", Strings.tale(Tale.Volume(TaleObject.TROJAN_HORSE, 1)))
        assertEquals("Cam cât 3 Ciclopi înainte de cină.", Strings.tale(Tale.Volume(TaleObject.CYCLOPS, 3)))
        assertEquals("120 de repetări, cât 120 de lovituri de vâslă.", Strings.tale(Tale.Reps(TaleAct.OAR_STROKES, 120)).replace('\u00A0', ' '))
    }
}
