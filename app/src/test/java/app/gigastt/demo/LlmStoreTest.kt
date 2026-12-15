package app.gigastt.demo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * Разбор `assets/llm-model.json` — единственного конфига модели для llama.cpp
 * (GGUF-файл лежит в каталоге моделей рядом с GigaAM).
 */
class LlmStoreTest {

    private val asset = """
        {
          "model_id": "gemma-2-2b-it-Q4_K_M",
          "file": "gemma-2-2b-it-Q4_K_M.gguf",
          "url": "https://huggingface.co/bartowski/gemma-2-2b-it-GGUF/resolve/main/gemma-2-2b-it-Q4_K_M.gguf",
          "bytes": 1381052416
        }
    """.trimIndent()

    @Test
    fun entryIsParsedFromAsset() {
        val entry = LlmStore.parseAppEntry(asset)
        assertEquals("gemma-2-2b-it-Q4_K_M", entry.modelId)
        assertEquals("gemma-2-2b-it-Q4_K_M.gguf", entry.fileName)
        assertEquals(1_381_052_416L, entry.sizeBytes)
        // Ссылка уже полная — приложение не приклеивает к ней resolve/main/.
        assertTrue(entry.modelUrl.endsWith(".gguf"))
    }

    @Test(expected = IOException::class)
    fun entryWithoutModelIdFails() {
        LlmStore.parseAppEntry("""{"file": "a.gguf", "url": "https://example.org/a.gguf"}""")
    }

    @Test(expected = IOException::class)
    fun entryWithoutFileFails() {
        LlmStore.parseAppEntry("""{"model_id": "x", "url": "https://example.org/a.gguf"}""")
    }

    @Test(expected = IOException::class)
    fun entryWithoutUrlFails() {
        LlmStore.parseAppEntry("""{"model_id": "x", "file": "a.gguf"}""")
    }

    @Test
    fun parsesStringsNumbersAndEscapes() {
        val parsed = MiniJson.parseObject(
            """{"s": "a\"b", "n": -12, "f": 1.5, "neg": true}"""
        )
        assertEquals("a\"b", parsed["s"])
        assertEquals(-12L, parsed["n"])
        assertEquals(1.5, parsed["f"])
        assertEquals("true", parsed["neg"])
    }
}
