package com.example.hellocompose.model

import android.content.Context
import com.example.hellocompose.speech.SpeechModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Process-scoped download state so a 1.4 GB model keeps downloading even if the
 * activity is recreated or backgrounded.
 */
object ModelDownloadState {

    val progress = MutableStateFlow<Int?>(null)
    val activeModel = MutableStateFlow<String?>(null)
    val finished = MutableStateFlow(0)
    val error = MutableStateFlow<String?>(null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun start(context: Context, model: SpeechModel) {
        if (progress.value != null) return
        val appContext = context.applicationContext
        error.value = null
        activeModel.value = model.id
        progress.value = 0
        scope.launch {
            val result = runCatching {
                ModelInstaller(appContext).download(model) { percent -> progress.value = percent }
            }
            result.onFailure {
                Timber.e(it, "Model download failed: %s", model.id)
                error.value = it.message ?: "неизвестная ошибка"
            }
            progress.value = null
            activeModel.value = null
            if (result.isSuccess) finished.value += 1
        }
    }

    fun isDownloading(): Boolean = progress.value != null

    fun clearError() {
        error.value = null
    }
}
