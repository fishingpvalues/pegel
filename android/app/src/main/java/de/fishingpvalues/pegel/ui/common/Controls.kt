package de.fishingpvalues.pegel.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import de.fishingpvalues.pegel.R
import de.fishingpvalues.pegel.dsp.FrequencyWeighting
import de.fishingpvalues.pegel.dsp.TimeWeighting

/** Material 3 Expressive connected button group with one checked option. */
@Composable
fun <T> ConnectedChoice(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        options.forEachIndexed { i, option ->
            ToggleButton(
                checked = option == selected,
                onCheckedChange = { onSelect(option) },
                modifier = Modifier
                    .weight(1f)
                    .semantics { role = Role.RadioButton },
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
            ) { Text(label(option)) }
        }
    }
}

@Composable
fun WeightingChoice(
    selected: FrequencyWeighting,
    onSelect: (FrequencyWeighting) -> Unit,
    modifier: Modifier = Modifier
) = ConnectedChoice(
    options = FrequencyWeighting.entries,
    selected = selected,
    onSelect = onSelect,
    label = { it.name },
    modifier = modifier.fillMaxWidth(),
)

@Composable
fun TimeChoice(selected: TimeWeighting, onSelect: (TimeWeighting) -> Unit, modifier: Modifier = Modifier) {
    val fast = stringResource(R.string.time_fast_label)
    val slow = stringResource(R.string.time_slow_label)
    ConnectedChoice(
        options = TimeWeighting.entries,
        selected = selected,
        onSelect = onSelect,
        label = { if (it == TimeWeighting.FAST) fast else slow },
        modifier = modifier.fillMaxWidth(),
    )
}
