package app.gigastt.demo.domain.summarizer

import app.gigastt.demo.domain.model.TranscriptSegment

/**
 * Промпты для локальной LLM. Формат ответа фиксирован, чтобы UI мог разобрать
 * разделы резюме, а модель не добавляла лишних вступлений.
 */
object SummaryPrompts {

    private const val SYSTEM =
        "Ты — протоколист телефонных разговоров. Работай только с данным текстом. " +
            "Не придумывай факты, имена, суммы, даты и сроки; числа, даты и имена переписывай дословно. " +
            "Участников называй «Собеседник 1», «Собеседник 2». Пиши законченными предложениями. " +
            "Нет данных для раздела — напиши: нет данных. Без вступлений и пояснений, только требуемый формат."

    private const val FORMAT =
        "Ответ строго такого вида (заголовки как есть, каждый пункт — одно предложение на своей строке):\n\n" +
            "ИТОГ:\n2–3 предложения связным текстом.\n\n" +
            "ДОГОВОРЁННОСТИ:\nпункты; если не было — нет данных\n\n" +
            "ЗАДАЧИ:\nпункты; если не было — нет данных\n\n" +
            "ОТКРЫТЫЕ ВОПРОСЫ:\nпункты; если не осталось — нет данных"

    fun render(segments: List<TranscriptSegment>): String =
        segments.joinToString("\n") { segment ->
            val who = if (segment.speaker > 0) "Собеседник ${segment.speaker}" else "Реплика"
            "[${time(segment.startMs)}] $who: ${segment.text}"
        }

    fun summary(transcript: String): String = buildString {
        append("<|im_start|>system\n")
        append(SYSTEM)
        append("<|im_end|>\n<|im_start|>user\n")
        append("РАСШИФРОВКА:\n")
        append(transcript)
        append("\n\nСделай итоговое резюме ТОЛЬКО по этому тексту. Ничего не добавляй и не домысливай.\n")
        append("В разделах ДОГОВОРЁННОСТИ и ЗАДАЧИ, если знаешь время реплики, укажи в конце пункта таймкод в квадратных скобках, например [02:14].\n")
        append(FORMAT)
        append("\n<|im_end|>\n<|im_start|>assistant\n")
    }

    fun summaryFromProtocol(protocol: String): String = buildString {
        append("<|im_start|>system\n")
        append(SYSTEM)
        append("<|im_end|>\n<|im_start|>user\n")
        append("ПРОТОКОЛ РАЗГОВОРА:\n")
        append(protocol)
        append("\n\nСделай итоговое резюме ТОЛЬКО по этому протоколу. Ничего не добавляй и не домысливай.\n")
        append(FORMAT)
        append("\n<|im_end|>\n<|im_start|>assistant\n")
    }

    fun protocolUpdate(protocol: String, chunk: String): String = buildString {
        append("<|im_start|>system\n")
        append(SYSTEM)
        append("<|im_end|>\n<|im_start|>user\n")
        if (protocol.isNotBlank()) {
            append("ТЕКУЩИЙ ПРОТОКОЛ:\n")
            append(protocol)
            append("\n\n")
        }
        append("НОВЫЙ ФРАГМЕНТ РАСШИФРОВКИ:\n")
        append(chunk)
        append("\n\nОбнови протокол: сохрани все факты, суммы, даты, имена, договорённости, задачи и открытые вопросы")
        append(" из текущего протокола и добавь новое из фрагмента. Ничего не выдумывай. Пиши кратко, пунктами, без вступлений.")
        append("\n<|im_end|>\n<|im_start|>assistant\n")
    }

    fun correction(summary: String, missing: List<String>): String = buildString {
        append("<|im_start|>system\n")
        append(SYSTEM)
        append("<|im_end|>\n<|im_start|>user\n")
        append("В резюме найдены числа, которых нет в исходном тексте: ")
        append(missing.joinToString(", "))
        append(". Исправь только эти места, не добавляй новые факты. Верни резюме в том же формате.\n\n")
        append(summary)
        append("\n<|im_end|>\n<|im_start|>assistant\n")
    }

    private fun time(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0) / 1000).toInt()
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return "%02d:%02d".format(minutes, seconds)
    }
}
