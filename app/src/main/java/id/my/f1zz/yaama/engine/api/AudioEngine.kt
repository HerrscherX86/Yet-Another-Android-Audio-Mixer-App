package id.my.f1zz.yaama.engine.api

import id.my.f1zz.yaama.domain.AppKey
import id.my.f1zz.yaama.domain.Gain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

enum class Backend { SHIZUKU, ADB }
enum class Connection {
    NOT_CONFIGURED, PERMISSION_DENIED, CONNECTING, CONNECTED, LIMITED, DISCONNECTED, INCOMPATIBLE
}

enum class Capability { ENUMERATION, OWNERSHIP, PLAYBACK_CALLBACKS, GAIN_REQUESTS }

data class EngineState(
    val backend: Backend,
    val generation: Long,
    val connection: Connection,
    val capabilities: Set<Capability> = emptySet(),
    val lastError: String? = null,
)

enum class Usage { MEDIA, GAME, EXCLUDED }
enum class Support { ELIGIBLE, UNRESOLVED, AMBIGUOUS, PROTECTED, UNSUPPORTED }

data class PlayerSession(
    val playerId: Int,
    val pid: Int?,
    val uid: Int?,
    val owner: AppKey?,
    val usage: Usage,
    val active: Boolean,
    val support: Support,
    val playerType: Int? = null,
    val label: String? = null,
) {
    init {
        if (support == Support.ELIGIBLE) {
            require(active && usage != Usage.EXCLUDED && owner != null)
            require(pid != null && pid > 0 && uid != null && uid >= 0)
        }
    }
}

sealed interface PlaybackSnapshot {
    val generation: Long

    data class Available(
        override val generation: Long,
        val players: List<PlayerSession>,
    ) : PlaybackSnapshot

    data class Unavailable(
        override val generation: Long,
        val reason: String,
    ) : PlaybackSnapshot
}

enum class RequestResult { SENT, STALE, UNSUPPORTED, DISCONNECTED, FAILED }

/**
 * Contract v1. One coordinator serializes calls and assigns a fresh generation per connection.
 * Connect registers callbacks before the initial snapshot. Changes carry the generation
 * that registered them and invalidate the snapshot. Disconnect invalidates all handles.
 */
interface AudioEngine {
    val state: StateFlow<EngineState>
    val playbackChanges: Flow<Long>

    fun cancelWait() {}
    suspend fun connect(generation: Long): EngineState
    suspend fun queryCapabilities(): Set<Capability>
    suspend fun snapshot(): PlaybackSnapshot

    /** Revalidate generation, current player identity, ownership and eligibility on the engine side. */
    suspend fun applyGain(generation: Long, player: PlayerSession, gain: Gain): RequestResult
    suspend fun disconnect()
    suspend fun release()

    companion object {
        const val PROTOCOL_VERSION = 1
    }
}
