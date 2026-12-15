package app.gigastt.demo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Сообщения об ошибках LLM: причина падения должна доходить до пользователя текстом,
 * а не молчаливым закрытием приложения.
 */
class LlmErrorTest {

    @Test
    fun crashReportNamesTheFailingFrame() {
        val error = UnsatisfiedLinkError("dlopen failed: library \"libllamajni.so\" not found")
        // Кадр из нашего движка — именно он указывает место отказа.
        error.stackTrace = arrayOf(
            StackTraceElement("java.lang.Runtime", "loadLibrary0", "Runtime.java", 1564),
            StackTraceElement("app.gigastt.demo.LlamaBridge", "load", "LlamaBridge.kt", 40)
        )
        val report = crashReport(error)
        assertTrue("нет класса исключения: $report", report.startsWith("UnsatisfiedLinkError"))
        assertTrue("нет кадра приложения: $report", report.contains("LlamaBridge.load()"))
        assertTrue("нет причины: $report", report.contains("libllamajni.so"))
    }

    @Test
    fun crashReportFallsBackToSimpleNameWithoutMessage() {
        val report = crashReport(OutOfMemoryError())
        assertEquals("OutOfMemoryError: OutOfMemoryError", report)
    }

    @Test
    fun crashReportWalksTheCauseChain() {
        val root = IllegalStateException("llama.cpp returned error")
        root.stackTrace = arrayOf(StackTraceElement("app.gigastt.demo.LlmEngine", "ensureLoaded", "LlmEngine.kt", 120))
        val wrapper = RuntimeException("generation failed", root)
        wrapper.stackTrace = arrayOf(StackTraceElement("java.lang.Thread", "run", "Thread.java", 1))
        val report = crashReport(wrapper)
        assertTrue("нет кадра приложения: $report", report.contains("LlmEngine.ensureLoaded()"))
    }
}
