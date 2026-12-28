package id.my.f1zz.yaama.data

import android.content.Context
import android.database.ContentObserver
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioManager.STREAM_MUSIC
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*

data class MediaLevel(
    val index: Int = 0,
    val minimum: Int = 0,
    val maximum: Int = 0,
    val fixed: Boolean = false,
    val error: String? = null,
)

/** Follows the current route. Android owns this value and its persistence. */
class MediaVolume(context: Context, scope: CoroutineScope) {
    private val audio = checkNotNull(context.getSystemService(AudioManager::class.java))
    private val resolver = context.contentResolver
    private val current = MutableStateFlow(MediaLevel())
    val level = current.asStateFlow()
    private val changes = Channel<Unit>(Channel.CONFLATED)
    private val handler = Handler(Looper.getMainLooper())
    private var pending: Int? = null
    private val observer = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) { refresh() }
    }
    private val devices = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) { refresh() }
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) { refresh() }
    }

    init {
        scope.launch {
            for (signal in changes) {
                val request = pending
                pending = null
                val observed = withContext(Dispatchers.IO) {
                    try {
                        val min = audio.getStreamMinVolume(STREAM_MUSIC)
                        val max = audio.getStreamMaxVolume(STREAM_MUSIC)
                        val fixed = audio.isVolumeFixed
                        val failed = request != null && !fixed && runCatching {
                            audio.setStreamVolume(STREAM_MUSIC, request.coerceIn(min, max), 0)
                        }.isFailure
                        val actual = audio.getStreamVolume(STREAM_MUSIC)
                        MediaLevel(actual, min, max, fixed, when {
                            fixed -> "Volume is fixed on this output."
                            failed || request != null && request != actual -> "Android limited this change."
                            else -> null
                        })
                    } catch (_: RuntimeException) {
                        MediaLevel(error = "Media volume unavailable on this output.")
                    }
                }
                if (pending == null) current.value = observed
            }
        }
    }

    fun observe() {
        resolver.registerContentObserver(Settings.System.CONTENT_URI, true, observer)
        audio.registerAudioDeviceCallback(devices, handler)
        refresh()
    }

    fun pause() {
        resolver.unregisterContentObserver(observer)
        audio.unregisterAudioDeviceCallback(devices)
    }

    fun refresh() { changes.trySend(Unit) }

    fun set(index: Int) {
        val old = current.value
        if (old.fixed || index !in old.minimum..old.maximum) return
        pending = index
        current.value = old.copy(index = index, error = null)
        refresh()
    }
}
