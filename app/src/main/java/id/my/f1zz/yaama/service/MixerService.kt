package id.my.f1zz.yaama.service

import android.app.*
import android.content.Intent
import android.os.IBinder
import id.my.f1zz.yaama.MainActivity
import id.my.f1zz.yaama.MixerApplication
import id.my.f1zz.yaama.R
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

/** Only started from a visible activity. Loss of the authorized session ends the service. */
class MixerService : Service() {
    private val coordinator get() = (application as MixerApplication).coordinator
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitoring = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            coordinator.stop()
            if (!monitoring) stopSelf()
            return START_NOT_STICKY
        }
        if (monitoring) return START_NOT_STICKY
        val channel = "live-mixer"
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(channel, "Live mixer", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1,
            Intent(this, MixerService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(this, channel)
            .setSmallIcon(R.drawable.ic_mixer)
            .setContentTitle("YAAMA • Live mixer")
            .setContentText("Watching playback to apply your saved levels")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Disconnect", stop).build())
            .build()
        try {
            startForeground(1, notification)
        } catch (_: RuntimeException) {
            coordinator.startFailed()
            stopSelf()
            return START_NOT_STICKY
        }
        monitoring = true
        coordinator.start()
        scope.launch {
            coordinator.session.first { !it.running }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        if (monitoring && coordinator.session.value.running) coordinator.stop()
        super.onDestroy()
    }

    private companion object { const val STOP = "id.my.f1zz.yaama.DISCONNECT" }
}
