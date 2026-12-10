package com.gumah.noor

import android.app.*
import android.content.Intent
import android.media.*
import android.os.*
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.io.File

class AdhanService : Service() {
    private var player: MediaPlayer? = null
    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        if (i?.action == "STOP") { stopSelf(); return START_NOT_STICKY }
        NotificationManagerCompat.from(this).createNotificationChannel(
            NotificationChannelCompat.Builder("adhan", NotificationManagerCompat.IMPORTANCE_HIGH)
                .setName("الأذان").setSound(null, null).build())
        val stop = PendingIntent.getService(this, 2,
            Intent(this, AdhanService::class.java).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE)
        startForeground(1, NotificationCompat.Builder(this, "adhan")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("حان وقت صلاة ${i?.getStringExtra("name") ?: ""}")
            .addAction(0, "إيقاف", stop).build())
        player?.release()
        val file = File(filesDir, "adhan.mp3")
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
                setWakeMode(this@AdhanService, PowerManager.PARTIAL_WAKE_LOCK)
                if (file.exists()) setDataSource(file.path)
                else setDataSource(this@AdhanService, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
                setOnCompletionListener { stopSelf() }
                prepare()
                start()
            }
        }.getOrNull()
        if (player == null) stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() { player?.release(); player = null }
}
