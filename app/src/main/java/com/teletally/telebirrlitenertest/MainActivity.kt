package com.teletally.telebirrlitenertest

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.teletally.telebirrlitenertest.ui.theme.LocalPalette
import com.teletally.telebirrlitenertest.ui.theme.TeleTallyTheme
import com.teletally.telebirrlitenertest.ui.theme.TeleTallyType
import com.teletally.telebirrlitenertest.ui.theme.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.time.LocalDate
import java.time.ZoneId

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}

sealed interface Screen {
    data object Main : Screen
    data object Settings : Screen
    data class SessionDetail(val session: Session) : Screen
}

@Composable
private fun App() {
    val context = LocalContext.current
    val settings = remember { SettingsStore(context) }
    val themeMode by settings.themeMode.collectAsState(initial = ThemeMode.SYSTEM)
    TeleTallyTheme(themeMode) { AppContent(context, settings, themeMode) }
}

@Composable
private fun AppContent(context: Context, settings: SettingsStore, themeMode: ThemeMode) {
    val palette = LocalPalette.current
    val onboardingCompleted by settings.onboardingCompleted.collectAsState(initial = null)
    when (onboardingCompleted) {
        null -> Box(Modifier.fillMaxSize().background(palette.background))
        false -> OnboardingScreen(context, settings)
        true -> MainAppContent(context, settings, themeMode)
    }
}

@Composable
private fun MainAppContent(context: Context, settings: SettingsStore, themeMode: ThemeMode) {
    var screen by remember { mutableStateOf<Screen>(Screen.Main) }
    var pendingStart by remember { mutableStateOf(false) }

    val db = remember { AppDatabase.get(context) }
    val paymentRepo = remember { PaymentRepository(db.paymentDao()) }
    val sessionRepo = remember { SessionRepository(db) }

    val entries by paymentRepo.observeActive().collectAsState(initial = emptyList())
    val fare by settings.fareAmount.collectAsState(initial = 0)
    val voice by settings.voiceEnabled.collectAsState(initial = false)
    val counting by settings.countingEnabled.collectAsState(initial = false)
    val lastTelebirrAt by settings.lastTelebirrAt.collectAsState(initial = 0L)
    val customSender by settings.telebirrSenderName.collectAsState(initial = "")

    var optimisticCounting by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(counting) { if (optimisticCounting == counting) optimisticCounting = null }
    val displayCounting = optimisticCounting ?: counting

    val notificationGranted by rememberNotificationAccess(context)
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                scope.launch {
                    val zone = ZoneId.of("Africa/Addis_Ababa")
                    val cutoff = LocalDate.now(zone)
                        .atStartOfDay(zone)
                        .toInstant()
                        .toEpochMilli()

                    sessionRepo.clearPreviousDays(cutoff)
                }
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    when (val s = screen) {
        Screen.Main -> MainScreen(
            fare = fare,
            counting = displayCounting,
            voice = voice,
            lastTelebirrAt = lastTelebirrAt,
            entries = entries,
            notificationGranted = notificationGranted,
            pendingStart = pendingStart,
            onStart = {
                if (!isNotificationAccessGranted(context)) {
                    context.startActivity(
                        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    )
                } else if (fare == 0) {
                    pendingStart = true
                } else {
                    optimisticCounting = true
                    context.startForegroundService(
                        Intent(context, CountingService::class.java).setAction(NotificationHelper.ACTION_START)
                    )
                }
            },
            onStop = {
                optimisticCounting = false
                context.startService(
                    Intent(context, CountingService::class.java).setAction(NotificationHelper.ACTION_STOP)
                )
            },
            onToggleVoice = { scope.launch { settings.setVoice(!voice) } },
            onReset = {
                scope.launch {
                    val fresh = paymentRepo.observeActive().first()
                    val pendings = fresh.filter { it.pending }
                    sessionRepo.resetActive()
                    pendings.forEach { NotificationHelper.cancelPending(context, it.reference) }
                }
            },
            onAccept = { ref -> scope.launch {
                paymentRepo.acceptPending(ref)
                NotificationHelper.cancelPending(context, ref)
            } },
            onReject = { ref -> scope.launch {
                paymentRepo.rejectPending(ref)
                NotificationHelper.cancelPending(context, ref)
            } },
            onReclassify = { ref, isFare -> scope.launch { paymentRepo.reclassify(ref, isFare) } },
            onOpenSettings = { screen = Screen.Settings },
            onOpenAccessSettings = {
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            },
            onFareSaved = { newFare ->
                scope.launch {
                    settings.setFare(newFare)
                    if (pendingStart) {
                        pendingStart = false
                        optimisticCounting = true
                        context.startForegroundService(
                            Intent(context, CountingService::class.java).setAction(NotificationHelper.ACTION_START)
                        )
                    }
                }
            },
            onCancelPendingStart = { pendingStart = false },
        )
        Screen.Settings -> SettingsScreen(
            context = context,
            fare = fare,
            voice = voice,
            themeMode = themeMode,
            customSender = customSender,
            settings = settings,
            sessionRepo = sessionRepo,
            onBack = { screen = Screen.Main },
            onOpenSession = { session -> screen = Screen.SessionDetail(session) },
        )
        is Screen.SessionDetail -> SessionDetailScreen(
            session = s.session,
            sessionRepo = sessionRepo,
            onBack = { screen = Screen.Settings },
        )
    }
}

