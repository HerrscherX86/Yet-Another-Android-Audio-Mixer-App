package id.my.f1zz.yaama.engine.android

import android.app.ActivityManager
import android.content.Context
import android.media.AudioAttributes
import android.os.*
import org.lsposed.hiddenapibypass.LSPass
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper
import android.media.AudioPlaybackConfiguration
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import id.my.f1zz.yaama.domain.AppKey
import id.my.f1zz.yaama.domain.Gain
import id.my.f1zz.yaama.engine.api.*

internal data class LivePlayer(val info: PlayerSession, val proxy: Any?)

/** Private adapters only. Each remote operation uses Shizuku's authorized shell transport. */
internal class PlaybackReader(context: Context, onChange: () -> Unit) {
    private fun method(type: Class<*>, name: String, vararg args: Class<*>) =
        LSPass.getDeclaredMethod(type, name, *args).apply { isAccessible = true }

    private fun asInterface(type: Class<*>) =
        method(Class.forName(type.name + "\$Stub"), "asInterface", IBinder::class.java)

    private fun service(type: Class<*>, name: String): Any {
        val binder = checkNotNull(SystemServiceHelper.getSystemService(name)) { "$name unavailable" }
        return checkNotNull(asInterface(type).invoke(null, ShizukuBinderWrapper(binder)))
    }

    private val audioType = Class.forName("android.media.IAudioService")
    private val activityType = Class.forName("android.app.IActivityManager")
    private val packageType = Class.forName("android.content.pm.IPackageManager")
    private val dispatcherType = Class.forName("android.media.IPlaybackConfigDispatcher")
    private val audio = service(audioType, Context.AUDIO_SERVICE)
    private val activity = service(activityType, Context.ACTIVITY_SERVICE)
    private val packages = service(packageType, "package")
    private val snapshot = method(audioType, "getActivePlaybackConfigurations")
    private val processes = method(activityType, "getRunningAppProcesses")
    private val packagesForUid = method(packageType, "getPackagesForUid", Int::class.javaPrimitiveType!!)
    private val register = method(audioType, "registerPlaybackCallback", dispatcherType)
    private val unregister = method(audioType, "unregisterPlaybackCallback", dispatcherType)

    // IPlaybackConfigDispatcher has one oneway method. Discard the parcel and refresh
    // through the authorized snapshot path, never trust identities from an event.
    private val callback = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code != FIRST_CALL_TRANSACTION) return super.onTransact(code, data, reply, flags)
            if (getCallingUid() != Process.SYSTEM_UID) return false
            data.enforceInterface(dispatcherType.name)
            onChange()
            return true
        }
    }
    private val dispatcher = asInterface(dispatcherType).invoke(null, callback)
    fun start() { register.invoke(audio, dispatcher) }
    fun stop() { unregister.invoke(audio, dispatcher) }

    private val users = checkNotNull(context.getSystemService(UserManager::class.java))
    private val pm = context.packageManager
    private val config = AudioPlaybackConfiguration::class.java
    private val getId = method(config, "getPlayerInterfaceId")
    private val getPid = method(config, "getClientPid")
    private val getUid = method(config, "getClientUid")
    private val getState = method(config, "getPlayerState")
    private val getType = method(config, "getPlayerType")
    private val getProxy = method(config, "getIPlayer")
    private val playerInterface = asInterface(getProxy.returnType)
    private val setVolume = method(getProxy.returnType, "setVolume", Float::class.javaPrimitiveType!!)

    fun read(): List<LivePlayer> {
        val configs = (snapshot.invoke(audio) as List<*>).map { it as AudioPlaybackConfiguration }
        require(configs.size <= 256) { "Too many playback configurations" }
        val running by lazy { (processes.invoke(activity) as? List<*>).orEmpty().filterIsInstance<ActivityManager.RunningAppProcessInfo>() }
        return configs.map { item ->
            val id = getId.invoke(item) as Int
            val pid = getPid.invoke(item) as Int
            val uid = getUid.invoke(item) as Int
            val type = getType.invoke(item) as Int
            val active = getState.invoke(item) == 2 // PLAYER_STATE_STARTED on API 33 and 36
            val usage = when (item.audioAttributes.usage) {
                AudioAttributes.USAGE_MEDIA -> Usage.MEDIA
                AudioAttributes.USAGE_GAME -> Usage.GAME
                else -> Usage.EXCLUDED
            }
            var owner: AppKey? = null
            var label: String? = null
            var proxy: Any? = null
            val support = when {
                !active || usage == Usage.EXCLUDED -> Support.UNSUPPORTED
                pid <= 0 || uid < 0 -> Support.UNRESOLVED
                !Process.isApplicationUid(uid) -> Support.PROTECTED
                else -> try {
                    val process = running.singleOrNull { it.pid == pid && it.uid == uid }
                    val packages = process?.pkgList.orEmpty().toSet()
                        .intersect((packagesForUid.invoke(this.packages, uid) as? Array<*>).orEmpty().filterIsInstance<String>().toSet())
                    val user = UserHandle.getUserHandleForUid(uid)
                    val serial = users.getSerialNumberForUser(user)
                    when {
                        packages.isEmpty() || serial < 0 -> Support.UNRESOLVED
                        packages.size != 1 -> Support.AMBIGUOUS
                        else -> {
                            val name = packages.single()
                            owner = AppKey(name, serial)
                            label = runCatching {
                                pm.getApplicationInfo(name, 0).takeIf { it.uid == uid }
                                    ?.loadLabel(pm)?.toString()?.take(100)
                            }.getOrNull()
                            proxy = getProxy.invoke(item)
                            if (proxy == null) Support.UNSUPPORTED else Support.ELIGIBLE
                        }
                    }
                } catch (_: SecurityException) {
                    Support.PROTECTED
                }
            }
            LivePlayer(PlayerSession(id, pid, uid, owner, usage, active, support, type, label), proxy)
        }
    }

    fun send(player: LivePlayer, gain: Gain) {
        check(player.info.support == Support.ELIGIBLE)
        val binder = (player.proxy as IInterface).asBinder()
        check(binder.isBinderAlive)
        val target = playerInterface.invoke(null, ShizukuBinderWrapper(binder))
        setVolume.invoke(target, gain.multiplier)
    }
}
