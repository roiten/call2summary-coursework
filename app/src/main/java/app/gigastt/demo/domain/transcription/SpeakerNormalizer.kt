package app.gigastt.demo.domain.transcription

import app.gigastt.demo.domain.model.TranscriptSegment

/**
 * Приводит спикеров от диаризации к правдоподобному набору.
 *
 * Проблема с устройства: в разговоре двух людей движок выдал четырёх спикеров —
 * короткие «Ага», «Хорошо» помечаются как отдельные голоса. Это шум диаризации,
 * и он попадает и в UI, и в промпт (модель начинает писать «Собеседник 3», «Собеседник 4»).
 *
 * Что делаем детерминированно, без модели:
 * 1. **Малоречистых** (доля речи < [minShare]) сливаем в ближайшего «крупного»
 *    спикера — обычно это реплики-поддакивания.
 * 2. Если спикеров всё равно больше [maxSpeakers], сливаем самых маленьких.
 * 3. Склеиваем соседние реплики одного спикера и перенумеровываем по первому появлению.
 */
object SpeakerNormalizer {

    /** Доля речи, ниже которой спикер считается шумом диаризации. */
    const val DEFAULT_MIN_SHARE = 0.12

    /** Верхняя граница числа участников (звонок — не конференция на 10 человек). */
    const val DEFAULT_MAX_SPEAKERS = 4

    fun normalize(
        segments: List<TranscriptSegment>,
        minShare: Double = DEFAULT_MIN_SHARE,
        maxSpeakers: Int = DEFAULT_MAX_SPEAKERS
    ): List<TranscriptSegment> {
        if (segments.size < 2) return renumber(segments)

        val speech = speechBySpeaker(segments)
        if (speech.isEmpty()) return renumber(segments)

        val totalSpeech = speech.values.sum().coerceAtLeast(1L)

        // 1. Сливаем малоречистых в ближайшего крупного спикера.
        val dominant = speech.entries
            .filter { it.value.toDouble() / totalSpeech >= minShare }
            .map { it.key.toInt() }
            .ifEmpty { listOf(speech.maxByOrNull { it.value }!!.key.toInt()) }

        var current = segments
        val weak = speech.keys.map { it.toInt() }.filter { it !in dominant }
        for (speaker in weak) {
            current = current.map { segment ->
                if (segment.speakerNumber != speaker) segment
                else segment.copy(speakerNumber = nearestDominant(current, segment, dominant))
            }
        }

        // 2. Если всё ещё много спикеров — сливаем самых маленьких.
        while (true) {
            val speechNow = speechBySpeaker(current)
            val speakers = speechNow.keys.map { it.toInt() }
            if (speakers.size <= maxSpeakers) break
            val smallest = speechNow.minByOrNull { it.value }!!.key.toInt()
            val others = speakers - smallest
            current = current.map { segment ->
                if (segment.speakerNumber != smallest) segment
                else segment.copy(speakerNumber = nearestDominant(current, segment, others))
            }
        }

        // 3. Склеиваем соседние реплики одного спикера и нумеруем заново.
        return renumber(mergeAdjacent(current))
    }

    /** Суммарная длительность речи по каждому спикеру. */
    fun speechBySpeaker(segments: List<TranscriptSegment>): Map<UInt, Long> {
        val result = mutableMapOf<UInt, Long>()
        for (segment in segments) {
            val speaker = segment.speakerNumber?.toUInt() ?: continue
            val duration = (segment.endMs - segment.startMs).coerceAtLeast(0)
            result[speaker] = (result[speaker] ?: 0L) + duration
        }
        return result
    }

    /**
     * Ближайший крупный спикер: сначала предыдущая реплика, потом следующая
     * (человек обычно продолжает свою же мысль), иначе — самый «крупный».
     */
    private fun nearestDominant(
        segments: List<TranscriptSegment>,
        target: TranscriptSegment,
        dominant: Collection<Int>
    ): Int {
        if (dominant.isEmpty()) return target.speakerNumber ?: 1
        val index = segments.indexOf(target)
        if (index >= 0) {
            for (i in index - 1 downTo 0) {
                val candidate = segments[i].speakerNumber
                if (candidate != null && candidate in dominant) return candidate
            }
            for (i in index + 1 until segments.size) {
                val candidate = segments[i].speakerNumber
                if (candidate != null && candidate in dominant) return candidate
            }
        }
        return dominant.first()
    }

    /** Соседние реплики одного спикера с паузой < 1 с — это одна реплика. */
    private fun mergeAdjacent(segments: List<TranscriptSegment>): List<TranscriptSegment> {
        if (segments.isEmpty()) return segments
        val result = mutableListOf<TranscriptSegment>()
        for (segment in segments) {
            val last = result.lastOrNull()
            if (last != null &&
                last.speakerNumber == segment.speakerNumber &&
                segment.startMs - last.endMs < 1000
            ) {
                result[result.lastIndex] = last.copy(
                    endMs = maxOf(last.endMs, segment.endMs),
                    text = (last.text.trim() + " " + segment.text.trim()).trim()
                )
            } else {
                result.add(segment)
            }
        }
        return result
    }

    /** Нумерация 1..N по первому появлению — стабильно и читаемо. */
    private fun renumber(segments: List<TranscriptSegment>): List<TranscriptSegment> {
        val map = LinkedHashMap<Int, Int>()
        return segments.map { segment ->
            val speaker = segment.speakerNumber
            if (speaker == null) {
                segment
            } else {
                val number = map.getOrPut(speaker) { map.size + 1 }
                segment.copy(speakerNumber = number)
            }
        }
    }
}
