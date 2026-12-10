package com.gumah.noor

import android.content.ComponentName
import android.content.Context
import android.hardware.*
import android.icu.util.IslamicCalendar
import android.icu.util.ULocale
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.*
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URL
import kotlin.math.*

class PlayerService : MediaSessionService() {
    private var session: MediaSession? = null
    override fun onCreate() {
        super.onCreate()
        session = MediaSession.Builder(this, ExoPlayer.Builder(this).build()).build()
    }
    override fun onGetSession(info: MediaSession.ControllerInfo) = session
    override fun onDestroy() { session?.player?.release(); session?.release(); super.onDestroy() }
}

private var controller: ListenableFuture<MediaController>? = null
internal fun withPlayer(c: Context, action: (MediaController) -> Unit) {
    val app = c.applicationContext
    val f = controller ?: MediaController.Builder(app,
        SessionToken(app, ComponentName(app, PlayerService::class.java))).buildAsync().also { controller = it }
    f.addListener({ runCatching { action(f.get()) } }, ContextCompat.getMainExecutor(app))
}
internal fun play(c: Context, url: String) = withPlayer(c) {
    it.setMediaItem(MediaItem.fromUri(url)); it.prepare(); it.play()
}

// تنزيل مرة واحدة ثم القراءة من الملف دون إنترنت
internal fun cached(c: Context, name: String, url: String): String {
    val f = File(c.filesDir, name)
    if (!f.exists()) {
        val text = URL(url).readText()
        JSONObject(text)
        f.writeText(text)
    }
    return f.readText()
}

internal fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
internal fun surahs(c: Context, edition: String) = JSONObject(
    cached(c, "$edition.json", "https://api.alquran.cloud/v1/quran/$edition")
).getJSONObject("data").getJSONArray("surahs").objects()

@Composable
internal fun <T> load(key: Any, block: (Context) -> T): Result<T>? {
    val c = LocalContext.current
    return produceState<Result<T>?>(null, key) {
        value = null
        value = withContext(Dispatchers.IO) { runCatching { block(c) } }
    }.value
}

@Composable
fun Tabs(prayer: @Composable () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val titles = if (java.util.Locale.getDefault().language == "en")
        listOf("Prayer", "Quran", "Radio", "Tasbih", "Qibla", "More")
    else listOf("الصلاة", "القرآن", "الراديو", "المسبحة", "القبلة", "المزيد")
    val body: @Composable () -> Unit = {
        when (tab) { 0 -> prayer(); 1 -> Quran(); 2 -> Radio(); 3 -> Tasbih(); 4 -> QiblaScreen(); else -> More() }
    }
    if (LocalConfiguration.current.screenWidthDp >= 600) Row(Modifier.safeDrawingPadding()) {
        NavigationRail(Modifier.verticalScroll(rememberScrollState())) {
            titles.forEachIndexed { i, t -> NavigationRailItem(tab == i, { tab = i }, icon = { Text(t) }) }
        }
        Column(Modifier.weight(1f)) { body() }
    } else Column(Modifier.safeDrawingPadding()) {
        ScrollableTabRow(tab, edgePadding = 0.dp) {
            titles.forEachIndexed { i, t -> Tab(tab == i, { tab = i }, text = { Text(t) }) }
        }
        body()
    }
}

@Composable
private fun Radio() {
    val c = LocalContext.current
    val data = load(Unit) {
        JSONObject(URL("https://mp3quran.net/api/v3/radios?language=ar").readText()).getJSONArray("radios").objects()
    }
    LazyColumn(Modifier.padding(16.dp)) {
        item {
            Button({ withPlayer(c) { it.pause() } }) { Text("إيقاف") }
            if (data == null) Text("جارٍ التحميل...")
            if (data?.isFailure == true) Text("تحقق من الإنترنت")
        }
        items(data?.getOrNull().orEmpty()) {
            Text(it.getString("name"), Modifier.fillMaxWidth().clickable { play(c, it.getString("url")) }.padding(14.dp))
        }
    }
}

@Composable
private fun Tasbih() {
    val p = LocalContext.current.prefs()
    var n by remember { mutableIntStateOf(p.getInt("tasbih", 0)) }
    fun set(v: Int) { n = v; p.edit().putInt("tasbih", v).apply() }
    Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
        Text("$n", fontSize = 80.sp)
        Button({ set(n + 1) }, Modifier.size(180.dp)) { Text("سبّح", fontSize = 28.sp) }
        TextButton({ set(0) }) { Text("تصفير") }
    }
}

@Composable
private fun QiblaScreen() {
    val c = LocalContext.current
    val p = c.prefs()
    var heading by remember { mutableFloatStateOf(0f) }
    val sm = c.getSystemService(SensorManager::class.java)
    val sensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    val lat = p.getFloat("lat", 0f)
    val lon = p.getFloat("lon", 0f)
    DisposableEffect(Unit) {
        val declination = GeomagneticField(lat, lon, 0f, System.currentTimeMillis()).declination
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val m = FloatArray(9); val o = FloatArray(3)
                SensorManager.getRotationMatrixFromVector(m, e.values)
                SensorManager.getOrientation(m, o)
                heading = Math.toDegrees(o[0].toDouble()).toFloat() + declination
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (sensor != null) sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(l) }
    }
    val a = Math.toRadians(lat.toDouble())
    val k = Math.toRadians(21.4225)
    val d = Math.toRadians(39.8262 - lon)
    val qibla = ((Math.toDegrees(atan2(sin(d), cos(a) * tan(k) - sin(a) * cos(d))) + 360) % 360).toFloat()
    val h = IslamicCalendar(ULocale("ar@calendar=islamic-umalqura"))
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("التاريخ الهجري: ${h.get(IslamicCalendar.DAY_OF_MONTH)}/${h.get(IslamicCalendar.MONTH) + 1}/${h.get(IslamicCalendar.YEAR)}")
        if (!p.contains("lat")) Text("حدد موقعك أولاً من تبويب الصلاة")
        else if (sensor == null) Text("لا توجد بوصلة. القبلة ${qibla.toInt()}° من الشمال")
        else {
            Text("↑", Modifier.rotate(qibla - heading), fontSize = 160.sp)
            Text("ضع الهاتف أفقياً وبعيداً عن المعادن")
        }
    }
}
