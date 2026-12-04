package io.github.rottencandy.openwizlight.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.rottencandy.openwizlight.wiz.WizDevice

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceListScreen(
    state: ScanState,
    onScan: () -> Unit,
    onDeviceClick: (WizDevice) -> Unit,
    onSetUpKey: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("OpenWiZLight") },
                actions = {
                    IconButton(onClick = onSetUpKey) {
                        Icon(Icons.Outlined.Key, contentDescription = "Signing key")
                    }
                    IconButton(onClick = onScan, enabled = !state.scanning) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Scan")
                    }
                },
            )
        },
    ) { padding ->
        // The spinner doubles as the scan indicator, so it also shows for scans started elsewhere.
        PullToRefreshBox(
            isRefreshing = state.scanning,
            onRefresh = onScan,
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            // Everything sits in a full-height list so the pull also works when it's empty.
            LazyColumn(Modifier.fillMaxSize()) {
                state.devicesNeedingKey().takeIf { it > 0 }?.let { count ->
                    item(key = "signing-key") {
                        SigningKeyCard(
                            text = if (count == 1) "1 light needs a signing key before it can be controlled"
                            else "$count lights need a signing key before they can be controlled",
                            onSetUp = onSetUpKey,
                        )
                    }
                }
                state.error?.let { error -> item(key = "error") { ErrorStatus(error, onSetUpKey) } }
                if (!state.scanning && state.error == null && state.devices.isEmpty()) {
                    item(key = "empty") { StatusText("No devices found") }
                }
                items(state.devices, key = { it.mac }) { device ->
                    DeviceRow(device = device, onClick = { onDeviceClick(device) })
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun DeviceRow(device: WizDevice, onClick: () -> Unit) {
    val on = device.pilot?.on == true
    ListItem(
        leadingContent = {
            // A lit (filled, accent-coloured) bulb for lights that are on.
            Icon(
                imageVector = if (on) Icons.Filled.Lightbulb else Icons.Outlined.Lightbulb,
                contentDescription = null,
                tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        headlineContent = { Text(device.displayName()) },
        supportingContent = { Text(stateSummary(device)) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

/** Name shown for a device: its model once known, otherwise its MAC. */
internal fun WizDevice.displayName(): String = moduleName ?: mac

/** One-line state, e.g. "On · 80%", "Off" or "Unknown" before the device answers. */
private fun stateSummary(device: WizDevice): String =
    device.pilot
        ?.let { pilot -> if (pilot.on) listOfNotNull("On", pilot.dimming?.let { "$it%" }).joinToString(" · ") else "Off" }
        ?: "Unknown"

@Composable
internal fun StatusText(text: String, isError: Boolean = false) {
    Text(
        text = text,
        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}
