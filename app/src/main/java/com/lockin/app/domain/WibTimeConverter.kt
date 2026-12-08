package com.lockin.app.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.regex.Pattern

object WibTimeConverter {

    val WIB_ZONE: ZoneId = ZoneId.of("Asia/Jakarta")

    private val DATE_TIME_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm 'WIB'", Locale("id", "ID"))
    private val DATE_ONLY_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale("id", "ID"))

    private val FOREIGN_ZONES = mapOf(
        "CET" to ZoneId.of("Europe/Budapest"),
        "CEST" to ZoneId.of("Europe/Budapest"),
        "EET" to ZoneId.of("Europe/Bucharest"),
        "EEST" to ZoneId.of("Europe/Bucharest"),
        "TRT" to ZoneId.of("Europe/Istanbul"),
        "KST" to ZoneId.of("Asia/Seoul"),
        "JST" to ZoneId.of("Asia/Tokyo"),
        "SGT" to ZoneId.of("Asia/Singapore"),
        "CST" to ZoneId.of("Asia/Shanghai"),
        "AEST" to ZoneId.of("Australia/Sydney"),
        "AEDT" to ZoneId.of("Australia/Sydney"),
        "EST" to ZoneId.of("America/New_York"),
        "EDT" to ZoneId.of("America/New_York"),
        "PST" to ZoneId.of("America/Los_Angeles"),
        "PDT" to ZoneId.of("America/Los_Angeles"),
        "GMT" to ZoneId.of("Europe/London"),
        "BST" to ZoneId.of("Europe/London"),
        "UTC" to ZoneId.of("UTC")
    )

    private val MONTH_MAP = mapOf(
        "jan" to 1, "januari" to 1, "feb" to 2, "februari" to 2,
        "mar" to 3, "maret" to 3, "apr" to 4, "april" to 4,
        "mei" to 5, "may" to 5, "jun" to 6, "juni" to 6,
        "jul" to 7, "juli" to 7, "agu" to 8, "aug" to 8, "agustus" to 8,
        "sep" to 9, "september" to 9, "okt" to 10, "oct" to 10, "oktober" to 10,
        "nov" to 11, "november" to 11, "des" to 12, "dec" to 12, "desember" to 12
    )

    fun toWibDate(epochMillis: Long): LocalDate {
        return Instant.ofEpochMilli(epochMillis).atZone(WIB_ZONE).toLocalDate()
    }

    fun formatEpochWib(epochMillis: Long, includeClock: Boolean = true): String {
        if (epochMillis <= 0L) return "Belum ditentukan (WIB)"
        val zdt = Instant.ofEpochMilli(epochMillis).atZone(WIB_ZONE)
        return if (includeClock) zdt.format(DATE_TIME_FMT) else zdt.format(DATE_ONLY_FMT)
    }

    fun formatMinuteWib(minuteOfDay: Int): String {
        val clamped = minuteOfDay.coerceIn(0, 1439)
        return String.format(Locale.US, "%02d:%02d WIB", clamped / 60, clamped % 60)
    }

    /**
     * Converts date/clock strings tagged with CET, CEST, TRT, KST, JST, SGT, EST, GMT, UTC
     * directly into WIB (Asia/Jakarta, UTC+7), preserving any approximate prefix '~'.
     */
    fun convertWindowToWib(raw: String): String {
        val text = raw.trim()
        if (text.isBlank()) return "WIB"
        if (text.contains("WIB", ignoreCase = true)) return text

        // Pattern: optional ~, day (1-31), month word, year (20xx), optional separator, HH:MM, optional AM/PM, TZ
        val regex = Pattern.compile(
            "(~?)(\\d{1,2})\\s+([A-Za-z]+)\\s+(20\\d{2})[,\\s]+(\\d{1,2})[:.](\\d{2})\\s*(AM|PM)?\\s*(CET|CEST|EET|EEST|TRT|KST|JST|SGT|CST|AEST|AEDT|EST|EDT|PST|PDT|GMT|BST|UTC)",
            Pattern.CASE_INSENSITIVE
        )
        val m = regex.matcher(text)
        if (m.find()) {
            val tilde = m.group(1) ?: ""
            val day = m.group(2)?.toIntOrNull() ?: 1
            val monthStr = m.group(3)?.lowercase() ?: "jan"
            val year = m.group(4)?.toIntOrNull() ?: 2027
            var hour = m.group(5)?.toIntOrNull() ?: 12
            val minute = m.group(6)?.toIntOrNull() ?: 0
            val amPm = m.group(7)?.uppercase()
            if (amPm == "PM" && hour < 12) hour += 12
            else if (amPm == "AM" && hour == 12) hour = 0
            val tzCode = m.group(8)?.uppercase() ?: "UTC"

            val month = MONTH_MAP[monthStr] ?: 1
            val maxDay = YearMonth.of(year, month).lengthOfMonth()
            val sourceZone = FOREIGN_ZONES[tzCode] ?: ZoneId.of("UTC")
            val sourceTime = ZonedDateTime.of(
                LocalDateTime.of(year, month, day.coerceIn(1, maxDay), hour.coerceIn(0, 23), minute.coerceIn(0, 59)),
                sourceZone
            )
            val wibTime = sourceTime.withZoneSameInstant(WIB_ZONE)
            val prefix = text.substring(0, m.start()).trim()
            val formatted = "${tilde}${wibTime.format(DATE_TIME_FMT)}"
            return if (prefix.isNotEmpty() && !prefix.endsWith(":")) "$prefix $formatted ($tzCode)"
            else if (prefix.endsWith(":")) "$prefix $formatted"
            else formatted
        }

        // Convert standalone "14:00 CET" / "11:59 PM EST" clock tokens inside prose
        val clockRegex = Pattern.compile("(\\d{1,2})[:.](\\d{2})\\s*(AM|PM)?\\s*(CET|CEST|EET|EEST|TRT|KST|JST|SGT|CST|AEST|AEDT|EST|EDT|PST|PDT|GMT|BST|UTC)", Pattern.CASE_INSENSITIVE)
        val cm = clockRegex.matcher(text)
        if (cm.find()) {
            var hour = cm.group(1)?.toIntOrNull() ?: 12
            val minute = cm.group(2)?.toIntOrNull() ?: 0
            val amPm = cm.group(3)?.uppercase()
            if (amPm == "PM" && hour < 12) hour += 12
            else if (amPm == "AM" && hour == 12) hour = 0
            val tzCode = cm.group(4)?.uppercase() ?: "UTC"
            val srcZone = FOREIGN_ZONES[tzCode] ?: ZoneId.of("UTC")
            val wibTime = ZonedDateTime.of(2027, 1, 15, hour.coerceIn(0, 23), minute.coerceIn(0, 59), 0, 0, srcZone)
                .withZoneSameInstant(WIB_ZONE)
            val dayShift = if (wibTime.dayOfMonth > 15) " (+1 hari)" else if (wibTime.dayOfMonth < 15) " (-1 hari)" else ""
            val wibClock = String.format(Locale.US, "%02d:%02d WIB%s", wibTime.hour, wibTime.minute, dayShift)
            return cm.replaceAll(wibClock)
        }

        return "$text (WIB)"
    }
}
