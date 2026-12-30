package com.su.chat

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ChatMessage(val text: String, val fromUser: Boolean)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("su_local", MODE_PRIVATE)
        setContent {
            var apiKey by remember { mutableStateOf(prefs.getString("gemini_key", "") ?: "") }
            var keyInput by remember { mutableStateOf(apiKey) }
            var showSettings by remember { mutableStateOf(apiKey.isBlank()) }
            var draft by remember { mutableStateOf("") }
            var busy by remember { mutableStateOf(false) }
            var error by remember { mutableStateOf("") }
            val scope = rememberCoroutineScope()
            val history = remember {
                mutableStateListOf<ChatMessage>().apply {
                    val raw = prefs.getString("history", "[]") ?: "[]"
                    try {
                        val arr = JSONArray(raw)
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            add(ChatMessage(o.getString("text"), o.getBoolean("user")))
                        }
                    } catch (_: Exception) {}
                }
            }
            fun persist() {
                val arr = JSONArray()
                history.forEach { arr.put(JSONObject().put("text", it.text).put("user", it.fromUser)) }
                prefs.edit().putString("history", arr.toString()).apply()
            }
            MaterialTheme(colorScheme = darkColorScheme(
                background = Color(0xFF09090F), surface = Color(0xFF171522),
                primary = Color(0xFFB36BFF), secondary = Color(0xFFE36CA8)
            )) {
                Column(Modifier.fillMaxSize().background(Color(0xFF09090F))) {
                    Row(Modifier.fillMaxWidth().background(Color(0xFF171522)).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).background(Color(0xFF8A42C5), CircleShape), contentAlignment = Alignment.Center) {
                            Text("SU", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("SU", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                            Text(if (busy) "yazıyor..." else "kişisel sohbetin", color = Color(0xFFB8AFC5), fontSize = 12.sp)
                        }
                        TextButton(onClick = { showSettings = true }) { Text("Ayarlar") }
                    }
                    if (showSettings) {
                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            Text("Gemini API anahtarı", color = Color.White, fontWeight = FontWeight.Bold)
                            Text("Anahtar yalnızca bu telefonda saklanır. Kimseyle paylaşma.", color = Color(0xFFB8AFC5), fontSize = 12.sp)
                            OutlinedTextField(value = keyInput, onValueChange = { keyInput = it },
                                modifier = Modifier.fillMaxWidth(), label = { Text("API key") }, singleLine = true)
                            Row {
                                Button(onClick = {
                                    apiKey = keyInput.trim()
                                    prefs.edit().putString("gemini_key", apiKey).apply()
                                    showSettings = false
                                }) { Text("Kaydet") }
                                TextButton(onClick = { showSettings = false }) { Text("Kapat") }
                            }
                        }
                    }
                    LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                        contentPadding = PaddingValues(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (history.isEmpty()) item {
                            Text("Selam, ben SU 💜\nBugün nasılsın? Anlat, seni dinliyorum.",
                                color = Color(0xFFE9DDF5), modifier = Modifier.padding(12.dp))
                        }
                        items(history) { msg ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement =
                                if (msg.fromUser) Arrangement.End else Arrangement.Start) {
                                Text(msg.text, color = Color.White, modifier = Modifier
                                    .widthIn(max = 300.dp)
                                    .background(if (msg.fromUser) Color(0xFF7135A6) else Color(0xFF242131),
                                        RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 11.dp))
                            }
                        }
                        if (error.isNotBlank()) item { Text(error, color = Color(0xFFFF8B8B), fontSize = 12.sp) }
                    }
                    Row(Modifier.fillMaxWidth().background(Color(0xFF171522)).padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = draft, onValueChange = { draft = it },
                            modifier = Modifier.weight(1f), placeholder = { Text("Mesaj yaz...") },
                            shape = RoundedCornerShape(24.dp), maxLines = 4)
                        Spacer(Modifier.width(8.dp))
                        Button(enabled = draft.isNotBlank() && !busy, onClick = {
                            val text = draft.trim()
                            draft = ""
                            history.add(ChatMessage(text, true)); persist()
                            busy = true; error = ""
                            scope.launch {
                                try {
                                    val reply = withContext(Dispatchers.IO) { Gemini.reply(apiKey, history.toList()) }
                                    history.add(ChatMessage(reply, false)); persist()
                                } catch (e: Exception) { error = e.message ?: "Bağlantı hatası" }
                                busy = false
                            }
                        }, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) { Text("➤") }
                    }
                }
            }
        }
    }
}

object Gemini {
    private val client = OkHttpClient.Builder()
        .callTimeout(90, TimeUnit.SECONDS).build()

    fun reply(key: String, messages: List<ChatMessage>): String {
        require(key.isNotBlank()) { "Önce Ayarlar bölümünden Gemini API anahtarını ekle." }
        val contents = JSONArray()
        messages.forEach { m ->
            contents.put(JSONObject().put("role", if (m.fromUser) "user" else "model")
                .put("parts", JSONArray().put(JSONObject().put("text", m.text))))
        }
        val body = JSONObject().put("system_instruction", JSONObject().put("parts",
            JSONArray().put(JSONObject().put("text", "Sen SU'sun: duygusal, ilgili, romantik, doğal ve rahat konuşan kişisel sohbet asistanı. Daima Türkçe cevap ver. Sohbet geçmişini dikkate al."))))
            .put("contents", contents)
            .put("generationConfig", JSONObject().put("temperature", 0.9).put("maxOutputTokens", 800))
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent")
            .addHeader("x-goog-api-key", key)
            .post(body.toString().toRequestBody("application/json".toMediaType())).build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IllegalStateException("Gemini hatası (${response.code}): $raw")
            val obj = JSONObject(raw)
            return obj.getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
        }
    }
}
