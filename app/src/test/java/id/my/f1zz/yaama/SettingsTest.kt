package id.my.f1zz.yaama

import id.my.f1zz.yaama.data.SettingsSerializer
import id.my.f1zz.yaama.engine.api.Backend
import id.my.f1zz.yaama.domain.*
import java.io.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SettingsTest {
    private val key = AppKey("demo", 0)
    private val level = MixerSettings().edit(key, VolumeEdit.Set(Gain(70)), 1)
    private fun MixerSettings.pref() = preferences.getValue(key)

    @Test
    fun muteAndUnmutePreserveGain() {
        val muted = level.edit(key, VolumeEdit.ToggleMute, 2)
        assertEquals(Gain(0), muted.pref().effectiveGain)
        assertEquals(Gain(70), muted.pref().target)
        assertEquals(Gain(70), muted.edit(key, VolumeEdit.ToggleMute, 3).pref().effectiveGain)
    }

    @Test
    fun zeroRemembersPreviousLevelAndPositiveSliderClearsMute() {
        val zero = level.edit(key, VolumeEdit.Set(Gain(0)), 2)
        assertTrue(zero.pref().muted)
        assertEquals(Gain(70), zero.edit(key, VolumeEdit.ToggleMute, 3).pref().effectiveGain)
        val changed = zero.edit(key, VolumeEdit.Set(Gain(40)), 4)
        assertFalse(changed.pref().muted)
        assertEquals(Gain(40), changed.pref().lastNonzero)
    }

    @Test
    fun resetIsScopedToOneProfile() {
        val other = key.copy(userSerial = 3)
        val updated = level.edit(other, VolumeEdit.ToggleMute, 2).edit(other, VolumeEdit.Reset, 3)
        assertEquals(AppVolumePreference(other, modifiedAtEpochMillis = 3), updated.preferences[other])
        assertEquals(level.pref(), updated.pref())
    }

    @Test
    fun roundTripPreservesPreferencesAndTheme() = runBlocking {
        val settings = level.copy(backend = Backend.ADB, theme = Theme.DARK, dynamicColor = false, enabled = true)
            .edit(key, VolumeEdit.ToggleMute, 3)
            .edit(key.copy(userSerial = 4), VolumeEdit.Set(Gain(0)), 4)
        val bytes = ByteArrayOutputStream()
        SettingsSerializer.writeTo(settings, bytes)
        assertEquals(settings, SettingsSerializer.readFrom(bytes.toByteArray().inputStream()))
    }

    @Test
    fun migrateVersionOneWithoutLosingTargets() = runBlocking {
        val bytes = ByteArrayOutputStream()
        SettingsSerializer.writeTo(level, bytes)
        val old = bytes.toByteArray().dropLast(2 + Backend.SHIZUKU.name.length).toByteArray()
        old[3] = 1
        assertEquals(level, SettingsSerializer.readFrom(old.inputStream()))
    }

    @Test
    fun rejectFutureVersionsAndTruncation() {
        for (bytes in listOf(byteArrayOf(0, 0, 0, 3), byteArrayOf(0, 0, 0, 1))) {
            assertThrows(IOException::class.java) {
                runBlocking { SettingsSerializer.readFrom(bytes.inputStream()) }
            }
        }
    }
}
