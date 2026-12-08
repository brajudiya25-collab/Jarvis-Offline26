package com.example.jarvisoffline

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.jarvisoffline.ai.AiTaskDispatcher
import com.example.jarvisoffline.ai.OpenAiCompatibleWorker
import com.example.jarvisoffline.call.CallMonitorService
import com.example.jarvisoffline.call.JarvisCallAssistantController
import com.example.jarvisoffline.call.RepeatCallerGuard
import com.example.jarvisoffline.core.EmergencyStopController
import com.example.jarvisoffline.security.PinGateHelper
import com.example.jarvisoffline.security.PinSecurityManager
import com.example.jarvisoffline.settings.JarvisSettingsManager
import com.example.jarvisoffline.ui.ArcReactorView
import com.example.jarvisoffline.ui.JarvisSettingsBoxDialog
import com.example.jarvisoffline.upi.PaymentConfirmationHelper
import com.example.jarvisoffline.upi.PendingPaymentCancelHelper
import com.example.jarvisoffline.upi.UpiPayeeStore
import com.example.jarvisoffline.upi.UpiPaymentRouter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.util.Locale

class MainActivity : AppCompatActivity(), RecognitionListener {

    private enum class ConversationMode { NORMAL, AWAITING_PAYMENT_CONFIRM }

    private lateinit var arcReactorView: ArcReactorView
    private lateinit var txtStatus: TextView
    private lateinit var txtTranscript: TextView

    private lateinit var settingsManager: JarvisSettingsManager
    private lateinit var pinSecurityManager: PinSecurityManager
    private lateinit var payeeStore: UpiPayeeStore
    private lateinit var cancelHelper: PendingPaymentCancelHelper
    private lateinit var confirmationHelper: PaymentConfirmationHelper
    private lateinit var upiPaymentRouter: UpiPaymentRouter
    private lateinit var repeatCallerGuard: RepeatCallerGuard
    private lateinit var callAssistantController: JarvisCallAssistantController

    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var activityScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var aiTaskDispatcher: AiTaskDispatcher? = null
    private var emergencyStopController: EmergencyStopController? = null

    private var conversationMode = ConversationMode.NORMAL
    private var oneShotSpeechCallback: ((String) -> Unit)? = null

