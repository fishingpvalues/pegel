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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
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
    onCapture: (String) -> Unit,
    onCancel: () -> Unit,
    onDelete: (Capture) -> Unit,
    onReference: (Long) -> Unit,
    onClear: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    var label by rememberSaveable { mutableStateOf(state.nextLabel) }
    var edited by rememberSaveable { mutableStateOf(false) }
    // follow the suggested next label until the person types their own
    LaunchedEffect(state.nextLabel) { if (!edited) label = state.nextLabel }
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
                    label = { Text("Name of this reading") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (!capturing) onCapture(label) }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("label"),
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    (Labels.channels + Labels.modes).forEach { preset ->
                        FilterChip(
                            selected = label == preset,
                            onClick = {
                                label = preset
                                edited = true
                            },
                            label = { Text(preset) },
                        )
                    }
                }
                if (capturing) {
                    Text(
                        "Measuring ${(state.window as WindowPurpose.Capture).label}, keep still",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    LinearWavyProgressIndicator(progress = { state.windowProgress }, modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.End)) { Text("Cancel") }
                } else {
                    Button(
                        onClick = {
                            onCapture(label)
                            edited = false
                        },
                        enabled = state.hasSignal,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("capture"),
                    ) { Text("Capture ${label.ifBlank { state.nextLabel }} (${state.settings.captureSeconds} s)") }
                }
            }
        }
        if (state.session.captures.isEmpty()) {
            item {
                Text(
                    "Play the test tone on one channel and capture it. Every next reading is compared with " +
                        "the pinned one, the first by default. Within ${dbText(
                            MATCH_TOLERANCE_DB
                        )} dB counts as matched.",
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
                    Text("Clear all readings")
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
        ref == null -> "No readings yet" to "Start with Front L at 75 dB."
        spread == null ->
            "Reference: ${ref.label}" to
                "${dbText(ref.levelDb)} dB ${ref.weighting.name}. Capture the next channel."
        session.allMatched -> "Matched within ${dbText(spread)} dB" to
            "Every reading is within ${dbText(MATCH_TOLERANCE_DB)} dB of ${ref.label}."
        else -> {
            val worst = session.captures.maxBy { abs(session.delta(it) ?: 0.0) }
            val d = session.delta(worst) ?: 0.0
            "Spread ${dbText(spread)} dB" to
                "${worst.label} is ${dbText(abs(d))} dB ${if (d > 0) "louder" else "quieter"} than ${ref.label}: " +
                "change its channel level by ${signedDb(-d)} dB."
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
                    contentDescription = if (isRef) "Reference" else "Use ${c.label} as reference",
                )
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (isRef) "ref" else signedDb(d),
                    style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                    color = when {
                        isRef -> MaterialTheme.colorScheme.onSurfaceVariant
                        ok -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.error
                    },
                )
                IconButton(onClick = { onDelete(c) }) { Icon(Icons.Rounded.Delete, "Delete ${c.label}") }
            }
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    )
}
