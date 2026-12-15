package app.gigastt.demo.domain.summarizer

/**
 * Проверка резюме на «выдуманные» данные — та часть анти-галлюцинаций,
 * которую можно сделать без второго прогона модели.
 *
 * Проверяем только **числа** (включая даты и время): имена и формулировки
 * локальная модель перефразирует, а числа обязана брать дословно.
 * Поэтому любое число, которого нет в исходнике, — почти наверняка выдумка.
 */
object SummaryVerifier {

    private val NUMBER = Regex("""\d+""")

    /**
     * Числа из [summary], которых нет в [source].
     *
     * @return отсортированный список «чужих» чисел; пусто — резюме согласовано с текстом.
     */
    fun unsupportedNumbers(summary: String, source: String): List<String> {
        val known = numbersIn(source)
        return NUMBER.findAll(summary)
            .map { normalize(it.value) }
            .filter { it !in known }
            .distinct()
            .sorted()
            .toList()
    }

    /**
     * Доля строк резюме, которые содержат «чужие» числа.
     * Нужна для логов и тестов: 0 — всё чисто.
     */
    fun violationRatio(summary: String, source: String): Double {
        val lines = summary.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return 0.0
        val bad = unsupportedNumbers(summary, source).toSet()
        if (bad.isEmpty()) return 0.0
        val offending = lines.count { line ->
            NUMBER.findAll(line).any { normalize(it.value) in bad }
        }
        return offending.toDouble() / lines.size
    }

    private fun numbersIn(text: String): Set<String> =
        NUMBER.findAll(text).map { normalize(it.value) }.toSet()

    /** «007» и «7» — одно и то же число. */
    private fun normalize(value: String): String = value.trimStart('0').ifEmpty { "0" }
}