// ---------------------------------------------------------------------------
// Main screen
// ---------------------------------------------------------------------------

@Composable
private fun MainScreen(
    fare: Int,
    counting: Boolean,
    voice: Boolean,
    lastTelebirrAt: Long,
    entries: List<PaymentEntity>,
    notificationGranted: Boolean,
    pendingStart: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onToggleVoice: () -> Unit,
    onReset: () -> Unit,
    onAccept: (String) -> Unit,
    onReject: (String) -> Unit,
    onReclassify: (String, Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAccessSettings: () -> Unit,
    onFareSaved: (Int) -> Unit,
    onCancelPendingStart: () -> Unit,
) {
    val palette = LocalPalette.current
    val pendingList = remember(entries) { entries.filter { it.pending } }
    val resolvedList = remember(entries) { entries.filter { !it.pending } }
    val greenList = remember(resolvedList) { resolvedList.filter { it.isFare } }
    val redList = remember(resolvedList) { resolvedList.filter { !it.isFare } }

    val greenCount = greenList.size
    val totalBirr = greenList.sumOf { it.amount }
    val passengers = greenList.sumOf { it.passengerCount }
    val checkCount = redList.size + pendingList.size

    val now = System.currentTimeMillis()
    val isStale = counting && (lastTelebirrAt == 0L || (now - lastTelebirrAt) > 30 * 60 * 1000L)

    var showResetDialog by remember { mutableStateOf(false) }
    var showFareDialog by remember { mutableStateOf(false) }
    LaunchedEffect(pendingStart) { if (pendingStart) showFareDialog = true }

    Column(Modifier.fillMaxSize().background(palette.background)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp)) {
            FareHeader(fare, onFareTap = { showFareDialog = true }, onSettingsTap = onOpenSettings)

            Spacer(Modifier.height(12.dp))
            TotalsRow(greenCount, totalBirr, passengers, checkCount)

            Spacer(Modifier.height(12.dp))
            LastMessageLine(lastTelebirrAt, counting)

            if (!notificationGranted || isStale) {
                Spacer(Modifier.height(12.dp))
                StatusBanner(!notificationGranted, onOpenAccessSettings)
            }

            Spacer(Modifier.height(16.dp))
            BigActionRow(
                counting = counting,
                fare = fare,
                voice = voice,
                canReset = entries.isNotEmpty(),
                onStart = onStart,
                onStop = onStop,
                onVoice = onToggleVoice,
                onReset = { showResetDialog = true },
            )
        }

        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.divider))

        PaymentList(
            entries = entries,
            pendingList = pendingList,
            resolvedList = resolvedList,
            counting = counting,
            fare = fare,
            onAccept = onAccept,
            onReject = onReject,
            onReclassify = onReclassify,
            modifier = Modifier.weight(1f),
        )
    }

    if (showResetDialog) {
        ResetConfirmDialog(
            onConfirm = { showResetDialog = false; onReset() },
            onDismiss = { showResetDialog = false },
            onSeePastCounts = { showResetDialog = false; onOpenSettings() },
        )
    }
    if (showFareDialog) {
        FareDialog(
            current = fare,
            title = if (pendingStart) "Set fare to start counting" else "Set the fare",
            onSave = { showFareDialog = false; onFareSaved(it) },
            onDismiss = { showFareDialog = false; onCancelPendingStart() },
        )
    }
}

