package id.my.f1zz.yaama.ui

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.*
import id.my.f1zz.yaama.R
import id.my.f1zz.yaama.backend.shizuku.Access
import id.my.f1zz.yaama.domain.*
import id.my.f1zz.yaama.engine.android.Session
import id.my.f1zz.yaama.engine.api.*

@Composable
fun MixerApp(model: MixerViewModel, settings: MixerSettings?) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val session by model.session.collectAsStateWithLifecycle()
    val access by model.access.collectAsStateWithLifecycle()
    val error by model.error.collectAsStateWithLifecycle()
    val diagnostics = { nav.navigate("Diagnostics") { launchSingleTop = true } }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        bottomBar = {
            NavigationBar {
                for ((label, icon) in listOf("Mixer" to R.drawable.ic_mixer, "Settings" to R.drawable.ic_settings)) {
                    NavigationBarItem(
                        selected = entry?.destination?.route == label,
                        onClick = {
                            nav.navigate(label) {
                                popUpTo("Mixer") { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(painterResource(icon), null) },
                        label = { Text(label) }
                    )
                }
            }
        }
    ) { insets ->
        Box(Modifier.padding(insets).consumeWindowInsets(insets).fillMaxSize(), Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                error?.let {
                    TextButton(model::retrySave) { Text("$it Tap to retry.", color = MaterialTheme.colorScheme.error) }
                }
                NavHost(nav, startDestination = "Mixer") {
                    composable("Mixer") { MixerHome(model, settings, session, access, diagnostics) }
                    composable("Settings") { Preferences(model, settings, session, access, diagnostics) }
                    composable("Diagnostics") { Diagnostics(session, access, model::refresh) { nav.popBackStack() } }
                }
            }
        }
    }
}

@Composable
private fun Title(text: String) {
    Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
}

@Composable
private fun MixerHome(
    model: MixerViewModel, settings: MixerSettings?, session: Session, access: Access, diagnostics: () -> Unit
) {
    val media by model.media.level.collectAsStateWithLifecycle()
    val groups = session.players.orEmpty().filter { it.active && it.owner != null }
        .groupBy { checkNotNull(it.owner) }
    val saved = settings?.preferences.orEmpty()
    val keys = (groups.keys + saved.keys).sortedWith(compareBy({ it !in groups }, { it.packageName }))
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Title("Mixer")
                Spacer(Modifier.weight(1f))
                IconButton(diagnostics) { Icon(painterResource(R.drawable.ic_pulse), "Diagnostics") }
            }
        }
        item { MasterCard(media, model.media::set) }
        item { ConnectionCard(model, session, access, settings, diagnostics) }
        if (groups.isEmpty()) item {
            Text(when {
                !session.live -> "Live controls are off. Saved levels can still be edited."
                session.players == null -> "Playback list unavailable. Open diagnostics to refresh."
                session.players.any { it.active } -> "No eligible apps. Check diagnostics for skipped players."
                else -> "Start music or a game to see it here."
            }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (groups.isNotEmpty()) item { Section("Playing now") }
        items(keys, key = { "${it.userSerial}:${it.packageName}" }) { key ->
            val players = groups[key].orEmpty()
            if (players.isEmpty() && key == keys.getOrNull(groups.size)) {
                Section("Saved levels")
                Spacer(Modifier.height(12.dp))
            }
            val pref = saved[key] ?: AppVolumePreference(key)
            AppLevelCard(pref, players, session, key in saved) { model.edit(key, it) }
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
}

private fun description(session: Session, access: Access): String = when {
    session.stopping -> "Restoring levels…"
    session.engine.connection == Connection.CONNECTING -> "Connecting…"
    session.engine.connection == Connection.LIMITED -> "Limited access"
    session.live -> "Connected"
    session.engine.backend == Backend.ADB -> when (session.engine.connection) {
        Connection.NOT_CONFIGURED -> "Not configured"
        Connection.PERMISSION_DENIED -> "Permission denied"
        Connection.INCOMPATIBLE -> "Incompatible"
        else -> "Disconnected"
    }
    access == Access.REQUESTING -> "Waiting for permission"
    access == Access.MISSING -> "Install Shizuku"
    access == Access.STOPPED -> "Start Shizuku with ADB"
    access == Access.DENIED || session.engine.connection == Connection.PERMISSION_DENIED -> "Permission denied"
    session.engine.connection == Connection.INCOMPATIBLE -> "Incompatible"
    else -> "Disconnected"
}

@Composable
private fun ConnectionCard(
    model: MixerViewModel, session: Session, access: Access, settings: MixerSettings?, diagnostics: () -> Unit
) {
    if (settings?.backend == Backend.ADB) {
        AdbSetup(model, session, description(session, access))
        return
    }
    val busy = session.stopping || session.engine.connection == Connection.CONNECTING || access == Access.REQUESTING
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Shizuku", style = MaterialTheme.typography.titleMedium)
                Text(description(session, access), color = MaterialTheme.colorScheme.primary)
            }
            if (session.live) OutlinedButton(model::disconnect, enabled = !busy) { Text("Disconnect") }
            else Button(model::connect, enabled = !busy && settings != null) {
                Text(if (access == Access.MISSING || access == Access.STOPPED) "Retry" else "Connect")
            }
        }
        if (!session.live) {
            Text(stringResource(R.string.setup_reason), style = MaterialTheme.typography.bodyMedium)
            if (access == Access.DENIED) Text("Allow YAAMA in Shizuku’s authorized apps and reconnect.")
            if (settings?.enabled == true && !busy) {
                TextButton(model::disconnect) { Text("Disable automatic reconnect") }
            }
        }
        session.engine.lastError?.let {
            Text(it, style = MaterialTheme.typography.bodySmall)
            TextButton(diagnostics) { Text("View diagnostics") }
        }
    }
}

