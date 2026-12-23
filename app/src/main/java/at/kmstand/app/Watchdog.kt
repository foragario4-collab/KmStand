package at.kmstand.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock

/**
 * Wächter: startet den Messdienst wieder, falls er beendet wurde –
 * z. B. über „Aktive Apps → Beenden“ in der Benachrichtigungsleiste.
 * Wecker laufen dort laut Android weiter, deshalb klappt das.
 */
object Watchdog {
    private const val EVERY_MS = 5L * 60_000   // alle 5 Minuten

    fun schedule(c: Context, delayMs: Long = EVERY_MS) {
        if (!Store.needsService(c)) return
        try {
            val am = c.getSystemService(AlarmManager::class.java) ?: return
            val pi = PendingIntent.getBroadcast(c, 77, Intent(c, WatchdogReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val at = SystemClock.elapsedRealtime() + delayMs
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
            }
        } catch (_: Exception) { }
    }

    fun gpsOn(c: Context): Boolean = try {
        (c.getSystemService(Context.LOCATION_SERVICE) as LocationManager).isProviderEnabled(LocationManager.GPS_PROVIDER)
    } catch (_: Exception) { false }
}

class WatchdogReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        if (!Store.needsService(c)) return
        if (!TrackingService.running) {
            // Dienst war weg: GPS-Zustand merken, damit späteres Einschalten erkannt wird
            if (!Watchdog.gpsOn(c)) Store.setGpsOnLast(c, false)
            TrackingService.ensure(c)
        }
        Watchdog.schedule(c)
    }
}
