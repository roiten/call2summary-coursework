package app.gigastt.demo.domain.summarizer

/**
 * Простейшая анти-галлюцинационная проверка: каждое число из резюме
 * должно встречаться в исходной расшифровке (допускаются пробелы и запятые).
 */
object SummaryVerifier {

    private val NUMBER = Regex("\\d(?:[\\d.,]|[ \\u00A0](?=\\d))*")

    fun missingNumbers(summary: String, source: String): List<String> {
        val sourceNumbers = extract(source).map { normalize(it) }.toSet()
        if (sourceNumbers.isEmpty()) return emptyList()
        return extract(summary)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filter { normalize(it) !in sourceNumbers }
            .distinct()
    }

    private fun extract(text: String): List<String> =
        NUMBER.findAll(text)
            .map { match -> match.value.trim().trimEnd('.', ',') }
            .filter { it.isNotEmpty() }
            .toList()

    private fun normalize(number: String): String =
        number.replace("\u00A0", "")
            .replace(" ", "")
            .replace(",", ".")
            .trim('.')
            .lowercase()
}
