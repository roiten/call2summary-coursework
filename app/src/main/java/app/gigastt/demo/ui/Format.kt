package app.gigastt.demo.ui

import java.util.Calendar
import java.util.Locale

private val RU = Locale("ru", "RU")
private val MONTHS_SHORT = arrayOf(
    "янв.", "февр.", "мар.", "апр.", "мая", "июн.",
    "июл.", "авг.", "сент.", "окт.", "нояб.", "дек."
)
private val WEEKDAYS_SHORT = arrayOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

fun startOfDay(timeMs: Long): Long = Calendar.getInstance().apply {
    timeInMillis = timeMs
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

fun dayKey(timeMs: Long): Int {
    val cal = Calendar.getInstance().apply { timeInMillis = timeMs }
    return cal.get(Calendar.YEAR) * 10000 + (cal.get(Calendar.MONTH) + 1) * 100 + cal.get(Calendar.DAY_OF_MONTH)
}

fun todayStart(): Long = startOfDay(System.currentTimeMillis())

fun dayStartOffset(days: Int): Long = Calendar.getInstance().apply {
    timeInMillis = startOfDay(System.currentTimeMillis())
    add(Calendar.DAY_OF_YEAR, days)
}.timeInMillis

fun dayLabel(dayStartMs: Long): String {
    val today = todayStart()
    val yesterday = dayStartOffset(-1)
    val cal = Calendar.getInstance().apply { timeInMillis = dayStartMs }
    return when {
        startOfDay(dayStartMs) == today -> "Сегодня"
        startOfDay(dayStartMs) == yesterday -> "Вчера"
        else -> "${cal.get(Calendar.DAY_OF_MONTH)} ${MONTHS_SHORT[cal.get(Calendar.MONTH)]}"
    }
}

fun dayOfWeekShort(dayStartMs: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = dayStartMs }
    // Calendar: воскресенье=1, понедельник=2, ... суббота=7; массив начинается с понедельника.
    val normalized = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
    return WEEKDAYS_SHORT[normalized]
}

fun dayNumber(dayStartMs: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = dayStartMs }
    return cal.get(Calendar.DAY_OF_MONTH).toString()
}

fun timeLabel(timeMs: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = timeMs }
    return "%02d:%02d".format(RU, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
}

fun listDateLabel(dateMs: Long): String {
    if (dateMs <= 0L) return ""
    val date = Calendar.getInstance().apply { timeInMillis = dateMs }
    val today = Calendar.getInstance()
    val yesterday = Calendar.getInstance().apply {
        timeInMillis = today.timeInMillis
        add(Calendar.DAY_OF_YEAR, -1)
    }
    fun sameDay(a: Calendar, b: Calendar): Boolean =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)

    return when {
        sameDay(date, today) -> String.format(RU, "%02d:%02d", date.get(Calendar.HOUR_OF_DAY), date.get(Calendar.MINUTE))
        sameDay(date, yesterday) -> "Вчера"
        date.get(Calendar.YEAR) == today.get(Calendar.YEAR) ->
            String.format(RU, "%02d.%02d", date.get(Calendar.DAY_OF_MONTH), date.get(Calendar.MONTH) + 1)
        else -> String.format(
            RU,
            "%02d.%02d.%02d",
            date.get(Calendar.DAY_OF_MONTH),
            date.get(Calendar.MONTH) + 1,
            date.get(Calendar.YEAR) % 100
        )
    }
}

fun recordingDate(dateMs: Long): String {
    if (dateMs <= 0L) return "Дата неизвестна"
    val cal = Calendar.getInstance().apply { timeInMillis = dateMs }
    val hour = cal.get(Calendar.HOUR_OF_DAY).toString().padStart(2, '0')
    val minute = cal.get(Calendar.MINUTE).toString().padStart(2, '0')
    return "${cal.get(Calendar.DAY_OF_MONTH)} ${MONTHS_SHORT[cal.get(Calendar.MONTH)]} ${cal.get(Calendar.YEAR)}, $hour:$minute"
}

fun durationLabel(durationMs: Long): String {
    if (durationMs <= 0L) return "0 мин"
    val totalMinutes = Math.round(durationMs / 60000.0).toInt().coerceAtLeast(1)
    return when {
        totalMinutes < 60 -> "$totalMinutes ${pluralMinutes(totalMinutes)}"
        else -> {
            val hours = totalMinutes / 60
            val minutes = totalMinutes % 60
            if (minutes == 0) "$hours ч" else "$hours ч $minutes мин"
        }
    }
}

private fun pluralMinutes(n: Int): String {
    val mod10 = n % 10
    val mod100 = n % 100
    return when {
        mod10 == 1 && mod100 != 11 -> "минута"
        mod10 in 2..4 && mod100 !in 12..14 -> "минуты"
        else -> "мин"
    }
}

fun clockLabel(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000).toInt()
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(RU, hours, minutes, seconds)
    } else {
        "%02d:%02d".format(RU, minutes, seconds)
    }
}

fun firstLine(text: String): String =
    text.lineSequence()
        .map { it.trim().trimStart('-', '•', '*', '#', ' ').trim() }
        .firstOrNull { it.isNotEmpty() }
        ?.take(140)
        ?: ""

fun displayName(fileName: String): String {
    val withoutExt = fileName.substringBeforeLast('.', fileName)
    return withoutExt.replace('_', ' ').trim().ifBlank { fileName }
}

fun recordsWord(count: Int): String {
    val mod10 = count % 10
    val mod100 = count % 100
    return when {
        mod10 == 1 && mod100 != 11 -> "запись"
        mod10 in 2..4 && mod100 !in 12..14 -> "записи"
        else -> "записей"
    }
}

fun formatSize(bytes: Long): String {
    if (bytes <= 0L) return "0 МБ"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        val gb = mb / 1024.0
        String.format(LRU, "%.2f ГБ", gb).replace('.', ',')
    } else {
        "${mb.toInt().coerceAtLeast(1)} МБ"
    }
}

fun formatGb(mb: Long): String {
    val gb = mb / 1024.0
    return String.format(LRU, "%.2f ГБ", gb).replace('.', ',')
}

fun speakerTitle(speaker: Int, names: Map<Int, String>): String {
    val normalized = if (speaker <= 0) 1 else speaker
    return names[normalized]?.takeIf { it.isNotBlank() } ?: "Собеседник $normalized"
}

private val LRU = Locale("ru", "RU")