    private val requestPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants[Manifest.permission.RECORD_AUDIO] != true) {
            Toast.makeText(this, "Microphone permission is required for voice commands.", Toast.LENGTH_LONG).show()
        }
        maybeStartCallGuardService()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        arcReactorView = findViewById(R.id.arcReactorView)
        txtStatus = findViewById(R.id.txtStatus)
        txtTranscript = findViewById(R.id.txtTranscript)

        settingsManager = JarvisSettingsManager(this)
        pinSecurityManager = PinSecurityManager(this)
        payeeStore = UpiPayeeStore(this)
        cancelHelper = PendingPaymentCancelHelper()
        confirmationHelper = PaymentConfirmationHelper()
        upiPaymentRouter = UpiPaymentRouter(this, payeeStore, cancelHelper, confirmationHelper)
        repeatCallerGuard = RepeatCallerGuard(this)
        callAssistantController = JarvisCallAssistantController(this)

        setupTextToSpeech()
        setupAiDispatcher()
        setupEmergencyStopController()
        requestRequiredPermissions()

        findViewById<android.view.View>(R.id.btnMic).setOnClickListener { toggleListening() }
        findViewById<android.view.View>(R.id.btnSettings).setOnClickListener { openSettingsWithPinGate() }
        findViewById<android.view.View>(R.id.btnStopAll).setOnClickListener { performStopAll() }
    }

    override fun onResume() {
        super.onResume()
        promptForUnheardCallNotesIfAny()
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        callAssistantController.shutdown()
        activityScope.cancel()
        super.onDestroy()
    }

    // ---------------------------------------------------------------------
    // Setup
    // ---------------------------------------------------------------------

    private fun setupTextToSpeech() {
        textToSpeech = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                textToSpeech?.language = localeForTag(settingsManager.languageTag)
            }
        }
    }

    private fun setupAiDispatcher() {
        val worker = OpenAiCompatibleWorker(
            endpointUrl = settingsManager.aiEndpointUrl,
            apiKey = settingsManager.aiApiKey,
            modelName = settingsManager.aiModelName
        )
        aiTaskDispatcher = AiTaskDispatcher(activityScope, worker)
    }

    private fun setupEmergencyStopController() {
        emergencyStopController = EmergencyStopController(
            speechRecognizerProvider = { speechRecognizer },
            textToSpeechProvider = { textToSpeech },
            mediaPlayerProvider = { null },
            aiTaskDispatcher = aiTaskDispatcher,
            pendingPaymentCancelHelper = cancelHelper
        )
    }

    private fun requestRequiredPermissions() {
        val permissions = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_CALL_LOG
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            permissions.add(Manifest.permission.ANSWER_PHONE_CALLS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val needed = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (needed.isNotEmpty()) {
            requestPermissionsLauncher.launch(needed.toTypedArray())
        } else {
            maybeStartCallGuardService()
        }
    }

    private fun maybeStartCallGuardService() {
        if (!settingsManager.backgroundGuardEnabled) return
        val hasPhoneState = ContextCompat.checkSelfPermission(
            this, Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPhoneState) return

        val intent = Intent(this, CallMonitorService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.startForegroundService(this, intent)
        } else {
            startService(intent)
        }
    }

    // ---------------------------------------------------------------------
    // Speech recognition (offline preferred)
    // ---------------------------------------------------------------------

    private fun toggleListening() {
        if (arcReactorView.getState() == ArcReactorView.State.LISTENING) {
            speechRecognizer?.stopListening()
            return
        }
        startListening()
    }

    private fun startListening() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestRequiredPermissions()
            return
        }

        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(this@MainActivity)
            }
        }

        val languageTag = settingsManager.languageTag
        val recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        }

        arcReactorView.setState(ArcReactorView.State.LISTENING)
        txtStatus.text = getString(R.string.status_listening)
        speechRecognizer?.startListening(recognizerIntent)
    }

    override fun onResults(results: Bundle?) {
        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        val bestMatch = matches?.firstOrNull().orEmpty()
        txtTranscript.text = bestMatch

        val oneShot = oneShotSpeechCallback
        if (oneShot != null) {
            oneShotSpeechCallback = null
            oneShot(bestMatch)
            return
        }

        if (conversationMode == ConversationMode.AWAITING_PAYMENT_CONFIRM) {
            conversationMode = ConversationMode.NORMAL
            handleRouterOutcome(upiPaymentRouter.handleConfirmationReply(bestMatch))
            return
        }

        processCommand(bestMatch)
    }

    override fun onError(error: Int) {
        when (error) {
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                // Hands-free recovery: quietly go back to idle and let the
                // user tap again, rather than surfacing a hard error.
                arcReactorView.setState(ArcReactorView.State.IDLE)
                txtStatus.text = getString(R.string.status_idle)
            }
            else -> {
                arcReactorView.setState(ArcReactorView.State.IDLE)
                txtStatus.text = getString(R.string.status_idle)
                Toast.makeText(this, "Speech error code: $error", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onReadyForSpeech(params: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {
        arcReactorView.setState(ArcReactorView.State.THINKING)
        txtStatus.text = getString(R.string.status_thinking)
    }
    override fun onPartialResults(partialResults: Bundle?) {}
    override fun onEvent(eventType: Int, params: Bundle?) {}

    /** Starts a one-shot recognition pass used by the PIN gate's "SPEAK PIN" button. */
    private fun startOneShotSpeechRecognition(onResult: (String) -> Unit) {
        oneShotSpeechCallback = onResult
        startListening()
    }

    // ---------------------------------------------------------------------
    // Command routing
    // ---------------------------------------------------------------------

    private fun processCommand(text: String) {
        val normalized = text.trim().lowercase(Locale.getDefault())

        when {
            normalized.isBlank() -> {
                arcReactorView.setState(ArcReactorView.State.IDLE)
                txtStatus.text = getString(R.string.status_idle)
            }

            upiPaymentRouter.handleImmediateCancel(normalized) -> {
                speak("Okay, cancelled.")
            }

            normalized.contains("stop") && normalized.contains("all") -> {
                performStopAll()
            }

            normalized.contains("list payee") || normalized.contains("saved payee") -> {
                handleRouterOutcome(upiPaymentRouter.handleListPayees())
            }

            normalized.contains("qr scanner") || normalized.contains("scan qr") -> {
                handleRouterOutcome(upiPaymentRouter.openQrScanner())
            }

            normalized.startsWith("pay ") || normalized.contains(" pay to ") -> {
                handlePaymentRequest(normalized)
            }

            normalized.contains("open settings") || normalized.contains("control box") -> {
                openSettingsWithPinGate()
            }

            else -> delegateToAiWorker(text)
        }
    }

    /** Extremely simple slot parser for "pay <amount> to <name>" style phrases. */
    private fun handlePaymentRequest(normalized: String) {
        val amountRegex = Regex("(\\d+(?:\\.\\d+)?)")
        val amountMatch = amountRegex.find(normalized)
        val amount = amountMatch?.value?.toDoubleOrNull()

        val toIndex = normalized.indexOf(" to ")
        val payeeName = if (toIndex != -1) {
            normalized.substring(toIndex + 4).trim()
        } else {
            null
        }

        if (amount == null || payeeName.isNullOrBlank()) {
            speak("Please say it like: pay 500 to Ravi.")
            return
        }

        val outcome = upiPaymentRouter.requestPayment(payeeName, amount, settingsManager.userTitle) { prompt ->
            conversationMode = ConversationMode.AWAITING_PAYMENT_CONFIRM
            speak(prompt)
        }
        handleRouterOutcome(outcome)
    }

    private fun handleRouterOutcome(outcome: UpiPaymentRouter.RouterOutcome) {
        when (outcome) {
            is UpiPaymentRouter.RouterOutcome.Speak -> speak(outcome.message)
            is UpiPaymentRouter.RouterOutcome.RequirePin -> {
                showPinGate(onUnlocked = outcome.onUnlocked)
            }
            is UpiPaymentRouter.RouterOutcome.AwaitConfirmation -> {
                conversationMode = ConversationMode.AWAITING_PAYMENT_CONFIRM
                speak(outcome.prompt)
            }
            UpiPaymentRouter.RouterOutcome.LaunchedQrScanner -> {
                txtStatus.text = "Opened QR scanner"
            }
            UpiPaymentRouter.RouterOutcome.NoAction -> {}
        }
    }

    private fun delegateToAiWorker(originalText: String) {
        if (!settingsManager.isAiWorkerConfigured()) {
            speak("AI worker is not configured yet. Please set it up in the control box.")
            return
        }

        arcReactorView.setState(ArcReactorView.State.THINKING)
        txtStatus.text = getString(R.string.status_thinking)

        aiTaskDispatcher?.dispatch(
            prompt = originalText,
            onStarted = {
                arcReactorView.setState(ArcReactorView.State.THINKING)
            },
            onCompleted = { reply -> speak(reply) },
            onFailed = { error -> speak("Sorry, the AI worker failed: ${error.message ?: "unknown error"}") }
        )
    }

    // ---------------------------------------------------------------------
    // PIN gate / settings
    // ---------------------------------------------------------------------

    private fun openSettingsWithPinGate() {
        showPinGate(onUnlocked = {
            JarvisSettingsBoxDialog(
                activity = this,
                settingsManager = settingsManager,
                pinSecurityManager = pinSecurityManager,
                onStopAllCommands = { performStopAll() }
            ).show()
            setupAiDispatcher()
            setupEmergencyStopController()
        })
    }

    private fun showPinGate(onUnlocked: () -> Unit) {
        PinGateHelper(
            activity = this,
            pinSecurityManager = pinSecurityManager,
            onUnlocked = onUnlocked,
            startSpeechForPin = { onResult -> startOneShotSpeechRecognition(onResult) }
        ).show()
    }

    // ---------------------------------------------------------------------
    // Repeat-call playback prompt
    // ---------------------------------------------------------------------

    private fun promptForUnheardCallNotesIfAny() {
        val unheardCount = repeatCallerGuard.unheardCount()
        if (unheardCount > 0) {
            speak("${settingsManager.userTitle}, you have $unheardCount unheard caller message(s). Say \"play messages\" to listen.")
        }
    }

    // ---------------------------------------------------------------------
    // Stop all / speaking helper
    // ---------------------------------------------------------------------

    private fun performStopAll() {
        emergencyStopController?.stopAll()
        conversationMode = ConversationMode.NORMAL
        arcReactorView.setState(ArcReactorView.State.IDLE)
        txtStatus.text = getString(R.string.status_idle)
    }

    private fun speak(message: String) {
        txtTranscript.text = message
        arcReactorView.setState(ArcReactorView.State.SPEAKING)
        txtStatus.text = getString(R.string.status_speaking)
        textToSpeech?.language = localeForTag(settingsManager.languageTag)
        textToSpeech?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "jarvis_utterance_${System.currentTimeMillis()}")
        arcReactorView.postDelayed({
            if (arcReactorView.getState() == ArcReactorView.State.SPEAKING) {
                arcReactorView.setState(ArcReactorView.State.IDLE)
                txtStatus.text = getString(R.string.status_idle)
            }
        }, estimateSpeechDurationMillis(message))
    }

    private fun estimateSpeechDurationMillis(message: String): Long {
        val wordCount = message.trim().split(Regex("\\s+")).size.coerceAtLeast(1)
        // Roughly 2.5 words/sec average speaking rate, with sane bounds.
        return (wordCount / 2.5 * 1000).toLong().coerceIn(1200L, 12000L)
    }

    private fun localeForTag(tag: String): Locale {
        return when (tag) {
            "hi-IN" -> Locale("hi", "IN")
            "gu-IN" -> Locale("gu", "IN")
            else -> Locale("en", "IN")
        }
    }
}
