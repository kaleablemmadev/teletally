package com.teletally.telebirrlitenertest

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teletally.telebirrlitenertest.ui.theme.LocalPalette
import com.teletally.telebirrlitenertest.ui.theme.TeleTallyType
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(
    context: Context,
    settings: SettingsStore,
    onComplete: () -> Unit = {},
) {
    val palette = LocalPalette.current
    val notificationGranted by rememberNotificationAccess(context)
    val batteryOk by rememberBatteryExemption(context)
    val scope = rememberCoroutineScope()

    var customSender by remember { mutableStateOf("") }
    var showSenderDialog by remember { mutableStateOf(false) }

    // Auto-request POST_NOTIFICATIONS on API 33+ during setup
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permLauncher.launch("android.permission.POST_NOTIFICATIONS")
        }
    }

    val canContinue = notificationGranted && batteryOk

    Column(
        Modifier
            .fillMaxSize()
            .background(palette.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Spacer(Modifier.height(24.dp))
        Text(
            "Welcome to TeleTally",
            style = TeleTallyType.Title.copy(fontSize = 26.sp),
            color = palette.onBackground,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Let's set up two things before we start.",
            style = TeleTallyType.Body,
            color = palette.onSurfaceMuted,
        )

        Spacer(Modifier.height(24.dp))

        SetupStep(
            number = 1,
            title = "Read telebirr messages",
            description = "Telebirr Tally needs to read telebirr notifications to count them.",
            done = notificationGranted,
            buttonLabel = "Allow",
            onAction = {
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            },
        )

        Spacer(Modifier.height(12.dp))

        SetupStep(
            number = 2,
            title = "Background running",
            description = "So Android doesn't stop counting while you drive.",
            done = batteryOk,
            buttonLabel = "Allow",
            onAction = {
                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            },
        )

        Spacer(Modifier.height(16.dp))

        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .background(palette.surface, RoundedCornerShape(12.dp))
                .clickable { showSenderDialog = true }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Telebirr sender name (optional)",
                    style = TeleTallyType.Body,
                    color = palette.onBackground,
                )
                Text(
                    "Leave empty if you saved 127 as \"Telebirr\" or didn't save it.",
                    style = TeleTallyType.Label,
                    color = palette.onSurfaceMuted,
                )
            }
            Text(
                if (customSender.isBlank()) "Default" else customSender,
                style = TeleTallyType.Body,
                color = palette.onSurfaceMuted,
            )
        }

        Spacer(Modifier.height(32.dp))

        val bg = if (canContinue) palette.buttonStart else palette.buttonStart.copy(alpha = 0.4f)
        Box(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(bg, RoundedCornerShape(12.dp))
                .clickable(enabled = canContinue) {
                    scope.launch {
                        settings.setOnboardingCompleted(true)
                        onComplete()
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (canContinue) "Continue" else "Complete both steps to continue",
                style = TeleTallyType.ButtonMedium,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(Modifier.height(24.dp))
    }

    if (showSenderDialog) {
        SenderNameDialog(
            current = customSender,
            onSave = { newName ->
                customSender = newName
                scope.launch { settings.setTelebirrSenderName(newName) }
                showSenderDialog = false
            },
            onDismiss = { showSenderDialog = false },
        )
    }
}

@Composable
private fun SetupStep(
    number: Int,
    title: String,
    description: String,
    done: Boolean,
    buttonLabel: String,
    onAction: () -> Unit,
) {
    val palette = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 96.dp)
            .background(palette.surface, RoundedCornerShape(12.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .background(
                    if (done) palette.greenPrimary else palette.buttonStart,
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (done) {
                Text("✓", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            } else {
                Text(number.toString(), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = TeleTallyType.Body.copy(fontWeight = FontWeight.SemiBold),
                color = palette.onBackground,
            )
            Spacer(Modifier.height(2.dp))
            Text(description, style = TeleTallyType.Label, color = palette.onSurfaceMuted)
        }
        if (!done) {
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .height(40.dp)
                    .background(palette.buttonStart, RoundedCornerShape(8.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    buttonLabel,
                    color = Color.White,
                    style = TeleTallyType.ButtonMedium.copy(fontSize = 14.sp),
                )
            }
        }
    }
}