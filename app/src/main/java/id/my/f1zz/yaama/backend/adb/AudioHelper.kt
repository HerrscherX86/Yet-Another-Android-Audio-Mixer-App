package id.my.f1zz.yaama.backend.adb

import android.content.AttributionSource
import android.content.Context
import android.content.pm.PackageManager
import android.os.*
import android.os.Process
import id.my.f1zz.yaama.domain.Gain
import id.my.f1zz.yaama.engine.android.PlaybackReader
import id.my.f1zz.yaama.engine.android.PlayerControls
import id.my.f1zz.yaama.engine.api.RequestResult
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/** Entry point for app_process, running as shell. No TCP listener or command parser. */
object AudioHelper {
    @JvmStatic
    @Suppress("DEPRECATION")
    fun main(args: Array<String>) {
        check(Process.myUid() == Process.SHELL_UID && args.isEmpty())
        Looper.prepareMainLooper()
        val thread = Class.forName("android.app.ActivityThread")
        val system = thread.getMethod("systemMain").invoke(null)
        val context = thread.getMethod("getSystemContext").invoke(system) as Context
        val info = context.packageManager.getApplicationInfo(APP, 0)
        check(info.sourceDir == System.getenv("CLASSPATH"))
        val helper = ShellSession(context, info.uid)
        Thread {
            if (!helper.started.await(25, TimeUnit.SECONDS)) exitProcess(1)
        }.start()
        if (!attach(helper)) {
            System.err.println("Open Standalone ADB and select Wait for helper first.")
            exitProcess(1)
        }
        Looper.loop()
    }

    // Shell has no registered application thread. Release the external reference immediately.
    private fun attach(helper: IBinder): Boolean {
        val am = Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null)
        val type = Class.forName("android.app.IActivityManager")
        val token = Binder()
        val holder = type.getMethod("getContentProviderExternal", String::class.java,
            Integer.TYPE, IBinder::class.java, String::class.java)
            .invoke(am, AUTHORITY, 0, token, APP) ?: return false
        try {
            val provider = holder.javaClass.getField("provider").get(holder) ?: return false
            val caller = AttributionSource.Builder(Process.SHELL_UID).setPackageName("com.android.shell").build()
            val result = Class.forName("android.content.IContentProvider")
                .getMethod("call", AttributionSource::class.java, String::class.java,
                    String::class.java, String::class.java, Bundle::class.java)
                .invoke(provider, caller, AUTHORITY, "attach", null,
                    Bundle().apply { putBinder("helper", helper) }) as? Bundle
            return result?.getBoolean("accepted") == true
        } finally {
            type.getMethod("removeContentProviderExternalAsUser", String::class.java,
                IBinder::class.java, Integer.TYPE).invoke(am, AUTHORITY, token, 0)
        }
    }
}

private class ShellSession(private val context: Context, private val uid: Int) : IAudioHelper.Stub() {
    val started = CountDownLatch(1)
    private var generation = 0L
    private var controls: PlayerControls? = null
    private var closed = false

    private inline fun <T> authorized(id: Long, action: () -> T): T = synchronized(this) {
        if (Binder.getCallingUid() != uid || closed || id <= 0 || (generation != 0L && id != generation))
            throw SecurityException()
        val token = Binder.clearCallingIdentity()
        try { action() } finally { Binder.restoreCallingIdentity(token) }
    }

    override fun open(version: Int, generation: Long, events: IPlaybackEvents): Int = authorized(generation) {
        check(this.generation == 0L && version == VERSION && events.verify(generation, VERSION))
        if (context.checkSelfPermission("android.permission.MODIFY_AUDIO_ROUTING") != PackageManager.PERMISSION_GRANTED)
            throw SecurityException()
        this.generation = generation
        events.asBinder().linkToDeath({ shutdown() }, 0)
        val reader = PlaybackReader(context) { runCatching { events.changed(generation) } }
        controls = PlayerControls(reader)
        reader.start()
        controls!!.snapshot()
        started.countDown()
        REQUIRED
    }

    override fun snapshot(generation: Long) = authorized(generation) {
        Protocol.encode(checkNotNull(controls).snapshot())
    }

    override fun apply(generation: Long, identity: ByteArray, percent: Int) = authorized(generation) {
        val player = Protocol.decode(identity, single = true).single()
        val gain = Gain(percent)
        try {
            checkNotNull(controls).apply(player, gain).ordinal
        } catch (_: Exception) {
            RequestResult.FAILED.ordinal
        }
    }

    override fun stop(generation: Long) = authorized(generation) { shutdown() }

    @Synchronized
    private fun shutdown(): Boolean {
        if (closed) return false
        closed = true
        Handler(Looper.getMainLooper()!!).postDelayed({ exitProcess(0) }, 1500)
        val reset = controls?.close() ?: true
        Handler(Looper.getMainLooper()!!).postDelayed({ exitProcess(0) }, 150)
        return reset
    }
}
