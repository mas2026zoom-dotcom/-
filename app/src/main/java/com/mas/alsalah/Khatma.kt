package com.mas.alsalah

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.ceil
import kotlin.math.max

/**
 * خطة الختم: a reader-chosen khatma plan (one to twelve months), the daily
 * portion it implies, a reminder at the time the reader picks, and the progress
 * and badges that come with it. Progress lives in SharedPreferences so it
 * survives restarts, and the reminder is a daily alarm on its own channel so it
 * never collides with the prayer alerts.
 */

internal const val KHATMA_TOTAL_PAGES = 604

internal data class KhatmaPlan(
    val active: Boolean = false,
    val months: Int = 3,
    val startEpochDay: Long = 0L,
    val endEpochDay: Long = 0L,
    val currentPage: Int = 1,
    val reminderHour: Int = 7,
    val reminderMinute: Int = 0,
    val reminderEnabled: Boolean = true,
    val completedDays: Int = 0,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val lastCompletedEpochDay: Long = -1L,
    val badges: Set<String> = emptySet()
) {
    val readPages: Int get() = (currentPage - 1).coerceIn(0, KHATMA_TOTAL_PAGES)
    val percent: Int get() = (readPages * 100 / KHATMA_TOTAL_PAGES)
    val totalDays: Int get() = max(1, (endEpochDay - startEpochDay + 1).toInt())
    val finished: Boolean get() = readPages >= KHATMA_TOTAL_PAGES

    fun daysLeft(today: LocalDate): Int =
        max(1, (endEpochDay - today.toEpochDay() + 1).toInt())

    /** What is left today, recalculated every day so a missed day widens the portion. */
    fun portion(today: LocalDate): Int {
        if (finished) return 0
        val left = KHATMA_TOTAL_PAGES - readPages
        return max(1, ceil(left.toDouble() / daysLeft(today)).toInt()).coerceAtMost(left)
    }

    fun portionStart(today: LocalDate): Int = currentPage.coerceAtMost(KHATMA_TOTAL_PAGES)
    fun portionEnd(today: LocalDate): Int =
        (currentPage + portion(today) - 1).coerceAtMost(KHATMA_TOTAL_PAGES)

    fun doneToday(today: LocalDate): Boolean = lastCompletedEpochDay == today.toEpochDay()

    fun endDate(): LocalDate = LocalDate.ofEpochDay(endEpochDay)

    /** Marks today's portion read. Pure, so the rule is testable on its own. */
    fun completed(today: LocalDate): KhatmaPlan {
        if (!active || finished) return this
        // A second tap on the same day must not skip pages or double the count.
        if (lastCompletedEpochDay == today.toEpochDay()) return this
        val portion = portion(today)
        val yesterday = today.minusDays(1).toEpochDay()
        val streak = if (lastCompletedEpochDay == yesterday) streak + 1 else 1
        return copy(
            currentPage = (currentPage + portion).coerceAtMost(KHATMA_TOTAL_PAGES + 1),
            completedDays = completedDays + 1,
            streak = streak,
            bestStreak = max(bestStreak, streak),
            lastCompletedEpochDay = today.toEpochDay()
        )
    }
}

internal object KhatmaStore {
    private const val FILE = "khatma_plan"
    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun load(context: Context): KhatmaPlan {
        val p = prefs(context)
        return KhatmaPlan(
            active = p.getBoolean("active", false),
            months = p.getInt("months", 3).coerceIn(1, 12),
            startEpochDay = p.getLong("start", 0L),
            endEpochDay = p.getLong("end", 0L),
            currentPage = p.getInt("page", 1).coerceIn(1, KHATMA_TOTAL_PAGES + 1),
            reminderHour = p.getInt("hour", 7).coerceIn(0, 23),
            reminderMinute = p.getInt("minute", 0).coerceIn(0, 59),
            reminderEnabled = p.getBoolean("remind", true),
            completedDays = p.getInt("done_days", 0),
            streak = p.getInt("streak", 0),
            bestStreak = p.getInt("best", 0),
            lastCompletedEpochDay = p.getLong("last_done", -1L),
            badges = p.getStringSet("badges", emptySet())?.toSet() ?: emptySet()
        )
    }

