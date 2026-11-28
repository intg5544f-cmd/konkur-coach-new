package ir.konkur.coach

import android.Manifest
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDate

fun String.fa() = map { if (it in '0'..'9') '۰' + (it - '0') else it }.joinToString("")
fun Int.fa() = toString().fa()
fun pickTime(c: Context, cur: Int, set: (Int) -> Unit) =
    TimePickerDialog(c, { _, h, m -> set(h * 60 + m) }, cur / 60, cur % 60, true).show()

@Composable
fun Footer() = Text("سازنده: مهدی آرام", Modifier.fillMaxWidth().padding(6.dp), textAlign = TextAlign.Center, fontSize = 11.sp)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33)
            registerForActivityResult(ActivityResultContracts.RequestPermission()) {}.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme { Surface(Modifier.fillMaxSize()) { App() } }
            }
        }
    }
}

@Composable
fun App() {
    val c = LocalContext.current
    var ready by remember { mutableStateOf(Store.p(c).getBoolean("ready", false)) }
    if (!ready) Onboarding { ready = true } else Home { ready = false }
}

@Composable
fun Onboarding(done: () -> Unit) {
    val c = LocalContext.current; val p = Store.p(c)
    var name by remember { mutableStateOf(p.getString("name", "") ?: "") }
    var days by remember { mutableStateOf(if (p.getBoolean("ready", false)) Store.daysLeft(c).toString() else "200") }
    var ws by remember { mutableIntStateOf(Store.winS(c)) }
    var we by remember { mutableIntStateOf(Store.winE(c)) }
    val levels = remember { mutableStateListOf(*Store.levels(c).toTypedArray()) }
    val names = listOf("ضعیف", "متوسط", "قوی", "حذف")
    val okWin = we - ws >= 30
    LazyColumn(Modifier.fillMaxSize().padding(20.dp).statusBarsPadding()) {
        item {
            Text("سلام! 👋", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text("هنرستان کامپیوتر؛ مربی مطالعهٔ تو", Modifier.padding(bottom = 12.dp))
            OutlinedTextField(name, { name = it.take(20) }, label = { Text("اسم کوچکت چیه؟") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(days, { days = it.filter(Char::isDigit).take(3) }, label = { Text("چند روز تا آزمون مانده؟ (هر روز خودکار کم می‌شود)") }, modifier = Modifier.fillMaxWidth())
            Text("چه ساعت‌هایی مطالعه می‌کنی؟", Modifier.padding(top = 14.dp), fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ pickTime(c, ws) { ws = it } }, Modifier.weight(1f)) { Text("از ${hm(ws)}") }
                OutlinedButton({ pickTime(c, we) { we = it } }, Modifier.weight(1f)) { Text("تا ${hm(we)}") }
            }
            if (!okWin) Text("ساعت پایان باید بعد از شروع باشد.", color = MaterialTheme.colorScheme.error)
            Text("سطح هر درس (لمس کن تا عوض شود؛ درس‌های لازم‌نداشته را «حذف» کن)", Modifier.padding(top = 14.dp, bottom = 6.dp))
        }
        itemsIndexed(SUBJECTS) { i, s ->
            if (i == 0 || SUBJECTS[i - 1].group != s.group)
                Text("دروس ${s.group}", Modifier.padding(top = 10.dp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(s.name, Modifier.weight(1f))
                FilledTonalButton({ levels[i] = (levels[i] + 1) % 4 }) { Text(names[levels[i]]) }
            }
        }
        item {
            Button({
                p.edit().putString("name", name.trim())
                    .putString("exam", LocalDate.now().plusDays(days.toLongOrNull() ?: 200).toString())
                    .putInt("win_s", ws).putInt("win_e", we)
                    .putString("levels", levels.joinToString(",")).putBoolean("ready", true).apply()
                Store.scheduleAll(c); done()
            }, Modifier.fillMaxWidth().padding(top = 16.dp), enabled = name.isNotBlank() && okWin) { Text("ساخت برنامه") }
            Footer()
        }
    }
}

@Composable
fun Home(reset: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    val items = listOf("🏠" to "خانه", "⏱" to "درس و تایمر", "📊" to "گزارش", "⚙️" to "تنظیمات")
    Scaffold(bottomBar = {
        Column {
            Footer()
            NavigationBar {
                items.forEachIndexed { i, it -> NavigationBarItem(tab == i, { tab = i }, { Text(it.first) }, label = { Text(it.second, fontSize = 10.sp) }) }
            }
        }
    }) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> HomeTab()
                1 -> TimerTab()
                2 -> Report()
                else -> SettingsTab(reset)
            }
        }
    }
}

