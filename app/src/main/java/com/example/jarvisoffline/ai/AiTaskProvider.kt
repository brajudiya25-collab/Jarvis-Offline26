package com.example.jarvisoffline.ai

/**
 * Abstraction over any backend capable of executing a natural-language task
 * and returning a textual completion reply.
 */
interface AiTaskProvider {
    suspend fun executeTask(prompt: String): Result<String>
}
