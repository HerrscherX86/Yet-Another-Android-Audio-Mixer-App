package id.my.f1zz.yaama.data

import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import id.my.f1zz.yaama.domain.*
import id.my.f1zz.yaama.engine.api.Backend
import java.io.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*

/** V1 is the first durable format. Unknown versions must survive a downgrade intact. */
object SettingsSerializer : Serializer<MixerSettings> {
    override val defaultValue = MixerSettings()

    override suspend fun readFrom(input: InputStream): MixerSettings {
        val data = DataInputStream(input.buffered())
        val version = data.readInt()
        if (version !in 1..2) throw IOException("Unsupported settings version")
        return with(data) {
            val theme = Theme.valueOf(readUTF())
            val dynamic = flag()
            val enabled = flag()
            val count = readInt()
            require(count in 0..50_000)
            val records = mutableMapOf<AppKey, AppVolumePreference>()
            repeat(count) {
                val key = AppKey(readUTF(), readLong())
                require(key.packageName.length <= 255 && key !in records)
                records[key] = AppVolumePreference(
                    key, Gain(readUnsignedByte()), flag(), Gain(readUnsignedByte()), readLong()
                )
            }
            val backend = if (version == 1) Backend.SHIZUKU else Backend.valueOf(readUTF())
            require(read() == -1)
            MixerSettings(theme, dynamic, enabled, records, backend)
        }
    }

    private fun DataInputStream.flag() = when (readUnsignedByte()) {
        0 -> false
        1 -> true
        else -> throw IOException("Invalid settings flag")
    }

    override suspend fun writeTo(t: MixerSettings, output: OutputStream) {
        with(DataOutputStream(output.buffered())) {
            writeInt(2)
            writeUTF(t.theme.name)
            writeBoolean(t.dynamicColor)
            writeBoolean(t.enabled)
            require(t.preferences.size <= 50_000)
            writeInt(t.preferences.size)
            for ((key, value) in t.preferences) {
                require(value.key == key && key.packageName.length <= 255)
                writeUTF(key.packageName)
                writeLong(key.userSerial)
                writeByte(value.target.percent)
                writeBoolean(value.muted)
                writeByte(value.lastNonzero.percent)
                writeLong(value.modifiedAtEpochMillis)
            }
            writeUTF(t.backend.name)
            flush()
        }
    }
}

class MixerRepository(private val store: DataStore<MixerSettings>, scope: CoroutineScope) {
    private val current = MutableStateFlow<MixerSettings?>(null)
    val settings = current.asStateFlow()
    private val failure = MutableStateFlow<String?>(null)
    val error = failure.asStateFlow()
    private val writes = Channel<Unit>(Channel.CONFLATED)

    init {
        scope.launch {
            for (signal in writes) {
                try {
                    val snapshot = current.value
                    if (snapshot == null) current.value = store.data.first()
                    else store.updateData { snapshot }
                    failure.value = null
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    failure.value = if (current.value == null) "Cannot read settings. Existing data was preserved."
                        else "Changes are in memory only. Check available storage."
                }
                // Throttle disk activity without cancelling the last pending write.
                delay(75)
            }
        }
        retry()
    }

    fun retry() { writes.trySend(Unit) }

    fun update(transform: (MixerSettings) -> MixerSettings) {
        current.update { it?.let(transform) }
        retry()
    }
}
