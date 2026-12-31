package com.example.engine.alarm

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.R

object ToolkitNotificationHelper {
    const val CHANNEL_ID = "hacker_toolkit_alerts"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Hacker Toolkit Alerts & Alarms",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Real scheduled alarms, timers, and system notifications."
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    fun showNotification(context: Context, id: Int, title: String, message: String): Result<Unit> {
        return runCatching {
            ensureChannel(context)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: error("NotificationManager tidak tersedia")
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()
            nm.notify(id, notification)
        }
    }
}

class ToolkitAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra("alarm_id", System.currentTimeMillis().toInt())
        val title = intent.getStringExtra("alarm_title") ?: "Hacker Toolkit Alarm"
        val message = intent.getStringExtra("alarm_message") ?: "Tugas terjadwal selesai dieksekusi."
        ToolkitNotificationHelper.showNotification(context, id, title, message)
    }
}

class AlarmScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    fun scheduleAlarm(id: Long, title: String, message: String, triggerAtMillis: Long): Result<String> {
        return runCatching {
            val am = alarmManager ?: error("AlarmManager tidak tersedia")
            ToolkitNotificationHelper.ensureChannel(context)
            val intent = Intent(context, ToolkitAlarmReceiver::class.java).apply {
                putExtra("alarm_id", id.toInt())
                putExtra("alarm_title", title)
                putExtra("alarm_message", message)
            }
            val pending = PendingIntent.getBroadcast(
                context,
                id.toInt(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.canScheduleExactAlarms()
            } else true

            if (canExact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
                "Exact alarm dijadwalkan"
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
                "Inexact alarm dijadwalkan (izin SCHEDULE_EXACT_ALARM belum aktif)"
            }
        }
    }

    fun cancelAlarm(id: Long) {
        val am = alarmManager ?: return
        val intent = Intent(context, ToolkitAlarmReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            id.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pending)
    }
}
