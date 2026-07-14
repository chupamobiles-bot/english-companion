package com.topistudios.englishcompanion

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

// ─────────────────────────────────────────────
// Data Models
// ─────────────────────────────────────────────

enum class PracticeMode(val label: String, val icon: ImageVector, val description: String) {
    FREE_CHAT("Free Chat", Icons.Default.Forum, "Natural conversation practice"),
    GRAMMAR("Grammar Fix", Icons.Default.Spellcheck, "Correct your grammar mistakes"),
    VOCABULARY("Vocabulary", Icons.Default.MenuBook, "Learn new words in context"),
    PRONUNCIATION("Pronunciation", Icons.Default.RecordVoiceOver, "Get pronunciation feedback")
}

data class ChatMessage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val text: String,
    val isUser: Boolean,
    val grammarNote: String? = null,
    val vocabWord: String? = null,
    val vocabDefinition: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

enum class AppTab(val label: String) {
    CHAT("Chat"),
    HISTORY("History"),
    TIPS("Tips"),
    PROFILE("Profile")
}

data class SessionSummary(
    val id: String = java.util.UUID.randomUUID().toString(),
    val mode: PracticeMode,
    val messageCount: Int,
    val preview: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class TipEntry(
    val id: String = java.util.UUID.randomUUID().toString(),
    val text: String,
    val mode: PracticeMode,
    val timestamp: Long = System.currentTimeMillis()
)

val conversationStarters = listOf(
    "What was the highlight of your day?",
    "What's your favorite way to relax?",
    "Tell me about a place you'd love to visit.",
    "What's a skill you're trying to improve?",
    "Describe your favorite meal in English.",
    "What's something that made you laugh recently?"
)

data class AppUiState(
    val messages: List<ChatMessage> = emptyList(),
    val isListening: Boolean = false,
    val isSpeaking: Boolean = false,
    val isThinking: Boolean = false,
    val currentMode: PracticeMode = PracticeMode.FREE_CHAT,
    val partialText: String = "",
    val sessionScore: Int = 0,
    val errorMessage: String? = null,
    val showModeSelector: Boolean = false,
    val rewardedAdReady: Boolean = false,
    val selectedTab: AppTab = AppTab.CHAT,
    val pastSessions: List<SessionSummary> = emptyList(),
    val savedTips: List<TipEntry> = emptyList(),
    val suggestionIndex: Int = 0
)

// ─────────────────────────────────────────────
// ViewModel
// ─────────────────────────────────────────────

class CompanionViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val conversationHistory = mutableListOf<JSONObject>()

    fun setMode(mode: PracticeMode) {
        _uiState.value = _uiState.value.copy(
            currentMode = mode,
            showModeSelector = false
        )
        conversationHistory.clear()

        val intro = when (mode) {
            PracticeMode.FREE_CHAT -> "Hello, I'm your English speaking companion. Let's have a natural conversation — what would you like to talk about today?"
            PracticeMode.GRAMMAR -> "You're in Grammar mode. Speak freely, and I'll correct any mistakes and explain each one clearly."
            PracticeMode.VOCABULARY -> "Welcome to Vocabulary mode. I'll introduce a new word naturally as we talk, along with its meaning and an example."
            PracticeMode.PRONUNCIATION -> "You're in Pronunciation mode. Speak clearly, and I'll give you tips to help you sound more natural."
        }
        addAiMessage(ChatMessage(text = intro, isUser = false))
    }

    fun toggleModeSelector() {
        _uiState.value = _uiState.value.copy(
            showModeSelector = !_uiState.value.showModeSelector
        )
    }

    fun selectTab(tab: AppTab) {
        _uiState.value = _uiState.value.copy(selectedTab = tab)
    }

    fun nextSuggestion() {
        _uiState.value = _uiState.value.copy(
            suggestionIndex = (_uiState.value.suggestionIndex + 1) % conversationStarters.size
        )
    }

    fun sendSuggestion() {
        processUserSpeech(conversationStarters[_uiState.value.suggestionIndex])
    }

    fun clearHistory() {
        _uiState.value = _uiState.value.copy(pastSessions = emptyList(), savedTips = emptyList())
    }

    fun setPartialText(text: String) {
        _uiState.value = _uiState.value.copy(partialText = text)
    }

    fun setListening(listening: Boolean) {
        _uiState.value = _uiState.value.copy(isListening = listening, partialText = "")
    }

    fun setSpeaking(speaking: Boolean) {
        _uiState.value = _uiState.value.copy(isSpeaking = speaking)
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    fun processUserSpeech(transcript: String) {
        if (transcript.isBlank()) return

        val userMsg = ChatMessage(text = transcript, isUser = true)
        addUserMessage(userMsg)

        _uiState.value = _uiState.value.copy(isThinking = true, isListening = false, partialText = "")

        viewModelScope.launch {
            try {
                val response = callGroqApi(transcript)
                _uiState.value = _uiState.value.copy(
                    isThinking = false,
                    sessionScore = _uiState.value.sessionScore + 1
                )
                addAiMessage(response)
            } catch (e: Exception) {
                val msg = when (e.message) {
                    "NO_API_KEY" -> "API key not configured."
                    "QUOTA_EXCEEDED" -> "Free quota reached. Get a new API key at console.groq.com/keys."
                    else -> e.message ?: "Unknown error"
                }
                _uiState.value = _uiState.value.copy(
                    isThinking = false,
                    errorMessage = msg
                )
            }
        }
    }

    private suspend fun callGroqApi(userText: String): ChatMessage {
        return withContext(Dispatchers.IO) {
            val apiKey = BuildConfig.GROQ_API_KEY
            if (apiKey.isBlank()) throw Exception("NO_API_KEY")

            // Add new user message to history first
            conversationHistory.add(JSONObject().apply {
                put("role", "user")
                put("content", userText)
            })

            // Build messages: system prompt + full history
            val messages = JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", buildSystemPrompt())
                })
                conversationHistory.forEach { put(it) }
            }

            val requestBody = JSONObject().apply {
                put("model", "llama-3.1-8b-instant")
                put("messages", messages)
                put("temperature", 0.8)
                put("max_tokens", 400)
            }

            val request = Request.Builder()
                .url("https://api.groq.com/openai/v1/chat/completions")
                .addHeader("Authorization", "Bearer $apiKey")
                .post(requestBody.toString().toRequestBody("application/json".toMediaType()))
                .build()

            val response = httpClient.newCall(request).execute()
            val responseBody = response.body?.string() ?: throw Exception("Empty response")

            if (!response.isSuccessful) {
                if (response.code == 429) throw Exception("QUOTA_EXCEEDED")
                val apiError = try {
                    JSONObject(responseBody).getJSONObject("error").getString("message")
                } catch (_: Exception) { "HTTP ${response.code}" }
                throw Exception(apiError)
            }

            val rawText = JSONObject(responseBody)
                .getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")

            conversationHistory.add(JSONObject().apply {
                put("role", "assistant")
                put("content", rawText)
            })

            parseAiResponse(rawText)
        }
    }

    private fun buildSystemPrompt(): String {
        val modeInstructions = when (_uiState.value.currentMode) {
            PracticeMode.FREE_CHAT -> """
                You are a supportive English conversation partner. Hold a natural, engaging conversation.
                Keep responses concise (2-3 sentences) and ask a follow-up question to keep the conversation going.
                Format your response EXACTLY like this:
                REPLY: [your conversational response]
                GRAMMAR: none
                VOCAB: none
            """.trimIndent()

            PracticeMode.GRAMMAR -> """
                You are an English grammar teacher. Respond naturally, then point out any grammar mistakes.
                Be encouraging and explain each correction clearly, in one sentence.
                Format your response EXACTLY like this:
                REPLY: [your response that continues the conversation]
                GRAMMAR: [identify one grammar mistake and the correct form, or write 'Perfect grammar!' if there are none]
                VOCAB: none
            """.trimIndent()

            PracticeMode.VOCABULARY -> """
                You are an English vocabulary coach. Hold a natural conversation and teach one new, useful word per response.
                Format your response EXACTLY like this:
                REPLY: [your conversational response, naturally using the vocabulary word]
                GRAMMAR: none
                VOCAB: [word] | [simple definition] | [example sentence]
            """.trimIndent()

            PracticeMode.PRONUNCIATION -> """
                You are an English pronunciation coach. Respond to what the learner said, then give one pronunciation tip.
                Focus on common problem sounds, word stress, or intonation patterns.
                Format your response EXACTLY like this:
                REPLY: [your response to what they said]
                GRAMMAR: [one pronunciation tip about a word they said, or a general tip]
                VOCAB: none
            """.trimIndent()
        }

        return """
            You are the English Speaking Companion, a conversation partner for students learning English.
            $modeInstructions

            IMPORTANT: Always use the exact format shown. Never deviate from the REPLY/GRAMMAR/VOCAB structure.
            Write in clear, grammatically correct, professional English at an intermediate level, since the
            learner is using your responses as a model for their own English. Avoid slang, jargon, and idioms
            unless you briefly explain them. Be warm and encouraging, but not overly casual.
            Never use markdown, asterisks, or special formatting in the REPLY text.
        """.trimIndent()
    }

    private fun parseAiResponse(raw: String): ChatMessage {
        val replyMatch = Regex("REPLY:\\s*(.+?)(?=GRAMMAR:|$)", RegexOption.DOT_MATCHES_ALL)
            .find(raw)?.groupValues?.get(1)?.trim() ?: raw.trim()

        val grammarMatch = Regex("GRAMMAR:\\s*(.+?)(?=VOCAB:|$)", RegexOption.DOT_MATCHES_ALL)
            .find(raw)?.groupValues?.get(1)?.trim()

        val vocabMatch = Regex("VOCAB:\\s*(.+?)$", RegexOption.DOT_MATCHES_ALL)
            .find(raw)?.groupValues?.get(1)?.trim()

        val grammar = if (grammarMatch.isNullOrBlank() || grammarMatch == "none") null else grammarMatch
        var vocabWord: String? = null
        var vocabDef: String? = null

        if (!vocabMatch.isNullOrBlank() && vocabMatch != "none") {
            val parts = vocabMatch.split("|")
            if (parts.size >= 2) {
                vocabWord = parts[0].trim()
                vocabDef = parts.drop(1).joinToString(" — ").trim()
            }
        }

        return ChatMessage(
            text = replyMatch,
            isUser = false,
            grammarNote = grammar,
            vocabWord = vocabWord,
            vocabDefinition = vocabDef
        )
    }

    private fun addUserMessage(msg: ChatMessage) {
        _uiState.value = _uiState.value.copy(
            messages = _uiState.value.messages + msg
        )
    }

    private fun addAiMessage(msg: ChatMessage) {
        _uiState.value = _uiState.value.copy(
            messages = _uiState.value.messages + msg
        )
    }

    fun clearConversation() {
        val state = _uiState.value
        val updatedSessions = if (state.messages.any { it.isUser }) {
            listOf(
                SessionSummary(
                    mode = state.currentMode,
                    messageCount = state.messages.size,
                    preview = state.messages.first { it.isUser }.text
                )
            ) + state.pastSessions
        } else state.pastSessions

        conversationHistory.clear()
        _uiState.value = state.copy(
            messages = emptyList(),
            sessionScore = 0,
            pastSessions = updatedSessions
        )
        setMode(_uiState.value.currentMode)
    }

    fun setRewardedAdReady(ready: Boolean) {
        _uiState.value = _uiState.value.copy(rewardedAdReady = ready)
    }

    fun requestBonusTip() {
        if (_uiState.value.isThinking) return
        _uiState.value = _uiState.value.copy(isThinking = true)
        viewModelScope.launch {
            try {
                val tip = callGroqForTip()
                _uiState.value = _uiState.value.copy(
                    isThinking = false,
                    savedTips = listOf(
                        TipEntry(text = tip.text, mode = _uiState.value.currentMode)
                    ) + _uiState.value.savedTips
                )
                addAiMessage(tip)
            } catch (e: Exception) {
                val msg = when (e.message) {
                    "NO_API_KEY" -> "API key not configured."
                    else -> "Could not load tip. Please check your internet connection."
                }
                _uiState.value = _uiState.value.copy(isThinking = false, errorMessage = msg)
            }
        }
    }

    private suspend fun callGroqForTip(): ChatMessage = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GROQ_API_KEY
        if (apiKey.isBlank()) throw Exception("NO_API_KEY")

        val mode = _uiState.value.currentMode
        val messages = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "system")
                put("content", "You are an English language coach. Give concise, practical tips in clear, grammatically correct, professional English.")
            })
            put(JSONObject().apply {
                put("role", "user")
                put("content", "Give one specific, practical English tip for ${mode.label} practice. Keep it 2-3 sentences. Format EXACTLY: REPLY: [tip] GRAMMAR: none VOCAB: none")
            })
        }

        val requestBody = JSONObject().apply {
            put("model", "llama-3.1-8b-instant")
            put("messages", messages)
            put("temperature", 0.9)
            put("max_tokens", 150)
        }

        val req = Request.Builder()
            .url("https://api.groq.com/openai/v1/chat/completions")
            .addHeader("Authorization", "Bearer $apiKey")
            .post(requestBody.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val resp = httpClient.newCall(req).execute()
        val body = resp.body?.string() ?: throw Exception("Empty response")

        if (!resp.isSuccessful) {
            if (resp.code == 429) throw Exception("QUOTA_EXCEEDED")
            val apiError = try {
                JSONObject(body).getJSONObject("error").getString("message")
            } catch (_: Exception) { "HTTP ${resp.code}" }
            throw Exception(apiError)
        }

        val raw = JSONObject(body)
            .getJSONArray("choices")
            .getJSONObject(0)
            .getJSONObject("message")
            .getString("content")

        parseAiResponse(raw)
    }
}

