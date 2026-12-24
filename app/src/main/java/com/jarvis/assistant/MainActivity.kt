package com.jarvis.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {

    private lateinit var brain: JarvisBrain
    private lateinit var controller: DeviceController
    private var tts: TextToSpeech? = null

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startWakeWordService()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        brain = JarvisBrain(this)
        controller = DeviceController(this)
        tts = TextToSpeech(this, this)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startWakeWordService()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }

        setContent {
            JarvisApp(
                brain = brain,
                controller = controller,
                onSpeak = { speak(it) },
                onStartVoiceInput = { launchSpeechRecognizer() }
            )
        }
    }

    private fun startWakeWordService() {
        val serviceIntent = Intent(this, JarvisForegroundService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }
    }

    private fun launchSpeechRecognizer() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "te-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Cheppu Teja, nenu vintunnanu...")
        }
        try {
            startActivityForResult(intent, 200)
        } catch (_: Exception) {}
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 200 && resultCode == RESULT_OK) {
            val results = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = results?.firstOrNull() ?: return
            lastSpokenText.value = spoken
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("en", "IN")
        }
    }

    private fun speak(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_tts")
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }

    companion object {
        val lastSpokenText = mutableStateOf("")
    }
}

@Composable
fun JarvisApp(
    brain: JarvisBrain,
    controller: DeviceController,
    onSpeak: (String) -> Unit,
    onStartVoiceInput: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var messages by remember { mutableStateOf(brain.getHistory()) }
    var input by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("IDLE") }
    var showSettings by remember { mutableStateOf(false) }
    var apiKeyInput by remember { mutableStateOf(brain.geminiApiKey) }

    val spoken by MainActivity.lastSpokenText
    LaunchedEffect(spoken) {
        if (spoken.isNotBlank()) {
            val text = spoken
            MainActivity.lastSpokenText.value = ""
            status = "THINKING"
            val deviceReply = controller.handleCommand(text)
            val reply = if (deviceReply != null) {
                brain.saveMessage("user", text)
                brain.saveMessage("jarvis", deviceReply)
                deviceReply
            } else {
                brain.processQuery(text)
            }
            messages = brain.getHistory()
            status = "SPEAKING"
            onSpeak(reply)
            status = "IDLE"
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070B14))
            .padding(16.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("J.A.R.V.I.S", color = Color(0xFF00E5FF), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Status: $status", color = Color(0xFF64B5F6), fontSize = 12.sp)
                }
                IconButton(onClick = { showSettings = true }) {
                    Icon(Icons.Default.Settings, contentDescription = "Settings", tint = Color(0xFF00E5FF))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                JarvisOrb(isActive = status != "IDLE")
            }

            Spacer(modifier = Modifier.height(16.dp))

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages) { msg ->
                    val isUser = msg.role == "user"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                    ) {
                        Box(
                            modifier = Modifier
                                .background(
                                    if (isUser) Color(0xFF1565C0) else Color(0xFF111C2E),
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(12.dp)
                        ) {
                            Text(msg.text, color = Color.White, fontSize = 14.sp)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("Type or speak...", color = Color.Gray) },
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFF00E5FF),
                        unfocusedBorderColor = Color(0xFF263859)
                    )
                )
                IconButton(onClick = {
                    if (input.isNotBlank()) {
                        val query = input
                        input = ""
                        scope.launch {
                            status = "THINKING"
                            val deviceReply = controller.handleCommand(query)
                            val reply = if (deviceReply != null) {
                                brain.saveMessage("user", query)
                                brain.saveMessage("jarvis", deviceReply)
                                deviceReply
                            } else {
                                brain.processQuery(query)
                            }
                            messages = brain.getHistory()
                            status = "SPEAKING"
                            onSpeak(reply)
                            status = "IDLE"
                        }
                    }
                }) {
                    Icon(Icons.Default.Send, contentDescription = "Send", tint = Color(0xFF00E5FF))
                }
                IconButton(onClick = onStartVoiceInput) {
                    Icon(Icons.Default.Mic, contentDescription = "Voice", tint = Color(0xFF00E5FF))
                }
            }
        }
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            containerColor = Color(0xFF0F172A),
            title = { Text("JARVIS Settings", color = Color(0xFF00E5FF)) },
            text = {
                Column {
                    Text("Gemini API Key:", color = Color.White, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    TextButton(onClick = {
                        brain.clearHistory()
                        messages = mutableListOf()
                    }) {
                        Text("Clear Chat History", color = Color(0xFFEF5350))
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    brain.geminiApiKey = apiKeyInput
                    showSettings = false
                }) {
                    Text("Save")
                }
            }
        )
    }
}

@Composable
fun JarvisOrb(isActive: Boolean) {
    val infiniteTransition = rememberInfiniteTransition(label = "orb")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.9f,
        targetValue = if (isActive) 1.15f else 1.0f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse"
    )

    Canvas(modifier = Modifier.size(130.dp)) {
        val radius = size.minDimension / 2 * pulse
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF00E5FF), Color(0xFF004D7A), Color.Transparent)
            ),
            radius = radius
        )
        drawCircle(
            color = Color(0xFF00E5FF),
            radius = radius * 0.65f,
            style = Stroke(width = 4f)
        )
    }
}
