package id.my.f1zz.yaama.backend.adb

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.IBinder
import id.my.f1zz.yaama.MainActivity
import id.my.f1zz.yaama.MixerApplication
import id.my.f1zz.yaama.R
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.catch
import java.util.UUID

/** A short, user-initiated session that survives switching to Android Settings.
 * Each reply targets this private service and is valid for one discovery only. */
class PairingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val wireless get() = (application as MixerApplication).adb.wireless
    private val manager get() = getSystemService(NotificationManager::class.java)
    private var search: Job? = null
    private var port: Int? = null
    private var reply: PendingIntent? = null
    private var action: String? = null
    private val cancelAction = UUID.randomUUID().toString()
    private var finished = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val command = intent?.action
        when {
            finished -> stopSelf()
            command == BEGIN && search == null -> begin()
            command == cancelAction && wireless.pairing.value.step != PairStep.PAIRING -> finish(null)
            command != null && command == action && port != null -> {
                val code = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(CODE)?.toString()?.trim().orEmpty()
                if (!validCode(code)) show(port, "Use all six digits shown by Android.")
                else submit(checkNotNull(port), code)
            }
            search == null -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun begin() {
        val state = wireless.pairing.value
        if (state.paired || state.busy || !available(this)) {
            wireless.step(null, "Pairing notification unavailable. Use manual entry.")
            stopSelf()
            return
        }
        show(null)
        search = scope.launch {
            withTimeoutOrNull(120_000) {
                discover(this@PairingService, AdbService.PAIR)
                    .catch { /* Surface discovery errors through the same manual fallback. */ }
                    .collect { show(it) }
            }
            finish("No pairing completed. Retry or use manual entry.")
        }
    }

    private fun show(found: Int?, hint: String? = null) {
        reply?.cancel()
        reply = null
        action = null
        port = found
        wireless.step(if (found == null) PairStep.SEARCHING else PairStep.ENTER_CODE)
        val message = hint ?: if (found == null) "Open Wireless debugging and select Pair device with pairing code."
            else "Tap Enter code and type the six digits shown by Android."
        val builder = notice(message).setOngoing(true)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        if (found != null) {
            val token = UUID.randomUUID().toString()
            action = token
            reply = PendingIntent.getService(this, 0, Intent(this, PairingService::class.java).setAction(token),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_ONE_SHOT)
            val input = RemoteInput.Builder(CODE).setLabel("Six-digit pairing code").build()
            builder.addAction(Notification.Action.Builder(null, "Enter code", reply)
                .addRemoteInput(input).setAllowGeneratedReplies(false).setAuthenticationRequired(true).build())
        }
        val cancel = PendingIntent.getService(this, 0, Intent(this, PairingService::class.java).setAction(cancelAction),
            PendingIntent.FLAG_IMMUTABLE)
        builder.addAction(Notification.Action.Builder(null, "Cancel", cancel).build())
        startForeground(ID, builder.build())
    }

    private fun submit(number: Int, code: String) {
        search?.cancel()
        action = null
        port = null
        wireless.step(PairStep.PAIRING)
        startForeground(ID, notice("Pairing this phone…").setOngoing(true).build())
        scope.launch {
            if (wireless.pairNow(number, code)) finish("Paired. Open YAAMA and tap Start helper.")
            else finish("Pairing failed. Try again with a fresh code.")
        }
    }

    private fun notice(message: String): Notification.Builder {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setContentTitle("YAAMA • Wireless pairing")
            .setContentText(message)
            .setStyle(Notification.BigTextStyle().bigText(message))
            .setContentIntent(open)
            .setSmallIcon(R.drawable.ic_mixer)
            .setVisibility(Notification.VISIBILITY_SECRET)
            .setLocalOnly(true)
            .setAllowSystemGeneratedContextualActions(false)
    }

    private fun finish(message: String?) {
        finished = true
        wireless.step(null, message)
        stopForeground(STOP_FOREGROUND_REMOVE)
        if (message != null && available(this) &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            manager.notify(RESULT, notice(message).setTimeoutAfter(60_000).setAutoCancel(true).build())
        }
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        reply?.cancel()
        if (!finished && wireless.pairing.value.step != null) wireless.step(null)
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "wireless-pairing"
        private const val CODE = "pairing-code"
        private const val BEGIN = "id.my.f1zz.yaama.PAIR"
        private const val ID = 2
        private const val RESULT = 3

        private fun available(context: Context): Boolean {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Wireless pairing",
                NotificationManager.IMPORTANCE_HIGH))
            return manager.areNotificationsEnabled() &&
                manager.getNotificationChannel(CHANNEL).importance != NotificationManager.IMPORTANCE_NONE
        }

        fun begin(context: Context): Boolean = runCatching {
            if (!available(context)) return false
            context.getSystemService(NotificationManager::class.java).cancel(RESULT)
            context.startForegroundService(Intent(context, PairingService::class.java).setAction(BEGIN))
            true
        }.getOrDefault(false)
    }
}
