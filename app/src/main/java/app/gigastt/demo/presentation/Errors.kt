package app.gigastt.demo.presentation

import uniffi.gigastt_uniffi.GigasttFfiException
import java.io.EOFException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.ProtocolException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.channels.ClosedChannelException
import java.util.Locale
import javax.net.ssl.SSLException

/**
 * Преобразует любое исключение в понятное пользователю сообщение на русском.
 * Технические сообщения (unexpected end of stream, HTTP 500, socket closed и т.п.)
 * никогда не показываются в интерфейсе напрямую.
 */
fun failureMessage(error: Throwable): String {
    if (error is kotlinx.coroutines.CancellationException) return "Операция отменена."
    val chain = generateSequence(error) { it.cause }.toList()

    chain.forEach { throwable ->
        when (throwable) {
            is GigasttFfiException.ModelNotFound ->
                return "Модель распознавания не загружена. Скачайте модели в настройках."
            is GigasttFfiException.InvalidAudio ->
                return "Файл повреждён или формат не поддерживается."
            is GigasttFfiException.PoolExhausted, is GigasttFfiException.Inference ->
                return "Ошибка распознавания речи. Попробуйте ещё раз."
            is GigasttFfiException.InvalidArgument ->
                return "Некорректные данные для распознавания. Попробуйте выбрать другой файл."
            is OutOfMemoryError ->
                return "Не хватает памяти для обработки. Закройте другие приложения и повторите."
        }
    }

    val linkage = chain.firstOrNull { it is LinkageError || it is UnsatisfiedLinkError }
    if (linkage != null) {
        val text = (linkage.message ?: "").lowercase(Locale.ROOT)
        return when {
            "gigastt" in text || "uniffi" in text || "onnxruntime" in text ->
                "Не загрузилась библиотека распознавания речи (gigastt/onnxruntime)."
            "llama" in text || "ggml" in text || "llamajni" in text ->
                "Не загрузилась библиотека локальной модели (llama.cpp)."
            else -> "Не загрузилась нативная библиотека приложения."
        }
    }

    val combined = chain.joinToString(" ") { it.message.orEmpty() }.lowercase(Locale.ROOT)

    val networkByType = chain.any {
        it is EOFException ||
            it is SocketTimeoutException ||
            it is UnknownHostException ||
            it is ConnectException ||
            it is NoRouteToHostException ||
            it is SocketException ||
            it is SSLException ||
            it is ProtocolException ||
            it is InterruptedIOException ||
            it is ClosedChannelException
    }
    val technicalText = TECHNICAL_PATTERNS.firstOrNull { it in combined }
    if (networkByType || technicalText != null) {
        return networkMessage(combined)
    }

    // Собственные сообщения приложения — на русском; показываем их как есть.
    val userFriendly = chain
        .asSequence()
        .mapNotNull { it.message?.trim() }
        .firstOrNull { message -> message.isNotEmpty() && message.any { it.isCyrillic() } }
    if (userFriendly != null) return userFriendly

    return if (chain.any { it is IOException }) {
        "Не удалось завершить операцию. Проверьте подключение к интернету и попробуйте ещё раз."
    } else {
        "Не удалось выполнить операцию. Попробуйте ещё раз."
    }
}

private fun networkMessage(combined: String): String = when {
    "unknownhost" in combined ||
        "unable to resolve host" in combined ||
        "failed to connect" in combined ||
        "network is unreachable" in combined ||
        "no route to host" in combined ||
        "connection refused" in combined ||
        "econnrefused" in combined ->
        "Нет соединения с интернетом. Проверьте сеть и попробуйте ещё раз."
    "timed out" in combined ||
        "timeout" in combined ||
        "тайм-аут" in combined ||
        "время ожидания" in combined ->
        "Сервер не отвечает. Проверьте интернет и попробуйте ещё раз."
    "ssl" in combined ||
        "handshake" in combined ||
        "certificate" in combined ||
        "сертификат" in combined ->
        "Не удалось установить защищённое соединение. Проверьте интернет и попробуйте ещё раз."
    "недостаточно свободного места" in combined ||
        "no space left" in combined ||
        "enospc" in combined ->
        "Недостаточно свободного места на устройстве. Освободите память и попробуйте ещё раз."
    else -> "Соединение прервалось. Проверьте интернет и попробуйте ещё раз."
}

private fun Char.isCyrillic(): Boolean =
    this in 'А'..'Я' || this in 'а'..'я' || this == 'Ё' || this == 'ё'

private val TECHNICAL_PATTERNS = listOf(
    "unexpected end of stream",
    "unexpected eof",
    "premature eof",
    "eofexception",
    "eof",
    "connection reset",
    "connection abort",
    "software caused connection abort",
    "broken pipe",
    "socket closed",
    "socketexception",
    "stream closed",
    "chunked",
    "failed to connect",
    "unable to resolve host",
    "network is unreachable",
    "no route to host",
    "connection refused",
    "timed out",
    "timeout",
    "sslhandshake",
    "sslpeerunverified",
    "handshake failed",
    "неожиданный конец потока",
    "соединение сброшено",
    "соединение было разорвано",
    "обрыв соединения",
    "поток закрыт"
)
