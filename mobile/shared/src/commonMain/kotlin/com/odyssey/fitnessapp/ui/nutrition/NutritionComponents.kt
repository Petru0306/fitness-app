package com.odyssey.fitnessapp.ui.nutrition

import com.odyssey.fitnessapp.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.odyssey.fitnessapp.ui.components.FieldCaption
import com.odyssey.fitnessapp.ui.components.OdysseyFilterChip
import com.odyssey.fitnessapp.ui.theme.TabularNumbers
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.odyssey.fitnessapp.domain.Meal
import com.odyssey.fitnessapp.domain.NutritionRules
import com.odyssey.fitnessapp.domain.Nutrients
import com.odyssey.fitnessapp.domain.formatHundredths
import com.odyssey.fitnessapp.domain.formatWhole
import com.odyssey.fitnessapp.domain.parseHundredths
import com.odyssey.fitnessapp.ui.Strings

/** 15000 -> "150", 4123 -> "41.23" */
fun formatGrams(gramsX100: Long): String = formatHundredths(gramsX100)

/** Grams from a number of servings (both x100), rounded half up to 2 decimals. */
internal fun servingsToGrams(servingsX100: Long, servingGramsX100: Long): Long =
    (servingsX100 * servingGramsX100 * 2 + 100) / 200

/**
 * How much of a food, in which meal. Shows what that amount contains as it is typed; quantities
 * can be entered in grams or, when the food defines one, in servings.
 *
 * One reading line, each part with its caption above (no floating labels): "Măsor în" (grams or
 * servings, only when the food has a serving), "Cantitate" (big centred number, the unit beside
 * it only once there is a number), "Conține" (kcal and macros, live), "Masa" (the four meals as
 * chips — all visible, one tap). The buttons: "Șterge" (when editing) alone on the left, in red,
 * away from "Anulează" and the action on the right.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuantityDialog(
    title: String,
    subtitle: String?,
    nutrients: Nutrients,
    servingGramsX100: Long?,
    servingLabel: String?,
    initialGramsX100: Long,
    initialMeal: Meal,
    confirmLabel: String,
    onConfirm: (Meal, Long) -> Unit,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var inServings by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(formatGrams(initialGramsX100)) }
    var meal by remember { mutableStateOf(initialMeal) }

    val typed = parseHundredths(text)
    val grams = when {
        typed == null -> null
        inServings && servingGramsX100 != null -> servingsToGrams(typed, servingGramsX100)
        else -> typed
    }
    val valid = grams != null && grams in 1..NutritionRules.MAX_GRAMS_X100
    // An empty field is being typed, not wrong: the action waits, without a red message.
    val showError = !valid && text.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(title)
                subtitle?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                if (servingGramsX100 != null) Column {
                    FieldCaption(Strings.quantityUnit, Modifier.padding(bottom = Space.xxs))
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !inServings,
                            onClick = {
                                if (inServings) {
                                    grams?.let { text = formatGrams(it) }
                                    inServings = false
                                }
                            },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                        ) { Text(Strings.grams) }
                        SegmentedButton(
                            selected = inServings,
                            onClick = {
                                if (!inServings) {
                                    text = "1"
                                    inServings = true
                                }
                            },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                        ) { Text(servingLabel?.takeIf { it.isNotBlank() } ?: Strings.servings) }
                    }
                }
                Column {
                    FieldCaption(Strings.quantity, Modifier.padding(bottom = Space.xxs))
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        textStyle = MaterialTheme.typography.titleMedium.merge(TabularNumbers).copy(textAlign = TextAlign.Center),
                        suffix = if (text.isBlank()) null else {
                            { Text(if (inServings) Strings.servings else Strings.grams) }
                        },
                        isError = showError,
                        supportingText = when {
                            showError -> { { Text(Strings.quantityInvalid) } }
                            valid && inServings -> { { Text("= ${formatGrams(grams!!)} ${Strings.grams}") } }
                            else -> null
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = Strings.quantity },
                    )
                }
                // Space kept while the number is being typed, so the meal chips below don't jump.
                Column(Modifier.heightIn(min = Space.xxl).semantics(mergeDescendants = true) {}) {
                    FieldCaption(Strings.portionContains, Modifier.padding(bottom = Space.xxs))
                    if (valid) {
                        val p = NutritionRules.portion(grams!!, nutrients)
                        Text(
                            "${formatWhole(p.kcalX100)} ${Strings.kcal}",
                            style = MaterialTheme.typography.titleMedium.merge(TabularNumbers),
                        )
                        Text(
                            Strings.macroLine(formatWhole(p.proteinX100), formatWhole(p.carbsX100), formatWhole(p.fatX100)),
                            style = MaterialTheme.typography.bodySmall.merge(TabularNumbers),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text("—", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Column {
                    FieldCaption(Strings.meal, Modifier.padding(bottom = Space.xxs))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                        Meal.entries.forEach { m ->
                            OdysseyFilterChip(selected = m == meal, onClick = { meal = m }, label = Strings.mealName(m))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text(Strings.delete, color = MaterialTheme.colorScheme.error) }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text(Strings.cancel) }
                TextButton(onClick = { grams?.let { onConfirm(meal, it) } }, enabled = valid) { Text(confirmLabel) }
            }
        },
    )
}

