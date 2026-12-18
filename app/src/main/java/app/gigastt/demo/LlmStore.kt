package app.gigastt.demo

import android.content.Context
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Хранилище и загрузка весов Ruadapt Qwen3 4B для [LlamaBridge] (llama.cpp).
 *
 * Один файл GGUF вместо россыпи шардов MLC: `model_id`/`url` берутся из
 * `assets/llm-model.json`, файл кладётся в подкаталог моделей рядом с GigaAM.
 * Контрольная сумма не сверяется (файл большой, источник стабильный), но размер
 * проверяется: оборванная загрузка не должна выглядеть готовой моделью.
 */
object LlmStore {
    internal const val MODEL_ASSET = "llm-model.json"

    /** Запись из `assets/llm-model.json`. */
    internal data class AppEntry(
        val modelId: String,
        /** Имя файла в каталоге моделей. */
        val fileName: String,
        val modelUrl: String,
        /** Ожидаемый размер; 0 — не проверять. */
        val sizeBytes: Long = 0L
    )

    /** Каталог весов LLM — подкаталог общего каталога моделей. */
    fun dir(ctx: Context): File = File(ModelStore.dir(ctx), "llm")

    /** Путь к самому GGUF — его грузит llama.cpp. */
    internal fun modelFile(ctx: Context, entry: AppEntry = appEntry(ctx)): File =
        File(dir(ctx), entry.fileName)

    internal fun appEntry(ctx: Context): AppEntry {
        val text = ctx.assets.open(MODEL_ASSET).bufferedReader().use { it.readText() }
        return parseAppEntry(text)
    }

    internal fun parseAppEntry(text: String): AppEntry {
        val obj = MiniJson.parseObject(text)
        val modelId = obj["model_id"] as? String
            ?: throw IOException("В $MODEL_ASSET нет model_id")
        val fileName = obj["file"] as? String
            ?: throw IOException("В $MODEL_ASSET нет file")
        val modelUrl = obj["url"] as? String
            ?: throw IOException("В $MODEL_ASSET нет url")
        val size = (obj["bytes"] as? Long) ?: 0L
        return AppEntry(modelId = modelId, fileName = fileName, modelUrl = modelUrl, sizeBytes = size)
    }

    /** Готовность: файл есть и по размеру совпадает с ожидаемым (±1 %). */
    fun isReady(ctx: Context): Boolean = runCatching {
        val entry = appEntry(ctx)
        sizeMatches(modelFile(ctx, entry), entry)
    }.getOrDefault(false)

    private const val MIN_READY_BYTES = 100L * 1024 * 1024

    internal fun sizeMatches(file: File, entry: AppEntry): Boolean {
        if (!file.isFile) return false
        val len = file.length()
        if (entry.sizeBytes <= 0) return len > MIN_READY_BYTES
        return kotlin.math.abs(len - entry.sizeBytes) <= entry.sizeBytes / 100
    }

    /** Размер загрузки в МБ для экрана моделей. */
    fun sizeMb(ctx: Context): Long = runCatching { appEntry(ctx).sizeBytes / (1024 * 1024) }.getOrDefault(0L)

    /** Блокирующий метод — вызывать только из фонового потока. */
    fun download(ctx: Context, onProgress: (String) -> Unit) {
        val entry = appEntry(ctx)
        val dir = dir(ctx).apply { mkdirs() }
        val target = modelFile(ctx, entry)
        if (sizeMatches(target, entry)) {
            onProgress("$LABEL: уже загружена")
            return
        }
        // Старые веса (Gemma и др.) удаляем до загрузки: два GGUF могут не поместиться.
        dir.listFiles()?.forEach { f ->
            val stale = f.isFile && f.name != target.name && f.name != target.name + ".part" &&
                (f.name.endsWith(".gguf") || f.name.endsWith(".gguf.part"))
            if (stale) f.delete()
        }
        if (target.isFile) target.delete()

        val need = if (entry.sizeBytes > 0) entry.sizeBytes else 2_500L * 1024 * 1024
        val part = File(dir, entry.fileName + ".part")
        val have = if (part.isFile) part.length() else 0L
        if (dir.usableSpace < need - have + 200L * 1024 * 1024) {
            throw IOException(
                "Недостаточно свободного места для $LABEL: нужно ~" + (need / (1024 * 1024) + 200) + " МБ"
            )
        }

        onProgress("$LABEL: подготовка…")
        // .part НЕ удаляем: обрыв сети не должен начинать загрузку с нуля.
        HttpFetch.download(entry.modelUrl, part, LABEL, onProgress)

        if (!sizeMatches(part, entry)) {
            val got = part.length()
            part.delete()
            throw IOException("Файл $LABEL скачан не полностью: $got байт, ожидалось ${entry.sizeBytes}")
        }
        if (!part.renameTo(target)) throw IOException("Не удалось сохранить " + entry.fileName)
        onProgress("$LABEL: готово")
    }

