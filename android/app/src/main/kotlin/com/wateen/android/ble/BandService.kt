package com.wateen.android.ble

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.wateen.android.MainActivity
import com.wateen.android.R
import com.wateen.android.l10n.tr

/**
 * Keeps the band connection alive while the app is in the background, the
 * way iOS keeps Bluetooth apps running. It only holds a quiet notification;
 * the connection itself lives in [WhoopBle].
 */
class BandService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.createNotificationChannel(NotificationChannel(CHANNEL, tr("Band connection"), NotificationManager.IMPORTANCE_MIN).apply {
            description = tr("Keeps the band connected so nights and live heart rate are saved.")
            setShowBadge(false)
        })
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(tr("Wateen is connected to your band"))
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
        val ok = runCatching { ServiceCompat.startForeground(this, ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) }.isSuccess
        if (!ok) stopSelf()
        BandHub.ble.resume()
        return START_STICKY
    }

    companion object {
        private const val CHANNEL = "band"
        private const val ID = 7301

        fun start(ctx: Context) {
            if (!BandHub.ble.hasPermission) return
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, BandService::class.java)) }
        }

        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, BandService::class.java)) }
    }
}