@Composable
private fun FareHeader(fare: Int, onFareTap: () -> Unit, onSettingsTap: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(56.dp))
        Column(
            Modifier
                .weight(1f)
                .clickable(onClick = onFareTap)
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("FARE", style = TeleTallyType.Label.copy(letterSpacing = 1.sp), color = palette.onSurfaceMuted)
            if (fare == 0) {
                Text("Set fare", style = TeleTallyType.FarePrompt, color = palette.buttonStart)
            } else {
                val fareText = formatBirr(fare)
                val fontSize = if (fareText.length > 10) 32.sp else 44.sp
                Text(
                    fareText,
                    style = TeleTallyType.FareDisplay.copy(
                        fontSize = fontSize,
                        lineHeight = (fontSize.value * 1.18f).sp,
                    ),
                    color = palette.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "Tap to change",
                    style = TeleTallyType.Label,
                    color = palette.onSurfaceMuted.copy(alpha = 0.75f),
                )
            }
        }
        Box(
            Modifier.size(56.dp).clickable(onClick = onSettingsTap)
                .semantics { contentDescription = "Settings" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_settings), contentDescription = null, tint = palette.onBackground)
        }
    }
}

@Composable
private fun TotalsRow(greenCount: Int, totalBirr: Int, passengers: Int, checkCount: Int) {
    val palette = LocalPalette.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val greenDesc = "Paid, $greenCount payments, $totalBirr birr" +
                if (passengers > 0) ", $passengers passengers" else ""
        Column(
            Modifier.weight(1f).height(120.dp)
                .background(palette.greenPrimary, RoundedCornerShape(16.dp))
                .semantics { contentDescription = greenDesc }
                .padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("PAID", style = TeleTallyType.Label.copy(letterSpacing = 1.sp), color = palette.onGreen)
            Text(
                greenCount.toString(),
                style = TeleTallyType.CountDisplay.copy(fontSize = 40.sp, lineHeight = 46.sp),
                color = palette.onGreen,
            )
            Text(
                formatBirr(totalBirr),
                style = TeleTallyType.TotalDisplay.copy(fontSize = 20.sp, lineHeight = 24.sp),
                color = palette.onGreen,
            )
            if (passengers > 0) {
                Text(
                    "$passengers passengers",
                    style = TeleTallyType.Label.copy(fontSize = 11.sp, lineHeight = 14.sp),
                    color = palette.onGreen.copy(alpha = 0.8f),
                )
            }
        }
        Column(
            Modifier.weight(1f).height(120.dp)
                .background(palette.redPrimary, RoundedCornerShape(16.dp))
                .semantics { contentDescription = "Check, $checkCount payments, not counted" }
                .padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("CHECK", style = TeleTallyType.Label.copy(letterSpacing = 1.sp), color = palette.onRed)
            Text(
                checkCount.toString(),
                style = TeleTallyType.CountDisplay.copy(fontSize = 40.sp, lineHeight = 46.sp),
                color = palette.onRed,
            )
            Text("not counted", style = TeleTallyType.Label, color = palette.onRed.copy(alpha = 0.75f))
        }
    }
}

@Composable
private fun LastMessageLine(lastTelebirrAt: Long, countingOn: Boolean) {
    val palette = LocalPalette.current
    val alpha = if (countingOn) 1f else 0.65f
    Box(Modifier.fillMaxWidth().height(28.dp), contentAlignment = Alignment.Center) {
        Text(
            if (lastTelebirrAt == 0L) "No telebirr message yet"
            else "Last telebirr message: ${formatTime(lastTelebirrAt)}",
            style = TeleTallyType.LastMessage,
            color = palette.onSurfaceMuted.copy(alpha = alpha),
        )
    }
}

