package com.mas.alsalah

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/**
 * The khatma rules that must not drift: how much is due each day, what happens
 * when a day is missed, how the streak moves, and that the reminder keeps the
 * exact time the reader chose.
 */
class KhatmaTest {

    private val start = LocalDate.of(2026, 12, 12)

    private fun plan(months: Int) = KhatmaPlan(
        active = true,
        months = months,
        startEpochDay = start.toEpochDay(),
        endEpochDay = start.plusMonths(months.toLong()).minusDays(1).toEpochDay(),
        currentPage = 1
    )

    @Test
    fun oneMonthPlanAsksForAboutTwentyPagesADay() {
        val p = plan(1)
        assertEquals(31, p.totalDays)
        assertEquals(20, p.portion(start))
        assertEquals(1, p.portionStart(start))
        assertEquals(20, p.portionEnd(start))
    }

    @Test
    fun threeMonthPlanAsksForAboutSevenPagesADay() {
        val p = plan(3)
        assertEquals(7, p.portion(start))
    }

    @Test
    fun twelveMonthPlanAsksForAboutTwoPagesADay() {
        val p = plan(12)
        assertEquals(2, p.portion(start))
    }

    @Test
    fun aMissedDayWidensTheNextPortionInsteadOfSkippingPages() {
        val p = plan(3)
        val fiveDaysLater = start.plusDays(5)
        assertTrue(p.portion(fiveDaysLater) > p.portion(start))
        // Nothing is lost: the whole mushaf is still covered by the end date.
        val left = KHATMA_TOTAL_PAGES - p.readPages
        assertTrue(p.portion(fiveDaysLater) * p.daysLeft(fiveDaysLater) >= left)
    }

    @Test
    fun completingThePortionAdvancesThePageAndKeepsTheStreak() {
        val p = plan(3)
        val day1 = p.completed(start)
        assertEquals(8, day1.currentPage)
        assertEquals(1, day1.streak)
        assertEquals(1, day1.completedDays)
        assertTrue(day1.doneToday(start))

        val day2 = day1.completed(start.plusDays(1))
        assertEquals(2, day2.streak)
        assertEquals(2, day2.completedDays)
    }

    @Test
    fun markingTwiceInADayDoesNotDoubleCount() {
        val once = plan(3).completed(start)
        val twice = once.completed(start)
        assertEquals(once.currentPage, twice.currentPage)
        assertEquals(1, twice.completedDays)
        assertEquals(1, twice.streak)
    }

    @Test
    fun aGapRestartsTheStreakButKeepsTheBest() {
        val day1 = plan(3).completed(start)
        val day2 = day1.completed(start.plusDays(1))
        val afterGap = day2.completed(start.plusDays(4))
        assertEquals(1, afterGap.streak)
        assertEquals(2, afterGap.bestStreak)
        assertEquals(3, afterGap.completedDays)
    }

    @Test
    fun finishingTheMushafStopsThePortion() {
        val p = plan(1).copy(currentPage = KHATMA_TOTAL_PAGES + 1)
        assertTrue(p.finished)
        assertEquals(0, p.portion(start))
        assertEquals(100, p.percent)
    }

    @Test
    fun theReminderKeepsTheChosenTimeEvenNextToAPrayer() {
        val prayers = listOf("المغرب" to LocalTime.of(17, 2))
        // 17:05 is inside the prayer's own alert window; it must stay 17:05.
        val warning = reminderWarning(17, 5, prayers)
        assertTrue(warning != null && warning.contains("المغرب"))
        // The chosen time is never rewritten, only explained.
        assertTrue(warning!!.contains("٥:٠٥"))
        assertTrue(reminderWarning(19, 30, prayers) == null)
        assertNull(reminderWarning(9, 0, emptyList()))
    }

    @Test
    fun noPrayerTimesMeansNoWarning() {
        assertNull(reminderWarning(17, 5, emptyList()))
    }

    @Test
    fun percentTracksPagesRead() {
        val p = plan(2).copy(currentPage = 303)
        assertEquals(302, p.readPages)
        assertEquals(50, p.percent)
        assertFalse(p.finished)
    }
}
