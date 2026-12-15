package app.gigastt.demo.domain.summarizer

/**
 * Оценка числа токенов без токенизатора.
 *
 * Нужна, чтобы резать транскрипт на чанки до подачи в модель: настоящий
 * токенизатор живёт в нативной части и требует загруженной модели.
 * Для русского текста SentencePiece-токенизатор Gemma даёт в среднем
 * ~2 символа на токен, для латиницы/кода — ~4.
 *
 * Оценка намеренно консервативная (чуть завышает): лучше отправить меньше
 * текста, чем получить обрезанный промпт в нативном коде.
 */
object TokenEstimator {

    /** Сколько символов в среднем приходится на один токен. */
    private const val CYRILLIC_CHARS_PER_TOKEN = 2.0
    private const val LATIN_CHARS_PER_TOKEN = 4.0
    private const val DIGIT_CHARS_PER_TOKEN = 2.0
    private const val OTHER_CHARS_PER_TOKEN = 2.0

    /**
     * Сколько разговора влезает в бюджет [tokens] с запасом.
     * Используется для проверки, что чанк действительно помещается.
     */
    fun fits(text: String, tokens: Int): Boolean = estimate(text) <= tokens

    fun estimate(text: String): Int {
        if (text.isEmpty()) return 0
        var cyrillic = 0
        var latin = 0
        var digits = 0
        var other = 0
        for (ch in text) {
            when {
                ch.isDigit() -> digits++
                ch in '\u0400'..'\u04FF' -> cyrillic++
                ch in 'a'..'z' || ch in 'A'..'Z' -> latin++
                ch.isWhitespace() -> other++
                else -> other++
            }
        }
        val tokens = cyrillic / CYRILLIC_CHARS_PER_TOKEN +
            latin / LATIN_CHARS_PER_TOKEN +
            digits / DIGIT_CHARS_PER_TOKEN +
            other / OTHER_CHARS_PER_TOKEN
        // +1 на округление: даже один символ — это как минимум один токен.
        return tokens.toInt() + 1
    }
}