@Composable
private fun StatusBanner(permissionMissing: Boolean, onOpenSettings: () -> Unit) {
    val palette = LocalPalette.current
    val text = if (permissionMissing)
        "Turn on telebirr message access in Settings"
    else
        "No messages for 30 min. Check the app is running."
    val baseMod = Modifier
        .fillMaxWidth()
        .heightIn(min = 56.dp)
        .background(palette.warningContainer, RoundedCornerShape(12.dp))
        .border(2.dp, palette.warningPrimary, RoundedCornerShape(12.dp))
    val mod = if (permissionMissing) baseMod.clickable(onClick = onOpenSettings) else baseMod
    Box(mod.padding(12.dp), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = TeleTallyType.BodySmall.copy(fontWeight = FontWeight.Medium),
            color = palette.warningPrimary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun BigActionRow(
    counting: Boolean,
    fare: Int,
    voice: Boolean,
    canReset: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onVoice: () -> Unit,
    onReset: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(160.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SmallCircleButton(
            iconRes = R.drawable.ic_reset,
            enabled = canReset,
            active = false,
            contentDescription = "Reset",
            onClick = onReset,
        )
        BigCircleButton(counting, fare, onStart, onStop)
        SmallCircleButton(
            iconRes = if (voice) R.drawable.ic_volume_on else R.drawable.ic_volume_off,
            enabled = true,
            active = voice,
            contentDescription = if (voice) "Voice: on" else "Voice: off",
            onClick = onVoice,
        )
    }
}

@Composable
private fun SmallCircleButton(
    iconRes: Int,
    enabled: Boolean,
    active: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    val alpha = if (enabled) 1f else 0.4f
    val bg = if (active) palette.greenContainer else palette.buttonSecondary
    val fg = if (active) palette.onGreenContainer else palette.onButtonSecondary
    Box(
        Modifier
            .size(72.dp)
            .background(bg.copy(alpha = alpha), CircleShape)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = fg.copy(alpha = alpha),
            modifier = Modifier.size(28.dp),
        )
    }
}

@Composable
private fun BigCircleButton(counting: Boolean, fare: Int, onStart: () -> Unit, onStop: () -> Unit) {
    val palette = LocalPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val base = if (counting) palette.bigStop else palette.bigStart
    val bg = if (pressed) lerp(base, Color.Black, 0.15f) else base
    val label = when {
        counting -> "Stop counting"
        fare == 0 -> "Set fare to start"
        else -> "Start counting"
    }
    val labelSize = if (fare == 0 && !counting) 16.sp else 20.sp

    Box(
        Modifier
            .size(160.dp)
            .shadow(
                elevation = 16.dp,
                shape = CircleShape,
                ambientColor = bg.copy(alpha = 0.5f),
                spotColor = bg.copy(alpha = 0.7f),
            )
            .background(bg, CircleShape)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = if (counting) onStop else onStart,
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = TeleTallyType.ButtonLarge.copy(
                fontSize = labelSize,
                lineHeight = (labelSize.value * 1.2f).sp,
            ),
            color = Color.White,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PaymentList(
    entries: List<PaymentEntity>,
    pendingList: List<PaymentEntity>,
    resolvedList: List<PaymentEntity>,
    counting: Boolean,
    fare: Int,
    onAccept: (String) -> Unit,
    onReject: (String) -> Unit,
    onReclassify: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    LazyColumn(modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        item(key = "header") {
            Box(Modifier.fillMaxWidth().height(36.dp), contentAlignment = Alignment.CenterStart) {
                Text(
                    "PAYMENTS",
                    style = TeleTallyType.Label.copy(letterSpacing = 1.sp),
                    color = palette.onSurfaceMuted,
                )
            }
        }
        if (entries.isEmpty()) {
            item(key = "empty") {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        when {
                            fare == 0 -> "Set fare, then tap Start counting"
                            counting -> "Waiting for telebirr payments"
                            else -> "Press Start counting to begin"
                        },
                        style = TeleTallyType.BodySmall,
                        color = palette.onSurfaceMuted,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            items(pendingList, key = { "p-${it.reference}" }) { e ->
                PaymentRow(e, onAccept, onReject, onReclassify, pending = true, modifier = Modifier.animateItem())
                Spacer(Modifier.height(8.dp))
            }
            items(resolvedList, key = { it.reference }) { e ->
                PaymentRow(e, onAccept, onReject, onReclassify, pending = false, modifier = Modifier.animateItem())
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun PaymentRow(
    entry: PaymentEntity,
    onAccept: (String) -> Unit,
    onReject: (String) -> Unit,
    onReclassify: (String, Boolean) -> Unit,
    pending: Boolean,
    modifier: Modifier = Modifier,
    readOnly: Boolean = false,
) {
    val palette = LocalPalette.current
    val isGreen = entry.isFare && !pending
    val bg = if (isGreen) palette.greenContainer else palette.redContainer
    val fg = if (isGreen) palette.onGreenContainer else palette.onRedContainer
    val accent = !isGreen
    val statusWord = when {
        pending -> "PENDING"
        entry.isFare -> "PAID"
        else -> "CHECK"
    }
    val canLongPress = !pending && !readOnly
    val rowDesc = "${entry.amount} birr from ${entry.senderName.ifBlank { "unknown sender" }}, ${statusWord.lowercase()}"

    val rowClickMod = if (canLongPress) {
        Modifier.combinedClickable(
            onClick = {},
            onLongClickLabel = "Reclassify",
            onLongClick = { onReclassify(entry.reference, !entry.isFare) },
        )
    } else Modifier

    // Bug 1: use semantics merge only for non-pending rows so Accept/Reject stay TalkBack-accessible
    val rowSemantics = if (!pending && !readOnly) {
        Modifier.semantics(mergeDescendants = true) { contentDescription = rowDesc }
    } else Modifier

    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(bg)) {
        if (accent) {
            Box(Modifier.matchParentSize().drawBehind {
                drawRect(palette.redPrimary, Offset.Zero, Size(4.dp.toPx(), size.height))
            })
        }
        Column(Modifier.fillMaxWidth().then(rowClickMod).then(rowSemantics)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.width(104.dp)) {
                    Text(
                        formatBirr(entry.amount),
                        style = TeleTallyType.Body.copy(fontWeight = FontWeight.Bold),
                        color = fg,
                    )
                    if (entry.passengerCount > 1) {
                        Text(
                            "${entry.passengerCount} passengers",
                            style = TeleTallyType.Label.copy(fontSize = 12.sp),
                            color = fg.copy(alpha = 0.7f),
                        )
                    }
                }
                Column(Modifier.weight(1f)) {
                    val blank = entry.senderName.isBlank()
                    Text(
                        if (blank) "Unknown sender" else entry.senderName,
                        style = TeleTallyType.Body,
                        color = fg.copy(alpha = if (blank) 0.6f else 1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(formatTime(entry.receivedAt), style = TeleTallyType.Label, color = fg.copy(alpha = 0.65f))
                    if (pending) {
                        Text(
                            "Group payment — ${entry.passengerCount} passengers",
                            style = TeleTallyType.Label.copy(fontSize = 12.sp),
                            color = fg.copy(alpha = 0.7f),
                        )
                    }
                }
                Text(
                    statusWord,
                    style = TeleTallyType.RowStatus.copy(letterSpacing = 1.sp),
                    color = fg,
                    modifier = Modifier.width(84.dp),
                    textAlign = TextAlign.End,
                )
            }
            if (pending && !readOnly) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier.weight(1f).height(48.dp)
                            .background(palette.greenPrimary, RoundedCornerShape(12.dp))
                            .clickable { onAccept(entry.reference) },
                        contentAlignment = Alignment.Center,
                    ) { Text("Accept", style = TeleTallyType.ButtonMedium, color = palette.onGreen) }
                    Box(
                        Modifier.weight(1f).height(48.dp)
                            .background(palette.buttonStop, RoundedCornerShape(12.dp))
                            .clickable { onReject(entry.reference) },
                        contentAlignment = Alignment.Center,
                    ) { Text("Reject", style = TeleTallyType.ButtonMedium, color = palette.onGreen) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Settings
// ---------------------------------------------------------------------------

@Composable
private fun SettingsScreen(
    context: Context,
    fare: Int,
    voice: Boolean,
    themeMode: ThemeMode,
    customSender: String,
    settings: SettingsStore,
    sessionRepo: SessionRepository,
    onBack: () -> Unit,
    onOpenSession: (Session) -> Unit,
) {
    val palette = LocalPalette.current
    val scope = rememberCoroutineScope()
    val notificationGranted by rememberNotificationAccess(context)
    val batteryOk by rememberBatteryExemption(context)
    val sessions by sessionRepo.observeSessions().collectAsState(initial = emptyList())
    var showFareDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showSenderDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Long?>(null) }

    Column(Modifier.fillMaxSize().background(palette.background)) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(56.dp).clickable(onClick = onBack)
                    .semantics { contentDescription = "Back" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = null, tint = palette.onBackground)
            }
            Text("Settings", style = TeleTallyType.Title, color = palette.onBackground)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.divider))

        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(top = 16.dp)) {
            item { SettingRow("Fare", if (fare == 0) "Not set" else formatBirr(fare)) { showFareDialog = true } }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                SettingRowWithControl(
                    label = "Read payments aloud",
                    control = {
                        Switch(
                            checked = voice,
                            onCheckedChange = { scope.launch { settings.setVoice(it) } },
                            colors = SwitchDefaults.colors(checkedTrackColor = palette.buttonStart),
                        )
                    },
                    onClick = { scope.launch { settings.setVoice(!voice) } },
                )
            }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                SettingRow(
                    "Theme",
                    when (themeMode) {
                        ThemeMode.SYSTEM -> "Follow system"
                        ThemeMode.LIGHT -> "Light"
                        ThemeMode.DARK -> "Dark"
                    },
                ) { showThemeDialog = true }
            }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                SettingRow(
                    "Telebirr sender name",
                    customSender.ifBlank { "Telebirr or 127" },
                ) { showSenderDialog = true }
            }
            item { Spacer(Modifier.height(24.dp)) }
            item {
                SettingRow(
                    "Keep app running",
                    if (batteryOk) "Allowed" else "Not allowed",
                    valueColor = if (batteryOk) palette.greenPrimary else palette.warningPrimary,
                    subline = if (!batteryOk) "Tap to allow" else null,
                ) { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                SettingRow(
                    "Read telebirr messages",
                    if (notificationGranted) "On" else "Off",
                    valueColor = if (notificationGranted) palette.greenPrimary else palette.warningPrimary,
                    subline = if (!notificationGranted) "Tap to turn on" else null,
                ) { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            }
            item { Spacer(Modifier.height(24.dp)) }
            item { Text("PAST COUNTS", style = TeleTallyType.Label.copy(letterSpacing = 1.sp), color = palette.onSurfaceMuted) }
            item { Spacer(Modifier.height(8.dp)) }
            if (sessions.isEmpty()) {
                item {
                    Text("No past counts yet", style = TeleTallyType.BodySmall, color = palette.onSurfaceMuted, modifier = Modifier.padding(vertical = 12.dp))
                }
            } else {
                items(sessions, key = { it.id }) { s ->
                    PastCountRow(
                        session = s,
                        sessionRepo = sessionRepo,
                        onOpen = { onOpenSession(s) },
                        onDelete = { pendingDelete = s.id },
                    )
                }
            }
        }
    }

    if (showFareDialog) {
        FareDialog(
            current = fare,
            title = "Set the fare",
            onSave = { scope.launch { settings.setFare(it) }; showFareDialog = false },
            onDismiss = { showFareDialog = false },
        )
    }
    if (showThemeDialog) {
        ThemeDialog(
            current = themeMode,
            onSelect = { scope.launch { settings.setThemeMode(it) }; showThemeDialog = false },
            onDismiss = { showThemeDialog = false },
        )
    }
    if (showSenderDialog) {
        SenderNameDialog(
            current = customSender,
            onSave = { scope.launch { settings.setTelebirrSenderName(it) }; showSenderDialog = false },
            onDismiss = { showSenderDialog = false },
        )
    }
    pendingDelete?.let { id ->
        DeleteConfirmDialog(
            onConfirm = { scope.launch { sessionRepo.deleteSession(id) }; pendingDelete = null },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun SettingRow(
    label: String,
    value: String,
    valueColor: Color = LocalPalette.current.onSurfaceMuted,
    subline: String? = null,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .background(palette.surface, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = TeleTallyType.Body, color = palette.onBackground)
            if (subline != null) Text(subline, style = TeleTallyType.Label, color = palette.onSurfaceMuted)
        }
        Text(value, style = TeleTallyType.Body, color = valueColor)
    }
}

@Composable
private fun SettingRowWithControl(label: String, control: @Composable () -> Unit, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .background(palette.surface, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = TeleTallyType.Body, color = palette.onBackground, modifier = Modifier.weight(1f))
        control()
    }
}

@Composable
private fun PastCountRow(
    session: Session,
    sessionRepo: SessionRepository,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = LocalPalette.current
    var stats by remember(session.id) { mutableStateOf<SessionStats?>(null) }
    LaunchedEffect(session.id) { stats = sessionRepo.statsFor(session.id) }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .background(palette.surface, RoundedCornerShape(12.dp))
            .clickable(onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(formatDate(session.endedAt), style = TeleTallyType.Body, color = palette.onBackground)
            val s = stats
            Text(
                if (s == null) "…" else "${s.greenCount} payments · ${s.totalBirr} birr · ${s.checkCount} to check",
                style = TeleTallyType.Label,
                color = palette.onSurfaceMuted,
            )
        }
        Box(
            Modifier.size(56.dp).clickable(onClick = onDelete),
            contentAlignment = Alignment.Center,
        ) { Text("Delete", style = TeleTallyType.ButtonMedium, color = palette.warningPrimary) }
    }
}

// ---------------------------------------------------------------------------
// Session detail
// ---------------------------------------------------------------------------

@Composable
private fun SessionDetailScreen(session: Session, sessionRepo: SessionRepository, onBack: () -> Unit) {
    val palette = LocalPalette.current
    val payments by sessionRepo.observePayments(session.id).collectAsState(initial = emptyList())
    var stats by remember(session.id) { mutableStateOf<SessionStats?>(null) }
    LaunchedEffect(session.id) { stats = sessionRepo.statsFor(session.id) }

    Column(Modifier.fillMaxSize().background(palette.background)) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(56.dp).clickable(onClick = onBack)
                    .semantics { contentDescription = "Back" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = null, tint = palette.onBackground)
            }
            Text(formatDateTime(session.endedAt), style = TeleTallyType.Title, color = palette.onBackground)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.divider))
        stats?.let { s ->
            Text(
                "${s.greenCount} payments · ${s.totalBirr} birr · ${s.checkCount} to check",
                style = TeleTallyType.BodySmall,
                color = palette.onSurfaceMuted,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            if (payments.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text("No payments in this count", style = TeleTallyType.BodySmall, color = palette.onSurfaceMuted)
                    }
                }
            } else {
                items(payments, key = { it.reference }) { e ->
                    PaymentRow(e, {}, {}, { _, _ -> }, pending = false, readOnly = true)
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Dialogs
// ---------------------------------------------------------------------------

@Composable
private fun ResetConfirmDialog(onConfirm: () -> Unit, onDismiss: () -> Unit, onSeePastCounts: () -> Unit) {
    val palette = LocalPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save and start a new count?", style = TeleTallyType.Title, color = palette.onBackground) },
        text = {
            Column {
                Text(
                    "Your current payments will be safely archived in Past counts before clearing this screen.",
                    style = TeleTallyType.Body,
                    color = palette.onSurfaceMuted,
                )
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onSeePastCounts) {
                    Text("See past counts", style = TeleTallyType.ButtonMedium, color = palette.buttonStart)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Save & reset", style = TeleTallyType.ButtonMedium, color = palette.warningPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", style = TeleTallyType.ButtonMedium, color = palette.onBackground)
            }
        },
        containerColor = palette.background,
        shape = RoundedCornerShape(24.dp),
    )
}

