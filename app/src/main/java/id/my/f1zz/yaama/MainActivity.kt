package id.my.f1zz.yaama

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.my.f1zz.yaama.engine.api.*
import id.my.f1zz.yaama.ui.MixerState
import id.my.f1zz.yaama.ui.MixerViewModel
import id.my.f1zz.yaama.ui.theme.YetAnotherAudioMixerAppTheme
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private val model by viewModels<MixerViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            YetAnotherAudioMixerAppTheme {
                val state by model.ui.collectAsStateWithLifecycle()
                Mixer(state, model)
            }
        }
    }
}

@Composable
private fun Mixer(state: MixerState, model: MixerViewModel) {
    val active = state.players.orEmpty().filter { it.active }
    val groups = active.filter { it.support == Support.ELIGIBLE }.groupBy { checkNotNull(it.owner) }
    Scaffold { insets ->
        LazyColumn(
            Modifier.padding(insets).fillMaxSize(),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
                Text("Shizuku • ${state.engine.connection.name.replace('_', ' ')}",
                    color = MaterialTheme.colorScheme.primary)
                Text(state.setup)
                state.engine.lastError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (state.live) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(model::disconnect, enabled = !state.busy) { Text("Disconnect") }
                        TextButton(model::refresh, enabled = !state.busy) { Text("Refresh") }
                    }
                    Text("Session ${state.engine.generation} • ${state.callbacks} playback updates")
                } else {
                    Text(stringResource(R.string.setup_reason))
                    Button(model::connect, enabled = !state.busy) { Text("Connect Shizuku") }
                }
            }
            if (state.live) {
                if (groups.isEmpty()) item {
                    Text(when {
                        state.players == null -> "Playback list unavailable. Refresh or reconnect."
                        active.isEmpty() -> "No active players. Start media or a game."
                        else -> "No eligible players. See diagnostics below."
                    })
                }
                items(groups.keys.toList(), key = { "${it.userSerial}:${it.packageName}" }) { key ->
                    val players = groups.getValue(key)
                    val value = state.targets[key]?.percent ?: 100
                    val sent = players.count { state.results[it] == RequestResult.SENT }
                    val result = when {
                        key !in state.targets -> "Default • no request"
                        players.any { state.results[it] == null } -> "Pending"
                        sent == players.size -> "Request sent to $sent"
                        sent > 0 -> "Partial • $sent of ${players.size} sent"
                        else -> players.map { state.results[it] }.distinct().joinToString()
                    }
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text(players.first().label ?: key.packageName, style = MaterialTheme.typography.titleMedium)
                            Text("${key.packageName} • profile ${key.userSerial}", style = MaterialTheme.typography.bodySmall)
                            Text("Target $value% • $result")
                            Slider(value.toFloat(), { model.change(key, it.roundToInt()) },
                                Modifier.semantics { contentDescription = "${key.packageName} target gain" },
                                enabled = !state.busy, valueRange = 0f..100f, steps = 99)
                        }
                    }
                }
                item {
                    Text("Targets last for this session. A request cannot confirm audible gain. " +
                        "Disconnect requests 100% and may override another mixer.")
                    Text("Diagnostics", style = MaterialTheme.typography.titleMedium)
                    Text(state.engine.capabilities.joinToString().ifEmpty { "No verified capabilities" })
                }
                items(active) { p ->
                    Text("#${p.playerId} • ${p.usage} • type ${p.playerType} • ${p.support}\n" +
                        "PID ${p.pid} / UID ${p.uid} • ${p.owner?.packageName ?: "Unmapped"} " +
                        (state.results[p]?.name ?: ""), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
