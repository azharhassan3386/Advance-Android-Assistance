package com.azhar.aiassistant

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

object AIHelper {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private const val API_URL = "https://api.openai.com/v1/chat/completions"

    suspend fun ask(userMessage: String): String = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.OPENAI_API_KEY
        if (apiKey.isBlank()) {
            return@withContext "AI key configure nahi hai. local.properties mein OPENAI_API_KEY daalein."
        }

        val messages = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "system")
                put(
                    "content",
                    "You are Azhar's helpful voice assistant on an Android phone. " +
                            "Keep answers short, clear, and spoken-friendly (1-3 sentences) " +
                            "since they will be read aloud by text-to-speech. " +
                            "Reply in the same language the user used (English, Urdu, or Roman Urdu)."
                )
            })
            put(JSONObject().apply {
                put("role", "user")
                put("content", userMessage)
            })
        }

        val body = JSONObject().apply {
            put("model", "gpt-4o-mini")
            put("messages", messages)
            put("max_tokens", 300)
        }

        val requestBody = body.toString().toRequestBody("application/json".toMediaType())

        val request = Request.Builder()
            .url(API_URL)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(requestBody)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val responseText = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext "AI se jawab nahi mila (error ${response.code}). Baad mein try karein."
                }
                val json = JSONObject(responseText)
                val choices = json.optJSONArray("choices")
                val content = choices
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                content?.trim().takeUnless { it.isNullOrBlank() }
                    ?: "AI ne khali jawab diya, dobara try karein."
            }
        } catch (e: IOException) {
            "Internet connection check karein, AI tak pahunch nahi ho payi."
        } catch (e: Exception) {
            "Kuch masla ho gaya: ${e.message}"
        }
    }
}