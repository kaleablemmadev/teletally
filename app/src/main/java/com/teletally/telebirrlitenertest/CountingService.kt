package com.teletally.telebirrlitenertest

import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class CountingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var settings: SettingsStore
    private lateinit var dao: PaymentDao

    private lateinit var paymentRepo: PaymentRepository
    private var notifyJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        settings = SettingsStore(applicationContext)
        dao = AppDatabase.get(applicationContext).paymentDao()
        paymentRepo = PaymentRepository(dao)
        NotificationHelper.ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            NotificationHelper.ACTION_START        -> startCounting()
            NotificationHelper.ACTION_STOP         -> stopCounting()
            NotificationHelper.ACTION_TOGGLE_VOICE -> toggleVoice()
            NotificationHelper.ACTION_ACCEPT_PENDING -> {
                val ref = intent?.getStringExtra(NotificationHelper.EXTRA_REFERENCE)
                if (ref != null) {
                    scope.launch {
                        paymentRepo.acceptPending(ref)
                        getSystemService(NotificationManager::class.java)
                            .cancel(NotificationHelper.pendingNotificationId(ref))
                    }
                }
            }
            NotificationHelper.ACTION_REJECT_PENDING -> {
                val ref = intent?.getStringExtra(NotificationHelper.EXTRA_REFERENCE)
                if (ref != null) {
                    scope.launch {
                        paymentRepo.rejectPending(ref)
                        getSystemService(NotificationManager::class.java)
                            .cancel(NotificationHelper.pendingNotificationId(ref))
                    }
                }
            }
            else -> {
                // START_STICKY restart (intent == null) — enter foreground to keep the
                // 5-second rule, then align with DataStore: keep running if we were ON.
                enterForeground(placeholderState())
                scope.launch {
                    if (settings.getCountingOnce()) observeAndUpdate()
                    else stopCounting()
                }
            }
        }
        return START_STICKY
    }

    private fun startCounting() {
        enterForeground(placeholderState())
        scope.launch { settings.setCounting(true) }
        observeAndUpdate()
    }

    private fun stopCounting() {
        notifyJob?.cancel()
        scope.launch {
            settings.setCounting(false)              // suspend — completes BEFORE moving on
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun toggleVoice() {
        scope.launch { settings.setVoice(!settings.getVoiceOnce()) }
        // observeAndUpdate is already collecting settings.voiceEnabled → notification refreshes
    }

    private fun observeAndUpdate() {
        notifyJob?.cancel()
        notifyJob = scope.launch {
            combine(
                dao.observeActive(),
                settings.voiceEnabled,
                settings.lastTelebirrAt,
            ) { rows, voice, lastAt ->
                val green = rows.filter { it.isFare && !it.pending }
                val check = rows.filter { !it.isFare || it.pending }
                CountingState(
                    countingOn = true,
                    greenCount = green.size,
                    totalBirr = green.sumOf { it.amount },
                    checkCount = check.size,
                    lastTelebirrAt = lastAt,
                    voiceEnabled = voice,
                )
            }.collect { state ->
                getSystemService(NotificationManager::class.java)
                    .notify(NotificationHelper.NOTIFICATION_ID,
                        NotificationHelper.build(this@CountingService, state))
            }
        }
    }

    private fun enterForeground(state: CountingState) {
        val notif = NotificationHelper.build(this, state)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NotificationHelper.NOTIFICATION_ID, notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NotificationHelper.NOTIFICATION_ID, notif)
        }
    }

    private fun placeholderState() = CountingState(
        countingOn = true, greenCount = 0, totalBirr = 0, checkCount = 0,
        lastTelebirrAt = 0L, voiceEnabled = false,
    )

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}