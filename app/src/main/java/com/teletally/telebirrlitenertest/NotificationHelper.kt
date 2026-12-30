package com.teletally.telebirrlitenertest

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object NotificationHelper {

    const val CHANNEL_ID = "counting"
    const val NOTIFICATION_ID = 1

    const val ACTION_START = "com.teletally.telebirrlitenertest.ACTION_START"
    const val ACTION_STOP  = "com.teletally.telebirrlitenertest.ACTION_STOP"
    const val ACTION_TOGGLE_VOICE = "com.teletally.telebirrlitenertest.ACTION_TOGGLE_VOICE"

    const val PENDING_CHANNEL_ID = "pending"
    const val EXTRA_REFERENCE = "reference"
    const val ACTION_ACCEPT_PENDING = "com.teletally.telebirrlitenertest.ACTION_ACCEPT_PENDING"
    const val ACTION_REJECT_PENDING = "com.teletally.telebirrlitenertest.ACTION_REJECT_PENDING"

    /** Call once (idempotent) before posting any notification. */
    fun ensureChannel(context: Context) {
        val mgr = context.getSystemService(NotificationManager::class.java)
        if (mgr.getNotificationChannel(CHANNEL_ID) != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            "Counting",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows counting status while running"
            setShowBadge(false)
        }
        mgr.createNotificationChannel(channel)
    }

    fun ensurePendingChannel(context: Context) {
        val mgr = context.getSystemService(NotificationManager::class.java)
        if (mgr.getNotificationChannel(PENDING_CHANNEL_ID) != null) return
        val ch = NotificationChannel(
            PENDING_CHANNEL_ID, "Pending payment",
            NotificationManager.IMPORTANCE_HIGH
        ).apply { description = "Ask driver to accept a large group payment" }
        mgr.createNotificationChannel(ch)
    }

    fun pendingNotificationId(reference: String): Int =
        10_000 + (reference.hashCode() and 0x7FFF)

    fun buildPending(
        context: Context,
        reference: String,
        amount: Int,
        sender: String,
        passengerCount: Int,
    ): Notification {
        val id = pendingNotificationId(reference)
        val accept = PendingIntent.getService(
            context, reference.hashCode(),
            Intent(context, CountingService::class.java)
                .setAction(ACTION_ACCEPT_PENDING)
                .putExtra(EXTRA_REFERENCE, reference),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val reject = PendingIntent.getService(
            context, reference.hashCode() + 1,
            Intent(context, CountingService::class.java)
                .setAction(ACTION_REJECT_PENDING)
                .putExtra(EXTRA_REFERENCE, reference),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(context, PENDING_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("Pending: $amount Birr")
            .setContentText("$sender — $passengerCount passengers. Accept?")
            .setAutoCancel(true)
            .addAction(Notification.Action.Builder(null, "Accept", accept).build())
            .addAction(Notification.Action.Builder(null, "Reject", reject).build())
            .build()
    }

    fun cancelPending(context: Context, reference: String) {
        context.getSystemService(NotificationManager::class.java)
            .cancel(pendingNotificationId(reference))
    }

    fun build(context: Context, state: CountingState): Notification {
        val openApp = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        val toggleAction = if (state.countingOn) ACTION_STOP else ACTION_START
        val toggleLabel  = if (state.countingOn) "Stop" else "Start"
        val togglePI = PendingIntent.getService(
            context, 1,
            Intent(context, CountingService::class.java).setAction(toggleAction),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val voiceLabel = if (state.voiceEnabled) "Voice ON" else "Voice OFF"
        val voicePI = PendingIntent.getService(
            context, 2,
            Intent(context, CountingService::class.java).setAction(ACTION_TOGGLE_VOICE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val title = if (state.countingOn) "Counting: on" else "Counting: off"
        val last = if (state.lastTelebirrAt == 0L) "none yet" else SimpleDateFormat("HH:mm", Locale.US).format(Date(state.lastTelebirrAt))
        val contentLine = "${state.greenCount} paid · ${state.totalBirr} birr · ${state.checkCount} to check"
        val expandedLine = "Last telebirr: $last"
        val body  = "Green: ${state.greenCount}  •  Total: ${state.totalBirr} Birr\nLast telebirr: $last"

        return Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(contentLine)
            .setStyle(Notification.BigTextStyle().bigText("$contentLine\n$expandedLine"))
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(null, toggleLabel, togglePI).build())
            .addAction(Notification.Action.Builder(null, voiceLabel, voicePI).build())
            .build()
    }
}