// ─────────────────────────────────────────────
// MainActivity
// ─────────────────────────────────────────────

class MainActivity : ComponentActivity() {

    private lateinit var speechRecognizer: SpeechRecognizer
    private lateinit var tts: TextToSpeech
    private var ttsReady by mutableStateOf(false)  // mutableState so LaunchedEffect reacts when TTS becomes ready
    private var autoListenAfterSpeak = true
    private lateinit var adManager: AdManager

    private val requestMicPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startListening()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val vm = ViewModelProvider(this)[CompanionViewModel::class.java]
        adManager = AdManager(this) { ready -> vm.setRewardedAdReady(ready) }
        adManager.initialize()

        setupTts()

        setContent {
            EnglishCompanionTheme {
                val viewModel: CompanionViewModel = viewModel()
                val uiState by viewModel.uiState.collectAsState()

                // Re-runs when messages change OR when ttsReady flips true
                LaunchedEffect(uiState.messages, ttsReady) {
                    val last = uiState.messages.lastOrNull()
                    if (last != null && !last.isUser && ttsReady) {
                        speakText(last.text, viewModel)
                    }
                }

                EnglishCompanionApp(
                    uiState = uiState,
                    onMicClick = {
                        if (uiState.isListening) {
                            stopListening(viewModel)
                        } else if (uiState.isSpeaking) {
                            stopSpeaking(viewModel)
                        } else {
                            checkMicAndStart(viewModel)
                        }
                    },
                    onModeSelect = { viewModel.setMode(it) },
                    onToggleModeSelector = { viewModel.toggleModeSelector() },
                    onClearChat = {
                        adManager.onChatCleared(
                            hasConversation = uiState.messages.any { it.isUser }
                        ) { viewModel.clearConversation() }
                    },
                    onDismissError = { viewModel.clearError() },
                    onWatchAdForTip = {
                        adManager.showRewarded(
                            onRewarded = { viewModel.requestBonusTip() },
                            onDismissed = {}
                        )
                    },
                    onSelectTab = { viewModel.selectTab(it) },
                    onNextSuggestion = { viewModel.nextSuggestion() },
                    onSendSuggestion = { viewModel.sendSuggestion() },
                    onClearHistory = { viewModel.clearHistory() }
                )
            }
        }

