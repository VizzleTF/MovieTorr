package vizzletf.movietorr

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import movietorr.core.Watch
import vizzletf.movietorr.ui.name
import vizzletf.movietorr.ui.newsWords

class Notifier(private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    @SuppressLint("MissingPermission") // without the permission areNotificationsEnabled is false
    fun tell(watch: Watch) {
        if (!manager.areNotificationsEnabled()) return
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(context.getString(R.string.waiting_channel)).build(),
        )
        // the address keeps the intents of two films apart
        val open = Intent(Intent.ACTION_VIEW, Uri.parse("$SCHEME:${watch.key}"), context, MainActivity::class.java)
        val notice = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_film)
            .setContentTitle(watch.name(context.resources))
            .setContentText(watch.newsWords(context.resources))
            .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
            .build()
        manager.notify(watch.key, 0, notice)
    }

    companion object {
        const val SCHEME = "movietorr"
        private const val CHANNEL = "waiting"
    }
}
