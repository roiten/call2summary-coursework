package app.gigastt.demo.ui

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val RU = Locale.forLanguageTag("ru-RU")

/** Начало суток для метки времени — по нему записи группируются в дни. */
fun startOfDay(ms: Long): Long = Calendar.getInstance().apply {
    timeInMillis = ms
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** Ключ дня `20261217` — удобен для сравнения и для множеств. */
fun dayKey(ms: Long): Int {
    val calendar = Calendar.getInstance().apply { timeInMillis = ms }
    return calendar.get(Calendar.YEAR) * 10_000 +
        (calendar.get(Calendar.MONTH) + 1) * 100 +
        calendar.get(Calendar.DAY_OF_MONTH)
}

fun todayStart(): Long = startOfDay(System.currentTimeMillis())

/** Сдвиг на [days] дней от начала сегодняшнего дня (учитывает переходы времени). */
fun dayStartOffset(days: Int): Long = Calendar.getInstance().apply {
    timeInMillis = todayStart()
    add(Calendar.DAY_OF_YEAR, days)
}.timeInMillis

/** Заголовок группы: «Сегодня», «Вчера» или «Пн, 14 дек.». */
fun dayLabel(ms: Long): String = when (dayKey(ms)) {
    dayKey(todayStart()) -> "Сегодня"
    dayKey(dayStartOffset(-1)) -> "Вчера"
    else -> dayOfWeekShort(ms) + ", " + SimpleDateFormat("d MMM", RU).format(Date(ms))
}

fun dayOfWeekShort(ms: Long): String =
    SimpleDateFormat("EE", RU).format(Date(ms)).replaceFirstChar { it.uppercase(RU) }

fun dayNumber(ms: Long): String = SimpleDateFormat("d", RU).format(Date(ms))

/** Время записи в списке: «8:47». */
fun timeLabel(ms: Long): String = SimpleDateFormat("H:mm", RU).format(Date(ms))

/** Длительность словами: «7 минут», «53 минуты», «1 ч 5 мин». */
fun durationLabel(ms: Long): String {
    if (ms <= 0) return ""
    val totalMinutes = ((ms + 59_999) / 60_000).toInt().coerceAtLeast(1)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours == 0 -> "$minutes ${pluralMinutes(minutes)}"
        minutes == 0 -> "$hours ч"
        else -> "$hours ч $minutes мин"
    }
}

private fun pluralMinutes(value: Int): String {
    val mod100 = value % 100
    val mod10 = value % 10
    return when {
        mod100 in 11..14 -> "минут"
        mod10 == 1 -> "минута"
        mod10 in 2..4 -> "минуты"
        else -> "минут"
    }
}

/** Первая содержательная строка текста — для превью в списке. */
fun firstLine(text: String?): String? = text
    ?.lineSequence()
    ?.map { it.trim().trimStart('•', '-', '*', '#').trim() }
    ?.firstOrNull { it.isNotEmpty() }

/** Имя для строки списка: имя файла без расширения. */
fun displayName(title: String): String {
    val base = title.substringBeforeLast('.', title).trim()
    return base.ifBlank { title }
}