        setupSpeechRecognizer()
    }

    private fun setupTts() {
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val result = tts.setLanguage(Locale.US)
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(Locale.getDefault())
                }
                tts.setSpeechRate(0.9f)
                tts.setPitch(1.0f)
                ttsReady = true
            }
        }
    }

    private fun setupSpeechRecognizer() {
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
    }

    private var currentViewModel: CompanionViewModel? = null

    private fun checkMicAndStart(vm: CompanionViewModel? = null) {
        currentViewModel = vm
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        ) {
            startListening(vm)
        } else {
            requestMicPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun startListening() {
        startListening(currentViewModel)
    }

    private fun startListening(vm: CompanionViewModel? = null) {
        tts.stop()
        vm?.setSpeaking(false)
        vm?.setListening(true)

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }

        speechRecognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull() ?: return
                vm?.setPartialText(partial)
            }

            override fun onResults(results: Bundle?) {
                val transcript = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull() ?: return
                vm?.processUserSpeech(transcript)
            }

            override fun onError(error: Int) {
                vm?.setListening(false)
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        speechRecognizer.startListening(intent)
    }

    private fun stopListening(vm: CompanionViewModel) {
        speechRecognizer.stopListening()
        vm.setListening(false)
    }

    private fun speakText(text: String, vm: CompanionViewModel) {
        autoListenAfterSpeak = true
        vm.setSpeaking(true)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                vm.setSpeaking(false)
                // Auto-start listening so the user can speak naturally without tapping
                if (autoListenAfterSpeak) {
                    runOnUiThread { startListening(vm) }
                }
            }
            override fun onError(utteranceId: String?) { vm.setSpeaking(false) }
        })
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "EC_${System.currentTimeMillis()}")
    }

    private fun stopSpeaking(vm: CompanionViewModel) {
        autoListenAfterSpeak = false  // user manually stopped — don't auto-listen
        tts.stop()
        vm.setSpeaking(false)
    }

    override fun onDestroy() {
        super.onDestroy()
        speechRecognizer.destroy()
        tts.shutdown()
    }
}

