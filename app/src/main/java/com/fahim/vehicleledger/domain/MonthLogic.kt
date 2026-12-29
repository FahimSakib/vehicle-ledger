package com.fahim.vehicleledger.domain

import com.fahim.vehicleledger.data.local.DailyEntryEntity
import java.time.LocalDate
import java.time.YearMonth

data class DayRow(
    val date: LocalDate,
    val cost: Long,
    val due: Long,
    val income: Long,
    val isToday: Boolean
)

data class MonthSection(
    val yearMonth: YearMonth,
    val isCurrentMonth: Boolean,
    val rows: List<DayRow>,
    val totalCost: Long,
    val totalDue: Long,
    val totalIncome: Long
)

object MonthLogic {

    /**
     * Lazy auto-expansion rule (zero cron / zero background wakeups):
     * - Normal days: show through the last day of the current month.
     * - On the very last day of the current month: automatically include the full next month too.
     */
    fun targetEndDate(today: LocalDate): LocalDate {
        val currentMonth = YearMonth.from(today)
        return if (today.dayOfMonth == currentMonth.lengthOfMonth()) {
            currentMonth.plusMonths(1).atEndOfMonth()
        } else {
            currentMonth.atEndOfMonth()
        }
    }

    fun buildMonthSections(
        startDate: LocalDate,
        today: LocalDate,
        entries: Map<Long, DailyEntryEntity>
    ): List<MonthSection> {
        val maxEntryDate = entries.keys.maxOrNull()?.let(LocalDate::ofEpochDay)
        val endDate = maxOf(
            targetEndDate(today),
            startDate,
            maxEntryDate ?: startDate
        )

        val currentMonth = YearMonth.from(today)
        val sections = mutableListOf<MonthSection>()

        var ym = YearMonth.from(startDate)
        val endYm = YearMonth.from(endDate)

        while (!ym.isAfter(endYm)) {
            val firstDay = maxOf(ym.atDay(1), startDate)
            val lastDay = minOf(ym.atEndOfMonth(), endDate)

            val rows = ArrayList<DayRow>((lastDay.dayOfMonth - firstDay.dayOfMonth + 1).coerceAtLeast(1))
            var monthCost = 0L
            var monthDue = 0L
            var monthIncome = 0L

            var cursor = firstDay
            while (!cursor.isAfter(lastDay)) {
                val entry = entries[cursor.toEpochDay()]
                val c = entry?.cost ?: 0L
                val d = entry?.due ?: 0L
                val i = entry?.income ?: 0L
                monthCost += c
                monthDue += d
                monthIncome += i
                rows.add(
                    DayRow(
                        date = cursor,
                        cost = c,
                        due = d,
                        income = i,
                        isToday = cursor == today
                    )
                )
                cursor = cursor.plusDays(1)
            }

            sections.add(
                MonthSection(
                    yearMonth = ym,
                    isCurrentMonth = ym == currentMonth,
                    rows = rows,
                    totalCost = monthCost,
                    totalDue = monthDue,
                    totalIncome = monthIncome
                )
            )

            ym = ym.plusMonths(1)
        }

        return sections
    }

    private val bnDigits = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')

    /**
     * Parses both English digits (0-9) and Bengali digits (০-৯), stripping spaces/commas.
     * Returns 0 for empty input.
     */
    fun parseWholeAmount(raw: String): Long {
        if (raw.isBlank()) return 0L
        val normalized = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                in '0'..'9' -> normalized.append(ch)
                in '০'..'৯' -> normalized.append('0' + (ch - '০'))
                // ignore commas, spaces, other non-digits
            }
        }
        return if (normalized.isEmpty()) 0L else normalized.toString().toLongOrNull() ?: Long.MAX_VALUE / 4
    }

    /**
     * Normalizes typed input for live cell editing (keeps only digits, converts Bengali digits to ASCII internally).
     */
    fun sanitizeDigits(raw: String, maxLength: Int = 12): String {
        val out = StringBuilder(raw.length.coerceAtMost(maxLength))
        for (ch in raw) {
            if (out.length >= maxLength) break
            when (ch) {
                in '0'..'9' -> out.append(ch)
                in '০'..'৯' -> out.append('0' + (ch - '০'))
            }
        }
        // Strip leading zeros unless value is literally "0"
        val stripped = out.toString().trimStart('0')
        return stripped
    }

    fun toBengaliDigits(input: String): String {
        val out = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') {
                out.append(bnDigits[ch - '0'])
            } else {
                out.append(ch)
            }
        }
        return out.toString()
    }
}
