package de.fishingpvalues.pegel.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable
fun PermissionScreen(
    permanentlyDenied: Boolean,
    onAllow: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.Mic, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Text("Pegel measures with the microphone", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Sound is analysed live and thrown away. Nothing is recorded, stored or sent: the app has no network access.",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.widthIn(max = 420.dp),
        )
        if (permanentlyDenied) {
            Text(
                "The microphone is blocked for Pegel. Allow it under Permissions in the app settings.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.widthIn(max = 420.dp),
            )
            OutlinedButton(onClick = onOpenSettings) { Text("Open app settings") }
        } else {
            Button(onClick = onAllow, modifier = Modifier.testTag("allow")) { Text("Allow microphone") }
        }
    }
}