@Composable
private fun FareDialog(current: Int, title: String, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    val palette = LocalPalette.current
    var input by remember { mutableStateOf(if (current == 0) "" else current.toString()) }
    val parsed = input.toIntOrNull() ?: 0
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(title, style = TeleTallyType.Title, color = palette.onBackground) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { v -> if (v.all { it.isDigit() } && v.length <= 5) input = v },
                label = { Text("Birr") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(parsed) }, enabled = parsed > 0) {
                Text("Save", style = TeleTallyType.ButtonMedium, color = if (parsed > 0) palette.buttonStart else palette.buttonStart.copy(alpha = 0.4f))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", style = TeleTallyType.ButtonMedium, color = palette.onBackground)
            }
        },
        containerColor = palette.background,
        shape = RoundedCornerShape(24.dp),
    )
}

@Composable
private fun DeleteConfirmDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val palette = LocalPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete this saved count?", style = TeleTallyType.Title, color = palette.onBackground) },
        text = { Text("This cannot be undone.", style = TeleTallyType.Body, color = palette.onSurfaceMuted) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Delete", style = TeleTallyType.ButtonMedium, color = palette.warningPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", style = TeleTallyType.ButtonMedium, color = palette.onBackground)
            }
        },
        containerColor = palette.background,
        shape = RoundedCornerShape(24.dp),
    )
}