    internal const val LABEL = "Ruadapt Qwen3 4B"
}
/** Минимальный HTTP-загрузчик с прогрессом и докачкой — для одного файла GGUF. */
internal object HttpFetch {

    fun download(url: String, dest: File, label: String, onProgress: (String) -> Unit) {
        // Сколько уже скачано: докачиваем с этого места через Range.
        val already = if (dest.isFile) dest.length() else 0L

        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 30_000
        conn.readTimeout = 60_000
        conn.instanceFollowRedirects = true // HF отдаёт 302 на CDN
        if (already > 0) conn.setRequestProperty("Range", "bytes=" + already + "-")

        try {
            val code = conn.responseCode
            // 206 — сервер продолжил с указанного места, 200 — отдаёт файл целиком.
            if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                throw IOException("Сервер вернул HTTP " + code + " для " + label)
            }
            val resumed = code == HttpURLConnection.HTTP_PARTIAL
            if (!resumed && already > 0) {
                // Сервер не умеет Range — начинаем файл заново.
                dest.delete()
            }
            val startFrom = if (resumed) already else 0L
            val total = if (conn.contentLengthLong > 0) startFrom + conn.contentLengthLong else -1L

            var done = startFrom
            var lastReport = 0L
            conn.inputStream.use { input ->
                // append=true — дописываем к уже скачанной части;
                // append=false — пишем файл с начала (одна точка открытия,
                // иначе outputStream() обнулил бы докачанный файл).
                java.io.FileOutputStream(dest, startFrom > 0).use { out ->
                    val buf = ByteArray(256 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        val now = System.currentTimeMillis()
                        if (now - lastReport > 400) {
                            lastReport = now
                            val mb = done / (1024 * 1024)
                            onProgress(
                                if (total > 0) {
                                    label + ": " + (done * 100 / total) + "% (" + mb + "/" +
                                        (total / (1024 * 1024)) + " МБ)"
                                } else {
                                    label + ": " + mb + " МБ"
                                }
                            )
                        }
                    }
                }
            }
            if (total > 0 && done != total) {
                throw IOException("Загрузка " + label + " оборвалась на " + done + " из " + total + " байт")
            }
        } finally {
            conn.disconnect()
        }
    }
}

/**
 * Крошечный парсер JSON-объекта: ассет — плоская карта, тянуть сюда
 * kotlinx.serialization ради четырёх полей незачем.
 */
internal object MiniJson {
    fun parseObject(text: String): Map<String, Any> {
        val result = LinkedHashMap<String, Any>()
        var i = 0
        fun skipWs() { while (i < text.length && text[i].isWhitespace()) i++ }
        fun parseString(): String {
            val sb = StringBuilder()
            require(text[i] == '"') { "ожидалась строка в позиции " + i }
            i++
            while (i < text.length && text[i] != '"') {
                if (text[i] == '\\') i++
                sb.append(text[i]); i++
            }
            i++
            return sb.toString()
        }
        skipWs()
        require(text.getOrNull(i) == '{') { "ожидался объект" }
        i++
        while (true) {
            skipWs()
            if (text.getOrNull(i) == '}') { i++; break }
            if (text.getOrNull(i) == ',') { i++; continue }
            val key = parseString()
            skipWs()
            require(text.getOrNull(i) == ':') { "ожидалось ':'" }
            i++
            skipWs()
            val value: Any = if (text.getOrNull(i) == '"') {
                parseString()
            } else {
                val start = i
                while (i < text.length && text[i] !in ",}\t\n\r ") i++
                val raw = text.substring(start, i)
                raw.toLongOrNull() ?: raw.toDoubleOrNull() ?: raw
            }
            result[key] = value
        }
        return result
    }
}
