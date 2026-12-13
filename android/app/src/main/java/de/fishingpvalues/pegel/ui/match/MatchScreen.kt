package de.fishingpvalues.pegel.ui.match

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import de.fishingpvalues.pegel.R
import de.fishingpvalues.pegel.data.Capture
import de.fishingpvalues.pegel.data.Labels
import de.fishingpvalues.pegel.data.MATCH_TOLERANCE_DB
import de.fishingpvalues.pegel.data.MatchSession
import de.fishingpvalues.pegel.ui.UiState
import de.fishingpvalues.pegel.ui.WindowPurpose
import de.fishingpvalues.pegel.ui.common.dbText
import de.fishingpvalues.pegel.ui.common.signedDb
import kotlin.math.abs

@Composable
fun MatchScreen(
    state: UiState,
    onCapture: (String, String?) -> Unit,
    onCancel: () -> Unit,
    onDelete: (Capture) -> Unit,
    onReference: (Long) -> Unit,
    onClear: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val nextPreset = state.nextPreset
    val nextText = nextPreset?.let { stringResource(it.labelRes) }
        ?: stringResource(R.string.preset_reading, state.session.captures.size + 1)
    var label by rememberSaveable { mutableStateOf(nextText) }
    var presetKey by rememberSaveable { mutableStateOf(nextPreset?.key) }
    var edited by rememberSaveable { mutableStateOf(false) }
    // Follow the suggested next label until the person types their own.
    LaunchedEffect(nextText) {
        if (!edited) {
            label = nextText
            presetKey = nextPreset?.key
        }
    }
    val capturing = state.window is WindowPurpose.Capture

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Summary(state.session) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.widthIn(max = 560.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = {
                        label = it
                        edited = true
                    },
                    label = { Text(stringResource(R.string.match_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        if (!capturing) onCapture(label, presetKey)
                    }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("label"),
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Labels.all.forEach { preset ->
                        val presetText = stringResource(preset.labelRes)
                        FilterChip(
                            selected = label == presetText && presetKey == preset.key,
                            onClick = {
                                label = presetText
                                presetKey = preset.key
                                edited = true
                            },
                            label = { Text(presetText) },
                        )
                    }
                }
                if (capturing) {
                    Text(
                        stringResource(
                            R.string.match_measuring,
                            (state.window as WindowPurpose.Capture).label,
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    LinearWavyProgressIndicator(progress = { state.windowProgress }, modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.End)) {
                        Text(stringResource(R.string.match_cancel))
                    }
                } else {
                    Button(
                        onClick = {
                            onCapture(label, presetKey)
                            edited = false
                        },
                        enabled = state.hasSignal,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("capture"),
                    ) {
                        Text(
                            stringResource(
                                R.string.match_capture,
                                label.ifBlank { nextText },
                                state.settings.captureSeconds,
                            ),
                        )
                    }
                }
            }
        }
        if (state.session.captures.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.match_empty_hint, MATCH_TOLERANCE_DB),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }
        } else {
            items(state.session.captures, key = { it.id }) { c ->
                CaptureRow(c, state.session, onDelete, onReference, Modifier.animateItem())
            }
            item {
                TextButton(onClick = onClear) {
                    Icon(Icons.Rounded.Delete, null, Modifier.padding(end = 8.dp))
                    Text(stringResource(R.string.match_clear_all))
                }
            }
        }
    }
}

@Composable
private fun Summary(session: MatchSession) {
    val ref = session.reference
    val spread = session.spreadDb
    val (headline, detail) = when {
        ref == null -> stringResource(R.string.match_no_readings) to stringResource(R.string.match_start_hint)
        spread == null ->
            stringResource(R.string.match_reference, ref.label) to
                stringResource(R.string.match_reference_detail, dbText(ref.levelDb), ref.weighting.name)
        session.allMatched -> stringResource(R.string.match_matched, dbText(spread)) to
            stringResource(R.string.match_matched_detail, MATCH_TOLERANCE_DB, ref.label)
        else -> {
            val worst = session.captures.maxBy { abs(session.delta(it) ?: 0.0) }
            val d = session.delta(worst) ?: 0.0
            stringResource(R.string.match_spread, dbText(spread)) to
                stringResource(
                    if (d > 0) R.string.match_spread_louder else R.string.match_spread_quieter,
                    worst.label,
                    dbText(abs(d)),
                    ref.label,
                    signedDb(-d),
                )
        }
    }
    val matched = session.allMatched
    val scheme = MaterialTheme.colorScheme
    Surface(
        color = if (matched) scheme.tertiaryContainer else scheme.secondaryContainer,
        contentColor = if (matched) scheme.onTertiaryContainer else scheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("summary"),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(headline, style = MaterialTheme.typography.headlineSmall)
            Text(detail, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun CaptureRow(
    c: Capture,
    session: MatchSession,
    onDelete: (Capture) -> Unit,
    onReference: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isRef = session.reference?.id == c.id
    val d = session.delta(c) ?: 0.0
    val ok = abs(d) <= MATCH_TOLERANCE_DB
    ListItem(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .fillMaxWidth()
            .testTag("capture-${c.label}"),
        headlineContent = { Text(c.label) },
        supportingContent = { Text("${dbText(c.levelDb)} dB ${c.weighting.name}") },
        leadingContent = {
            IconToggleButton(checked = isRef, onCheckedChange = { onReference(c.id) }) {
                Icon(
                    if (isRef) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                    contentDescription = if (isRef) {
                        stringResource(R.string.match_reference, c.label)
                    } else {
                        stringResource(R.string.match_use_reference, c.label)
                    },
                )
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (isRef) stringResource(R.string.match_ref_short) else signedDb(d),
                    style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                    color = when {
                        isRef -> MaterialTheme.colorScheme.onSurfaceVariant
                        ok -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.error
                    },
                )
                IconButton(onClick = { onDelete(c) }) {
                    Icon(
                        Icons.Rounded.Delete,
                        stringResource(R.string.match_delete, c.label),
                    )
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    )
}
