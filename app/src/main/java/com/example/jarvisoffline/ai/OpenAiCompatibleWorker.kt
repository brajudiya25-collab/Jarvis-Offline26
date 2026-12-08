package com.example.jarvisoffline.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

/**
 * Executes a task against any OpenAI-compatible `/v1/chat/completions`
 * endpoint (e.g. OpenAI, Azure OpenAI proxies, local OpenAI-compatible
 * servers). Reads endpoint URL, API key, and model name from
 * [JarvisSettingsManager] via the constructor parameters.
 */
class OpenAiCompatibleWorker(
    private val endpointUrl: String,
    private val apiKey: String,
    private val modelName: String
) : AiTaskProvider {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    override suspend fun executeTask(prompt: String): Result<String> {
        if (endpointUrl.isBlank() || apiKey.isBlank()) {
            return Result.failure(IllegalStateException("AI worker endpoint or API key is not configured."))
        }

        return withContext(Dispatchers.IO) {
            try {
                val bodyJson = JSONObject().apply {
                    put("model", modelName)
                    put("messages", JSONArray().apply {
                        put(JSONObject().apply {
                            put("role", "system")
                            put("content", "You are Jarvis, a concise offline-first voice assistant task worker. Reply briefly.")
                        })
                        put(JSONObject().apply {
                            put("role", "user")
                            put("content", prompt)
                        })
                    })
                    put("temperature", 0.4)
                }

                val request = Request.Builder()
                    .url(endpointUrl)
                    .addHeader("Authorization", "Bearer $apiKey")
                    .addHeader("Content-Type", "application/json")
                    .post(bodyJson.toString().toRequestBody(jsonMediaType))
                    .build()

                val responseBody = executeSuspend(request)
                val parsed = JSONObject(responseBody)
                val choices = parsed.optJSONArray("choices")
                val content = choices
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")

                if (content.isNullOrBlank()) {
                    Result.failure(IllegalStateException("AI worker returned an empty response."))
                } else {
                    Result.success(content.trim())
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    private suspend fun executeSuspend(request: Request): String = suspendCoroutine { continuation ->
        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWith(Result.failure(e))
            }

            override fun onResponse(call: Call, response: okhttp3.Response) {
                response.use {
                    val bodyString = it.body?.string().orEmpty()
                    if (!it.isSuccessful) {
                        continuation.resumeWith(
                            Result.failure(IOException("AI worker HTTP ${it.code}: $bodyString"))
                        )
                    } else {
                        continuation.resume(bodyString)
                    }
                }
            }
        })
    }
}
