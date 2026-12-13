package de.fishingpvalues.pegel.ui.spectrum

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.fishingpvalues.pegel.R
import de.fishingpvalues.pegel.dsp.FLOOR_DB
import de.fishingpvalues.pegel.dsp.FrequencyWeighting
import de.fishingpvalues.pegel.dsp.ThirdOctaveBands
import de.fishingpvalues.pegel.ui.UiState
import de.fishingpvalues.pegel.ui.common.ConnectedChoice
import de.fishingpvalues.pegel.ui.common.WeightingChoice
import de.fishingpvalues.pegel.ui.common.dbText
import de.fishingpvalues.pegel.ui.common.signedDb

@Composable
fun SpectrumScreen(
    state: UiState,
    onWeighting: (FrequencyWeighting) -> Unit,
    onHold: (String) -> Unit,
    onClearHold: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    var selected by rememberSaveable { mutableStateOf<Int?>(null) }
    var modeIndex by rememberSaveable { mutableIntStateOf(0) }
    val ref = state.spectrumReference
    val mode = if (ref != null && modeIndex == 1) SpectrumMode.DIFFERENCE else SpectrumMode.LEVELS

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(12.dp)) {
                if (state.bands.isEmpty()) {
                    Text(
                        stringResource(R.string.spectrum_collecting),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(16.dp),
                    )
                }
                SpectrumChart(
                    bands = state.bands,
                    reference = ref?.bandsDb,
                    mode = mode,
                    selected = selected,
                    onSelect = { selected = it },
                    modifier = Modifier.testTag("spectrum"),
                )
            }
        }
        BandReadout(state, selected)
        Column(Modifier.widthIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            WeightingChoice(state.settings.weighting, onWeighting)
            if (ref != null) {
                val levels = stringResource(R.string.spectrum_levels)
                val difference = stringResource(R.string.spectrum_difference)
                ConnectedChoice(
                    options = listOf(0, 1),
                    selected = modeIndex,
                    onSelect = { modeIndex = it },
                    label = { if (it == 0) levels else difference },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = { onHold(state.nextLabel) },
                    enabled = state.bands.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Lock, null, Modifier.padding(end = 8.dp))
                    Text(
                        stringResource(
                            if (ref == null) R.string.spectrum_hold else R.string.spectrum_hold_again,
                        ),
                    )
                }
                if (ref != null) {
                    OutlinedButton(onClick = {
                        onClearHold()
                        modeIndex = 0
                    }) {
                        Icon(Icons.Rounded.Close, null, Modifier.padding(end = 8.dp))
                        Text(stringResource(R.string.spectrum_release))
                    }
                }
            }
        }
        Text(
            stringResource(R.string.spectrum_hint, UNRELIABLE_BELOW_HZ.toInt()),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun BandReadout(state: UiState, selected: Int?) {
    val i = selected ?: return
    val band = ThirdOctaveBands.bands[i]
    val live = state.bands.getOrNull(i) ?: FLOOR_DB
    val ref = state.spectrumReference?.bandsDb?.getOrNull(i)
    val text = if (ref != null && ref > FLOOR_DB && live > FLOOR_DB) {
        stringResource(
            R.string.spectrum_readout_diff,
            band.label,
            dbText(live),
            state.settings.weighting.name,
            signedDb(live - ref),
        )
    } else {
        stringResource(
            R.string.spectrum_readout,
            band.label,
            dbText(live),
            state.settings.weighting.name,
        )
    }
    Text(text, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
}
