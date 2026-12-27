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
