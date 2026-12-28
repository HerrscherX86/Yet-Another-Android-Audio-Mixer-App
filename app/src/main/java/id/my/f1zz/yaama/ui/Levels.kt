package id.my.f1zz.yaama.ui

import android.os.UserManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import id.my.f1zz.yaama.R
import id.my.f1zz.yaama.data.MediaLevel
import id.my.f1zz.yaama.domain.*
import id.my.f1zz.yaama.engine.android.Session
import id.my.f1zz.yaama.engine.api.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
internal fun MasterCard(level: MediaLevel, change: (Int) -> Unit) {
    val available = level.maximum > level.minimum
    val value = if (available) "${level.index} / ${level.maximum}" else "—"
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.primaryContainer) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(painterResource(if (level.index == 0) R.drawable.ic_mute else R.drawable.ic_sound), null)
                Text("Media volume", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text(value, style = MaterialTheme.typography.titleLarge)
            }
            Slider(
                value = level.index.toFloat(), onValueChange = { change(it.roundToInt()) },
                enabled = available && !level.fixed,
                valueRange = if (available) level.minimum.toFloat()..level.maximum.toFloat() else 0f..1f,
                steps = (level.maximum - level.minimum - 1).coerceAtLeast(0),
                modifier = Modifier.semantics { contentDescription = "Android media volume"; stateDescription = value }
            )
            Text(level.error ?: "System level for this output", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun AppLevelCard(
    preference: AppVolumePreference,
    players: List<PlayerSession>,
    session: Session,
    saved: Boolean,
    edit: (VolumeEdit) -> Unit,
) {
    val key = preference.key
    val context = LocalContext.current
    val app by produceState<Pair<String, androidx.compose.ui.graphics.ImageBitmap>?>(null, key) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val user = context.getSystemService(UserManager::class.java)
                check(user.getSerialNumberForUser(android.os.Process.myUserHandle()) == key.userSerial)
                val pm = context.packageManager
                val info = pm.getApplicationInfo(key.packageName, 0)
                info.loadLabel(pm).toString() to info.loadIcon(pm).toBitmap(120, 120).asImageBitmap()
            }.getOrNull()
        }
    }
    val name = app?.first ?: players.firstOrNull()?.label ?: key.packageName
    val percent = preference.effectiveGain.percent
    val eligible = players.filter { it.support == Support.ELIGIBLE }
    val sent = eligible.count { session.results[it] == RequestResult.SENT }
    val status = when {
        !session.live -> "Saved • Live control unavailable"
        session.players == null -> "Saved • Playback unavailable"
        players.isEmpty() -> "Applies when playback starts"
        eligible.isEmpty() -> "Unsupported • Saved level only"
        !saved -> "Active • ${eligible.size} eligible"
        eligible.any { session.results[it] == null } -> "Pending"
        sent == players.size -> "Request sent to $sent"
        sent > 0 -> "Partial • $sent of ${players.size} sent"
        else -> "Request " + eligible.mapNotNull { session.results[it]?.name?.lowercase() }.distinct().joinToString()
    }
    Card(
        modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val icon = app?.second
                if (icon != null) Image(icon, null, Modifier.size(44.dp))
                else Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                    Icon(painterResource(R.drawable.ic_mixer), null, Modifier.padding(10.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleMedium)
                    Text("Profile ${key.userSerial} • $status", style = MaterialTheme.typography.bodySmall)
                }
                Text("$percent%", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
            }
            Slider(
                value = percent.toFloat(), onValueChange = { edit(VolumeEdit.Set(Gain(it.roundToInt()))) },
                modifier = Modifier.semantics {
                    contentDescription = "${key.packageName} target gain"
                    stateDescription = if (preference.muted) "Muted" else "$percent%"
                },
                valueRange = 0f..100f, steps = 99
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton({ edit(VolumeEdit.ToggleMute) }, Modifier.weight(1f, fill = false)) {
                    Icon(painterResource(if (preference.muted) R.drawable.ic_sound else R.drawable.ic_mute),
                        null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (preference.muted) "Unmute to ${preference.lastNonzero.percent}%" else "Mute")
                }
                Spacer(Modifier.width(12.dp))
                TextButton({ edit(VolumeEdit.Reset) }) { Text("Reset") }
            }
        }
    }
}
