package com.gumah.noor

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.location.Geocoder
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.text.DateFormat
import java.util.Date
import kotlin.concurrent.thread

private const val ID = "90---azan---90---azan--many----sound----mp3---alazan"

class MainActivity : ComponentActivity() {
    private var version by mutableIntStateOf(0)
    private var status by mutableStateOf("")
    private var sounds by mutableStateOf(listOf<String>())

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        setContent {
            val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                if (it[Manifest.permission.ACCESS_COARSE_LOCATION] == true) locate()
                else status = "يلزم إذن الموقع لحساب المواقيت"
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(darkColorScheme(primary = Color(0xFFD4AF37), background = Color(0xFF062B22))) {
                    Surface(Modifier.fillMaxSize()) { Tabs {
                        LazyColumn(Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            item {
                                Text("نور", style = MaterialTheme.typography.displaySmall)
                                Button({ ask.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION,
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.POST_NOTIFICATIONS)) }) { Text("تحديد موقعي") }
                                Text("الدولة: ${version.let { prefs().getString("country", "—") }}  $status")
                            }
                            items(version.let { prayers(this@MainActivity, Date()) }) { (n, t) ->
                                Card(Modifier.fillMaxWidth()) {
                                    Text("$n   ${DateFormat.getTimeInstance(DateFormat.SHORT).format(t)}",
                                        Modifier.padding(16.dp))
                                }
                            }
                            item {
                                Button({ loadSounds() }) { Text("اختيار صوت الأذان") }
                                OutlinedButton({ ContextCompat.startForegroundService(this@MainActivity,
                                    Intent(this@MainActivity, AdhanService::class.java)) }) { Text("تجربة الصوت") }
                            }
                            items(sounds) { name ->
                                Text(name, Modifier.fillMaxWidth().clickable { download(name) }.padding(8.dp))
                            }
                        }
                    }
                }
            }
        }
        }
        scheduleNext(this)
    }

    @SuppressLint("MissingPermission")
    private fun locate() {
        val lm = getSystemService(LocationManager::class.java)
        val provider = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .firstOrNull { it in lm.allProviders && lm.isProviderEnabled(it) }
        if (provider == null) { status = "فعّل خدمة الموقع"; return }
        status = "جارٍ التحديد..."
        runCatching {
            LocationManagerCompat.getCurrentLocation(lm, provider,
                null as android.os.CancellationSignal?, ContextCompat.getMainExecutor(this)) { loc ->
                if (loc == null) status = "تعذر تحديد الموقع" else thread {
                    @Suppress("DEPRECATION")
                    val code = runCatching {
                        Geocoder(this).getFromLocation(loc.latitude, loc.longitude, 1)?.firstOrNull()?.countryCode
                    }.getOrNull() ?: resources.configuration.locales[0].country
                    prefs().edit().putFloat("lat", loc.latitude.toFloat())
                        .putFloat("lon", loc.longitude.toFloat()).putString("country", code).apply()
                    scheduleNext(this)
                    runOnUiThread { status = ""; version++ }
                }
            }
        }.onFailure { status = "تعذر تحديد الموقع" }
    }

    private fun loadSounds() {
        status = "جارٍ تحميل القائمة..."
        thread {
            val r = runCatching {
                val files = JSONObject(URL("https://archive.org/metadata/$ID").readText()).getJSONArray("files")
                (0 until files.length()).map { files.getJSONObject(it).getString("name") }
                    .filter { it.endsWith(".mp3", true) }
            }
            runOnUiThread { sounds = r.getOrDefault(emptyList()); status = if (r.isSuccess) "" else "تحقق من الإنترنت" }
        }
    }

    private fun download(name: String) {
        status = "جارٍ التنزيل..."
        thread {
            val ok = runCatching {
                val tmp = File(filesDir, "adhan.tmp")
                URL("https://archive.org/download/$ID/${Uri.encode(name, "/")}").openStream()
                    .use { input -> tmp.outputStream().use { input.copyTo(it) } }
                check(tmp.renameTo(File(filesDir, "adhan.mp3")))
            }.isSuccess
            runOnUiThread { status = if (ok) "تم حفظ الأذان" else "فشل التنزيل"; if (ok) sounds = emptyList() }
        }
    }
}