    fun save(context: Context, plan: KhatmaPlan) {
        prefs(context).edit()
            .putBoolean("active", plan.active)
            .putInt("months", plan.months)
            .putLong("start", plan.startEpochDay)
            .putLong("end", plan.endEpochDay)
            .putInt("page", plan.currentPage)
            .putInt("hour", plan.reminderHour)
            .putInt("minute", plan.reminderMinute)
            .putBoolean("remind", plan.reminderEnabled)
            .putInt("done_days", plan.completedDays)
            .putInt("streak", plan.streak)
            .putInt("best", plan.bestStreak)
            .putLong("last_done", plan.lastCompletedEpochDay)
            .putStringSet("badges", plan.badges)
            .apply()
    }

    fun start(context: Context, months: Int, hour: Int, minute: Int, today: LocalDate): KhatmaPlan {
        val start = today.toEpochDay()
        val end = today.plusMonths(months.toLong()).minusDays(1).toEpochDay()
        val plan = KhatmaPlan(
            active = true,
            months = months,
            startEpochDay = start,
            endEpochDay = end,
            currentPage = 1,
            reminderHour = hour,
            reminderMinute = minute,
            reminderEnabled = true,
            completedDays = 0,
            streak = 0,
            bestStreak = 0,
            lastCompletedEpochDay = -1L,
            badges = setOf("start")
        )
        save(context, plan)
        return plan
    }

    /** Marks today's portion read, keeps the streak and opens any new badges. */
    fun completeToday(context: Context, plan: KhatmaPlan, today: LocalDate): KhatmaPlan {
        if (!plan.active || plan.finished) return plan
        return saveWithBadges(context, plan.completed(today))
    }

    fun saveWithBadges(context: Context, plan: KhatmaPlan): KhatmaPlan {
        val unlocked = plan.badges.toMutableSet()
        for (badge in KhatmaBadges.all) {
            if (plan.badges.contains(badge.id)) continue
            if (badge.unlocked(plan)) unlocked.add(badge.id)
        }
        val updated = plan.copy(badges = unlocked)
        save(context, updated)
        return updated
    }

    fun cancel(context: Context) {
        save(context, KhatmaPlan())
        KhatmaReminder.cancel(context)
    }
}

internal data class KhatmaBadge(
    val id: String,
    val title: String,
    val note: String,
    val unlocked: (KhatmaPlan) -> Boolean
)

internal object KhatmaBadges {
    val all = listOf(
        KhatmaBadge("start", "بداية الختم", "خطتك بدأت") { it.active },
        KhatmaBadge("first", "أول ورد", "أول يوم أتممته") { it.completedDays >= 1 },
        KhatmaBadge("week", "سبعة أيام", "سبعة أيام متتابعة") { it.bestStreak >= 7 },
        KhatmaBadge("fortnight", "أسبوعان", "أربعة عشر يومًا متتابعة") { it.bestStreak >= 14 },
        KhatmaBadge("month", "شهر متواصل", "ثلاثون يومًا بلا انقطاع") { it.bestStreak >= 30 },
        KhatmaBadge("quarter", "ربع المصحف", "١٥١ صفحة") { it.readPages >= 151 },
        KhatmaBadge("half", "نصف المصحف", "٣٠٢ صفحة") { it.readPages >= 302 },
        KhatmaBadge("threequarters", "ثلاثة أرباع", "٤٥٣ صفحة") { it.readPages >= 453 },
        KhatmaBadge("hundred", "مئة يوم", "مئة يوم من الورد") { it.completedDays >= 100 },
        KhatmaBadge("khatma", "ختم كامل", "٦٠٤ صفحات") { it.readPages >= KHATMA_TOTAL_PAGES }
    )
}

/* ------------------------------ the daily reminder ------------------------------ */