@Composable
fun HomeTab() {
    val c = LocalContext.current
    val slots = remember { Store.slots(c) }
    val done = remember { mutableStateListOf(*Store.doneSet(c).toTypedArray()) }
    val (jy, jm, jd) = jalali(LocalDate.now())
    val tot = slots.sumOf { it.end - it.start }.coerceAtLeast(1)
    val dm = done.sumOf { slots.getOrNull(it)?.let { s -> s.end - s.start } ?: 0 }
    LazyColumn(Modifier.fillMaxSize().padding(20.dp).statusBarsPadding()) {
        item {
            Text("سلام ${Store.who(c)} 👋", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text("${jd.fa()} ${MONTHS[jm - 1]} ${jy.fa()}", fontSize = 13.sp)
            Card(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(Store.daysLeft(c).fa(), fontSize = 56.sp, fontWeight = FontWeight.Bold)
                    Text("روز تا آزمون مانده")
                }
            }
            Text("برنامهٔ امروز: ${hm(Store.winS(c))} تا ${hm(Store.winE(c))}", fontWeight = FontWeight.Bold)
            Text("پیشرفت: ${(dm * 100 / tot).fa()}٪", fontSize = 12.sp)
            LinearProgressIndicator(progress = { dm / tot.toFloat() }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            if (slots.isEmpty()) Text("بازهٔ مطالعه یا درس‌ها را در تنظیمات بررسی کن.")
        }
        itemsIndexed(slots) { i, s ->
            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(i in done, { on -> if (on) done.add(i) else done.remove(i); Store.setDone(c, i, s, on) })
                    Column(Modifier.weight(1f)) {
                        Text(s.subject, fontWeight = FontWeight.Bold)
                        Text("${hm(s.start)} – ${hm(s.end)}  (${fmt(s.end - s.start)})", fontSize = 12.sp)
                    }
                }
            }
        }
        item { Text("وقتی درسی را خواندی، تیک بزن تا در گزارش ثبت شود.", Modifier.padding(top = 8.dp), fontSize = 11.sp) }
    }
}

@Composable
fun TimerTab() {
    val c = LocalContext.current; val p = Store.p(c)
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var tick by remember { mutableIntStateOf(0) }
    var subject by remember { mutableStateOf(SUBJECTS[0].name) }
    var min by remember { mutableStateOf("") }
    var lazy by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    val refresh = tick
    val end = p.getLong("t_end", 0L)
    val over = end != 0L && now >= end
    LaunchedEffect(over) { if (over) { Store.finishTimer(c); tick = refresh + 1 } }
    Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        if (end != 0L && !over) {
            val s = ((end - now) / 1000).toInt().coerceAtLeast(0)
            Text(p.getString("t_sub", "") ?: "", fontSize = 20.sp)
            Text("%02d:%02d".format(s / 60, s % 60).fa(), fontSize = 72.sp, fontWeight = FontWeight.Bold)
            Text("با بستن برنامه هم آلارم پایان زنگ می‌خورد", fontSize = 12.sp)
            Button({ Store.finishTimer(c); tick = refresh + 1 }, Modifier.padding(top = 16.dp)) { Text("توقف و ثبت زمان خوانده‌شده") }
        } else {
            Text("${Store.who(c)}، کدوم درس رو می‌خوای بخونی؟", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Box(Modifier.padding(top = 16.dp)) {
                OutlinedButton({ menu = true }) { Text(subject) }
                DropdownMenu(menu, { menu = false }) {
                    SUBJECTS.forEach { s -> DropdownMenuItem({ Text(s.name) }, { subject = s.name; menu = false }) }
                }
            }
            OutlinedTextField(min, { min = it.filter(Char::isDigit).take(3); lazy = false }, label = { Text("چند دقیقه وقت می‌ذاری؟") }, modifier = Modifier.padding(vertical = 12.dp))
            if (lazy) Text("${Store.who(c)}، زمان رو وارد نکردی؛ امروز تنبلی کردی! 😴", color = MaterialTheme.colorScheme.error)
            Button({
                val m = min.toIntOrNull() ?: 0
                if (m <= 0) lazy = true else { Store.startTimer(c, subject, m); tick = refresh + 1 }
            }) { Text("شروع") }
        }
    }
}

