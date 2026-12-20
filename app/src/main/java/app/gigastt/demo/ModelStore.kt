package app.gigastt.demo

import android.content.Context
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.security.MessageDigest

/**
 * Хранилище и загрузка весов распознавания речи (GigaAM v3) и диаризации (WeSpeaker).
 * Файлы лежат в filesDir/gigastt_models и проверяются по SHA-256 после загрузки.
 */
object ModelStore {

    private const val BASE_GITHUB =
        "https://github.com/ekhodzitsky/gigastt/releases/download/models-v3-2026-10-09"
    private const val WESPEAKER_URL =
        "https://huggingface.co/onnx-community/wespeaker-voxceleb-resnet34-LM/resolve/main/onnx/model.onnx"

    data class ModelFile(
        val localName: String,
        val sha256: String,
        val downloadUrl: String,
        val sizeBytes: Long
    )

    internal val FILES = listOf(
        ModelFile(
            "v3_e2e_rnnt_encoder_int8.onnx",
            "16805903b102d8b27bb0253de044f25e33a8a5bf07fce0c4da4ac1a5a7544091",
            "$BASE_GITHUB/v3_e2e_rnnt_encoder_int8.onnx",
            319_665_270L
        ),
        ModelFile(
            "v3_e2e_rnnt_decoder.onnx",
            "7b0a16d67fd2cb37061decc93c69e364a9ab27afee3c57495d55b1c974cf7231",
            "$BASE_GITHUB/v3_e2e_rnnt_decoder.onnx",
            4_599_910L
        ),
        ModelFile(
            "v3_e2e_rnnt_joint.onnx",
            "602ff7017a93311aad34df1437c8d7f49911353c13d6eae7a6ee7b041339465c",
            "$BASE_GITHUB/v3_e2e_rnnt_joint.onnx",
            2_712_896L
        ),
        ModelFile(
            "v3_e2e_rnnt_vocab.txt",
            "39abae20e692998290c574e606f11a9edef2902a1995463fcff63d1490cf22b7",
            "$BASE_GITHUB/v3_e2e_rnnt_vocab.txt",
            13_354L
        ),
        ModelFile(
            "wespeaker_resnet34.onnx",
            "3955447b0499dc9e0a4541a895df08b03c69098eba4e56c02b5603e9f7f4fcbb",
            WESPEAKER_URL,
            26_535_549L
        )
    )

    private const val NEEDED_BYTES = 800L * 1024 * 1024
    private val PERCENT = Regex("(\\d{1,3})\\s*%")

    fun dir(ctx: Context): File = File(ctx.filesDir, "gigastt_models")

    fun totalBytes(): Long = FILES.sumOf { it.sizeBytes }

    fun isReady(ctx: Context): Boolean = FILES.all { file ->
        val f = File(dir(ctx), file.localName)
        f.isFile && f.length() > 0
    }

    /** Уже скачанная доля файлов распознавания по данным на диске (0..1). */
    fun progressOnDisk(ctx: Context): Float {
        if (isReady(ctx)) return 1f
        val folder = dir(ctx)
        val total = totalBytes().coerceAtLeast(1L)
        var done = 0L
        for (model in FILES) {
            val target = File(folder, model.localName)
            if (target.isFile && target.length() > 0) {
                done += model.sizeBytes.coerceAtMost(target.length())
                continue
            }
            val part = File(folder, model.localName + ".part")
            if (part.isFile && part.length() > 0) {
                done += part.length().coerceAtMost(model.sizeBytes)
            }
        }
        return (done.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }

    /**
     * Блокирующая загрузка — вызывать из фонового потока.
     * [isActive] позволяет кооперативно остановить загрузку при отмене.
     */
    fun download(
        ctx: Context,
        onProgress: (String) -> Unit,
        isActive: () -> Boolean = { true }
    ) {
        LlmStore.ensureActive(isActive)
        val folder = dir(ctx).apply { mkdirs() }
        if (folder.usableSpace < NEEDED_BYTES) {
            throw IOException("Недостаточно свободного места для загрузки моделей: нужно ~800 МБ.")
        }
        val totalAll = totalBytes().coerceAtLeast(1L)
        var beforeBytes = 0L
        for ((index, model) in FILES.withIndex()) {
            LlmStore.ensureActive(isActive)
            val target = File(folder, model.localName)
            if (target.isFile && target.length() > 0) {
                beforeBytes += model.sizeBytes
                continue
            }
            val part = File(folder, model.localName + ".part")
            if (part.isFile && part.length() == 0L) part.delete()

            val beforeForFile = beforeBytes
            HttpFetch.download(model.downloadUrl, part, model.localName, { message ->
                val filePercent = PERCENT.find(message)?.groupValues?.getOrNull(1)
                    ?.toFloatOrNull() ?: 0f
                val fileDone = (filePercent.coerceIn(0f, 100f) / 100f * model.sizeBytes).toLong()
                val combined = ((beforeForFile + fileDone) * 100 / totalAll)
                    .toInt()
                    .coerceIn(0, 100)
                onProgress("GigaAM v3: $combined% (файл ${index + 1} из ${FILES.size})")
            }, isActive)

            LlmStore.ensureActive(isActive)
            val actual = sha256(part, isActive)
            if (!actual.equals(model.sha256, ignoreCase = true)) {
                part.delete()
                throw IOException("Файл модели повреждён при загрузке. Попробуйте загрузить ещё раз.")
            }
            if (!part.renameTo(target)) {
                throw IOException("Не удалось сохранить файл модели. Проверьте свободное место и попробуйте ещё раз.")
            }
            beforeBytes += model.sizeBytes
        }
    }

    internal fun sha256(file: File, isActive: () -> Boolean = { true }): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                LlmStore.ensureActive(isActive)
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
