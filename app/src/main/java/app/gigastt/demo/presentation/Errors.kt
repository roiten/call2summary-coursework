package app.gigastt.demo.presentation

import java.net.UnknownHostException

/** Текст ошибки для пользователя: узнаём типичные причины, иначе показываем корневую. */
fun failureMessage(failure: Throwable): String {
    val causes = generateSequence(failure) { it.cause }.take(10).toList()
    val isSpeechLinkage = causes.any {
        it.javaClass.name.startsWith("com.sun.jna") || it.javaClass.name.startsWith("uniffi")
    }
    return when {
        causes.any { it is UnknownHostException } ->
            "Нет подключения к интернету. Он нужен только для первой загрузки моделей."
        isSpeechLinkage ->
            "Не удалось загрузить нативную библиотеку gigastt/onnxruntime. Для распознавания нужно устройство arm64: " +
                rootCauseText(failure)
        causes.any { it.javaClass.name.contains("InvalidAudio") } ->
            "Не удалось прочитать аудио: формат не поддерживается или файл повреждён."
        causes.any { it.javaClass.name.contains("ModelNotFound") } ->
            "Не удалось загрузить модель: " + rootCauseText(failure)
        causes.any { it is SecurityException } ->
            "Нет доступа к папке или записи. Выберите папку заново."
        else -> rootCauseText(failure)
    }
}

private fun rootCauseText(failure: Throwable): String {
    val root = generateSequence(failure) { it.cause }.last()
    val message = root.message?.takeIf { it.isNotBlank() }
    return if (message != null) "${root.javaClass.simpleName}: $message" else root.javaClass.simpleName
}
