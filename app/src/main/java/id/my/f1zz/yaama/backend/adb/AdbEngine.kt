package id.my.f1zz.yaama.backend.adb

import android.os.Binder
import android.os.IBinder
import android.os.Process
import id.my.f1zz.yaama.domain.Gain
import id.my.f1zz.yaama.engine.android.withPlayers
import id.my.f1zz.yaama.engine.api.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

internal const val AUTO_PORT = 0
private const val LOST = "ADB helper lost. Gains may remain until playback restarts. Start the helper again."
private data class Offer(val binder: IBinder, val pid: Int)
private class Attempt(val port: Int?) {
    val incoming = CompletableDeferred<Offer?>()
    @Volatile var client: Job? = null
    @Volatile var helper: IAudioHelper? = null
    @Volatile var accepting = false
}

class AdbEngine(val wireless: Wireless, private val scope: CoroutineScope) : AudioEngine {
    private val status = MutableStateFlow(EngineState(Backend.ADB, 0, Connection.NOT_CONFIGURED))
    override val state = status.asStateFlow()
    private val changes = Channel<Long>(Channel.CONFLATED)
    override val playbackChanges = changes.receiveAsFlow()
    private val pending = AtomicReference<Attempt?>()

    fun authorize(port: Int?): Boolean {
        if (wireless.pairing.value.step != null) return false
        if (port != null && (port != AUTO_PORT && !validPort(port) || !wireless.pairing.value.paired)) return false
        val attempt = Attempt(port)
        if (!pending.compareAndSet(null, attempt)) return false
        scope.launch {
            delay(10_000)
            if (!attempt.accepting && pending.compareAndSet(attempt, null)) attempt.incoming.complete(null)
        }
        return true
    }

    internal fun offer(binder: IBinder, pid: Int): Boolean =
        pid > 0 && pending.get()?.takeIf { it.accepting }?.incoming?.complete(Offer(binder, pid)) == true

    override fun cancelWait() {
        pending.get()?.let { if (it.incoming.complete(null)) pending.compareAndSet(it, null) }
    }

    private fun lost(attempt: Attempt) {
        if (!pending.compareAndSet(attempt, null)) return
        attempt.incoming.complete(null)
        attempt.client?.cancel()
        status.update { it.copy(connection = Connection.DISCONNECTED, capabilities = emptySet(), lastError = LOST) }
    }

    override suspend fun connect(generation: Long): EngineState {
        val initial = EngineState(Backend.ADB, generation, Connection.CONNECTING)
        status.value = initial
        val attempt = pending.get() ?: return initial.copy(connection = Connection.DISCONNECTED).also { status.value = it }
        var failure = when (attempt.port) {
            null -> "No helper arrived. Tap Wait for helper and run the computer script again."
            AUTO_PORT -> "Could not connect automatically. Check Wireless debugging or enter the connection port manually."
            else -> "Check ADB authorization and the current connection port."
        }
        try {
            attempt.accepting = true
            attempt.port?.let { port ->
                attempt.client = scope.launch {
                    runCatching {
                        val resolved = if (port == AUTO_PORT) wireless.connectionPort() else port
                        ensureActive()
                        wireless.runClient(resolved)
                    }
                    if (isActive && !attempt.incoming.complete(null)) {
                        lost(attempt)
                        runCatching { attempt.helper?.stop(generation) }
                    }
                }
            }
            val offer = checkNotNull(withTimeoutOrNull(if (attempt.port == null) 120000L else 25000L) {
                attempt.incoming.await()
            })
            failure = "Helper handshake or audio discovery failed. Check compatibility and update YAAMA."
            val remote = IAudioHelper.Stub.asInterface(offer.binder)
            offer.binder.linkToDeath({ lost(attempt) }, 0)
            val verified = AtomicBoolean()
            val events = object : IPlaybackEvents.Stub() {
                private fun trusted(id: Long) = id == generation && pending.get() === attempt &&
                    Binder.getCallingUid() == Process.SHELL_UID
                override fun verify(id: Long, version: Int) = trusted(id) && Binder.getCallingPid() == offer.pid &&
                    version == VERSION && verified.compareAndSet(false, true)
                // oneway Binder transactions do not carry a reliable PID.
                override fun changed(id: Long) {
                    if (verified.get() && trusted(id)) changes.trySend(id)
                }
            }
            attempt.helper = remote
            check(pending.get() === attempt)
            check(remote.open(VERSION, generation, events) == REQUIRED && verified.get())
            val players = Protocol.decode(remote.snapshot(generation))
            status.compareAndSet(initial, initial.withPlayers(players))
        } catch (e: Exception) {
            pending.compareAndSet(attempt, null)
            runCatching { attempt.helper?.stop(generation) }
            attempt.client?.cancel()
            val denied = e is SecurityException
            status.compareAndSet(initial, initial.copy(
                connection = when {
                    denied -> Connection.PERMISSION_DENIED
                    attempt.incoming.isCompleted && attempt.incoming.await() != null -> Connection.INCOMPATIBLE
                    else -> Connection.DISCONNECTED
                },
                lastError = if (denied) "Shell audio permission denied." else failure))
        }
        return state.value
    }

    override suspend fun queryCapabilities() = state.value.capabilities

    override suspend fun snapshot(): PlaybackSnapshot {
        val current = state.value
        val id = current.generation
        val attempt = pending.get() ?: return PlaybackSnapshot.Unavailable(id, LOST)
        return try {
            val players = Protocol.decode(checkNotNull(attempt.helper).snapshot(id))
            status.compareAndSet(current, current.withPlayers(players))
            PlaybackSnapshot.Available(id, players)
        } catch (_: Exception) {
            runCatching { attempt.helper?.stop(id) }
            lost(attempt)
            PlaybackSnapshot.Unavailable(id, LOST)
        }
    }

    override suspend fun applyGain(generation: Long, player: PlayerSession, gain: Gain): RequestResult {
        if (state.value.generation != generation) return RequestResult.STALE
        val attempt = pending.get() ?: return RequestResult.DISCONNECTED
        return try {
            val result = checkNotNull(attempt.helper).apply(generation, Protocol.encode(listOf(player)), gain.percent)
            RequestResult.entries[result]
        } catch (_: Exception) {
            runCatching { attempt.helper?.stop(generation) }
            lost(attempt)
            RequestResult.DISCONNECTED
        }
    }

    override suspend fun disconnect() {
        val attempt = pending.getAndSet(null)
        val reset = runCatching { attempt?.helper?.stop(state.value.generation) }.getOrNull()
        attempt?.client?.cancel()
        status.update { it.copy(connection = Connection.DISCONNECTED, capabilities = emptySet(),
            lastError = when (reset) {
                true -> "Helper stopped. Unity requested for controlled players."
                false -> LOST
                null -> if (attempt == null && it.lastError != LOST) "Setup cancelled." else LOST
            }) }
    }

    override suspend fun release() {
        disconnect()
        changes.close()
    }
}
