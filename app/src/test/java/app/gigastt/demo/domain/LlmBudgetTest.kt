package app.gigastt.demo.domain

import app.gigastt.demo.domain.summarizer.LlmBudget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Бюджет контекста: гарантия, что фрагмент + инструкции + ответ помещаются,
 * и что на 4 ГБ телефоне контекст урезается (иначе система убивает процесс).
 */
class LlmBudgetTest {

    @Test
    fun lowRamDeviceGetsSmallerContext() {
        assertEquals(LlmBudget.CONTEXT_LOW_RAM, LlmBudget.contextTokens(totalRamMb = 3_000))
        assertEquals(LlmBudget.CONTEXT_HIGH_RAM, LlmBudget.contextTokens(totalRamMb = 6_000))
        assertEquals(LlmBudget.CONTEXT_HIGH_RAM, LlmBudget.contextTokens(totalRamMb = 8_000))
    }

    @Test
    fun chunkFitsIntoContextWithPromptAndAnswer() {
        listOf(LlmBudget.CONTEXT_LOW_RAM, LlmBudget.CONTEXT_HIGH_RAM).forEach { context ->
            val chunk = LlmBudget.chunkTokens(context)
            val needed = chunk + LlmBudget.PROMPT_OVERHEAD_TOKENS + LlmBudget.FINAL_TOKENS
            assertTrue("фрагмент $chunk не влезает в контекст $context", needed <= context)
        }
    }

    @Test
    fun chunkSizeIsBounded() {
        // На большом контексте не раздуваем фрагмент: prefill на CPU дорог.
        assertEquals(LlmBudget.MAX_CHUNK_TOKENS, LlmBudget.chunkTokens(8_192))
        // На маленьком — не мельчаем ниже разумного минимума.
        assertTrue(LlmBudget.chunkTokens(512) >= LlmBudget.MIN_CHUNK_TOKENS)
    }
}
