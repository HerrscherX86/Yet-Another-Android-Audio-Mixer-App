package id.my.f1zz.yaama.backend.shizuku

import android.content.Context
import android.content.pm.PackageManager
import android.os.Process
import id.my.f1zz.yaama.domain.Gain
import id.my.f1zz.yaama.engine.android.PlaybackReader
import id.my.f1zz.yaama.engine.api.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import rikka.shizuku.Shizuku

private const val ROUTING = "android.permission.MODIFY_AUDIO_ROUTING"
private const val LOST = "Connection lost. Gains may remain until playback restarts."

/** Called by one serialized worker. No remotely accessible service or shell endpoint. */
class ShizukuEngine(private val context: Context) : AudioEngine {
    private val status = MutableStateFlow(EngineState(Backend.SHIZUKU, 0, Connection.NOT_CONFIGURED))
    override val state = status.asStateFlow()
    private val changes = Channel<Long>(Channel.CONFLATED)
    override val playbackChanges = changes.receiveAsFlow()
    private var reader: PlaybackReader? = null
    private val controlled = mutableMapOf<Int, PlayerSession>()
    private val death = Shizuku.OnBinderDeadListener { lost() }

    init {
        Shizuku.addBinderDeadListener(death)
    }

    private fun lost() {
        status.update { it.copy(connection = Connection.DISCONNECTED, capabilities = emptySet(), lastError = LOST) }
    }

    private fun failure(e: Throwable): String {
        val cause = e.cause ?: e
        return "${cause.javaClass.simpleName} • ${cause.message.orEmpty().take(120)}"
    }

    override suspend fun connect(generation: Long): EngineState {
        val initial = EngineState(Backend.SHIZUKU, generation, Connection.CONNECTING)
        status.value = initial
        try {
            if (!Shizuku.pingBinder()) {
                lost()
                return state.value
            }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                status.value = initial.copy(connection = Connection.PERMISSION_DENIED)
                return state.value
            }
            check(Shizuku.getVersion() >= 13 && Shizuku.getUid() == Process.SHELL_UID) {
                "Start Shizuku v13+ with ADB (UID 2000)."
            }
            check(Shizuku.checkRemotePermission(ROUTING) == PackageManager.PERMISSION_GRANTED) {
                "Shell lacks MODIFY_AUDIO_ROUTING."
            }
            runCatching { reader?.stop() }
            reader = null
            controlled.clear()
            val session = PlaybackReader(context) {
                if (state.value.generation == generation) changes.trySend(generation)
            }
            session.start()
            reader = session
            status.compareAndSet(initial, initial.copy(connection = Connection.CONNECTED))
        } catch (e: Exception) {
            status.compareAndSet(initial, initial.copy(
                connection = if (e is SecurityException) Connection.PERMISSION_DENIED else Connection.INCOMPATIBLE,
                lastError = "Setup failed • ${failure(e)}"
            ))
        } catch (e: LinkageError) {
            status.compareAndSet(initial, initial.copy(connection = Connection.INCOMPATIBLE, lastError = failure(e)))
        }
        return state.value
    }

    override suspend fun queryCapabilities() = state.value.capabilities

    override suspend fun snapshot(): PlaybackSnapshot {
        val current = state.value
        val id = current.generation
        val session = reader
        if (session == null || current.connection == Connection.DISCONNECTED) {
            return PlaybackSnapshot.Unavailable(id, current.lastError ?: LOST)
        }
        return try {
            val players = session.read().map { it.info }
            controlled.keys.retainAll(players.map { it.playerId }.toSet())
            val redacted = players.any { it.active && (it.uid == -1 || it.pid == -1) }
            val limited = redacted || players.any {
                it.active && it.usage != Usage.EXCLUDED && it.support != Support.ELIGIBLE
            }
            val caps = buildSet {
                add(Capability.PLAYBACK_CALLBACKS)
                if (!redacted) add(Capability.ENUMERATION)
                if (players.any { it.owner != null }) add(Capability.OWNERSHIP)
                if (players.any { it.support == Support.ELIGIBLE }) add(Capability.GAIN_REQUESTS)
            }
            status.compareAndSet(current, current.copy(
                connection = if (limited) Connection.LIMITED else Connection.CONNECTED,
                capabilities = caps,
                lastError = if (redacted) "Player identities were redacted." else null
            ))
            PlaybackSnapshot.Available(id, players)
        } catch (e: Exception) {
            val reason = "Discovery failed • ${failure(e)}. Check authorization and reconnect."
            status.compareAndSet(current, current.copy(connection = Connection.LIMITED,
                capabilities = emptySet(), lastError = reason))
            PlaybackSnapshot.Unavailable(id, reason)
        }
    }

    override suspend fun applyGain(generation: Long, player: PlayerSession, gain: Gain): RequestResult {
        if (generation != state.value.generation) return RequestResult.STALE
        val session = reader ?: return RequestResult.DISCONNECTED
        if (state.value.connection == Connection.DISCONNECTED) return RequestResult.DISCONNECTED
        if (player.support != Support.ELIGIBLE) return RequestResult.UNSUPPORTED
        return try {
            val live = session.read().singleOrNull { it.info == player } ?: return RequestResult.STALE
            session.send(live, gain)
            if (gain.percent == 100) controlled.remove(player.playerId) else controlled[player.playerId] = player
            RequestResult.SENT
        } catch (_: Exception) {
            if (!Shizuku.pingBinder()) {
                lost()
                RequestResult.DISCONNECTED
            } else RequestResult.FAILED
        }
    }

    override suspend fun disconnect() {
        val reset = controlled.values.toList().map {
            applyGain(state.value.generation, it, Gain(100))
        }.all { it == RequestResult.SENT }
        runCatching { reader?.stop() }
        reader = null
        controlled.clear()
        status.update { it.copy(connection = Connection.DISCONNECTED, capabilities = emptySet(),
            lastError = if (reset) "Disconnected. Unity requested for controlled players." else LOST) }
    }

    override suspend fun release() {
        Shizuku.removeBinderDeadListener(death)
        if (reader != null) disconnect()
        changes.close()
    }
}
