package app.gigastt.demo.domain.summarizer

import app.gigastt.demo.domain.model.TranscriptSegment

/** Один запрос к локальной модели (Ruadapt Qwen3 4B, ChatML). */
object SummaryPrompts {

    private const val SYSTEM = """
Ты — протоколист телефонных разговоров. Работай только с данным текстом.
Не придумывай факты, имена, суммы, даты и сроки; числа, даты и имена переписывай дословно.
Участников называй «Собеседник 1», «Собеседник 2». Пиши законченными предложениями.
Нет данных для раздела — напиши: нет данных.
Без вступлений и пояснений, только требуемый формат.
"""

    private const val FORMAT = """
Ответь строго так (заголовки как есть, каждый пункт — одно предложение на своей строке):

ИТОГ:
2–3 предложения связным текстом.

ДОГОВОРЁННОСТИ:
пункты; если не было — нет данных

ЗАДАЧИ:
пункты; если не было — нет данных

ОТКРЫТЫЕ ВОПРОСЫ:
пункты; если не осталось — нет данных
"""

    fun render(segments: List<TranscriptSegment>): String = segments.joinToString("\n") {
        val who = if (it.speaker > 0) "Собеседник ${it.speaker}" else "Речь"
        "$who: ${it.text}"
    }

    fun summary(transcript: String): String = buildString {
        append("<|im_start|>system\n").append(SYSTEM.trim())
        append("<|im_end|>\n<|im_start|>user\n")
        append("РАСШИФРОВКА РАЗГОВОРА:\n").append(transcript).append("\n\n")
        append("Сделай итоговое резюме ТОЛЬКО по этому тексту. Ничего не добавляй и не додумывай.\n")
        append(FORMAT.trim())
        append("<|im_end|>\n<|im_start|>assistant\n")
    }
}
