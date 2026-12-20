package app.gigastt.demo.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import app.gigastt.demo.App

/** Фабрика ViewModel для ручного DI без Hilt. */
class AppViewModelFactory(
    private val app: App,
    private val recordingId: Long = 0L
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(MainViewModel::class.java) ->
                MainViewModel(app) as T
            modelClass.isAssignableFrom(DetailViewModel::class.java) ->
                DetailViewModel(app, recordingId) as T
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
