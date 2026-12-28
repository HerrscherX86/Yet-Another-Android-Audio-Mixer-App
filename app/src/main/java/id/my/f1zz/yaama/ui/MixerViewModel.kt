package id.my.f1zz.yaama.ui

import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import id.my.f1zz.yaama.MixerApplication
import id.my.f1zz.yaama.backend.shizuku.Access
import id.my.f1zz.yaama.backend.shizuku.ShizukuAccess
import id.my.f1zz.yaama.data.MediaVolume
import id.my.f1zz.yaama.domain.*
import id.my.f1zz.yaama.engine.api.Backend
import id.my.f1zz.yaama.service.MixerService
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class MixerViewModel(private val app: android.app.Application) : AndroidViewModel(app) {
    private val container = app as MixerApplication
    private val coordinator = container.coordinator
    private val repository = container.repository
    private val authorization = ShizukuAccess(app)
    val access = authorization.status
    val media = MediaVolume(app, viewModelScope)
    val session = coordinator.session
    val settings = repository.settings
    val wireless = container.adb.wireless
    val error = repository.error
    private var visible = false
    private var requested = false
    private var attempted = false

    init {
        viewModelScope.launch {
            combine(access, settings.map { it?.enabled }.distinctUntilChanged()) { grant, enabled ->
                if (grant == Access.STOPPED) attempted = false
                if (grant == Access.DENIED || grant == Access.MISSING) requested = false
                if (enabled != null) maybeStart()
            }.collect()
        }
    }

    fun resume() {
        visible = true
        authorization.inspect()
        media.observe()
        maybeStart()
        coordinator.refresh()
    }

    fun pause() {
        visible = false
        media.pause()
    }

    fun connect() {
        authorization.inspect()
        when (access.value) {
            Access.AUTHORIZED -> {
                requested = true
                maybeStart()
            }
            Access.READY, Access.DENIED -> {
                requested = true
                authorization.request()
            }
            else -> Unit
        }
    }

    private fun maybeStart() {
        val saved = settings.value ?: return
        if (saved.backend != Backend.SHIZUKU || !visible || access.value != Access.AUTHORIZED || session.value.running) return
        if (!requested && (!saved.enabled || attempted)) return
        requested = false
        attempted = true
        startService()
    }

    fun select(backend: Backend) {
        if (session.value.running || wireless.pairing.value.step != null) return
        requested = false
        repository.update { it.copy(backend = backend, enabled = false) }
    }

    fun startAdb(port: Int?) {
        if (!visible || settings.value?.backend != Backend.ADB || session.value.running) return
        if (container.adb.authorize(port)) startService()
    }

    private fun startService() {
        try {
            app.startForegroundService(Intent(app, MixerService::class.java))
        } catch (_: RuntimeException) {
            coordinator.startFailed()
        }
    }

    fun disconnect() {
        requested = false
        coordinator.stop()
    }

    fun refresh() {
        authorization.inspect()
        coordinator.refresh()
        media.refresh()
    }

    fun edit(key: AppKey, action: VolumeEdit) {
        val now = System.currentTimeMillis()
        repository.update { it.edit(key, action, now) }
        coordinator.invalidate(key)
    }

    fun theme(theme: Theme) = repository.update { it.copy(theme = theme) }
    fun dynamic(enabled: Boolean) = repository.update { it.copy(dynamicColor = enabled) }
    fun retrySave() = repository.retry()

    override fun onCleared() { authorization.close() }
}
