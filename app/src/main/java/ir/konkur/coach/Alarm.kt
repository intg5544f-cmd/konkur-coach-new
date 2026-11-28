package ir.konkur.coach

import android.app.*
import android.content.*
import android.media.AudioAttributes
import android.media.RingtoneManager
import java.time.LocalDate
import java.util.Calendar

fun jalali(d: LocalDate): Triple<Int, Int, Int> {
    val gy = d.year; val gm = d.monthValue; val gd = d.dayOfMonth
    val g = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
    val gy2 = if (gm > 2) gy + 1 else gy
    var days = 355666 + 365 * gy + (gy2 + 3) / 4 - (gy2 + 99) / 100 + (gy2 + 399) / 400 + gd + g[gm - 1]
    var jy = -1595 + 33 * (days / 12053); days %= 12053
    jy += 4 * (days / 1461); days %= 1461
    if (days > 365) { jy += (days - 1) / 365; days = (days - 1) % 365 }
    val jm = if (days < 186) 1 + days / 31 else 7 + (days - 186) / 30
    val jd = 1 + if (days < 186) days % 31 else (days - 186) % 30
    return Triple(jy, jm, jd)
}
val MONTHS = listOf("فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور", "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند")
fun fmt(m: Int): String = when {
    m < 60 -> "$m دقیقه"
    m % 60 == 0 -> "${m / 60} ساعت"
    else -> "${m / 60} ساعت و ${m % 60} دقیقه"
}.fa()

fun hm(m: Int) = "%02d:%02d".format(m / 60, m % 60).fa()

val QUOTES = listOf(
    "هر دقیقهٔ امروز، یک پله به آیندهٔ تو نزدیک‌تره.",
    "سخت‌ترین قدم شروع کردنه؛ تو شروع کردی، ادامه بده!",
    "پیروزی مال کسیه که امروز خسته نمی‌شه.",
    "کم‌کم می‌شه زیاد؛ فقط ول نکن.",
    "تو از دیروزت قوی‌تری و فردا از امروزت قوی‌تر می‌شی.",
    "رؤیاهات ارزش تلاش کردن دارن.",
    "تمرکز کن؛ نتیجه‌اش رو توی امتحان می‌بینی.",
    "یه متخصص کامپیوتر خوب با تمرین ساخته می‌شه، نه با شانس.",
    "نظم امروزت، موفقیت فردای توئه.",
    "به خودت افتخار کن، یه قدم دیگه جلو رفتی!"
)

object Store {
    fun p(c: Context): SharedPreferences = c.getSharedPreferences("coach", Context.MODE_PRIVATE)
    fun day(offset: Long = 0) = LocalDate.now().minusDays(offset).toString()
    fun who(c: Context) = (p(c).getString("name", "") ?: "").ifBlank { "دوست من" }
    fun winS(c: Context) = p(c).getInt("win_s", 960)
    fun winE(c: Context) = p(c).getInt("win_e", 1260)
    fun daysLeft(c: Context) = (LocalDate.parse(p(c).getString("exam", day())).toEpochDay() - LocalDate.now().toEpochDay()).toInt().coerceAtLeast(0)
    fun levels(c: Context) = (p(c).getString("levels", "") ?: "").split(",").mapNotNull { it.toIntOrNull() }
        .let { if (it.size == SUBJECTS.size) it else List(SUBJECTS.size) { 1 } }
    fun slots(c: Context) = buildSlots(winS(c), winE(c), levels(c), daysLeft(c))

    fun log(c: Context, d: String): Map<String, Int> =
        (p(c).getString("log_$d", "") ?: "").split("|").filter { it.contains(":") }
            .associate { it.substringBefore(":") to (it.substringAfter(":").toIntOrNull() ?: 0) }
    fun total(c: Context, d: String) = log(c, d).values.sum()
    fun addLog(c: Context, subject: String, min: Int) {
        val m = log(c, day()).toMutableMap()
        val v = ((m[subject] ?: 0) + min).coerceAtLeast(0)
        if (v == 0) m.remove(subject) else m[subject] = v
        p(c).edit().putString("log_" + day(), m.entries.joinToString("|") { "${it.key}:${it.value}" }).apply()
    }
    fun doneSet(c: Context): Set<Int> = (p(c).getString("sd_" + day(), "") ?: "").split(",").mapNotNull { it.toIntOrNull() }.toSet()
    fun setDone(c: Context, i: Int, s: Slot, on: Boolean) {
        val d = doneSet(c).toMutableSet(); if (on) d.add(i) else d.remove(i)
        p(c).edit().putString("sd_" + day(), d.joinToString(",")).apply()
        addLog(c, s.subject, if (on) s.end - s.start else -(s.end - s.start))
    }
    fun streak(c: Context): Int {
        var s = 0; var o = if (total(c, day()) >= 30) 0L else 1L
        while (total(c, day(o)) >= 30) { s++; o++ }
        return s
    }
    fun summary(c: Context): String {
        val t = total(c, day()); val y = total(c, day(1)); val d = t - y; val w = who(c)
        if (t == 0) return "$w، امروز تنبلی کردی 😴 فردا جبران کن!"
        val cmp = when {
            y == 0 -> "دیروز مطالعه‌ای ثبت نشده بود."
            d > 0 -> "${fmt(d)} بیشتر از دیروز 👏"
            d < 0 -> "${fmt(-d)} کمتر از دیروز؛ فردا جبران کن 💪"
            else -> "برابر با دیروز."
        }
        return "$w، امروز ${fmt(t)} درس خواندی. $cmp"
    }

