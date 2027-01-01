package com.astroabd.gymtracking

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.getSystemService
import androidx.core.content.edit

private const val CHANNEL = "workout-rest"
private const val ALERT = 17

class RestAlarm : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val token = intent.getStringExtra("token") ?: return
        val prefs = context.getSharedPreferences(CHANNEL, 0)
        if (prefs.getString("token", null) != token) return
        prefs.edit { remove("token") }
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService<NotificationManager>() ?: return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Rest complete", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(context, ALERT, Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(ALERT, Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_workout).setContentTitle("Rest complete")
            .setContentText("Ready for your next set?").setContentIntent(open).setAutoCancel(true).build())
    }
}

fun Context.scheduleRest(deadline: Long?, now: Long) {
    val alarm = getSystemService<AlarmManager>() ?: return
    val token = java.util.UUID.randomUUID().toString()
    val prefs = getSharedPreferences(CHANNEL, 0)
    prefs.edit { remove("token") }
    val intent = Intent(this, RestAlarm::class.java).putExtra("token", token)
    val action = PendingIntent.getBroadcast(this, ALERT, intent, PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    alarm.cancel(action)
    getSystemService<NotificationManager>()?.cancel(ALERT)
    if (deadline == null || deadline <= now) return
    prefs.edit { putString("token", token) }
    val trigger = android.os.SystemClock.elapsedRealtime() + (deadline - now)
    if (Build.VERSION.SDK_INT < 31 || alarm.canScheduleExactAlarms()) {
        try {
            alarm.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, trigger, action)
            return
        } catch (_: SecurityException) {
            // Access changed between the check and scheduling.
        }
    }
    alarm.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, trigger, action)
}
