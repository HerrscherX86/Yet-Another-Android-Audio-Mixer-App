package id.my.f1zz.yaama

import id.my.f1zz.yaama.domain.AppKey
import id.my.f1zz.yaama.domain.Gain
import id.my.f1zz.yaama.engine.android.Reconciler
import id.my.f1zz.yaama.engine.api.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ReconcilerTest {
    private val key = AppKey("test.media", 0)
    private val a = PlayerSession(1, 42, 10003, key, Usage.MEDIA, true, Support.ELIGIBLE)
    private val engine = RecordingEngine()
    private val worker = Reconciler(engine)

    @Test
    fun targetsAllInstancesWithoutTouchingOtherProfilesOrExcludedPlayers() = runBlocking {
        val players = listOf(a, a.copy(playerId = 2),
            a.copy(playerId = 3, owner = key.copy(userSerial = 1)),
            a.copy(playerId = 4, support = Support.PROTECTED),
            a.copy(playerId = 5, usage = Usage.EXCLUDED, support = Support.UNSUPPORTED))
        val snapshot = PlaybackSnapshot.Available(1, players)
        repeat(2) { worker.reconcile(snapshot, mapOf(key to Gain(30))) }
        assertEquals(listOf(1 to 30, 2 to 30), engine.requests)
        worker.reconcile(snapshot, mapOf(key to Gain(0)))
        assertEquals(listOf(1 to 0, 2 to 0), engine.requests.takeLast(2))
    }

    @Test
    fun recreationAndReconnectReapplyAndIgnoreStaleCallbacks() = runBlocking {
        val target = mapOf(key to Gain(30))
        val initial = PlaybackSnapshot.Available(1, listOf(a))
        worker.reconcile(initial, target)
        worker.reconcile(initial.copy(players = listOf(a.copy(playerId = 6))), target)
        engine.connect(2)
        worker.reconcile(initial, target)
        worker.reconcile(initial.copy(generation = 2), target)
        assertEquals(listOf(1 to 30, 6 to 30, 1 to 30), engine.requests)
    }

    @Test
    fun failedRequestsAreVisibleAndCanBeRetried() = runBlocking {
        val snapshot = PlaybackSnapshot.Available(1, listOf(a))
        engine.result = RequestResult.FAILED
        assertEquals(RequestResult.FAILED, worker.reconcile(snapshot, mapOf(key to Gain(40)))[a])
        engine.result = RequestResult.SENT
        assertEquals(RequestResult.SENT, worker.reconcile(snapshot, mapOf(key to Gain(40)))[a])
        assertEquals(2, engine.requests.size)
    }

    private class RecordingEngine : AudioEngine {
        override val state = MutableStateFlow(EngineState(Backend.SHIZUKU, 1, Connection.CONNECTED))
        override val playbackChanges = emptyFlow<Long>()
        val requests = mutableListOf<Pair<Int, Int>>()
        var result = RequestResult.SENT
        override suspend fun connect(generation: Long): EngineState {
            state.value = state.value.copy(generation = generation)
            return state.value
        }
        override suspend fun queryCapabilities() = emptySet<Capability>()
        override suspend fun snapshot() = error("Unused")
        override suspend fun applyGain(generation: Long, player: PlayerSession, gain: Gain): RequestResult {
            requests.add(player.playerId to gain.percent)
            return result
        }
        override suspend fun disconnect() = Unit
        override suspend fun release() = Unit
    }
}