// ─────────────────────────────────────────────
// UI Colors & Theme
// ─────────────────────────────────────────────

val DeepNavy = Color(0xFF0A0E1A)
val CardDark = Color(0xFF141829)
val CardMedium = Color(0xFF1E2440)
val AccentBlue = Color(0xFF4F8EF7)
val AccentPurple = Color(0xFF9B6FF7)
val AccentGreen = Color(0xFF34D399)
val AccentAmber = Color(0xFFF59E0B)
val TextPrimary = Color(0xFFEEF2FF)
val TextSecondary = Color(0xFF8B9EC7)
val UserBubble = Color(0xFF2563EB)
val AiBubble = Color(0xFF1E2440)

@Composable
fun EnglishCompanionTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = DeepNavy,
            surface = CardDark,
            primary = AccentBlue,
            onBackground = TextPrimary,
            onSurface = TextPrimary
        ),
        content = content
    )
}

// ─────────────────────────────────────────────
// Main App Composable
// ─────────────────────────────────────────────

@Composable
fun EnglishCompanionApp(
    uiState: AppUiState,
    onMicClick: () -> Unit,
    onModeSelect: (PracticeMode) -> Unit,
    onToggleModeSelector: () -> Unit,
    onClearChat: () -> Unit,
    onDismissError: () -> Unit,
    onWatchAdForTip: () -> Unit,
    onSelectTab: (AppTab) -> Unit,
    onNextSuggestion: () -> Unit,
    onSendSuggestion: () -> Unit,
    onClearHistory: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepNavy)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.weight(1f)) {
                when (uiState.selectedTab) {
                    AppTab.CHAT -> ChatTabContent(
                        uiState = uiState,
                        onMicClick = onMicClick,
                        onModeSelect = onModeSelect,
                        onToggleModeSelector = onToggleModeSelector,
                        onClearChat = onClearChat,
                        onWatchAdForTip = onWatchAdForTip,
                        onNextSuggestion = onNextSuggestion,
                        onSendSuggestion = onSendSuggestion
                    )
                    AppTab.HISTORY -> HistoryScreen(sessions = uiState.pastSessions)
                    AppTab.TIPS -> TipsScreen(
                        tips = uiState.savedTips,
                        adReady = uiState.rewardedAdReady,
                        onWatchAd = onWatchAdForTip
                    )
                    AppTab.PROFILE -> ProfileScreen(uiState = uiState, onClearHistory = onClearHistory)
                }
            }

            BottomNavBar(selectedTab = uiState.selectedTab, onSelectTab = onSelectTab)
        }

        // Mode selector overlay
        AnimatedVisibility(
            visible = uiState.showModeSelector,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            ModeSelectorOverlay(
                currentMode = uiState.currentMode,
                onSelect = onModeSelect,
                onDismiss = onToggleModeSelector
            )
        }

        // Error snackbar
        uiState.errorMessage?.let { error ->
            Snackbar(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
                action = {
                    TextButton(onClick = onDismissError) {
                        Text("OK", color = AccentBlue)
                    }
                }
            ) {
                Text(error)
            }
        }
    }
}