internal object KhatmaReminder {
    const val CHANNEL = "khatma_reminder"
    private const val REQUEST = 4101

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL) != null) return
        val channel = NotificationChannel(CHANNEL, "تذكير ورد الختم", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "تذكير يومي بورد الختم في الوقت الذي تختاره"
            enableVibration(true)
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build()
            )
        }
        manager.createNotificationChannel(channel)
    }

    fun pending(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST,
        Intent(context, KhatmaAlarmReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    fun schedule(context: Context, plan: KhatmaPlan) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (!plan.active || !plan.reminderEnabled) {
            alarm.cancel(pending(context))
            return
        }
        ensureChannel(context)
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zone)
        var at = now.toLocalDate().atTime(plan.reminderHour, plan.reminderMinute).atZone(zone)
        if (!at.isAfter(now.plusMinutes(1))) at = at.plusDays(1)
        val millis = at.toInstant().toEpochMilli()
        android.util.Log.i(
            "Khatma",
            "REMINDER_SCHEDULED at=" + plan.reminderHour + ":" + plan.reminderMinute + " next=" + at.toString()
        )
        val pendingIntent = pending(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarm.canScheduleExactAlarms()) {
            alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pendingIntent)
        } else {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pendingIntent)
        }
    }

    fun cancel(context: Context) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarm.cancel(pending(context))
    }

    fun nextFire(plan: KhatmaPlan): ZonedDateTime {
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zone)
        var at = now.toLocalDate().atTime(plan.reminderHour, plan.reminderMinute).atZone(zone)
        if (!at.isAfter(now)) at = at.plusDays(1)
        return at
    }

    fun post(context: Context, plan: KhatmaPlan) {
        ensureChannel(context)
        android.util.Log.i(
            "Khatma",
            "REMINDER_POSTED hour=" + plan.reminderHour + " minute=" + plan.reminderMinute + " id=6102"
        )
        val today = LocalDate.now()
        val start = plan.portionStart(today)
        val end = plan.portionEnd(today)
        val open = PendingIntent.getActivity(
            context,
            4201,
            Intent(context, MainActivity::class.java).putExtra("open", "khatma"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val body = if (plan.finished) "أتممت الختم، تقبّل الله" else
            "ورد اليوم: صفحة " + arDigits(start) + " إلى " + arDigits(end) + " · الختم " + arDigits(plan.percent) + "٪"
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_prayer)
            .setLargeIcon(BitmapFactory.decodeResource(context.resources, R.drawable.ic_launcher_art))
            .setContentTitle("ورد الختم اليوم")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(6102, notification)
        } catch (_: SecurityException) {
        }
    }
}

class KhatmaAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val plan = KhatmaStore.load(context)
        android.util.Log.i(
            "Khatma",
            "REMINDER_FIRED active=" + plan.active + " enabled=" + plan.reminderEnabled +
                " at=" + plan.reminderHour + ":" + plan.reminderMinute
        )
        if (plan.active && plan.reminderEnabled) {
            KhatmaReminder.post(context, plan)
            KhatmaReminder.schedule(context, plan)
        }
    }
}

/**
 * The reminder fires at the time the reader chose, always. The prayer times are
 * only used to warn that a prayer alert will land close to it; the reader can
 * keep the time or pick another one. Nothing is moved on their behalf.
 */
internal fun reminderWarning(
    hour: Int,
    minute: Int,
    prayers: List<Pair<String, LocalTime>>
): String? {
    val chosen = hour * 60 + minute
    for ((name, time) in prayers) {
        val prayer = time.hour * 60 + time.minute
        val pre = prayer - 10
        if (chosen in (pre - 5)..(prayer + 15)) {
            return "وقتك قريب من أذان $name (" + clock(prayer / 60, prayer % 60) +
                "). التذكير هيجي في " + clock(hour, minute) + " زي ما اخترت، وغيّره لو تحب."
        }
    }
    return null
}

internal fun clock(hour: Int, minute: Int): String {
    val suffix = if (hour < 12) "ص" else "م"
    val h = when {
        hour == 0 -> 12
        hour > 12 -> hour - 12
        else -> hour
    }
    return arDigits(h) + ":" + (if (minute < 10) "٠" + arDigits(minute) else arDigits(minute)) + " " + suffix
}
