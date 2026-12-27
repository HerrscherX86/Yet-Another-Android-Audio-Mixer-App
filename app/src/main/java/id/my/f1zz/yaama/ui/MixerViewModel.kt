package id.my.f1zz.yaama.ui

import android.app.Application
import android.content.pm.PackageManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import id.my.f1zz.yaama.backend.shizuku.ShizukuEngine
import id.my.f1zz.yaama.domain.AppKey
import id.my.f1zz.yaama.domain.Gain
import id.my.f1zz.yaama.engine.android.Reconciler
import id.my.f1zz.yaama.engine.api.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import rikka.shizuku.Shizuku

data class MixerState(
    val engine: EngineState = EngineState(Backend.SHIZUKU, 0, Connection.NOT_CONFIGURED),
    val setup: String = "Checking Shizuku…",
    val busy: Boolean = false,
    val players: List<PlayerSession>? = null,
    val targets: Map<AppKey, Gain> = emptyMap(),
    val results: Map<PlayerSession, RequestResult> = emptyMap(),
    val callbacks: Int = 0,
) {
    val live get() = engine.connection == Connection.CONNECTED || engine.connection == Connection.LIMITED
}

class MixerViewModel(app: Application) : AndroidViewModel(app) {
    private val engine: AudioEngine = ShizukuEngine(app)
    private val reconciler = Reconciler(engine)
    private val model = MutableStateFlow(MixerState())
    val ui = model.asStateFlow()
    private val refresh = Channel<Unit>(Channel.CONFLATED)
    private val worker = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = kotlinx.coroutines.sync.Mutex()
    private var generation = 0L
    private val ready = Shizuku.OnBinderReceivedListener { inspect() }
    private val permission = Shizuku.OnRequestPermissionResultListener { code, result ->
        if (code == 1 && !ui.value.live) {
            if (result == PackageManager.PERMISSION_GRANTED) bind()
            else model.update { it.copy(busy = false, setup = "Permission denied. Allow YAAMA in Shizuku.",
                engine = it.engine.copy(connection = Connection.PERMISSION_DENIED)) }
        }
    }

    init {
        Shizuku.addBinderReceivedListenerSticky(ready)
        Shizuku.addRequestPermissionResultListener(permission)
        inspect()
        viewModelScope.launch {
            engine.state.collect { state ->
                if (state.connection == Connection.DISCONNECTED) {
                    model.update { it.copy(engine = state, players = null, results = emptyMap(),
                        busy = false, setup = "Reconnect to start another session.") }
                }
            }
        }
        viewModelScope.launch {
            engine.playbackChanges.collect { id ->
                if (id == engine.state.value.generation) {
                    model.update { it.copy(callbacks = it.callbacks + 1) }
                    refresh.trySend(Unit)
                }
            }
        }
        worker.launch {
            for (signal in refresh) serialized {
                val current = engine.state.value
                if (current.connection != Connection.CONNECTED && current.connection != Connection.LIMITED)
                    return@serialized
                val snapshot = engine.snapshot() as? PlaybackSnapshot.Available
                val targets = model.value.targets
                val results = snapshot?.let { reconciler.reconcile(it, targets) }.orEmpty()
                model.update { old ->
                    val state = engine.state.value
                    if (state.connection == Connection.DISCONNECTED) old
                    else old.copy(engine = state, players = snapshot?.players,
                        results = results.filterKeys { targets[it.owner] == old.targets[it.owner] })
                }
            }
        }
    }

    private suspend fun serialized(block: suspend () -> Unit) {
        mutex.lock()
        try { block() } finally { mutex.unlock() }
    }

    private fun inspect() {
        val installed = runCatching {
            getApplication<Application>().packageManager.getApplicationInfo("moe.shizuku.privileged.api", 0)
        }.isSuccess
        val message = when {
            !installed -> "Install Shizuku, then start it with ADB."
            !Shizuku.pingBinder() -> "Start Shizuku with ADB, then retry."
            else -> "Shizuku is running. Connect to authorize playback access."
        }
        model.update { if (it.live || it.busy) it else it.copy(setup = message) }
    }

    fun connect() {
        if (ui.value.busy || ui.value.live) return
        if (!Shizuku.pingBinder()) return inspect()
        model.update { it.copy(busy = true, setup = "Waiting for Shizuku permission…") }
        try {
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) bind()
            else Shizuku.requestPermission(1)
        } catch (_: RuntimeException) {
            model.update { it.copy(busy = false, setup = "Permission unavailable. Restart Shizuku.") }
        }
    }

    private fun bind() {
        model.update { it.copy(busy = true, setup = "Checking audio access…", callbacks = 0) }
        worker.launch {
            serialized {
                val state = engine.connect(++generation)
                model.update { it.copy(engine = state, busy = false, setup =
                    if (state.connection == Connection.CONNECTED) "Authorized • shell UID 2000"
                    else "Check Shizuku and retry.") }
                refresh.trySend(Unit)
            }
        }
    }

    fun change(key: AppKey, percent: Int) {
        model.update { current ->
            if (!current.live) current else current.copy(
                targets = current.targets + (key to Gain(percent)),
                results = current.results.filterKeys { it.owner != key })
        }
        refresh.trySend(Unit)
    }

    fun refresh() { refresh.trySend(Unit) }

    fun disconnect() {
        model.update { it.copy(busy = true) }
        worker.launch { serialized { engine.disconnect() } }
    }

    override fun onCleared() {
        Shizuku.removeBinderReceivedListener(ready)
        Shizuku.removeRequestPermissionResultListener(permission)
        refresh.close()
        worker.launch {
            try { serialized { engine.release() } } finally { worker.cancel() }
        }
    }
}