@Composable
fun ChatTabContent(
    uiState: AppUiState,
    onMicClick: () -> Unit,
    onModeSelect: (PracticeMode) -> Unit,
    onToggleModeSelector: () -> Unit,
    onClearChat: () -> Unit,
    onWatchAdForTip: () -> Unit,
    onNextSuggestion: () -> Unit,
    onSendSuggestion: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        TopBar(
            mode = uiState.currentMode,
            score = uiState.sessionScore,
            onModeClick = onToggleModeSelector,
            onClearChat = onClearChat
        )

        if (uiState.messages.isEmpty()) {
            HeroSection(
                uiState = uiState,
                onModeSelect = onModeSelect,
                onOpenModeSelector = onToggleModeSelector,
                onNextSuggestion = onNextSuggestion,
                onSendSuggestion = onSendSuggestion,
                modifier = Modifier.weight(1f)
            )
        } else {
            AvatarSection(uiState = uiState)

            ChatArea(
                messages = uiState.messages,
                isThinking = uiState.isThinking,
                modifier = Modifier.weight(1f)
            )
        }

        BottomPanel(
            uiState = uiState,
            onMicClick = onMicClick,
            onWatchAdForTip = onWatchAdForTip
        )
    }
}

// ─────────────────────────────────────────────
// Top Bar
// ─────────────────────────────────────────────

@Composable
fun TopBar(
    mode: PracticeMode,
    score: Int,
    onModeClick: () -> Unit,
    onClearChat: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xFF0F1528), Color(0xFF141D35))
                )
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // App title + mode
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "English Companion",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clickable { onModeClick() }
                        .padding(top = 2.dp)
                ) {
                    Icon(
                        mode.icon,
                        contentDescription = null,
                        tint = AccentBlue,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        mode.label,
                        color = AccentBlue,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        " ▾",
                        color = AccentBlue,
                        fontSize = 10.sp
                    )
                }
            }

            // Score chip
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF1A2540))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.LocalFireDepartment,
                    contentDescription = "Streak",
                    tint = AccentAmber,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "$score",
                    color = AccentAmber,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.width(8.dp))

            // Menu button
            Box {
                var menuOpen by remember { mutableStateOf(false) }
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Menu, contentDescription = "Menu", tint = TextSecondary, modifier = Modifier.size(20.dp))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Change mode") },
                        onClick = { menuOpen = false; onModeClick() }
                    )
                    DropdownMenuItem(
                        text = { Text("Clear conversation") },
                        onClick = { menuOpen = false; onClearChat() }
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────
// Chat Area
// ─────────────────────────────────────────────

@Composable
fun ChatArea(
    messages: List<ChatMessage>,
    isThinking: Boolean,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, isThinking) {
        delay(100)
        val target = messages.size + (if (isThinking) 1 else 0)
        if (target > 0) listState.animateScrollToItem(target - 1)
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(messages, key = { it.id }) { msg ->
            AnimatedVisibility(
                visible = true,
                enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 })
            ) {
                MessageBubble(msg)
            }
        }

        if (isThinking) {
            item {
                ThinkingIndicator()
            }
        }
    }
}

