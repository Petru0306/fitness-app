package com.odyssey.fitnessapp.ui.nutrition

import com.odyssey.fitnessapp.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
 */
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
    var mealMenu by remember { mutableStateOf(false) }

    val typed = parseHundredths(text)
    val grams = when {
        typed == null -> null
        inServings && servingGramsX100 != null -> servingsToGrams(typed, servingGramsX100)
        else -> typed
    }
    val valid = grams != null && grams in 1..NutritionRules.MAX_GRAMS_X100

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                subtitle?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                if (servingGramsX100 != null) {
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
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(Strings.quantity) },
                    suffix = { Text(if (inServings) Strings.servings else Strings.grams) },
                    isError = !valid,
                    supportingText = {
                        if (!valid) {
                            Text(Strings.quantityInvalid)
                        } else if (inServings) {
                            Text("= ${formatGrams(grams!!)} g")
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (valid) {
                    val p = NutritionRules.portion(grams!!, nutrients)
                    Text("${formatWhole(p.kcalX100)} ${Strings.kcal}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        Strings.macroLine(formatWhole(p.proteinX100), formatWhole(p.carbsX100), formatWhole(p.fatX100)),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Box {
                    OutlinedButton(onClick = { mealMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("${Strings.meal}: ${Strings.mealName(meal)}")
                    }
                    DropdownMenu(expanded = mealMenu, onDismissRequest = { mealMenu = false }) {
                        Meal.entries.forEach {
                            DropdownMenuItem(text = { Text(Strings.mealName(it)) }, onClick = { meal = it; mealMenu = false })
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { grams?.let { onConfirm(meal, it) } }, enabled = valid) { Text(confirmLabel) }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text(Strings.delete, color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text(Strings.cancel) }
            }
        },
    )
}

