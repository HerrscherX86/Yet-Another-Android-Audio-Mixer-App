package id.my.f1zz.yaama.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.my.f1zz.yaama.backend.adb.*
import id.my.f1zz.yaama.engine.android.Session

@Composable
internal fun AdbSetup(model: MixerViewModel, session: Session, description: String) {
    val state by model.wireless.pairing.collectAsStateWithLifecycle()
    var wireless by remember { mutableStateOf(true) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Standalone ADB • Experimental", style = MaterialTheme.typography.titleMedium)
        Text(description, color = MaterialTheme.colorScheme.primary)
        session.engine.lastError?.let { Text(it) }
        if (session.running) {
            OutlinedButton(model::disconnect, enabled = !session.stopping) {
                Text(if (session.live) "Disconnect and stop helper" else "Cancel setup")
            }
            return@Column
        }
        state.step?.let { step ->
            PairingProgress(step)
            return@Column
        }
        Text("ADB gives shell access to the helper. Only pair on a trusted network. " +
            "Start again after reboot, lost authorization or an Android background restriction.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(wireless, { wireless = true }, { Text("Wireless") })
            FilterChip(!wireless, { wireless = false }, { Text("Computer") })
        }
        if (!wireless) {
            Text("Authorize your computer, tap below, then run scripts/start-yaama.sh within two minutes. Keep the terminal open.")
            Button({ model.startAdb(null) }) { Text("Wait for helper") }
        } else if (state.busy) {
            Text("Checking wireless credentials…")
        } else {
            state.message?.let { Text(it) }
            WirelessForm(state.paired, model)
        }
    }
}

@Composable
private fun WirelessForm(paired: Boolean, model: MixerViewModel) = key(paired) {
    val context = LocalContext.current
    var manual by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun developerOptions() {
        runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
            .onFailure { error = "Open Developer options in Android Settings." }
    }
    fun begin(granted: Boolean) {
        if (granted && PairingService.begin(context)) {
            error = null
            developerOptions()
        } else {
            error = "Notification pairing is unavailable. Allow pairing notifications or enter the details below."
            manual = true
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { begin(it) }
    if (paired) {
        Text("Local key saved. Enable Wireless debugging, then start the helper. YAAMA will find the port.")
        Button({ model.startAdb(AUTO_PORT) }) { Text("Start helper") }
    } else {
        Text("Tap Pair device, then open Wireless debugging and choose Pair device with pairing code. " +
            "Pull down the YAAMA notification to enter the six digits. Keep the phone unlocked.")
        Button({
            if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
                begin(true)
            else permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }) { Text("Pair device") }
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    TextButton({ developerOptions() }) { Text("Open Developer options") }
    OutlinedButton({ manual = !manual }) {
        Text(if (manual) "Hide manual entry" else "Enter manually")
    }
    if (manual) ManualForm(paired, model)
    if (paired) TextButton(model.wireless::forget) { Text("Forget pairing") }
}

@Composable
private fun PairingProgress(step: PairStep) {
    val context = LocalContext.current
    Text(when (step) {
        PairStep.SEARCHING -> "Looking for this phone for up to two minutes. In Wireless debugging, choose Pair device with pairing code."
        PairStep.ENTER_CODE -> "Phone found. Pull down the YAAMA notification and tap Enter code."
        PairStep.PAIRING -> "Pairing this phone…"
    })
    if (step != PairStep.PAIRING) {
        OutlinedButton({ context.stopService(Intent(context, PairingService::class.java)) }) { Text("Cancel pairing") }
    }
}

@Composable
private fun ManualForm(paired: Boolean, model: MixerViewModel) {
    var port by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    val number = port.toIntOrNull() ?: 0
    if (paired) {
        Text("Enter the port from IP address & port on the main Wireless debugging page.")
    } else {
        val window = LocalActivity.current?.window
        DisposableEffect(window) {
            val secure = WindowManager.LayoutParams.FLAG_SECURE
            val added = window != null && window.attributes.flags and secure == 0
            if (added) window?.addFlags(secure)
            onDispose { if (added) window?.clearFlags(secure) }
        }
        Text("Open Developer options › Wireless debugging in split screen. Choose Pair device with pairing code. " +
            "Enter the port after the colon and the six digits here. Keep the dialog open.")
    }
    OutlinedTextField(port, { if (it.length <= 5 && it.all(Char::isDigit)) port = it },
        label = { Text(if (paired) "Connection port" else "Pairing port") }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
    if (paired) {
        Button({ model.startAdb(number) }, enabled = validPort(number)) { Text("Start with this port") }
    } else {
        OutlinedTextField(code, { if (it.length <= 6 && it.all(Char::isDigit)) code = it },
            label = { Text("Pairing code") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation = PasswordVisualTransformation())
        Button({ model.wireless.pair(number, code); code = "" },
            enabled = validPort(number) && validCode(code)) { Text("Pair this phone") }
    }
}