@Composable
fun MessageBubble(msg: ChatMessage) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start
    ) {
        // Main bubble
        Box(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = if (msg.isUser) 16.dp else 4.dp,
                        bottomEnd = if (msg.isUser) 4.dp else 16.dp
                    )
                )
                .background(if (msg.isUser) UserBubble else AiBubble)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = msg.text,
                color = TextPrimary,
                fontSize = 15.sp,
                lineHeight = 22.sp
            )
        }

        // Grammar note card
        msg.grammarNote?.let { note ->
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1A2A1A))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Default.Spellcheck,
                        contentDescription = null,
                        tint = AccentGreen,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = note,
                        color = AccentGreen,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        }

        // Vocabulary card
        if (msg.vocabWord != null) {
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1A1A2E))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.MenuBook,
                            contentDescription = null,
                            tint = AccentPurple,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = msg.vocabWord,
                            color = AccentPurple,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    msg.vocabDefinition?.let {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = it,
                            color = TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontStyle = FontStyle.Italic
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ThinkingIndicator() {
    val infiniteTransition = rememberInfiniteTransition(label = "thinking")
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(AiBubble)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { index ->
            val scale by infiniteTransition.animateFloat(
                initialValue = 0.6f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(400),
                    repeatMode = RepeatMode.Reverse,
                    initialStartOffset = androidx.compose.animation.core.StartOffset(index * 130)
                ),
                label = "dot$index"
            )
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .scale(scale)
                    .clip(CircleShape)
                    .background(TextSecondary)
            )
        }
    }
}

// ─────────────────────────────────────────────
// Hero Section (Home / empty-chat state)
// ─────────────────────────────────────────────

