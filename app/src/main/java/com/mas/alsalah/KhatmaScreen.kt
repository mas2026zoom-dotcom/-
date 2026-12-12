package com.mas.alsalah

import android.app.AlarmManager
import android.app.TimePickerDialog
import android.content.Context
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * خطة الختم on the reader's own paper: pick a length from one to twelve months,
 * see the portion it means today, set the reminder time, and follow progress
 * and badges. Every number here comes from the same 604-page division the
 * reader pages through.
 */

@Composable
internal fun KhatmaScreen(
    back: () -> Unit,
    onOpenPage: (Int) -> Unit,
    prayers: List<Pair<String, LocalTime>>,
    askNotifications: () -> Unit,
    askExactAlarms: () -> Unit
) {
    val context = LocalContext.current
    val today = remember { LocalDate.now() }
    var plan by remember { mutableStateOf(KhatmaStore.load(context)) }
    var months by remember { mutableStateOf(if (plan.months in 1..12) plan.months else 3) }
    var hour by remember { mutableStateOf(plan.reminderHour) }
    var minute by remember { mutableStateOf(plan.reminderMinute) }
    var slotNote by remember { mutableStateOf<String?>(null) }

    val notificationsOn = remember {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    val exactOk = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarm.canScheduleExactAlarms()
        } else true
    }

    Column(Modifier.fillMaxSize().background(QPage.Paper)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).clickable(onClick = back),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.ArrowBack, "رجوع", tint = QPage.Ink.copy(alpha = 0.8f), modifier = Modifier.size(20.dp))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("خطة الختم", color = QPage.Ink, fontFamily = AmiriQuran, fontSize = 19.sp)
                Text(
                    "ورد يومي وتذكير ومتابعة",
                    color = QPage.Ink.copy(alpha = 0.7f), fontSize = 9.5.sp, letterSpacing = 1.sp, fontFamily = PlexArabic
                )
            }
            Box(Modifier.size(40.dp))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(QPage.Rule))

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            if (!plan.active) {
                Text(
                    "كم شهرًا تريد أن تختم فيه؟",
                    color = QPage.Ink, fontFamily = AmiriQuran, fontSize = 17.sp,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End
                )
                Spacer(Modifier.height(10.dp))
                for (row in 0 until 2) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (column in 0 until 6) {
                            val value = row * 6 + column + 1
                            MonthChip(value, months == value, Modifier.weight(1f)) { months = value }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                Spacer(Modifier.height(10.dp))
                val preview = remember(months) {
                    val end = today.plusMonths(months.toLong()).minusDays(1)
                    val days = (end.toEpochDay() - today.toEpochDay() + 1).coerceAtLeast(1)
                    Triple(end, days, kotlin.math.ceil(KHATMA_TOTAL_PAGES.toDouble() / days).toInt())
                }
                PaperCard {
                    Text(
                        arDigits(months) + (if (months == 1) " شهر" else " أشهر") + " · " + arDigits(preview.third) + " صفحة في اليوم",
                        color = QPage.Ink, fontFamily = AmiriQuran, fontSize = 16.sp,
                        modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End
                    )
                    Text(
                        "تبدأ اليوم وتنتهي " + arDigitsIn(preview.first.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ar")))) +
                            " · " + arDigits(preview.second.toInt()) + " يومًا",
                        color = QPage.Ink.copy(alpha = 0.72f), fontSize = 11.sp, fontFamily = PlexArabic,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp), textAlign = TextAlign.End
                    )
                }
                Spacer(Modifier.height(10.dp))
                PaperCard {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Switch(
                            checked = plan.reminderEnabled,
                            onCheckedChange = { plan = plan.copy(reminderEnabled = it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = QPage.Paper, checkedTrackColor = QPage.Teal)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            Text("تذكير يومي بالورد", color = QPage.Ink, fontSize = 13.sp, fontFamily = PlexArabic)
                            Text(
                                "في " + clock(hour, minute),
                                color = QPage.Teal, fontSize = 11.sp, fontFamily = PlexArabic
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "تغيير",
                            color = QPage.Teal, fontSize = 12.sp, fontFamily = PlexArabic,
                            modifier = Modifier.clip(RoundedCornerShape(2.dp))
                                .clickable {
                                    TimePickerDialog(context, { _, h, m ->
                                        hour = h
                                        minute = m
                                        slotNote = reminderWarning(h, m, prayers)
                                    }, hour, minute, false).show()
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                    slotNote?.let {
                        Text(
                            it, color = QPage.Teal, fontSize = 10.5.sp, fontFamily = PlexArabic,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp), textAlign = TextAlign.End
                        )
                    }
                    if (!notificationsOn) {
                        Text(
                            "الإشعارات متوقفة، فعّلها ليصلك التذكير",
                            color = Color(0xFF9C3B2C), fontSize = 10.5.sp, fontFamily = PlexArabic,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp), textAlign = TextAlign.End
                        )
                        Text(
                            "تشغيل الإشعارات", color = QPage.Teal, fontSize = 12.sp, fontFamily = PlexArabic,
                            modifier = Modifier.fillMaxWidth().clickable { askNotifications() }.padding(top = 4.dp),
                            textAlign = TextAlign.End
                        )
                    }
                    if (!exactOk) {
                        Text(
                            "التذكير غير مضبوط بالدقيقة: اسمح بالمنبهات الدقيقة من الإعدادات",
                            color = QPage.Ink.copy(alpha = 0.72f), fontSize = 10.5.sp, fontFamily = PlexArabic,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp), textAlign = TextAlign.End
                        )
                        Text(
                            "فتح إعدادات المنبه", color = QPage.Teal, fontSize = 12.sp, fontFamily = PlexArabic,
                            modifier = Modifier.fillMaxWidth().clickable { askExactAlarms() }.padding(top = 4.dp),
                            textAlign = TextAlign.End
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                PaperButton("ابدأ الخطة", modifier = Modifier.fillMaxWidth()) {
                    slotNote = reminderWarning(hour, minute, prayers)
                    plan = KhatmaStore.start(context, months, hour, minute, today)
                    KhatmaReminder.schedule(context, plan)
                }
                Spacer(Modifier.height(24.dp))
            } else {
                val portion = plan.portion(today)
                val done = plan.doneToday(today)
                PaperCard {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        ProgressRing(plan.percent)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (plan.finished) "تم الختم" else "الختم",
                                    color = QPage.Ink, fontFamily = AmiriQuran, fontSize = 19.sp
                                )
                                if (!plan.finished) {
                                    Spacer(Modifier.width(6.dp))
                                    Text(arDigits(plan.percent), color = QPage.Ink, fontFamily = AmiriQuran, fontSize = 19.sp)
                                    Text("٪", color = QPage.Ink, fontFamily = AmiriQuran, fontSize = 15.sp)
                                }
                            }
                            Text(
                                "قرأت " + arDigits(plan.readPages) + " من " + arDigits(KHATMA_TOTAL_PAGES) + " صفحة",
                                color = QPage.Ink.copy(alpha = 0.72f), fontSize = 11.sp, fontFamily = PlexArabic
                            )
                            Text(
                                "باقي " + arDigits(plan.daysLeft(today)) + " يومًا · تنتهي " +
                                    arDigitsIn(plan.endDate().format(DateTimeFormatter.ofPattern("d MMMM", Locale("ar")))),
                                color = QPage.Ink.copy(alpha = 0.72f), fontSize = 11.sp, fontFamily = PlexArabic
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                PaperCard {
                    Text(
                        "ورد اليوم", color = QPage.Teal, fontSize = 10.sp, letterSpacing = 1.4.sp, fontFamily = PlexArabic,
                        modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End
                    )
                    Text(
                        if (plan.finished) "أتممت الختم" else "صفحة " + arDigits(plan.portionStart(today)) + " إلى " + arDigits(plan.portionEnd(today)) +
                            " · " + arDigits(portion) + " صفحات",
                        color = QPage.Ink, fontFamily = AmiriQuran, fontSize = 18.sp,
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp), textAlign = TextAlign.End
                    )
                    Text(
                        "سلسلة " + arDigits(plan.streak) + " يوم · أفضل سلسلة " + arDigits(plan.bestStreak) + " يوم · " +
                            arDigits(plan.completedDays) + " يوم مكتمل",
                        color = QPage.Ink.copy(alpha = 0.72f), fontSize = 10.5.sp, fontFamily = PlexArabic,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp), textAlign = TextAlign.End
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PaperButton("تم الورد", enabled = !done && !plan.finished, modifier = Modifier.weight(1f)) {
                            plan = KhatmaStore.completeToday(context, plan, today)
                            KhatmaReminder.schedule(context, plan)
                        }
                        PaperButton(
                            if (done) "تم اليوم ✓" else "افتح الورد",
                            filled = false,
                            enabled = true,
                            modifier = Modifier.weight(1f)
                        ) {
                            onOpenPage(plan.portionStart(today))
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    "الإنجازات", color = QPage.Ink, fontFamily = AmiriQuran, fontSize = 16.sp,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End
                )
                Spacer(Modifier.height(8.dp))
                val badges = KhatmaBadges.all
                for (row in badges.indices step 2) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (index in row until minOf(row + 2, badges.size)) {
                            val badge = badges[index]
                            val open = plan.badges.contains(badge.id)
                            BadgeTile(badge, open, Modifier.weight(1f))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Spacer(Modifier.height(6.dp))
                PaperCard {
                    Text(
                        "التذكير اليومي", color = QPage.Ink, fontSize = 13.sp, fontFamily = PlexArabic,
                        modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End
                    )
                    Text(
                        if (plan.reminderEnabled) "في " + clock(plan.reminderHour, plan.reminderMinute) + " · " +
                            "القادم " + clock(KhatmaReminder.nextFire(plan).hour, KhatmaReminder.nextFire(plan).minute)
                        else "متوقف",
                        color = QPage.Ink.copy(alpha = 0.72f), fontSize = 11.sp, fontFamily = PlexArabic,
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp), textAlign = TextAlign.End
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PaperButton("تغيير الوقت", filled = false, modifier = Modifier.weight(1f)) {
                            TimePickerDialog(context, { _, h, m ->
                                hour = h
                                minute = m
                                slotNote = reminderWarning(h, m, prayers)
                                plan = plan.copy(reminderHour = h, reminderMinute = m)
                                KhatmaStore.save(context, plan)
                                KhatmaReminder.schedule(context, plan)
                            }, plan.reminderHour, plan.reminderMinute, false).show()
                        }
                        PaperButton("إلغاء الخطة", filled = false, modifier = Modifier.weight(1f)) {
                            KhatmaStore.cancel(context)
                            plan = KhatmaPlan()
                        }
                    }
                    slotNote?.let {
                        Text(
                            it, color = QPage.Teal, fontSize = 10.5.sp, fontFamily = PlexArabic,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp), textAlign = TextAlign.End
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** Arabic-Indic digits everywhere on this screen, including formatted dates. */
internal fun arDigitsIn(text: String): String {
    val out = StringBuilder(text.length)
    for (ch in text) out.append(if (ch in '0'..'9') "٠١٢٣٤٥٦٧٨٩"[ch - '0'] else ch)
    return out.toString()
}

@Composable
private fun MonthChip(value: Int, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(42.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(if (selected) QPage.Teal else Color.Transparent)
            .drawBehind {
                if (!selected) {
                    drawRect(QPage.Ink.copy(alpha = 0.22f), style = Stroke(1.dp.toPx()))
                }
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            arDigits(value),
            color = if (selected) QPage.Paper else QPage.Ink,
            fontSize = 15.sp,
            fontFamily = PlexArabic,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun PaperCard(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .drawBehind {
                drawRect(QPage.Ink.copy(alpha = 0.16f), style = Stroke(1.dp.toPx()))
            }
            .padding(14.dp)
    ) { content() }
}

@Composable
private fun PaperButton(
    label: String,
    filled: Boolean = true,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier.height(44.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(if (filled && enabled) QPage.Teal else Color.Transparent)
            .drawBehind {
                if (!filled || !enabled) {
                    drawRect((if (enabled) QPage.Teal else QPage.Ink).copy(alpha = if (enabled) 0.7f else 0.25f), style = Stroke(1.dp.toPx()))
                }
            }
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = when {
                !enabled -> QPage.Ink.copy(alpha = 0.35f)
                filled -> QPage.Paper
                else -> QPage.Teal
            },
            fontSize = 13.sp,
            fontFamily = PlexArabic,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun ProgressRing(percent: Int) {
    val fraction = (percent / 100f).coerceIn(0f, 1f)
    Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(96.dp)) {
            val stroke = 6.dp.toPx()
            drawArc(
                color = QPage.Ink.copy(alpha = 0.12f),
                startAngle = 0f, sweepAngle = 360f, useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = QPage.Teal,
                startAngle = -90f, sweepAngle = 360f * fraction, useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
                topLeft = Offset(stroke / 2, stroke / 2),
                size = Size(size.width - stroke, size.height - stroke)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(arDigits(percent), color = QPage.Ink, fontFamily = AmiriQuran, fontSize = 21.sp)
                Text("٪", color = QPage.Ink, fontFamily = AmiriQuran, fontSize = 15.sp)
            }
            Text("من الختم", color = QPage.Ink.copy(alpha = 0.62f), fontSize = 9.sp, fontFamily = PlexArabic)
        }
    }
}

@Composable
private fun BadgeTile(badge: KhatmaBadge, open: Boolean, modifier: Modifier = Modifier) {
    Column(
        modifier
            .height(74.dp)
            .drawBehind {
                drawRect(
                    (if (open) QPage.Teal else QPage.Ink).copy(alpha = if (open) 0.55f else 0.14f),
                    style = Stroke(1.dp.toPx())
                )
            }
            .padding(9.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.End
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (open) Icon(Icons.Outlined.Check, null, tint = QPage.Teal, modifier = Modifier.size(15.dp))
            Text(
                badge.title,
                color = if (open) QPage.Ink else QPage.Ink.copy(alpha = 0.62f),
                fontFamily = AmiriQuran, fontSize = 13.sp,
                modifier = Modifier.weight(1f, fill = false), textAlign = TextAlign.End
            )
        }
        Text(
            badge.note,
            color = if (open) QPage.InkMute else QPage.Ink.copy(alpha = 0.5f),
            fontSize = 9.sp, fontFamily = PlexArabic,
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp), textAlign = TextAlign.End
        )
    }
}
