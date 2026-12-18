package com.odyssey.fitnessapp.ui.nutrition

import com.odyssey.fitnessapp.domain.NutritionRules
import com.odyssey.fitnessapp.domain.Nutrients
import com.odyssey.fitnessapp.domain.formatWhole
import com.odyssey.fitnessapp.ui.Strings

/**
 * A food's name as shown: the first letter capitalised ("felii de brânză" → "Felii de brânză").
 * Names written by the AI scan come in lower case and sat oddly next to "Banana"; the stored name
 * (and the copy in the journal) stays exactly as it is.
 */
internal fun displayFoodName(name: String): String {
    val i = name.indexOfFirst { !it.isWhitespace() }
    if (i < 0) return name
    val first = name[i]
    return if (first.isLowerCase()) name.substring(0, i) + first.uppercase() + name.substring(i + 1) else name
}

/**
 * The grey line under a food in Add food. With a remembered quantity (recent foods) it is what
 * that portion holds — "144 g · 403 kcal", what adding it again will log; without one (search
 * results, own foods) the density, "280 kcal / 100 g". The brand, when known, comes first.
 */
internal fun foodRowDetails(brand: String?, nutrients: Nutrients, lastGramsX100: Long?): String = listOfNotNull(
    brand?.trim()?.takeIf { it.isNotEmpty() },
    if (lastGramsX100 != null) {
        Strings.gramsKcal(formatGrams(lastGramsX100), formatWhole(NutritionRules.portion(lastGramsX100, nutrients).kcalX100))
    } else {
        Strings.per100(formatWhole(nutrients.kcalX100))
    },
).joinToString(" · ")

/**
 * A one-tap amount under the quantity field. [servingsX100] is set for the serving-based ones,
 * so in "servings" mode the field shows "0.5" / "1" rather than switching to grams.
 */
internal data class QuickAmount(val label: String, val gramsX100: Long, val servingsX100: Long? = null)

/**
 * The amounts worth a shortcut: with a serving, half / one serving and 100 g (two servings when
 * a serving already is 100 g); without one, 50 / 100 / 200 g.
 */
internal fun quickAmounts(servingGramsX100: Long?): List<QuickAmount> {
    val serving = servingGramsX100?.takeIf { it > 0 }
        ?: return listOf(50_00L, 100_00L, 200_00L).map { QuickAmount(Strings.gramsAmount(formatGrams(it)), it) }
    return listOf(
        QuickAmount(Strings.halfServing, servingsToGrams(50, serving), 50),
        QuickAmount(Strings.oneServing, serving, 100),
        if (serving == 100_00L) {
            QuickAmount(Strings.twoServings, servingsToGrams(200, serving), 200)
        } else {
            QuickAmount(Strings.gramsAmount(formatGrams(100_00L)), 100_00L)
        },
    )
}