@Composable
fun HeroSection(
    uiState: AppUiState,
    onModeSelect: (PracticeMode) -> Unit,
    onOpenModeSelector: () -> Unit,
    onNextSuggestion: () -> Unit,
    onSendSuggestion: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "WELCOME BACK",
                    color = TextSecondary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    letterSpacing = 1.2.sp
                )
                Spacer(Modifier.height(4.dp))
                Text("Your English", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 32.sp)
                Text("Companion", color = AccentBlue, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 32.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Practice, learn, and improve your English fluency.",
                    color = TextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            }
            Spacer(Modifier.width(12.dp))
            AnimatedAvatarFace(uiState = uiState, avatarSize = 110.dp)
        }

        Spacer(Modifier.height(20.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickActionCard(
                title = "Talk",
                subtitle = "Practice conversations",
                icon = Icons.Default.Forum,
                iconColor = AccentBlue,
                modifier = Modifier.weight(1f)
            ) { onModeSelect(PracticeMode.FREE_CHAT) }

            QuickActionCard(
                title = "Learn",
                subtitle = "Grammar, vocabulary, and more",
                icon = Icons.Default.MenuBook,
                iconColor = AccentPurple,
                modifier = Modifier.weight(1f)
            ) { onOpenModeSelector() }

            QuickActionCard(
                title = "Improve",
                subtitle = "Build confidence and fluency",
                icon = Icons.Default.GpsFixed,
                iconColor = AccentAmber,
                modifier = Modifier.weight(1f)
            ) { onModeSelect(PracticeMode.PRONUNCIATION) }
        }

        Spacer(Modifier.height(16.dp))

        val suggestion = conversationStarters[uiState.suggestionIndex]
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF1A2140))
                .clickable { onSendSuggestion() }
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Try asking me", color = AccentPurple, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "“$suggestion”",
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 22.sp,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF2A3358))
                        .clickable(onClick = onNextSuggestion)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text("More ideas", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
fun QuickActionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(CardDark)
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(iconColor.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(title, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Spacer(Modifier.height(2.dp))
        Text(subtitle, color = TextSecondary, fontSize = 11.sp, lineHeight = 14.sp)
    }
}

// ─────────────────────────────────────────────
// Speaking Avatar
// ─────────────────────────────────────────────

@Composable
fun AvatarSection(uiState: AppUiState) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedAvatarFace(uiState = uiState, avatarSize = 200.dp)

        // State label below avatar
        val stateLabel = when {
            uiState.isListening -> "Listening…"
            uiState.isSpeaking -> "Speaking…"
            uiState.isThinking -> "Thinking…"
            else -> ""
        }
        Box(modifier = Modifier.height(20.dp), contentAlignment = Alignment.Center) {
            if (stateLabel.isNotEmpty()) {
                Text(
                    text = stateLabel,
                    color = when {
                        uiState.isListening -> AccentBlue
                        uiState.isSpeaking -> AccentPurple
                        else -> TextSecondary
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun AnimatedAvatarFace(uiState: AppUiState, avatarSize: androidx.compose.ui.unit.Dp) {
    val tr = rememberInfiniteTransition(label = "av")

    val breathe by tr.animateFloat(
        initialValue = 0.97f, targetValue = 1.03f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breathe"
    )
    val mouthCycle by tr.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(260, easing = LinearEasing), RepeatMode.Reverse),
        label = "mouth"
    )
    val ringCycle by tr.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(950, easing = LinearEasing), RepeatMode.Restart),
        label = "ring"
    )
    val bounceCycle by tr.animateFloat(
        initialValue = 0f, targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Restart),
        label = "bounce"
    )
    val blinkCycle by tr.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Restart),
        label = "blink"
    )

    val eyeH = if (blinkCycle > 0.90f) {
        val t = (blinkCycle - 0.90f) / 0.10f
        if (t < 0.5f) 1f - t * 1.96f else (t - 0.5f) * 1.96f + 0.04f
    } else 1f

    val idle = !uiState.isListening && !uiState.isSpeaking && !uiState.isThinking
    val mouthOpen = if (uiState.isSpeaking) mouthCycle else 0f

    Box(modifier = Modifier.size(avatarSize), contentAlignment = Alignment.Center) {

        // Listening: two expanding concentric rings
        if (uiState.isListening) {
            Canvas(Modifier.fillMaxSize()) {
                val base = size.minDimension * 0.395f
                val max = size.minDimension * 0.5f
                listOf(ringCycle, (ringCycle + 0.5f) % 1f).forEach { p ->
                    drawCircle(
                        color = AccentBlue.copy(alpha = (1f - p) * 0.48f),
                        radius = base + (max - base) * p,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }
        }

        // Speaking: pulsing purple glow
        if (uiState.isSpeaking) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(
                    color = AccentPurple.copy(alpha = 0.18f + mouthOpen * 0.12f),
                    radius = size.minDimension * (0.41f + mouthOpen * 0.025f)
                )
            }
        }

        // Avatar face
        Canvas(
            modifier = Modifier
                .size(avatarSize * 0.775f)
                .scale(if (idle) breathe else 1f)
        ) {
            val w = size.width; val h = size.height
            val cx = w / 2f; val cy = h / 2f
            val r = minOf(w, h) / 2f

            // Gradient face circle
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF7C8EFF), Color(0xFF3D52E8), Color(0xFF131B99)),
                    center = Offset(cx, cy * 0.7f),
                    radius = r * 1.15f
                ),
                radius = r
            )
            // Subtle highlight sheen
            drawCircle(color = Color.White.copy(alpha = 0.06f), radius = r * 0.87f)

            // Eyes
            val eyeY = h * 0.375f
            val eyeXOff = w * 0.215f
            val eyeR = w * 0.107f
            val pupilR = eyeR * 0.57f

            listOf(-1f, 1f).forEach { side ->
                val ex = cx + side * eyeXOff
                drawCircle(Color.White, eyeR, Offset(ex, eyeY))
                drawOval(
                    color = Color(0xFF0D1460),
                    topLeft = Offset(ex - pupilR, eyeY - pupilR * eyeH),
                    size = Size(pupilR * 2f, pupilR * 2f * eyeH)
                )
                drawCircle(
                    Color.White.copy(alpha = 0.85f),
                    pupilR * 0.28f,
                    Offset(ex - pupilR * 0.22f, eyeY - pupilR * 0.28f)
                )
            }

            // Mouth / state expression
            val mY = h * 0.68f
            when {
                uiState.isThinking -> {
                    val dR = w * 0.038f; val sp = w * 0.12f
                    for (i in 0..2) {
                        val phase = ((bounceCycle - i + 3f) % 3f)
                        val up = if (phase < 1.5f) phase / 1.5f else (3f - phase) / 1.5f
                        drawCircle(
                            color = Color.White.copy(alpha = 0.5f + up * 0.5f),
                            radius = dR * (0.75f + up * 0.35f),
                            center = Offset(cx + (i - 1) * sp, mY - up * dR * 1.8f)
                        )
                    }
                }
                uiState.isSpeaking -> {
                    val mw = w * 0.36f
                    val mh = (h * 0.13f * mouthOpen).coerceAtLeast(1.5.dp.toPx())
                    drawOval(Color(0xFF07102E), Offset(cx - mw / 2f, mY - mh / 2f), Size(mw, mh))
                    if (mouthOpen > 0.28f) {
                        val tw = mw * 0.80f; val th = mh * 0.38f
                        drawOval(
                            Color.White.copy(alpha = 0.90f),
                            Offset(cx - tw / 2f, mY - mh / 2f + 0.8.dp.toPx()),
                            Size(tw, th)
                        )
                    }
                    drawOval(
                        Color.White.copy(alpha = 0.22f),
                        Offset(cx - mw / 2f, mY - mh / 2f),
                        Size(mw, mh),
                        style = Stroke(width = 1.4.dp.toPx())
                    )
                }
                else -> {
                    val sw = w * 0.28f; val sh = h * 0.082f
                    drawArc(
                        color = Color.White.copy(alpha = 0.88f),
                        startAngle = 0f, sweepAngle = 180f, useCenter = false,
                        topLeft = Offset(cx - sw / 2f, mY - sh / 2f),
                        size = Size(sw, sh),
                        style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────
// Bottom Panel
// ─────────────────────────────────────────────

@Composable
fun BottomPanel(
    uiState: AppUiState,
    onMicClick: () -> Unit,
    onWatchAdForTip: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color(0xFF0A0E1A))
                )
            )
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Partial text / status
        val statusText = when {
            uiState.isListening && uiState.partialText.isNotBlank() -> uiState.partialText
            uiState.isListening -> "Listening…"
            uiState.isSpeaking -> "Speaking… (tap to stop)"
            uiState.isThinking -> "Thinking…"
            else -> "Tap mic to speak"
        }

        Text(
            text = statusText,
            color = if (uiState.isListening) AccentBlue else TextSecondary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
                .heightIn(min = 36.dp)
        )

        // Mic button
        val micScale by rememberInfiniteTransition(label = "mic").animateFloat(
            initialValue = 1f,
            targetValue = if (uiState.isListening) 1.12f else 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(600),
                repeatMode = RepeatMode.Reverse
            ),
            label = "micScale"
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            WaveformBars(active = uiState.isListening)

            Spacer(Modifier.width(16.dp))

            Box(
                modifier = Modifier
                    .scale(micScale)
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            uiState.isListening -> Brush.radialGradient(listOf(AccentBlue, Color(0xFF2563EB)))
                            uiState.isSpeaking -> Brush.radialGradient(listOf(AccentPurple, Color(0xFF7C3AED)))
                            uiState.isThinking -> Brush.radialGradient(listOf(CardMedium, CardMedium))
                            else -> Brush.radialGradient(listOf(AccentBlue, AccentPurple))
                        }
                    )
                    .clickable(enabled = !uiState.isThinking) { onMicClick() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (uiState.isListening || uiState.isSpeaking) Icons.Default.Stop else Icons.Default.Mic,
                    contentDescription = "Microphone",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }

            Spacer(Modifier.width(16.dp))

            WaveformBars(active = uiState.isListening)
        }

        Spacer(Modifier.height(8.dp))

        Text(
            text = uiState.currentMode.description,
            color = TextSecondary,
            fontSize = 11.sp
        )

        // Rewarded ad banner — only visible when an ad is ready and the user is idle
        val showRewardButton = uiState.rewardedAdReady
            && !uiState.isListening
            && !uiState.isSpeaking
            && !uiState.isThinking
        AnimatedVisibility(
            visible = showRewardButton,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF1A2140))
                    .clickable(onClick = onWatchAdForTip)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.CardGiftcard,
                    contentDescription = null,
                    tint = AccentAmber,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Watch a short ad", color = TextSecondary, fontSize = 11.sp)
                    Text("Get a free tip", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Icon(
                    Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun WaveformBars(active: Boolean, barCount: Int = 5) {
    val tr = rememberInfiniteTransition(label = "waveform")
    Row(verticalAlignment = Alignment.CenterVertically) {
        repeat(barCount) { index ->
            val heightFraction by tr.animateFloat(
                initialValue = 0.3f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(450 + index * 70, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                    initialStartOffset = androidx.compose.animation.core.StartOffset(index * 90)
                ),
                label = "bar$index"
            )
            val fraction = if (active) heightFraction else 0.25f
            Box(
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .width(3.dp)
                    .height(24.dp * fraction)
                    .clip(RoundedCornerShape(2.dp))
                    .background((if (active) AccentBlue else TextSecondary).copy(alpha = if (active) 0.8f else 0.35f))
            )
        }
    }
}

// ─────────────────────────────────────────────
// Bottom Navigation Bar
// ─────────────────────────────────────────────

@Composable
fun BottomNavBar(selectedTab: AppTab, onSelectTab: (AppTab) -> Unit) {
    data class NavItem(val tab: AppTab, val icon: androidx.compose.ui.graphics.vector.ImageVector)

    val items = listOf(
        NavItem(AppTab.CHAT, Icons.Default.Forum),
        NavItem(AppTab.HISTORY, Icons.Default.History),
        NavItem(AppTab.TIPS, Icons.Default.Lightbulb),
        NavItem(AppTab.PROFILE, Icons.Default.Person)
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardDark)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        items.forEach { item ->
            val isSelected = item.tab == selectedTab
            val tint = if (isSelected) AccentBlue else TextSecondary
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clickable { onSelectTab(item.tab) }
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Icon(item.icon, contentDescription = item.tab.label, tint = tint, modifier = Modifier.size(22.dp))
                Spacer(Modifier.height(4.dp))
                Text(item.tab.label, color = tint, fontSize = 11.sp, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

// ─────────────────────────────────────────────
// Mode Selector Overlay
// ─────────────────────────────────────────────

@Composable
fun ModeSelectorOverlay(
    currentMode: PracticeMode,
    onSelect: (PracticeMode) -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xCC000000))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(CardDark)
                .padding(20.dp)
                .clickable(enabled = false) {},
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "Choose Practice Mode",
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            PracticeMode.entries.forEach { mode ->
                val isSelected = mode == currentMode
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) Color(0xFF1E3A6E) else CardMedium)
                        .clickable { onSelect(mode) }
                        .padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            mode.icon,
                            contentDescription = null,
                            tint = if (isSelected) AccentBlue else TextSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                mode.label,
                                color = if (isSelected) AccentBlue else TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp
                            )
                            Text(
                                mode.description,
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                        if (isSelected) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = "Selected",
                                tint = AccentBlue,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
