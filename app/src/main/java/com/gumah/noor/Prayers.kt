package com.gumah.noor

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.*
import android.os.Build
import androidx.core.content.ContextCompat
import com.batoulapps.adhan.*
import com.batoulapps.adhan.data.DateComponents
import java.util.Date

fun Context.prefs(): SharedPreferences = getSharedPreferences("noor", Context.MODE_PRIVATE)

fun method(country: String) = when (country) {
    "SA", "YE" -> CalculationMethod.UMM_AL_QURA
    "EG", "LY", "SD", "SY", "LB", "IQ" -> CalculationMethod.EGYPTIAN
    "AE" -> CalculationMethod.DUBAI
    "KW" -> CalculationMethod.KUWAIT
    "QA" -> CalculationMethod.QATAR
    "US", "CA" -> CalculationMethod.NORTH_AMERICA
    "PK", "IN", "BD", "AF" -> CalculationMethod.KARACHI
    "SG", "MY", "ID" -> CalculationMethod.SINGAPORE
    else -> CalculationMethod.MUSLIM_WORLD_LEAGUE
}

fun prayers(c: Context, day: Date): List<Pair<String, Date>> {
    val p = c.prefs()
    if (!p.contains("lat")) return emptyList()
    val t = PrayerTimes(
        Coordinates(p.getFloat("lat", 0f).toDouble(), p.getFloat("lon", 0f).toDouble()),
        DateComponents.from(day),
        method(p.getString("country", "")!!).parameters
    )
    return listOf("الفجر" to t.fajr, "الظهر" to t.dhuhr, "العصر" to t.asr,
        "المغرب" to t.maghrib, "العشاء" to t.isha)
}

fun scheduleNext(c: Context) {
    val now = System.currentTimeMillis()
    val next = (prayers(c, Date(now)) + prayers(c, Date(now + 86_400_000)))
        .firstOrNull { it.second.time > now + 60_000 } ?: return
    val pi = PendingIntent.getBroadcast(c, 1,
        Intent(c, PrayerReceiver::class.java).setAction("ADHAN").putExtra("name", next.first),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    val am = c.getSystemService(AlarmManager::class.java)
    if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
        am.setAlarmClock(AlarmManager.AlarmClockInfo(next.second.time, pi), pi)
    else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.second.time, pi)
}

class PrayerReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == "ADHAN") runCatching {
            ContextCompat.startForegroundService(c,
                Intent(c, AdhanService::class.java).putExtra("name", i.getStringExtra("name")))
        }
        scheduleNext(c)
    }
}
