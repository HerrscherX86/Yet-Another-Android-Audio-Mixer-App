package id.my.f1zz.yaama

import androidx.datastore.core.DataStore
import id.my.f1zz.yaama.data.MixerRepository
import id.my.f1zz.yaama.domain.*
import id.my.f1zz.yaama.engine.android.MixerCoordinator
import id.my.f1zz.yaama.engine.api.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.Assert.*
import org.junit.Test

class CoordinatorTest {
    private val key = AppKey("demo", 0)

    @Test
    fun deniedConnectionAndDeathClearPlayersWithoutErasingTargets() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            withTimeout(5000) {
                val engine = TestEngine()
                val repository = MixerRepository(MemoryStore(), scope)
                val coordinator = MixerCoordinator(engine, repository, scope)
                repository.settings.filterNotNull().first()
                coordinator.start()
                coordinator.session.first { it.engine.connection == Connection.PERMISSION_DENIED }
                assertFalse(coordinator.session.value.live)
                repository.update { it.edit(key, VolumeEdit.Set(Gain(35)), 1) }
                engine.allowed = true
                coordinator.start()
                coordinator.session.first { it.results.values.contains(RequestResult.SENT) }
                assertEquals(Gain(35), engine.last)
                engine.state.update { it.copy(connection = Connection.DISCONNECTED) }
                val lost = coordinator.session.first { !it.live }
                assertNull(lost.players)
                assertTrue(lost.results.isEmpty())
                assertEquals(Gain(35), repository.settings.value?.preferences?.get(key)?.target)
                coordinator.start()
                coordinator.session.first { it.results.values.contains(RequestResult.SENT) }
                coordinator.stop()
                coordinator.session.first { !it.running }
                assertFalse(repository.settings.value!!.enabled)
            }
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun coalescedWritesEventuallyStoreLastValue() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val store = MemoryStore()
            val repository = MixerRepository(store, scope)
            withTimeout(5000) {
                repository.settings.filterNotNull().first()
                repeat(100) { index ->
                    repository.update { it.edit(key, VolumeEdit.Set(Gain(index)), index.toLong()) }
                }
                store.data.first { it.preferences[key]?.target == Gain(99) }
            }
            assertTrue(store.writes < 100)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun switchingBackendsIgnoresPreviousDeath() = runBlocking<Unit> {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            withTimeout(5000) {
                val first = TestEngine().apply { allowed = true }
                val second = TestEngine(Backend.ADB).apply { allowed = true }
                val repository = MixerRepository(MemoryStore(), scope)
                val coordinator = MixerCoordinator(first, repository, scope, second)
                repository.settings.filterNotNull().first()
                coordinator.start()
                coordinator.session.first { it.live }
                coordinator.stop()
                coordinator.session.first { !it.running }
                repository.update { it.copy(backend = Backend.ADB) }
                coordinator.session.first { it.engine.backend == Backend.ADB }
                coordinator.start()
                coordinator.session.first { it.live }
                first.state.update { it.copy(lastError = "old session") }
                repository.update { it.edit(key, VolumeEdit.Set(Gain(30)), 2) }
                coordinator.session.first { it.results.values.contains(RequestResult.SENT) }
                assertEquals(Gain(30), second.last)
                assertNull(first.last)
                coordinator.stop()
                coordinator.session.first { !it.running }
            }
        } finally {
            scope.cancel()
        }
    }

    private class MemoryStore : DataStore<MixerSettings> {
        override val data = MutableStateFlow(MixerSettings())
        var writes = 0
        override suspend fun updateData(transform: suspend (MixerSettings) -> MixerSettings): MixerSettings {
            writes++
            data.value = transform(data.value)
            return data.value
        }
    }

    private inner class TestEngine(private val backend: Backend = Backend.SHIZUKU) : AudioEngine {
        override val state = MutableStateFlow(EngineState(backend, 0, Connection.NOT_CONFIGURED))
        override val playbackChanges = emptyFlow<Long>()
        var allowed = false
        var last: Gain? = null
        override suspend fun connect(generation: Long): EngineState {
            state.value = EngineState(backend, generation,
                if (allowed) Connection.CONNECTED else Connection.PERMISSION_DENIED)
            return state.value
        }
        override suspend fun queryCapabilities() = emptySet<Capability>()
        override suspend fun snapshot() = PlaybackSnapshot.Available(state.value.generation,
            listOf(PlayerSession(1, 2, 10001, key, Usage.GAME, true, Support.ELIGIBLE)))
        override suspend fun applyGain(generation: Long, player: PlayerSession, gain: Gain): RequestResult {
            last = gain
            return RequestResult.SENT
        }
        override suspend fun disconnect() { state.update { it.copy(connection = Connection.DISCONNECTED) } }
        override suspend fun release() = Unit
    }
}
