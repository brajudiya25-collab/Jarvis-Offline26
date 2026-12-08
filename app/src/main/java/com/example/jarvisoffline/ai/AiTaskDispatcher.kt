package com.example.jarvisoffline.ai

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Runs AI worker tasks asynchronously on the provided [scope], exposing the
 * currently active [Job] so [com.example.jarvisoffline.core.EmergencyStopController]
 * can cancel it as part of a STOP ALL action.
 */
class AiTaskDispatcher(
    private val scope: CoroutineScope,
    private val taskProvider: AiTaskProvider
) {

    @Volatile
    private var activeJob: Job? = null

    fun dispatch(
        prompt: String,
        onStarted: () -> Unit,
        onCompleted: (reply: String) -> Unit,
        onFailed: (error: Throwable) -> Unit
    ) {
        activeJob?.cancel()
        onStarted()
        activeJob = scope.launch {
            val result = taskProvider.executeTask(prompt)
            result.fold(
                onSuccess = { reply -> onCompleted(reply) },
                onFailure = { error -> onFailed(error) }
            )
        }
    }

    fun cancelActiveTask() {
        activeJob?.cancel()
        activeJob = null
    }

    fun hasActiveTask(): Boolean = activeJob?.isActive == true
}
