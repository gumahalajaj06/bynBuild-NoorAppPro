package com.gumah.noor

import android.content.Context
import android.icu.util.IslamicCalendar
import android.icu.util.ULocale
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URL

private fun text(c: Context, name: String, url: String): String {
    val f = File(c.filesDir, name)
    if (f.exists()) return f.readText()
    return URL(url).readText().also {
        require(it.trimStart().startsWith("[") || it.trimStart().startsWith("{"))
        f.writeText(it)
    }
}

private fun adhkar(c: Context) = JSONArray(text(c, "adhkar.json",
    "https://raw.githubusercontent.com/rn0x/Adhkar-json/main/adhkar.json")).objects()
    .map { cat ->
        cat.getString("category") to cat.getJSONArray("array").objects()
            .map { it.getString("text") to it.optInt("count", 1) }
    }

private fun hadith(c: Context) = listOf("nawawi" to "الأربعون النووية", "bukhari" to "صحيح البخاري", "muslim" to "صحيح مسلم")
    .map { (id, title) ->
        title to {
            JSONObject(text(c, "$id.json", "https://cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1/editions/ara-$id.min.json"))
                .getJSONArray("hadiths").objects().map { it.getString("text") to 0 }
        }
    }

private fun names(c: Context) = JSONObject(text(c, "asma.json", "https://api.aladhan.com/v1/asmaAlHusna"))
    .getJSONArray("data").objects().map { it.getString("name") to 0 }

@Composable
fun More() {
    var screen by remember { mutableStateOf("") }
    BackHandler(screen.isNotEmpty()) { screen = "" }
    when (screen) {
        "" -> Column(Modifier.padding(16.dp)) {
            listOf("الأذكار", "الأحاديث", "أسماء الله الحسنى", "رمضان والختمة", "المكتبة").forEach {
                Button({ screen = it }, Modifier.fillMaxWidth()) { Text(it) }
            }
        }
        "الأذكار" -> Sections { c -> adhkar(c).map { (t, list) -> t to { list } } }
        "الأحاديث" -> Sections(::hadith)
        "أسماء الله الحسنى" -> Sections { c -> listOf("أسماء الله الحسنى" to { names(c) }) }
        "المكتبة" -> Library()
        else -> Ramadan()
    }
}

@Composable
private fun Sections(source: (Context) -> List<Pair<String, () -> List<Pair<String, Int>>>>) {
    var chosen by remember { mutableStateOf<(() -> List<Pair<String, Int>>)?>(null) }
    BackHandler(chosen != null) { chosen = null }
    val open = chosen
    if (open != null) {
        val data = load(open) { open() }
        val done = remember(open) { mutableStateMapOf<Int, Int>() }
        val list = data?.getOrNull()
        if (list == null) Text(if (data == null) "جارٍ التحميل..." else "تعذر التنزيل")
        else LazyColumn(Modifier.padding(16.dp)) {
            items(list.size) { i ->
                val (t, count) = list[i]
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable {
                    if ((done[i] ?: 0) < count) done[i] = (done[i] ?: 0) + 1
                }) {
                    Text(t, Modifier.padding(12.dp), fontSize = 20.sp, lineHeight = 34.sp)
                    if (count > 0) Text("${done[i] ?: 0} / $count", Modifier.padding(12.dp))
                }
            }
        }
    } else {
        val data = load(Unit) { source(it) }
        val list = data?.getOrNull()
        if (list == null) Text(if (data == null) "جارٍ التحميل..." else "تعذر التنزيل")
        else LazyColumn {
            items(list) { (title, fetch) ->
                Text(title, Modifier.fillMaxWidth().clickable { chosen = fetch }.padding(16.dp))
            }
        }
    }
}

@Composable
private fun Ramadan() {
    val page = LocalContext.current.prefs().getInt("page", 1)
    val days = remember {
        val cal = IslamicCalendar(ULocale("ar@calendar=islamic-umalqura"))
        var n = 0
        while (cal.get(IslamicCalendar.MONTH) != IslamicCalendar.RAMADAN && n < 400) {
            cal.add(IslamicCalendar.DATE, 1); n++
        }
        n
    }
    Column(Modifier.padding(16.dp)) {
        Text(if (days == 0) "رمضان مبارك" else "باقي على رمضان تقريباً $days يوماً (حسب تقويم أم القرى)")
        Text("الختمة: صفحة $page من 604")
        LinearProgressIndicator({ page / 604f }, Modifier.fillMaxWidth())
        Text("لختمة في 30 يوماً: نحو 21 صفحة يومياً")
    }
}

@Composable
private fun Library() {
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    val books = listOf(
        "قصص الأنبياء - ابن كثير" to "https://shamela.ws/book/932",
        "السيرة النبوية - ابن هشام" to "https://shamela.ws/book/23833",
        "الحج والعمرة: التحقيق والإيضاح - ابن باز" to "https://ketabonline.com/ar/books/3934")
    LazyColumn(Modifier.padding(16.dp)) {
        items(books) { (title, url) ->
            Text(title, Modifier.fillMaxWidth().clickable { runCatching { uri.openUri(url) } }.padding(16.dp))
        }
    }
}
