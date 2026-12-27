package id.my.f1zz.yaama

import id.my.f1zz.yaama.domain.AppKey
import id.my.f1zz.yaama.domain.AppVolumePreference
import id.my.f1zz.yaama.domain.Gain
import id.my.f1zz.yaama.engine.api.PlayerSession
import id.my.f1zz.yaama.engine.api.Support
import id.my.f1zz.yaama.engine.api.Usage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class FoundationTest {
    private val key = AppKey("example.player", 0)

    @Test
    fun profilesAreDistinct() {
        assertNotEquals(key, key.copy(userSerial = 10))
        assertThrows(IllegalArgumentException::class.java) { key.copy(userSerial = -1) }
        assertThrows(IllegalArgumentException::class.java) { key.copy(packageName = " ") }
    }

    @Test
    fun gainIsLinearAndBounded() {
        assertEquals(1f, AppVolumePreference(key).effectiveGain.multiplier, 0f)
        assertEquals(0.30f, Gain(30).multiplier, 0f)
        assertThrows(IllegalArgumentException::class.java) { Gain(-1) }
        assertThrows(IllegalArgumentException::class.java) { Gain(101) }
    }

    @Test
    fun silencePreservesNonzeroTarget() {
        val muted = AppVolumePreference(key, Gain(70), muted = true)
        assertEquals(Gain(0), muted.effectiveGain)
        assertEquals(Gain(70), muted.copy(target = Gain(0)).lastNonzero)
        assertThrows(IllegalArgumentException::class.java) { muted.copy(lastNonzero = Gain(0)) }
        assertThrows(IllegalArgumentException::class.java) { muted.copy(target = Gain(0), muted = false) }
    }

    @Test
    fun eligiblePlayerRequiresKnownOwnerAndActiveMediaOrGame() {
        val media = PlayerSession(1, 42, 10001, key, Usage.MEDIA, true, Support.ELIGIBLE)
        assertThrows(IllegalArgumentException::class.java) { media.copy(owner = null) }
        assertThrows(IllegalArgumentException::class.java) { media.copy(active = false) }
        assertThrows(IllegalArgumentException::class.java) { media.copy(usage = Usage.EXCLUDED) }
    }
}