    fun startTimer(c: Context, subject: String, min: Int) {
        val now = System.currentTimeMillis()
        p(c).edit().putLong("t_start", now).putLong("t_end", now + min * 60000L)
            .putString("t_sub", subject).putInt("t_min", min).apply()
        Sched.set(c, 1, now + min * 60000L, "timer")
    }
    fun finishTimer(c: Context) {
        val pr = p(c); val end = pr.getLong("t_end", 0L); if (end == 0L) return
        val el = ((minOf(System.currentTimeMillis(), end) - pr.getLong("t_start", 0L)) / 60000L).toInt()
        addLog(c, pr.getString("t_sub", "") ?: "", minOf(pr.getInt("t_min", 0), el.coerceAtLeast(0)))
        pr.edit().remove("t_end").apply(); Sched.cancel(c, 1)
    }

    /** آلارم شروع و پایان هر درس امروز + گزارش پایان روز + بازسازی نیمه‌شب */
    fun scheduleAll(c: Context) {
        for (id in 100..161) Sched.cancel(c, id)
        Sched.cancel(c, 3)
        Sched.set(c, 9, Sched.next(0, 5), "rebuild")
        if (!p(c).getBoolean("alarms_on", true)) return
        val now = System.currentTimeMillis()
        val mid = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
        slots(c).forEachIndexed { i, s ->
            val st = mid + s.start * 60000L; val en = mid + s.end * 60000L
            if (st > now) Sched.set(c, 100 + 2 * i, st, "start", s.subject, i)
            if (en > now) Sched.set(c, 101 + 2 * i, en, "end", s.subject, i)
        }
        val sum = mid + (winE(c) + 5) * 60000L
        if (sum > now) Sched.set(c, 3, sum, "summary")
    }
}

object Sched {
    private fun pi(c: Context, id: Int, type: String, sub: String = "", idx: Int = 0) =
        PendingIntent.getBroadcast(c, id, Intent(c, AlarmReceiver::class.java).putExtra("type", type).putExtra("sub", sub).putExtra("idx", idx),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun set(c: Context, id: Int, at: Long, type: String, sub: String = "", idx: Int = 0) {
        val show = PendingIntent.getActivity(c, id, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        c.getSystemService(AlarmManager::class.java).setAlarmClock(AlarmManager.AlarmClockInfo(at, show), pi(c, id, type, sub, idx))
    }
    fun cancel(c: Context, id: Int) = c.getSystemService(AlarmManager::class.java).cancel(pi(c, id, ""))
    fun next(h: Int, m: Int): Long {
        val cal = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        if (cal.timeInMillis <= System.currentTimeMillis()) cal.add(Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val who = Store.who(c); val q = QUOTES.random()
        val s = i.getStringExtra("sub") ?: ""; val idx = i.getIntExtra("idx", 0)
        when (i.getStringExtra("type")) {
            "timer" -> {
                val ts = Store.p(c).getString("t_sub", "") ?: ""; val m = Store.p(c).getInt("t_min", 0)
                Store.finishTimer(c)
                ring(c, 1, "$who، زمان $ts تمام شد؛ برو استراحت ⏰", "${fmt(m)} مطالعه ثبت شد. $q")
            }
            "start" -> ring(c, 200 + idx, if (idx == 0) "$who، الان وقت مطالعهٔ $s است 📖" else "$who، درس بعدی شروع شد: $s 🚀", q)
            "end" -> ring(c, 300 + idx, "$who، $s تمام شد! برو استراحت 😌", q)
            "summary" -> ring(c, 3, "گزارش امروز", Store.summary(c))
            "rebuild" -> Store.scheduleAll(c)
            else -> if (i.action == Intent.ACTION_BOOT_COMPLETED) Store.scheduleAll(c)
        }
    }
    private fun ring(c: Context, id: Int, title: String, text: String) {
        val nm = c.getSystemService(NotificationManager::class.java)
        val attr = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        nm.createNotificationChannel(NotificationChannel("alarm", "آلارم مطالعه", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), attr); enableVibration(true)
        })
        val open = PendingIntent.getActivity(c, id, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(c, "alarm").setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title).setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(open).setAutoCancel(true).build()
        n.flags = n.flags or Notification.FLAG_INSISTENT
        nm.notify(id, n)
    }
}
