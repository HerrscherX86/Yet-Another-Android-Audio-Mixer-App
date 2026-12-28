package id.my.f1zz.yaama

import android.app.Application
import androidx.datastore.core.DataStoreFactory
import id.my.f1zz.yaama.backend.adb.*
import id.my.f1zz.yaama.backend.shizuku.ShizukuEngine
import id.my.f1zz.yaama.data.MixerRepository
import id.my.f1zz.yaama.data.SettingsSerializer
import id.my.f1zz.yaama.engine.android.MixerCoordinator
import kotlinx.coroutines.*

class MixerApplication : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val repository by lazy {
        val store = DataStoreFactory.create(serializer = SettingsSerializer, scope = scope) {
            noBackupFilesDir.resolve("mixer.dat")
        }
        MixerRepository(store, scope)
    }
    val adb by lazy { AdbEngine(Wireless(this, scope), scope) }
    val coordinator by lazy { MixerCoordinator(ShizukuEngine(this), repository, scope, adb) }
}
