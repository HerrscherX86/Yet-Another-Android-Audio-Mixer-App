package id.my.f1zz.yaama.backend.adb

import android.app.Service
import android.content.*
import android.os.*
import android.os.Process
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

private const val ALIAS = "yaama-wireless-v1"
private const val PAIR = 1
private const val START = 2
private fun keys() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

internal fun validPort(port: Int) = port in 1024..65535
internal fun validCode(code: String) = code.length == 6 && code.all { it in '0'..'9' }

private class LocalAdb(store: KeyStore) : AbsAdbConnectionManager() {
    private val key = store.getKey(ALIAS, null) as PrivateKey
    private val cert = checkNotNull(store.getCertificate(ALIAS))
    override fun getPrivateKey() = key
    override fun getCertificate() = cert
    override fun getDeviceName() = "YAAMA"

    init {
        setApi(Build.VERSION.SDK_INT)
        setTimeout(10, TimeUnit.SECONDS)
        setThrowOnUnauthorised(true)
    }
}

/** One operation per private process. Unbinding also clears libadb's cached TLS context
 * and bounds blocking socket calls, including during a failed pairing handshake. */
class WirelessService : Service() {
    private var started = false
    private val messenger = Messenger(Handler(Looper.getMainLooper()) { request ->
        if (!started && request.sendingUid == Process.myUid()) {
            started = true
            val operation = request.what
            val port = request.arg1
            val data = request.data
            val reply = request.replyTo
            Thread {
                val outcome = runCatching {
                    require(validPort(port))
                    when (operation) {
                        PAIR -> {
                            val code = checkNotNull(data.getString("code"))
                            require(validCode(code))
                            val generator = KeyPairGenerator.getInstance("RSA", "AndroidKeyStore")
                            generator.initialize(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                                .setKeySize(2048)
                                .setDigests("NONE", "SHA-256", "SHA-384", "SHA-512")
                                // Conscrypt prepares TLS 1.3 PSS padding before its Keystore signing call.
                                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                                .setSignaturePaddings("PKCS1", "PSS").build())
                            generator.generateKeyPair()
                            check(LocalAdb(keys()).pair("127.0.0.1", port, code))
                            reply.send(Message.obtain(null, PAIR))
                        }
                        START -> {
                            val client = LocalAdb(keys())
                            check(client.connect("127.0.0.1", port))
                            val path = applicationInfo.sourceDir
                            require(!path.contains(39.toChar()))
                            val command = "exec:CLASSPATH='$path' exec /system/bin/app_process " +
                                "/system/bin $APP.backend.adb.AudioHelper"
                            client.openStream(command).use { stream ->
                                val buffer = ByteArray(512)
                                while (stream.read(buffer, 0, buffer.size) > 0) Unit
                            }
                        }
                    }
                }
                if (operation == START || outcome.isFailure) runCatching { reply.send(Message.obtain(null, 0)) }
            }.start()
        }
        true
    })

    override fun onBind(intent: Intent) = messenger.binder
    override fun onUnbind(intent: Intent): Boolean = exitProcess(0)
}

enum class PairStep { SEARCHING, ENTER_CODE, PAIRING }

data class Pairing(val paired: Boolean = false, val busy: Boolean = true, val message: String? = null, val step: PairStep? = null)

class Wireless(private val context: Context, private val scope: CoroutineScope) {
    private val marker = context.noBackupFilesDir.resolve("paired")
    private val status = MutableStateFlow(Pairing())
    val pairing = status.asStateFlow()

    init {
        scope.launch {
            status.value = runCatching { Pairing(marker.exists() && keys().containsAlias(ALIAS), false) }
                .getOrElse { Pairing(false, false, "Keystore unavailable.") }
        }
    }

    internal suspend fun connectionPort() = withTimeout(10_000) {
        discover(context, AdbService.CONNECT).filterNotNull().first()
    }

    internal fun step(step: PairStep?, message: String? = null) {
        status.update { it.copy(step = step, message = message) }
    }

    fun forget() {
        val old = status.value
        if (old.busy || !status.compareAndSet(old, Pairing())) return
        scope.launch {
            status.value = runCatching {
                keys().deleteEntry(ALIAS)
                marker.delete()
                Pairing(false, false, "Local key deleted. Also forget YAAMA in Wireless debugging.")
            }.getOrElse { old.copy(message = "Key deletion failed. Revoke YAAMA in Wireless debugging.") }
        }
    }

    fun pair(port: Int, code: String) {
        if (status.value.step == null) scope.launch { pairNow(port, code) }
    }

    internal suspend fun pairNow(port: Int, code: String): Boolean {
        val old = status.value
        if (old.busy || old.paired || !validPort(port) || !validCode(code)) return false
        if (!status.compareAndSet(old, Pairing(step = old.step))) return false
        val success = withContext(Dispatchers.IO + NonCancellable) {
            val paired = runCatching {
                marker.delete()
                withTimeout(25_000) { runClient(port, code) }
                marker.createNewFile() || marker.exists()
            }.getOrDefault(false)
            if (!paired) runCatching { keys().deleteEntry(ALIAS) }
            status.value = Pairing(paired, false, if (paired) null else
                "Pairing failed. Check Wireless debugging and try a fresh code.")
            paired
        }
        return success
    }

    // A start stays bound for the entire session. Completion means the ADB stream ended.
    internal suspend fun runClient(port: Int, code: String? = null) {
        val result = CompletableDeferred<Boolean>()
        val reply = Messenger(Handler(Looper.getMainLooper()) {
            result.complete(it.what == PAIR && code != null)
            true
        })
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, service: IBinder) {
                if (result.isCompleted) return
                runCatching {
                    Messenger(service).send(Message.obtain(null, if (code == null) START else PAIR, port, 0).also {
                        it.replyTo = reply
                        if (code != null) it.data = Bundle().apply { putString("code", code) }
                    })
                }.onFailure { result.complete(false) }
            }
            override fun onServiceDisconnected(name: ComponentName) { result.complete(false) }
            override fun onBindingDied(name: ComponentName) { result.complete(false) }
        }
        check(context.bindService(Intent(context, WirelessService::class.java), connection, Context.BIND_AUTO_CREATE))
        try { check(result.await()) } finally {
            result.cancel()
            context.unbindService(connection)
        }
    }
}
