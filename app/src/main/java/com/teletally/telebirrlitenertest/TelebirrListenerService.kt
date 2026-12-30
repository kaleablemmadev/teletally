package com.teletally.telebirrlitenertest

import android.app.NotificationManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import android.content.ComponentName

class TelebirrListenerService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val settings by lazy { SettingsStore(applicationContext) }

    private val processingMutex = Mutex()
    private val repository by lazy {
        PaymentRepository(AppDatabase.get(applicationContext).paymentDao())
    }
    private val audioManager by lazy {
        getSystemService(AudioManager::class.java)
    }

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingUtterance: String? = null
    private val ttsLock = Any()
    private var activeUtterances = 0
    private var focusRequest: AudioFocusRequest? = null

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.ENGLISH
                synchronized(ttsLock) {
                    ttsReady = true
                    pendingUtterance?.let { u ->
                        tts?.speak(u, TextToSpeech.QUEUE_FLUSH, null, "teletally-init")
                        pendingUtterance = null
                    }
                }
            }
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                synchronized(ttsLock) {
                    activeUtterances++
                }
            }
            override fun onDone(utteranceId: String?) { releaseFocusIfDone() }
            override fun onError(utteranceId: String?) { releaseFocusIfDone() }
        })
        focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .build()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName != SMS_PACKAGE) return

        val extras = sbn.notification.extras
        val title   = extras.getCharSequence("android.title")?.toString().orEmpty()
        val text    = extras.getCharSequence("android.text")?.toString().orEmpty()
        val bigText = extras.getCharSequence("android.bigText")?.toString().orEmpty()
        val body = listOf(text, bigText)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString("\n")
        val now = System.currentTimeMillis()

        val fastMatch = isTelebirrSenderFast(title, text, bigText)

        scope.launch {
            processingMutex.withLock {
                val matched = fastMatch || run {
                val custom = settings.getTelebirrSenderNameOnce()
                custom.isNotBlank() && title.trim().equals(custom.trim(), ignoreCase = true)
            }
            if (!matched) return@launch

            settings.setLastTelebirrAt(now)

            if (!settings.getCountingOnce()) {
                log("NOT_COUNTING | title=[$title] | text=[$body]")
                return@launch
            }

            val payment = PaymentParser.parse(title, body, now)
            if (payment == null) {
                log("UNPARSED | title=[$title] | text=[$body]")
                return@launch
            }

            val fare    = settings.getFareOnce()
            val result  = repository.record(payment, fare)
            val voiceOn = settings.getVoiceOnce()

            log("RECORDED | $result | amount=${payment.amount} | sender=[${payment.senderName}] | ref=${payment.reference} | fare=$fare | voice=$voiceOn")

            if (result is RecordResult.Pending) {
                NotificationHelper.ensurePendingChannel(this@TelebirrListenerService)
                getSystemService(NotificationManager::class.java).notify(
                    NotificationHelper.pendingNotificationId(payment.reference),
                    NotificationHelper.buildPending(
                        this@TelebirrListenerService,
                        payment.reference,
                        payment.amount,
                        payment.senderName,
                        result.passengerCount,
                    ),
                )
                // Dismiss notification after 5 min — row stays PENDING until driver acts (Option A).
                scope.launch {
                    delay(5 * 60 * 1000L)
                    NotificationHelper.cancelPending(this@TelebirrListenerService, payment.reference)
                }
            }

            if (voiceOn) {
                when (result) {
                    is RecordResult.Green -> {
                        val suffix = if (result.passengerCount > 1)
                            ", ${result.passengerCount} passengers" else ""
                        speakText("${payment.amount} birr, ${payment.senderName}$suffix")
                    }

                    is RecordResult.Red ->
                        speakText("Check, ${payment.amount} birr, ${payment.senderName}")

                    is RecordResult.Pending ->
                        speakText("Received ${payment.amount} from ${payment.senderName}; is it payment for ${result.passengerCount} people?")

                    RecordResult.Duplicate -> { /* silent */
                    }
                }
            }
            }
        }
    }

    private fun isTelebirrSenderFast(title: String, text: String, bigText: String): Boolean {
        val t = title.lowercase()
        if (t.contains("telebirr")) return true
        if (title.trim() == "127") return true
        return text.contains("telebirr", ignoreCase = true) ||
                bigText.contains("telebirr", ignoreCase = true)
    }

    private fun speakText(text: String) {
        synchronized(ttsLock) {
            if (ttsReady) {
                scope.launch {
                    if (isInCall()) return@launch
                    tts?.setSpeechRate(settings.getVoiceSpeedOnce())
                    focusRequest?.let { audioManager?.requestAudioFocus(it) }
                    tts?.speak(text, TextToSpeech.QUEUE_ADD, null, "teletally-${System.nanoTime()}")
                }
            } else {
                pendingUtterance = text
            }
        }
    }

    private fun isInCall(): Boolean {
        val mode = audioManager?.mode ?: return false
        return mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION
    }

    private fun releaseFocusIfDone() {
        val shouldRelease = synchronized(ttsLock) {
            activeUtterances = (activeUtterances - 1).coerceAtLeast(0)
            activeUtterances == 0
        }

        if (shouldRelease) {
            focusRequest?.let {
                audioManager?.abandonAudioFocusRequest(it)
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        log("CONNECTED")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        log("DISCONNECTED")

        requestRebind(
            ComponentName(this, TelebirrListenerService::class.java)
        )
    }

    override fun onDestroy() {
        scope.cancel()

        synchronized(ttsLock) {
            ttsReady = false
            pendingUtterance = null
            activeUtterances = 0

            tts?.stop()
            tts?.shutdown()
            tts = null
        }

        focusRequest?.let {
            audioManager?.abandonAudioFocusRequest(it)
        }
        focusRequest = null

        super.onDestroy()
    }

    private fun log(line: String) {
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        try {
            File(filesDir, LOG_FILE).appendText("$ts | $line\n")
        } catch (t: Throwable) {
            Log.e("TelebirrListener", "log write failed", t)
        }
    }

    companion object {
        const val SMS_PACKAGE = "com.samsung.android.messaging"
        const val LOG_FILE = "telebirr_log.txt"
    }
}