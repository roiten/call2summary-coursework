package app.gigastt.demo.domain.summarizer

/**
 * Режет длинную расшифровку на фрагменты по границам реплик с небольшим перекрытием.
 * Это позволяет строить резюме (rolling summary) при постоянном объёме памяти LLM.
 */
object TranscriptChunker {

    fun chunk(
        lines: List<String>,
        maxChars: Int,
        overlapLines: Int = 1
    ): List<String> {
        if (lines.isEmpty()) return emptyList()
        val limit = maxChars.coerceAtLeast(200)
        val result = ArrayList<String>()
        val current = StringBuilder()

        fun flush() {
            if (current.isNotEmpty()) {
                result += current.toString().trim()
                current.setLength(0)
            }
        }

        for (line in lines) {
            val pieces = if (line.length > limit) splitLongLine(line, limit) else listOf(line)
            for (piece in pieces) {
                val extra = if (current.isEmpty()) piece.length else piece.length + 1
                if (current.length + extra > limit && current.isNotEmpty()) {
                    flush()
                    repeat(overlapLines.coerceAtLeast(0)) { index ->
                        val prev = result.lastOrNull() ?: return@repeat
                        val tail = prev.lines().takeLast(index + 1)
                        val overlap = tail.joinToString("\n")
                        if (overlap.length < limit / 3) {
                            current.append(overlap).append('\n')
                        }
                    }
                }
                if (current.isNotEmpty()) current.append('\n')
                current.append(piece)
            }
        }
        flush()
        return result
    }

    private fun splitLongLine(line: String, limit: Int): List<String> {
        val words = line.split(' ')
        if (words.size <= 1) return line.chunked(limit)
        val parts = ArrayList<String>()
        val sb = StringBuilder()
        for (word in words) {
            if (sb.isNotEmpty() && sb.length + 1 + word.length > limit) {
                parts += sb.toString()
                sb.setLength(0)
            }
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(word)
        }
        if (sb.isNotEmpty()) parts += sb.toString()
        return parts
    }
}
