package id.my.f1zz.yaama.engine.android

import id.my.f1zz.yaama.data.MixerRepository
import id.my.f1zz.yaama.engine.api.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class Session(
    val engine: EngineState = EngineState(Backend.SHIZUKU, 0, Connection.NOT_CONFIGURED),
    val players: List<PlayerSession>? = null,
    val results: Map<PlayerSession, RequestResult> = emptyMap(),
    val callbacks: Int = 0,
    val stopping: Boolean = false,
) {
    val live get() = engine.connection == Connection.CONNECTED || engine.connection == Connection.LIMITED
    val running get() = live || engine.connection == Connection.CONNECTING || stopping
}

/** One owner for the process. The UI and service share its session across activity recreation. */
class MixerCoordinator(
    private val primary: AudioEngine,
    private val repository: MixerRepository,
    private val scope: CoroutineScope,
    private val adb: AudioEngine? = null,
) {
    private val worker = Mutex()
    private var engine = primary
    private var reconciler = Reconciler(engine)
    private val updates = Channel<Unit>(Channel.CONFLATED)
    private val current = MutableStateFlow(Session())
    val session = current.asStateFlow()

    private fun observe(engine: AudioEngine) {
        scope.launch {
            engine.playbackChanges.collect { id ->
                current.update {
                    if (it.running && it.engine.backend == engine.state.value.backend && it.engine.generation == id) it.copy(callbacks = it.callbacks + 1) else it
                }
                if (id == current.value.engine.generation) refresh()
            }
        }
        scope.launch {
            engine.state.collect { state ->
                if (state.connection == Connection.DISCONNECTED) {
                    current.update {
                        if (it.engine.backend == state.backend && it.engine.generation == state.generation && it.running && !it.stopping) Session(state) else it
                    }
                }
            }
        }
    }

    init {
        observe(primary)
        adb?.let(::observe)
        scope.launch {
            repository.settings.filterNotNull().map { it.backend }.distinctUntilChanged().collect { selected ->
                current.update {
                    if (it.running || it.engine.backend == selected) it
                    else Session(EngineState(selected, it.engine.generation, Connection.NOT_CONFIGURED,
                        lastError = it.engine.lastError?.takeIf { message -> "may remain" in message }))
                }
            }
        }
        scope.launch {
            repository.settings.filterNotNull().map { it.preferences }.distinctUntilChanged().collect {
                refresh()
            }
        }
        scope.launch {
            for (signal in updates) worker.withLock {
                if (!current.value.live || current.value.stopping) return@withLock
                val snapshot = engine.snapshot() as? PlaybackSnapshot.Available
                val preferences = repository.settings.value?.preferences.orEmpty()
                val targets = preferences.mapValues { it.value.effectiveGain }
                val results = snapshot?.let { reconciler.reconcile(it, targets) }.orEmpty()
                current.update { previous ->
                    val state = engine.state.value
                    when {
                        !previous.live || previous.stopping || previous.engine.generation != state.generation -> previous
                        state.connection == Connection.DISCONNECTED -> Session(state)
                        else -> previous.copy(engine = state, players = snapshot?.players,
                            results = results.filterKeys {
                                preferences[it.owner] == repository.settings.value?.preferences?.get(it.owner)
                            })
                    }
                }
            }
        }
    }

    fun refresh() { updates.trySend(Unit) }

    fun invalidate(key: id.my.f1zz.yaama.domain.AppKey) {
        current.update { it.copy(results = it.results.filterKeys { player -> player.owner != key }) }
        refresh()
    }

    fun startFailed() {
        adb?.cancelWait()
        current.update { Session(it.engine.copy(connection = Connection.DISCONNECTED,
            lastError = "Android blocked the live service. Reopen the mixer and retry.")) }
    }

    fun start() {
        val previous = current.value
        if (previous.running || repository.settings.value == null) return
        val generation = previous.engine.generation + 1
        val backend = repository.settings.value?.backend ?: return
        val selected = if (backend == Backend.ADB) adb ?: return else primary
        if (backend != Backend.ADB) adb?.cancelWait()
        val starting = Session(EngineState(backend, generation, Connection.CONNECTING))
        if (!current.compareAndSet(previous, starting)) return
        scope.launch {
            worker.withLock {
                engine = selected
                reconciler = Reconciler(selected)
                val state = engine.connect(generation)
                current.update {
                    if (it.engine.generation == generation && it.running && !it.stopping) it.copy(engine = state)
                    else it
                }
                if (current.value.live && !current.value.stopping) {
                    repository.update { it.copy(enabled = true) }
                    refresh()
                }
            }
        }
    }

    fun stop() {
        repository.update { it.copy(enabled = false) }
        if (!current.value.running || current.value.stopping) return
        current.update { it.copy(stopping = true) }
        adb?.cancelWait()
        scope.launch {
            worker.withLock {
                engine.disconnect()
                current.value = Session(engine.state.value)
                repository.update { it.copy(enabled = false) }
            }
        }
    }
}
