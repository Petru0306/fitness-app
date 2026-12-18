package com.odyssey.fitnessapp.ui

import com.odyssey.fitnessapp.domain.Nutrients
import com.odyssey.fitnessapp.ui.nutrition.QuickAmount
import com.odyssey.fitnessapp.ui.nutrition.displayFoodName
import com.odyssey.fitnessapp.ui.nutrition.foodRowDetails
import com.odyssey.fitnessapp.ui.nutrition.quickAmounts
import com.odyssey.fitnessapp.ui.nutrition.sunArcRemark
import com.odyssey.fitnessapp.ui.nutrition.sunTrailAlpha
import kotlin.math.PI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** How foods read in Add food, the quantity sheet and the day's sun: names, rows, shortcuts. */
class FoodFormatTest {
    private fun kcal(per100: Long) = Nutrients(kcalX100 = per100 * 100, proteinX100 = 0, carbsX100 = 0, fatX100 = 0)

    @Test
    fun aLowerCaseNameIsShownWithACapitalFirstLetter() {
        assertEquals("Felii de brânză topită", displayFoodName("felii de brânză topită"))
        assertEquals("Ștrudel cu mere", displayFoodName("ștrudel cu mere"))
        assertEquals("  Înghețată", displayFoodName("  înghețată"))
    }

    @Test
    fun aNameThatStartsWellIsLeftAlone() {
        assertEquals("Banana", displayFoodName("Banana"))
        assertEquals("100% suc de portocale", displayFoodName("100% suc de portocale"))
        assertEquals("(umplutură) burrito", displayFoodName("(umplutură) burrito"))
        assertEquals("", displayFoodName(""))
        assertEquals("   ", displayFoodName("   "))
    }

    @Test
    fun aRecentFoodShowsWhatItsRememberedPortionHolds() {
        // 144 g of a 280 kcal / 100 g food: 403.2 kcal.
        assertEquals("144 g · 403 kcal", foodRowDetails(null, kcal(280), 144_00))
        assertEquals("Chiquita · 126 g · 112 kcal", foodRowDetails("Chiquita", Nutrients(89_00, 1_09, 22_84, 33), 126_00))
    }

    @Test
    fun aFoodWithoutAQuantityShowsItsDensity() {
        assertEquals("280 kcal / 100 g", foodRowDetails(null, kcal(280), null))
        assertEquals("Chiquita · 89 kcal / 100 g", foodRowDetails("Chiquita", kcal(89), null))
        assertEquals("89 kcal / 100 g", foodRowDetails("  ", kcal(89), null))
    }

    @Test
    fun withAServingTheShortcutsAreHalfAndOneServingAnd100Grams() {
        assertEquals(
            listOf(
                QuickAmount(Strings.halfServing, 15_00, 50),
                QuickAmount(Strings.oneServing, 30_00, 100),
                QuickAmount(Strings.gramsAmount("100"), 100_00),
            ),
            quickAmounts(30_00),
        )
        // Half of 25 g is 12.5 g, kept exact (2 decimals).
        assertEquals(12_50, quickAmounts(25_00).first().gramsX100)
    }

    @Test
    fun aServingOf100GramsOffersTwoServingsInsteadOfARepeated100Grams() {
        assertEquals(
            listOf(
                QuickAmount(Strings.halfServing, 50_00, 50),
                QuickAmount(Strings.oneServing, 100_00, 100),
                QuickAmount(Strings.twoServings, 200_00, 200),
            ),
            quickAmounts(100_00),
        )
    }

    @Test
    fun withoutAServingTheShortcutsAreGrams() {
        val expected = listOf(
            QuickAmount(Strings.gramsAmount("50"), 50_00),
            QuickAmount(Strings.gramsAmount("100"), 100_00),
            QuickAmount(Strings.gramsAmount("200"), 200_00),
        )
        assertEquals(expected, quickAmounts(null))
        assertEquals(expected, quickAmounts(0))
    }

    @Test
    fun anEmptyDayDoesNotRepeatTheTargetAsWhatIsLeft() {
        assertNull(sunArcRemark(0, 2800))
        assertNull(sunArcRemark(40, 2800)) // 0.4 kcal is shown as 0
    }

    @Test
    fun onceSomethingIsEatenTheSunSaysWhatIsLeftOrHowFarOver() {
        assertEquals(Strings.caloriesLeft("1800"), sunArcRemark(1000_00, 2800))
        assertEquals(Strings.caloriesLeft("0"), sunArcRemark(2800_00, 2800))
        assertEquals(Strings.caloriesOver("200"), sunArcRemark(3000_00, 2800))
    }

    @Test
    fun theSunsTrailShowsOnlyOnceItIsLongerThanTheSun() {
        // A phone's arc in dp: radius about 145, halo 16, half a stroke 4.
        fun alpha(percent: Int) = sunTrailAlpha(PI.toFloat() * 145f * percent / 100f, halo = 16f, cap = 4f)
        assertEquals(0f, alpha(0))
        assertEquals(0f, alpha(4), "112 of 2800 kcal: no stick under the sun")
        assertTrue(alpha(6) > 0f && alpha(6) < 1f, "fades in")
        assertEquals(1f, alpha(10))
        assertEquals(1f, alpha(20))
        assertEquals(1f, alpha(100))
    }
}