@Composable
private fun Preferences(
    model: MixerViewModel, settings: MixerSettings?, session: Session, access: Access, diagnostics: () -> Unit
) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Title("Settings")
        Section("Appearance")
        settings?.let {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                Theme.entries.forEachIndexed { index, theme ->
                    SegmentedButton(
                        selected = it.theme == theme, onClick = { model.theme(theme) },
                        shape = SegmentedButtonDefaults.itemShape(index, Theme.entries.size)
                    ) { Text(theme.name.lowercase().replaceFirstChar(Char::uppercase)) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Use wallpaper colors", Modifier.weight(1f))
                Switch(it.dynamicColor, model::dynamic)
            }
        }
        HorizontalDivider()
        Section("Live session")
        val pairing by model.wireless.pairing.collectAsStateWithLifecycle()
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            Backend.entries.forEachIndexed { i, backend ->
                SegmentedButton(selected = settings?.backend == backend, onClick = { model.select(backend) },
                    enabled = settings != null && !session.running && pairing.step == null && access != Access.REQUESTING,
                    shape = SegmentedButtonDefaults.itemShape(i, 2)) {
                    Text(if (backend == Backend.ADB) "Standalone ADB" else "Shizuku")
                }
            }
        }
        if (session.running) Text("Disconnect before changing backends.")
        ConnectionCard(model, session, access, settings, diagnostics)
        Text("Connecting keeps the mixer active while you use other apps. Shizuku reconnects on launch if still authorized. " +
            "Disconnect requests 100% for controlled players and may override another mixer.")
        if (session.live) NotificationOption()
        OutlinedButton(diagnostics) { Text("Playback diagnostics") }
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun NotificationOption() {
    val context = LocalContext.current
    val manager = context.getSystemService(NotificationManager::class.java)
    var enabled by remember { mutableStateOf(manager.areNotificationsEnabled()) }
    LifecycleResumeEffect(Unit) {
        enabled = manager.areNotificationsEnabled()
        onPauseOrDispose { }
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { enabled = it }
    if (!enabled) {
        Text("Notifications are off. Enable them for a Disconnect action in the notification shade.")
        TextButton({ request.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Allow notifications") }
    }
    TextButton({
        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }) { Text("Notification settings") }
}

@Composable
private fun Diagnostics(session: Session, access: Access, refresh: () -> Unit, back: () -> Unit) {
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            TextButton(back) { Text("Back") }
            Title("Diagnostics")
            Text("${Build.MANUFACTURER} ${Build.MODEL} • Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            val backend = if (session.engine.backend == Backend.ADB) "Standalone ADB" else "Shizuku"
            Text("$backend • ${description(session, access)}")
            if (session.engine.backend == Backend.SHIZUKU)
                Text("Authorization • ${access.name.lowercase()}")
            if (session.live) Text("Shell UID 2000 • Session ${session.engine.generation}")
            Text("${session.callbacks} playback updates")
            session.engine.lastError?.let { Text(it) }
            Text(session.engine.capabilities.joinToString { it.name.lowercase().replace('_', ' ') }
                .ifEmpty { "No verified capabilities" })
            OutlinedButton(refresh) { Text("Refresh") }
            Text("Sent means the request reached the control path. Actual gain cannot be read back.")
        }
        val active = session.players?.filter { it.active }
        if (active.isNullOrEmpty()) item {
            Text(if (active == null) "Playback list unavailable. Check authorization and reconnect."
                else "No active players. Start a music app or game.")
        }
        items(active.orEmpty()) { p ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(p.owner?.packageName ?: "Unmapped player", style = MaterialTheme.typography.titleMedium)
                    Text("#${p.playerId} • ${p.usage} • type ${p.playerType} • ${p.support}")
                    Text("PID ${p.pid} / UID ${p.uid} • ${session.results[p] ?: "No request"}")
                }
            }
        }
    }
}
