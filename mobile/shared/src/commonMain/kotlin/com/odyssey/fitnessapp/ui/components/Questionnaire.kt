package com.odyssey.fitnessapp.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Space
import com.odyssey.fitnessapp.ui.theme.TabularNumbers

// The pieces of the app's questionnaires (onboarding, daily targets) and of the profile form.

@Composable
fun Question(text: String) {
    Text(text, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
fun Note(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

/**
 * One answer of a single-choice question: bronze fill, edge and title when chosen, with a check at
 * the end so the choice doesn't rest on colour alone; announced as a selected radio button.
 */
@Composable
fun ChoiceCard(title: String, hint: String, selected: Boolean, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    OdysseyCard(
        onClick = { haptics.tick(); onClick() },
        hero = selected,
        color = if (selected) Palette.BronzeShadow else Palette.Plank,
        modifier = Modifier.fillMaxWidth().semantics {
            this.selected = selected
            role = Role.RadioButton
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (selected) {
                Icon(
                    AppIcons.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = Space.sm),
                )
            }
        }
    }
}

/** One choice among short options. */
@Composable
fun <T> ChoiceChips(options: List<Pair<T, String>>, selected: T?, onSelect: (T) -> Unit) =
    MultiChoiceChips(options, setOfNotNull(selected), onSelect)

/** Any number of short options; [onToggle] gets the one tapped. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> MultiChoiceChips(options: List<Pair<T, String>>, selected: Set<T>, onToggle: (T) -> Unit) {
    // No vertical gap: each chip already brings its 48dp touch height. One-digit chips are at least
    // as wide as that too, or their touch area would push them off the alignment line.
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
        options.forEach { (value, label) ->
            OdysseyFilterChip(selected = value in selected, onClick = { onToggle(value) }, label = label, modifier = Modifier.widthIn(min = 48.dp))
        }
    }
}

/** A number with its caption above (unit in the caption), as in every form of the app. */
@Composable
fun NumberField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    decimal: Boolean = true,
) {
    Column(modifier) {
        FieldCaption(label, Modifier.padding(bottom = Space.xxs))
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            textStyle = MaterialTheme.typography.bodyLarge.merge(TabularNumbers),
            keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        )
    }
}

/**
 * A birth date typed as digits, day first; the dots appear by themselves ("12.04.1995"). Faster
 * than a calendar that opens decades away from the answer. [invalid]: complete, but not a date
 * that can be used.
 */
@Composable
fun BirthDateField(digits: String, onChange: (String) -> Unit, invalid: Boolean, modifier: Modifier = Modifier.fillMaxWidth()) {
    Column(modifier) {
        FieldCaption(Strings.birthDate, Modifier.padding(bottom = Space.xxs))
        OutlinedTextField(
            value = digits,
            onValueChange = { text -> onChange(text.filter { it in '0'..'9' }.take(8)) },
            placeholder = { Text(Strings.birthDatePlaceholder) },
            textStyle = MaterialTheme.typography.bodyLarge.merge(TabularNumbers),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            visualTransformation = DateDots,
            singleLine = true,
            isError = invalid,
            supportingText = if (invalid) { { Text(Strings.birthDateInvalid) } } else null,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = Strings.birthDate },
        )
    }
}

/** "12041995" shown as "12.04.1995": a dot once there is a digit after it. */
internal object DateDots : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val shown = buildString {
            text.text.forEachIndexed { i, c ->
                if (i == 2 || i == 4) append('.')
                append(c)
            }
        }
        val offsets = object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = offset + (if (offset > 2) 1 else 0) + (if (offset > 4) 1 else 0)
            override fun transformedToOriginal(offset: Int) =
                (offset - (if (offset > 2) 1 else 0) - (if (offset > 5) 1 else 0)).coerceIn(0, text.length)
        }
        return TransformedText(AnnotatedString(shown), offsets)
    }
}
