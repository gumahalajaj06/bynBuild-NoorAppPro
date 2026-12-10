package com.gumah.noor

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.util.Locale
import kotlin.concurrent.thread

private const val DEFAULT_SERVER = "https://server8.mp3quran.net/afs/"
private fun download(url: String, f: File) {
    if (f.exists()) return
    f.parentFile?.mkdirs()
    val tmp = File(f.path + ".tmp")
    URL(url).openStream().use { i -> tmp.outputStream().use { i.copyTo(it) } }
    check(tmp.renameTo(f))
}
private fun audioFile(c: Context, server: String, n: Int) = File(c.filesDir, "audio/${server.hashCode()}_$n.mp3")

@Composable
fun Quran() {
    val c = LocalContext.current
    val p = c.prefs()
    var screen by remember { mutableStateOf("list") }
    var surah by remember { mutableIntStateOf(p.getInt("surah", 0).coerceAtLeast(0)) }
    var page by remember { mutableIntStateOf(p.getInt("page", 1)) }
    BackHandler(screen != "list") { screen = "list" }
    Column {
        Row {
            TextButton({ screen = "list" }) { Text("السور") }
            TextButton({ screen = "pages" }) { Text("المصحف المصور") }
            TextButton({ screen = "search" }) { Text("بحث") }
            TextButton({ screen = "reciters" }) { Text("القراء") }
        }
        Row {
            TextButton({ withPlayer(c) { if (it.isPlaying) it.pause() else it.play() } }) { Text("تشغيل/إيقاف") }
            TextButton({ withPlayer(c) { it.repeatMode =
                if (it.repeatMode == Player.REPEAT_MODE_ONE) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE } }) { Text("تكرار للحفظ") }
        }
        fun openSurah(i: Int) { surah = i; p.edit().putInt("surah", i).apply(); screen = "read" }
        when (screen) {
            "pages" -> Pages(page) { page = it; p.edit().putInt("page", it).apply() }
            "search" -> Search(::openSurah)
            "reciters" -> Reciters { screen = "list" }
            "read" -> Reader(surah) { page = it; screen = "pages" }
            else -> Loaded("quran-uthmani") { list ->
                LazyColumn {
                    items(list.indices.toList()) { i ->
                        Text("${i + 1}. ${list[i].getString("name")}",
                            Modifier.fillMaxWidth().clickable { openSurah(i) }.padding(14.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Loaded(edition: String, content: @Composable (List<JSONObject>) -> Unit) {
    var retry by remember { mutableIntStateOf(0) }
    val data = load("$edition$retry") { surahs(it, edition) }
    val list = data?.getOrNull()
    if (list != null) content(list)
    else if (data == null) Text("جارٍ التحميل...", Modifier.padding(16.dp))
    else Button({ retry++ }) { Text("تعذر التنزيل، أعد المحاولة") }
}

@Composable
private fun Reader(index: Int, openPage: (Int) -> Unit) {
    val c = LocalContext.current
    var mode by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("") }
    Loaded(listOf("quran-uthmani", "ar.muyassar", "en.sahih")[mode]) { list ->
        val ayahs = list[index].getJSONArray("ayahs").objects()
        val server = c.prefs().getString("server", DEFAULT_SERVER)!!
        val name = "%03d.mp3".format(Locale.US, index + 1)
        LazyColumn(Modifier.padding(horizontal = 16.dp)) {
            item {
                Row {
                    TextButton({ mode = (mode + 1) % 3 }) { Text(listOf("التفسير", "English", "النص")[mode]) }
                    TextButton({ openPage(ayahs[0].getInt("page")) }) { Text("صور") }
                    TextButton({
                        val f = audioFile(c, server, index + 1)
                        play(c, if (f.exists()) Uri.fromFile(f).toString() else server + name)
                    }) { Text("استماع") }
                    TextButton({
                        status = "جارٍ التنزيل..."
                        thread {
                            val ok = runCatching { download(server + name, audioFile(c, server, index + 1)) }.isSuccess
                            status = if (ok) "تم التنزيل" else "فشل التنزيل"
                        }
                    }) { Text("تنزيل") }
                }
                Text("اضغط على آية لسماعها وما بعدها (العفاسي) $status")
            }
            items(ayahs.size) { i ->
                Text("${ayahs[i].getString("text")} ﴿${ayahs[i].getInt("numberInSurah")}﴾",
                    Modifier.fillMaxWidth().clickable {
                        val items = ayahs.drop(i).map {
                            MediaItem.fromUri("https://cdn.islamic.network/quran/audio/128/ar.alafasy/${it.getInt("number")}.mp3")
                        }
                        withPlayer(c) { it.setMediaItems(items); it.prepare(); it.play() }
                    }.padding(vertical = 8.dp), fontSize = 22.sp, lineHeight = 40.sp)
            }
        }
    }
}

@Composable
private fun Pages(start: Int, onPage: (Int) -> Unit) {
    val state = rememberPagerState(start - 1) { 604 }
    LaunchedEffect(state.currentPage) { onPage(state.currentPage + 1) }
    Text("صفحة ${state.currentPage + 1} من 604", Modifier.padding(horizontal = 16.dp))
    HorizontalPager(state, Modifier.fillMaxSize()) { i ->
        val image = load(i) {
            val n = "page%03d.png".format(Locale.US, i + 1)
            val f = File(it.filesDir, "pages/$n")
            download("https://android.quran.com/data/width_1024/$n", f)
            BitmapFactory.decodeFile(f.path)!!.asImageBitmap()
        }
        Box(Modifier.fillMaxSize().background(Color(0xFFFFF8E7)), Alignment.Center) {
            val bmp = image?.getOrNull()
            if (bmp != null) Image(bmp, "صفحة ${i + 1}", Modifier.fillMaxSize())
            else Text(if (image == null) "جارٍ التحميل..." else "تحقق من الإنترنت", color = Color.Black)
        }
    }
}

@Composable
private fun Search(open: (Int) -> Unit) {
    var q by remember { mutableStateOf("") }
    Loaded("quran-simple-clean") { list ->
        val results = remember(q) {
            if (q.trim().length < 2) emptyList() else list.flatMapIndexed { i, s ->
                s.getJSONArray("ayahs").objects().filter { q.trim() in it.getString("text") }
                    .map { i to "${s.getString("name")} ${it.getInt("numberInSurah")}: ${it.getString("text")}" }
            }
        }
        LazyColumn(Modifier.padding(16.dp)) {
            item {
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), label = { Text("اكتب دون تشكيل") })
                Text("النتائج: ${results.size}")
            }
            items(results) { (i, text) -> Text(text, Modifier.clickable { open(i) }.padding(vertical = 10.dp)) }
        }
    }
}

@Composable
private fun Reciters(done: () -> Unit) {
    val c = LocalContext.current
    val data = load(Unit) {
        JSONObject(cached(it, "reciters.json", "https://mp3quran.net/api/v3/reciters?language=ar"))
            .getJSONArray("reciters").objects().flatMap { r ->
                r.getJSONArray("moshaf").objects().map { m ->
                    "${r.getString("name")} - ${m.getString("name")}" to m.getString("server")
                }
            }
    }
    LazyColumn(Modifier.padding(16.dp)) {
        item { if (data == null) Text("جارٍ التحميل...") else if (data.isFailure) Text("تحقق من الإنترنت") }
        items(data?.getOrNull().orEmpty()) { (name, server) ->
            Text(name, Modifier.fillMaxWidth().clickable {
                c.prefs().edit().putString("server", server).apply(); done()
            }.padding(12.dp))
        }
    }
}
