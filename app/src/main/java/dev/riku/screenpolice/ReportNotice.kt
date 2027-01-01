package dev.riku.screenpolice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/** Whether to send the report after each night, and the start of the last night that needs no notice anymore. */
data class Notices(val areOn: Boolean = false, val lastNight: Long = 0)

/** The report as a silent notification, which opens the report in the app. */
object ReportNotice {
    private const val CHANNEL = "night_report"

    fun show(context: Context, night: Night) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Night report", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.OPEN_REPORT, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val use = if (night.lastSeen > 0) " ${usedTime(night.usedMs)} of use, last seen ${clockAt(context, night.lastSeen)}." else ""
        manager.notify(
            1,
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notice)
                .setContentTitle("Night report")
                .setContentText(verdict(night).line + use)
                .setStyle(Notification.BigTextStyle())
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }
}
