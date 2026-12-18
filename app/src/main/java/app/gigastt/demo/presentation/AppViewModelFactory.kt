package app.gigastt.demo.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import app.gigastt.demo.App

class AppViewModelFactory(
    private val app: App,
    private val recordingId: Long = 0
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when (modelClass) {
        MainViewModel::class.java -> MainViewModel(app)
        DetailViewModel::class.java -> DetailViewModel(app, recordingId)
        else -> throw IllegalArgumentException("Неизвестная ViewModel: ${modelClass.name}")
    } as T
}