@Composable
private fun ThemeDialog(current: ThemeMode, onSelect: (ThemeMode) -> Unit, onDismiss: () -> Unit) {
    val palette = LocalPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Theme", style = TeleTallyType.Title, color = palette.onBackground) },
        text = {
            Column {
                ThemeMode.entries.forEach { mode ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onSelect(mode) }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = current == mode, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when (mode) {
                                ThemeMode.SYSTEM -> "Follow system"
                                ThemeMode.LIGHT -> "Light"
                                ThemeMode.DARK -> "Dark"
                            },
                            style = TeleTallyType.Body,
                            color = palette.onBackground,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = palette.onBackground) }
        },
        containerColor = palette.background,
        shape = RoundedCornerShape(24.dp),
    )
}

@Composable
internal fun SenderNameDialog(current: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    val palette = LocalPalette.current
    var input by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Telebirr sender name", style = TeleTallyType.Title, color = palette.onBackground) },
        text = {
            Column {
                Text(
                    "The contact name you saved 127 as in your phone Contacts. Leave empty to match 'Telebirr' or '127'.",
                    style = TeleTallyType.BodySmall,
                    color = palette.onSurfaceMuted,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(input) }) {
                Text("Save", style = TeleTallyType.ButtonMedium, color = palette.buttonStart)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", style = TeleTallyType.ButtonMedium, color = palette.onBackground)
            }
        },
        containerColor = palette.background,
        shape = RoundedCornerShape(24.dp),
    )
}

