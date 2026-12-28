package id.my.f1zz.yaama.domain

/** Local user serial, never a PID, UID or recyclable Android user ID. */
data class AppKey(val packageName: String, val userSerial: Long) {
    init {
        require(packageName.isNotBlank() && packageName.none { it.isWhitespace() })
        require(userSerial >= 0)
    }
}

@JvmInline
value class Gain(val percent: Int) {
    init {
        require(percent in 0..100)
    }

    val multiplier: Float get() = percent / 100f
}

/** Desired state only. A muted slider may retain its previous positive setting. */
data class AppVolumePreference(
    val key: AppKey,
    val target: Gain = Gain(100),
    val muted: Boolean = target.percent == 0,
    val lastNonzero: Gain = if (target.percent == 0) Gain(100) else target,
    val modifiedAtEpochMillis: Long = 0,
) {
    init {
        require(muted || target.percent > 0)
        require(lastNonzero.percent > 0)
        require(target.percent == 0 || lastNonzero == target)
        require(modifiedAtEpochMillis >= 0)
    }

    val effectiveGain: Gain get() = if (muted) Gain(0) else target
}

enum class Theme { SYSTEM, LIGHT, DARK }

data class MixerSettings(
    val theme: Theme = Theme.SYSTEM,
    val dynamicColor: Boolean = true,
    val enabled: Boolean = false,
    val preferences: Map<AppKey, AppVolumePreference> = emptyMap(),
    val backend: id.my.f1zz.yaama.engine.api.Backend = id.my.f1zz.yaama.engine.api.Backend.SHIZUKU,
) {
    fun edit(key: AppKey, edit: VolumeEdit, now: Long): MixerSettings {
        val old = preferences[key] ?: AppVolumePreference(key)
        val next = when (edit) {
            is VolumeEdit.Set -> AppVolumePreference(
                key, edit.gain, lastNonzero = if (edit.gain.percent == 0) old.lastNonzero else edit.gain
            )
            VolumeEdit.ToggleMute -> if (old.muted) AppVolumePreference(key, old.lastNonzero)
                else old.copy(muted = true)
            VolumeEdit.Reset -> AppVolumePreference(key)
        }
        return copy(preferences = preferences + (key to next.copy(modifiedAtEpochMillis = now)))
    }
}

sealed interface VolumeEdit {
    data class Set(val gain: Gain) : VolumeEdit
    data object ToggleMute : VolumeEdit
    data object Reset : VolumeEdit
}
