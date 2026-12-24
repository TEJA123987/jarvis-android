package com.jarvis.assistant

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder

data class ChatMessage(val role: String, val text: String, val timestamp: Long = System.currentTimeMillis())

class JarvisBrain(private val context: Context) {

    private val client = OkHttpClient()
    private val gson = Gson()
    private val prefs = context.getSharedPreferences("jarvis_memory", Context.MODE_PRIVATE)

    var geminiApiKey: String
        get() = prefs.getString("gemini_api_key", "") ?: ""
        set(value) = prefs.edit().putString("gemini_api_key", value.trim()).apply()

    fun getHistory(): MutableList<ChatMessage> {
        val json = prefs.getString("chat_history", "[]") ?: "[]"
        val type = object : TypeToken<MutableList<ChatMessage>>() {}.type
        return gson.fromJson(json, type) ?: mutableListOf()
    }

    fun saveMessage(role: String, text: String) {
        val history = getHistory()
        history.add(ChatMessage(role, text))
        if (history.size > 50) history.removeAt(0)
        prefs.edit().putString("chat_history", gson.toJson(history)).apply()
    }

    fun clearHistory() {
        prefs.edit().putString("chat_history", "[]").apply()
    }

    suspend fun processQuery(userText: String): String = withContext(Dispatchers.IO) {
        saveMessage("user", userText)
        val lower = userText.lowercase()

        // 1. Offline / Quick Local Commands
        val localReply = when {
            lower.contains("time") || lower.contains("samayam") ->
                "Ippudu time ${java.text.SimpleDateFormat("hh:mm a", java.util.Locale.getDefault()).format(java.util.Date())}."
            lower.contains("date") || lower.contains("tareeku") ->
                "Eeroju date ${java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date())}."
            lower.contains("who are you") || lower.contains("nuvvu evaru") ->
                "Nenu J.A.R.V.I.S, mee personal AI assistant."
            else -> null
        }

        if (localReply != null) {
            saveMessage("jarvis", localReply)
            return@withContext localReply
        }

        // 2. Wikipedia Quick Lookup
        if (lower.startsWith("wikipedia ") || lower.startsWith("wiki ")) {
            val query = userText.substringAfter(" ").trim()
            val wikiResult = fetchWikipedia(query)
            saveMessage("jarvis", wikiResult)
            return@withContext wikiResult
        }

        // 3. Gemini AI Online Query
        if (geminiApiKey.isNotEmpty()) {
            val geminiReply = callGemini(userText)
            saveMessage("jarvis", geminiReply)
            return@withContext geminiReply
        }

        val fallback = "Gemini API key set cheyyaledhu. Settings lo key enter cheyyandi, leda 'wiki [topic]' ani adagandi."
        saveMessage("jarvis", fallback)
        return@withContext fallback
    }

    private fun fetchWikipedia(topic: String): String {
        return try {
            val encoded = URLEncoder.encode(topic.replace(" ", "_"), "UTF-8")
            val url = "https://en.wikipedia.org/api/rest_v1/page/summary/$encoded"
            val req = Request.Builder().url(url).header("User-Agent", "JARVIS-Android/1.0").build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return "Wikipedia lo '$topic' gurinchi info dorkaledhu."
                val body = res.body?.string() ?: return "Empty response."
                val map = gson.fromJson(body, Map::class.java)
                map["extract"]?.toString() ?: "Summary available ledhu."
            }
        } catch (e: Exception) {
            "Internet connection check cheyyandi. Offline lo Wikipedia work avvadhu."
        }
    }

    private fun callGemini(prompt: String): String {
        return try {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=$geminiApiKey"
            val payload = mapOf(
                "system_instruction" to mapOf(
                    "parts" to listOf(mapOf("text" to "You are J.A.R.V.I.S, a concise, smart AI assistant. Reply naturally in the same language the user uses (Telugu, Tenglish, or English). Keep answers brief for voice output."))
                ),
                "contents" to listOf(
                    mapOf("parts" to listOf(mapOf("text" to prompt)))
                )
            )
            val body = gson.toJson(payload).toRequestBody("application/json".toMediaType())
            val req = Request.Builder().url(url).post(body).build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return "Gemini API error (${res.code}). Key check cheyyandi."
                val json = gson.fromJson(res.body?.string(), Map::class.java)
                val candidates = json["candidates"] as? List<*>
                val first = candidates?.firstOrNull() as? Map<*, *>
                val content = first?.get("content") as? Map<*, *>
                val parts = content?.get("parts") as? List<*>
                val part = parts?.firstOrNull() as? Map<*, *>
                part?.get("text")?.toString()?.trim() ?: "Answer generate cheyyalekapoyanu."
            }
        } catch (e: Exception) {
            "Network error: Offline mode lo unnaru anukunta."
        }
    }
}
