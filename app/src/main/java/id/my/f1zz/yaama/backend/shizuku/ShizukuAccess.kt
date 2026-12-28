package id.my.f1zz.yaama.backend.shizuku

import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku

enum class Access { MISSING, STOPPED, READY, REQUESTING, DENIED, AUTHORIZED }

/** Permission is requested only from an explicit connect action. */
class ShizukuAccess(private val context: Context) {
    private val value = MutableStateFlow(Access.STOPPED)
    val status = value.asStateFlow()
    private val ready = Shizuku.OnBinderReceivedListener { inspect() }
    private val dead = Shizuku.OnBinderDeadListener { value.value = Access.STOPPED }
    private val permission = Shizuku.OnRequestPermissionResultListener { code, result ->
        if (code == REQUEST) {
            value.value = if (result == PackageManager.PERMISSION_GRANTED) Access.AUTHORIZED else Access.DENIED
        }
    }

    init {
        Shizuku.addBinderReceivedListenerSticky(ready)
        Shizuku.addBinderDeadListener(dead)
        Shizuku.addRequestPermissionResultListener(permission)
        inspect()
    }

    fun inspect() {
        value.value = try {
            when {
                !Shizuku.pingBinder() -> {
                    context.packageManager.getApplicationInfo("moe.shizuku.privileged.api", 0)
                    Access.STOPPED
                }
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> Access.AUTHORIZED
                value.value == Access.REQUESTING -> Access.REQUESTING
                value.value == Access.DENIED || Shizuku.shouldShowRequestPermissionRationale() -> Access.DENIED
                else -> Access.READY
            }
        } catch (_: PackageManager.NameNotFoundException) {
            Access.MISSING
        } catch (_: RuntimeException) {
            Access.STOPPED
        }
    }

    fun request() {
        if (status.value == Access.REQUESTING) return
        value.value = Access.REQUESTING
        try {
            Shizuku.requestPermission(REQUEST)
        } catch (_: RuntimeException) {
            value.value = Access.DENIED
        }
    }

    fun close() {
        Shizuku.removeBinderReceivedListener(ready)
        Shizuku.removeBinderDeadListener(dead)
        Shizuku.removeRequestPermissionResultListener(permission)
    }

    private companion object { const val REQUEST = 1 }
}