@Composable
fun Report() {
    val c = LocalContext.current
    val y = Store.total(c, Store.day(1))
    val week = (6L downTo 0L).map { Store.total(c, Store.day(it)) }
    val mx = week.max().coerceAtLeast(1)
    LazyColumn(Modifier.fillMaxSize().padding(20.dp).statusBarsPadding()) {
        item {
            Text("گزارش امروز", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(Store.summary(c), Modifier.padding(vertical = 8.dp), fontSize = 17.sp)
            Text("دیروز: ${fmt(y)}   |   🔥 رکورد پیاپی: ${Store.streak(c).fa()} روز")
            Text("نمودار ۷ روز اخیر (عدد بالای ستون: ساعت)", Modifier.padding(top = 20.dp, bottom = 8.dp), fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth().height(130.dp), Arrangement.spacedBy(6.dp), Alignment.Bottom) {
                week.forEach { m ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text((m / 60).fa(), fontSize = 10.sp)
                        Box(Modifier.fillMaxWidth().height((m * 100 / mx).coerceAtLeast(2).dp)
                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp)))
                    }
                }
            }
            Text("به تفکیک درس (امروز)", Modifier.padding(top = 16.dp), fontWeight = FontWeight.Bold)
        }
        itemsIndexed(Store.log(c, Store.day()).toList()) { _, e -> Text("• ${e.first}: ${fmt(e.second)}") }
    }
}

@Composable
fun SettingsTab(reset: () -> Unit) {
    val c = LocalContext.current; val p = Store.p(c)
    var name by remember { mutableStateOf(Store.who(c).let { if (it == "دوست من") "" else it }) }
    var days by remember { mutableStateOf(Store.daysLeft(c).toString()) }
    var ws by remember { mutableIntStateOf(Store.winS(c)) }
    var we by remember { mutableIntStateOf(Store.winE(c)) }
    var on by remember { mutableStateOf(p.getBoolean("alarms_on", true)) }
    LazyColumn(Modifier.fillMaxSize().padding(20.dp).statusBarsPadding()) {
        item {
            Text("تنظیمات", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(name, { name = it.take(20); p.edit().putString("name", name.trim()).apply() }, label = { Text("اسم کوچک") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(days, { days = it.filter(Char::isDigit).take(3) }, label = { Text("روز تا آزمون") }, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Button({ p.edit().putString("exam", LocalDate.now().plusDays(days.toLongOrNull() ?: 0).toString()).apply(); Store.scheduleAll(c) }) { Text("ثبت") }
            }
            Text("ساعت‌های مطالعه", Modifier.padding(top = 16.dp), fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ pickTime(c, ws) { if (we - it >= 30) { ws = it; p.edit().putInt("win_s", it).apply(); Store.scheduleAll(c) } } }, Modifier.weight(1f)) { Text("از ${hm(ws)}") }
                OutlinedButton({ pickTime(c, we) { if (it - ws >= 30) { we = it; p.edit().putInt("win_e", it).apply(); Store.scheduleAll(c) } } }, Modifier.weight(1f)) { Text("تا ${hm(we)}") }
            }
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("آلارم شروع و پایان درس‌ها", Modifier.weight(1f))
                Switch(on, { on = it; p.edit().putBoolean("alarms_on", it).apply(); Store.scheduleAll(c) })
            }
            Text("برای اینکه گوشی (شیائومی، سامسونگ و...) آلارم‌ها را نبندد، بهینه‌سازی باتری را برای این برنامه خاموش کن.", Modifier.padding(top = 16.dp), fontSize = 13.sp)
            OutlinedButton({ c.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }) { Text("باز کردن تنظیمات باتری") }
            TextButton(reset, Modifier.padding(top = 12.dp)) { Text("تغییر دروس و سطح‌ها") }
        }
    }
}
