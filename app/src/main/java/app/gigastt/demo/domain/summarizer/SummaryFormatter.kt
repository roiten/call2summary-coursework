package app.gigastt.demo.domain.summarizer

/**
 * Детерминированная правка ответа модели.
 *
 * Модель на 2B даже с хорошим промптом иногда ломает формат. Вместо того чтобы
 * показывать пользователю сырой текст (как в отчёте: «- что — компьютер; кто — Собеседник 2»),
 * приводим его к нормальному виду и сообщаем, что было не так — этот же список
 * проблем уходит в корректирующий проход.
 */
object SummaryFormatter {

    val SECTIONS = listOf("ИТОГ", "ДОГОВОРЁННОСТИ", "ЗАДАЧИ", "ОТКРЫТЫЕ ВОПРОСЫ")

    private const val EMPTY = "нет данных"

    /** «- кто — Собеседник 2» и родственные поля-заготовки. */
    private val FIELD_FRAGMENT = Regex(
        """^\s*[-•*]?\s*(кто|что|когда|где|зачем|почему)\s*[—–-]\s*(.+?)\s*[;.,]?\s*$""",
        RegexOption.IGNORE_CASE
    )

    private val BULLET = Regex("""^\s*[-•*]\s*(.*)$""")
    private val PLACEHOLDERS = Regex("""^\s*([-•*]\s*)?(…|\.{3}|<.*>)\s*$""")

    /**
     * Приводит ответ к каноническому виду: четыре раздела, каждый пункт —
     * одна строка без полей-заготовок, пустые пункты убраны.
     */
    fun format(raw: String): String {
        val cleaned = raw.replace("```", "")

        val result = LinkedHashMap<String, MutableList<String>>()
        SECTIONS.forEach { result[it] = mutableListOf() }

        var current: String? = null
        val fieldBuffer = mutableListOf<Pair<String, String>>()

        fun flushFields() {
            val section = current
            if (fieldBuffer.isEmpty() || section == null) {
                fieldBuffer.clear()
                return
            }
            // «кто/что/когда» → одно осмысленное предложение вместо списка полей.
            val who = fieldBuffer.firstOrNull { it.first == "кто" }?.second
            val rest = fieldBuffer.filter { it.first != "кто" }.map { it.second }
            val sentence = buildString {
                if (who != null) append(who.trim().removeSuffix("."))
                if (who != null && rest.isNotEmpty()) append(": ")
                append(rest.joinToString(", ").removeSuffix("."))
                append('.')
            }
            result.getValue(section).add(sentence)
            fieldBuffer.clear()
        }

        for (line in cleaned.lines()) {
            // Модель пишет заголовки с двоеточием («ИТОГ:»), поэтому сравниваем
            // без хвостовой пунктуации — иначе всё содержимое сваливается в один раздел.
            val headerText = line.trim().trimEnd(':', '：').trim()
            val header = SECTIONS.firstOrNull { headerText.equals(it, ignoreCase = true) }
            if (header != null) {
                flushFields()
                current = header
                continue
            }
            val section = current ?: continue
            val bulletText = BULLET.matchEntire(line)?.groupValues?.get(1) ?: line
            if (bulletText.isBlank()) continue

            val field = FIELD_FRAGMENT.matchEntire(line.trim())
            if (field != null) {
                fieldBuffer.add(field.groupValues[1].lowercase() to field.groupValues[2])
                continue
            }
            flushFields()
            if (PLACEHOLDERS.matches(line) || bulletText.trim() == "…") continue
            result.getValue(section).add(bulletText.trim().trimEnd(';'))
        }
        flushFields()

        return buildString {
            result.forEach { (section, items) ->
                append(section).append(":\n")
                val unique = items
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinctBy { it.lowercase() }
                if (unique.isEmpty()) {
                    append(EMPTY)
                } else {
                    unique.forEach { append(it).append('\n') }
                }
                if (section != SECTIONS.last()) append('\n')
            }
        }.trim()
    }

    /**
     * Что не так с ответом — человекочитаемые проблемы для корректирующего прохода.
     * Пустой список = всё в порядке.
     */
    fun problems(draft: String, source: String): List<String> {
        val problems = mutableListOf<String>()

        val fields = draft.lines().count { FIELD_FRAGMENT.matches(it.trim()) }
        if (fields > 0) {
            problems += "Вместо предложений использованы поля «кто/что/когда» ($fields строк)."
        }

        val invented = SummaryVerifier.unsupportedNumbers(draft, source)
        if (invented.isNotEmpty()) {
            problems += "Чисел ${invented.joinToString(", ")} нет в источнике."
        }

        val formatted = format(draft)
        if (sectionBody(formatted, "ИТОГ").length < 15) {
            problems += "Раздел ИТОГ пуст или слишком короткий."
        }
        // Все три списка «нет данных» — повод для переспроса только на большом
        // разговоре: в коротком это законный результат («просто поболтали»).
        if (source.length > 400) {
            val lists = listOf("ДОГОВОРЁННОСТИ", "ЗАДАЧИ", "ОТКРЫТЫЕ ВОПРОСЫ")
                .count { sectionBody(formatted, it) == EMPTY }
            if (lists == 3) {
                problems += "Разделы пусты: модель не извлекла ни одного факта."
            }
        }
        return problems
    }

    /** Тело раздела без заголовка. */
    fun sectionBody(text: String, section: String): String {
        val start = text.indexOf(section, ignoreCase = true)
        if (start < 0) return ""
        val afterHeader = text.indexOf('\n', start).let { if (it < 0) text.length else it + 1 }
        val nextHeader = SECTIONS
            .filter { it != section }
            .map { text.indexOf(it, afterHeader, ignoreCase = true) }
            .filter { it > 0 }
            .minOrNull() ?: text.length
        return text.substring(afterHeader, nextHeader).trim()
    }
}