// ---------------------------------------------------------------------------
// Helpers
// ---------------------------------------------------------------------------

private fun formatBirr(value: Int): String = "%,d birr".format(Locale.US, value)

private fun formatTime(millis: Long): String =
    if (millis == 0L) "never" else SimpleDateFormat("HH:mm", Locale.US).format(Date(millis))

private fun formatDate(millis: Long): String =
    SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(millis))

private fun formatDateTime(millis: Long): String =
    SimpleDateFormat("dd MMM yyyy HH:mm", Locale.US).format(Date(millis))

internal fun isNotificationAccessGranted(context: Context): Boolean {
    val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
    val component = ComponentName(context, TelebirrListenerService::class.java).flattenToString()
    return enabled.split(":").any { it.equals(component, ignoreCase = true) }
}

internal fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    val pm = context.getSystemService(PowerManager::class.java) ?: return false
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}

@Composable
internal fun rememberNotificationAccess(context: Context): State<Boolean> {
    val lo = LocalLifecycleOwner.current
    val state = remember { mutableStateOf(isNotificationAccessGranted(context)) }
    DisposableEffect(lo) {
        val obs = LifecycleEventObserver { _, ev ->
            if (ev == Lifecycle.Event.ON_RESUME) state.value = isNotificationAccessGranted(context)
        }
        lo.lifecycle.addObserver(obs)
        onDispose { lo.lifecycle.removeObserver(obs) }
    }
    return state
}

@Composable
internal fun rememberBatteryExemption(context: Context): State<Boolean> {
    val lo = LocalLifecycleOwner.current
    val state = remember { mutableStateOf(isIgnoringBatteryOptimizations(context)) }
    DisposableEffect(lo) {
        val obs = LifecycleEventObserver { _, ev ->
            if (ev == Lifecycle.Event.ON_RESUME) state.value = isIgnoringBatteryOptimizations(context)
        }
        lo.lifecycle.addObserver(obs)
        onDispose { lo.lifecycle.removeObserver(obs) }
    }
    return state
}