package io.github.rottencandy.openwizlight.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** README section with the same steps, which can be updated without an app release. */
private const val HELP_URL = "https://github.com/rottencandy/openwizlight#signing-key"

/**
 * Walks the user through getting the home's `udp_signing_key` from the WiZ app and entering
 * it. [onSave] receives the entered key, or null to remove it, and returns false if the key
 * was rejected as invalid; the screen closes via [onBack] after a successful save.
 *
 * @param devicesNeedingKey how many found lights can't be controlled without a key
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SigningKeySetupScreen(
    current: String?,
    devicesNeedingKey: Int,
    readSigningKey: suspend (Uri) -> Result<String>,
    onSave: (String?) -> Boolean,
    onBack: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(current.orEmpty()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    // Exports may not be labelled application/json by every file provider, so accept any file.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            readSigningKey(uri).fold(
                onSuccess = { text = it; error = null },
                onFailure = { error = it.message },
            )
        }
    }
    val uriHandler = LocalUriHandler.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Signing key") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "Lights on newer firmware only accept commands signed with your home's key. " +
                    "The key is stored only on this phone." +
                    (if (devicesNeedingKey > 0) " ${lightsNeedingKeyText(devicesNeedingKey)}." else ""),
                style = MaterialTheme.typography.bodyLarge,
            )

            SetupStep(1, "In the WiZ app, open Settings › Security.")
            SetupStep(2, "Turn on “Allow local”, then tap the button that appears to generate a key.")
            SetupStep(3, "Copy the key and paste it here.")

            OutlinedTextField(
                value = text,
                onValueChange = { text = it; error = null },
                label = { Text("Signing key") },
                placeholder = { Text("32 hex characters") },
                singleLine = true,
                isError = error != null,
                supportingText = { error?.let { Text(it) } },
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (onSave(text.ifBlank { null })) onBack() else error = "Must be 32 hex characters"
                    },
                ) { Text("Save") }
                OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }) { Text("Import from file") }
            }
            if (current != null) {
                TextButton(onClick = { onSave(null); onBack() }) { Text("Remove saved key") }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("If lights reject the key", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Make sure it was generated for the home these lights belong to, and that " +
                        "the phone sets its date and time automatically: lights reject commands " +
                        "whose time is off by more than about a minute.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = { uriHandler.openUri(HELP_URL) }) { Text("More help") }
        }
    }
}

/** One numbered instruction, with the number in a filled circle. */
@Composable
private fun SetupStep(number: Int, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
            Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                Text(
                    "$number",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

/** Prompt shown where a light can't be controlled until a signing key is set up. */
@Composable
fun SigningKeyCard(text: String, onSetUp: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Outlined.Key, contentDescription = null)
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onSetUp) { Text("Set up") }
        }
    }
}

/** E.g. "2 of your lights need it": how many found lights can't be controlled without a key. */
internal fun lightsNeedingKeyText(count: Int): String =
    if (count == 1) "1 of your lights needs it" else "$count of your lights need it"

/** An error line, with a link to the key setup when changing the key may fix it. */
@Composable
internal fun ErrorStatus(error: StatusError, onSetUpKey: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { StatusText(error.message, isError = true) }
        if (error.offerKeySetup) {
            TextButton(onClick = onSetUpKey, modifier = Modifier.padding(end = 8.dp)) { Text("Change key") }
        }
    }
}
