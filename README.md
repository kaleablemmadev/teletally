# TeleTally

**A lightweight Android payment tally assistant for Ethiopian minibus drivers.**

TeleTally helps drivers keep track of Telebirr payments during a shift. It detects supported Telebirr payment notifications, compares each payment with the configured fare, keeps a running tally, and can announce incoming payments aloud.

> **Current implementation:** TeleTally uses Android's `NotificationListenerService` to read notifications posted by the **Samsung Messages** app. It does not read the SMS inbox directly and does not connect to the Telebirr API.

## Why TeleTally?

Minibus drivers may receive several digital payments while also handling passengers and cash. Checking each payment notification and calculating the total manually can be distracting.

TeleTally is designed to reduce that effort by:
- Recognizing supported Telebirr payment notifications.
- Comparing received amounts with the fare set by the driver.
- Counting straightforward payments automatically.
- Flagging unusual or group-sized payments for review.
- Announcing payment details through text-to-speech.
- Keeping a record of the current count and previous sessions.

## Features

### Automatic payment detection

- Listens for notifications posted by Samsung Messages.
- Filters notifications using the sender name or the default Telebirr sender identifiers.
- Supports an optional custom sender/contact name.
- Extracts the payment amount, sender name, and transaction reference from supported notification text.
- Ignores duplicate transaction references.

### Fare-based tally

Set the fare before starting a count. TeleTally classifies each recognized payment against that fare:

| Payment amount | Current behavior |
|---|---|
| A whole-number multiple of the fare for 1–5 passengers | Counted automatically |
| A whole-number multiple for 6–20 passengers | Marked pending for driver confirmation |
| Not a whole-number multiple, or more than 20 fares | Marked for checking |

The driver can accept or reject pending group payments and reclassify entries when necessary. Only accepted fare payments contribute to the paid total.

### Voice announcements

When voice is enabled, TeleTally can announce:
- Counted payments.
- Payments that need checking.
- Pending group payments.

Speech uses Android Text-to-Speech. The app currently configures English speech and provides a voice-speed setting.

### Shift counting and history

- Start and stop a counting session.
- View the current payment count, passenger count, total birr, and entries to check.
- See the latest detected Telebirr notification time.
- Save the current count to **Past Counts** before starting a new one.
- Open previous sessions to review their payments.
- Delete a saved session after confirmation.

### Background operation

A foreground service keeps the counting status visible through an ongoing Android notification. The notification provides quick actions to start or stop counting and toggle voice announcements.

### Preferences

- Fare amount.
- Voice announcements and speech speed.
- Light, dark, or system theme.
- Custom Telebirr sender/contact name.
- Notification access and battery-optimization settings.

## How it works

1. A Telebirr payment SMS arrives and Samsung Messages posts a notification.
2. TeleTally receives the notification through Android's notification-listener service.
3. The app filters for the Samsung Messages package and a recognized Telebirr sender.
4. The payment parser extracts the amount, sender name, and transaction reference.
5. The payment is compared with the configured fare and classified.
6. The result is stored locally, reflected in the tally, and optionally announced.

**Important:** A notification is a signal from the messaging app, not independent confirmation from Telebirr. TeleTally does not verify transactions with Telebirr's servers. Drivers should review questionable entries and confirm payment through their normal process when needed.

## Screenshots
### Home Screen
![Home Screen (Light Mode)](assets/screenshots/light-mode-home-page.jpg)

![Home Screen (Dark Mode)](assets/screenshots/dark-mode-home-page.jpg)

![Home Screen (Light Mode - Counting)](assets/screenshots/light-mode-home-page-counting.jpg)

### Settings Screen
![Settings Screen (Light Mode)](assets/screenshots/light-mode-settings-page.jpg)

![Settings Screen (Dark Mode)](assets/screenshots/dark-mode-settings-page.jpg)

### Notification Bar (Notification)
![Notification Bar (Notification)](assets/screenshots/notification-bar-view.jpg)

## Technology stack

| Area | Technology |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose, Material 3 |
| Android platform | Android SDK |
| Notification detection | Android `NotificationListenerService` |
| Background counting | Android foreground service |
| Local database | Room |
| Preferences | Jetpack DataStore |
| Asynchronous work | Kotlin Coroutines and Flow |
| Voice | Android Text-to-Speech |
| Build system | Gradle Kotlin DSL, Android Gradle Plugin, KSP |

## Requirements

- Android 8.0 (API 26) or later.
- A device using **Samsung Messages** for the Telebirr SMS notifications.
- Telebirr payment notifications enabled in Samsung Messages.
- Notification access granted to TeleTally.
- Battery-optimization exemption enabled for more reliable background operation.
- Android 13 or later: notification permission must also be allowed.

The app's current notification filter is hard-coded to the Samsung Messages package (`com.samsung.android.messaging`). Notifications from other messaging apps are not currently supported.

## Getting started

### 1. Clone the repository

```powershell
git clone https://github.com/kaleablemmadev/teletally.git
cd teletally
git checkout v1.0
```

### 2. Open the project

Open the cloned folder in Android Studio and allow Gradle to sync. Install the Android SDK platform required by the project if Android Studio prompts you.

The project uses the Gradle wrapper and a Java 21 Gradle toolchain.

### 3. Build the debug APK

From the repository root in PowerShell:

```powershell
.\gradlew.bat :app:assembleDebug
```

The generated APK is located at:

```text
app\build\outputs\apk\debug\app-debug.apk
```

You can install it on a connected device with:

```powershell
.\gradlew.bat :app:installDebug
```

## First-time setup

1. Install and open TeleTally.
2. Allow notifications when Android asks.
3. Enable TeleTally under Android's **Notification access** settings.
4. Allow the app to run without battery optimization, if prompted by the setup screen.
5. Make sure Samsung Messages displays Telebirr payment notifications.
6. If needed, set the sender/contact name used for the Telebirr sender.
7. Set the fare and start counting.

Keep the notification access enabled while using the app. Android settings names may differ slightly between device models and versions.

## Project structure

```text
teletally/
├── app/
│   ├── src/main/
│   │   ├── java/com/teletally/telebirrlitenertest/
│   │   │   ├── MainActivity.kt
│   │   │   ├── OnboardingScreen.kt
│   │   │   ├── TelebirrListenerService.kt
│   │   │   ├── CountingService.kt
│   │   │   ├── PaymentParser.kt
│   │   │   ├── PaymentRepository.kt
│   │   │   ├── PaymentDao.kt
│   │   │   ├── PaymentEntity.kt
│   │   │   ├── SessionRepository.kt
│   │   │   ├── SessionDao.kt
│   │   │   ├── Session.kt
│   │   │   ├── AppDatabase.kt
│   │   │   ├── SettingsStore.kt
│   │   │   ├── NotificationHelper.kt
│   │   │   └── ui/theme/
│   │   └── res/
│   └── build.gradle.kts
├── gradle/
├── build.gradle.kts
├── settings.gradle.kts
└── gradlew.bat
```

## Data and privacy

TeleTally is currently designed to process and store its tally data on the device.

- Payment entries and session history are stored in a local Room database.
- App preferences are stored with DataStore.
- The notification listener filters for the configured messaging app and recognized Telebirr senders before processing a payment.
- Diagnostic log entries for matched Telebirr notifications are written to the app's private files area.
- The project currently contains no application backend or cloud synchronization.

Notification access is sensitive: Android gives the enabled listener access to posted notifications. Only enable it on a device you trust. Do not share diagnostic logs without checking them first; they may contain payment details and personal names.

## Current limitations

- **Samsung Messages only:** Other SMS/messaging applications are not currently supported.
- **Notification-dependent:** Detection requires Samsung Messages to post a notification. It is not direct SMS inbox monitoring.
- **Format-dependent parsing:** Payment extraction expects the supported Telebirr notification wording and may need updates if that wording changes.
- **No Telebirr API verification:** The app does not independently validate a transaction with Telebirr.
- **No cash tracking:** The tally covers recognized digital payments only.
- **English voice:** The current text-to-speech configuration uses English.
- **Device background behavior:** Battery management and notification behavior can vary by Android version and manufacturer.

## Development notes

- The application ID is `com.teletally.telebirrlitenertest`.
- The current app version is `1.0` (version code `1`).
- Minimum Android SDK: `26`.
- Target Android SDK: `37`.
- Release signing reads credentials from a local `keystore.properties` file when provided. Never commit signing keys or passwords to the repository. Without that file, the configured release build uses the debug signing configuration and is not suitable for publishing.

## Google Play distribution

The current implementation requests notification-listener access rather than declaring `READ_SMS` or `RECEIVE_SMS`. These are different Android access mechanisms; using a notification listener should not be treated as a way to bypass Google Play's user-data and permission policies. Review the current [Google Play policy on sensitive permissions and APIs](https://support.google.com/googleplay/android-developer/answer/16558241) and Android's [notification listener documentation](https://developer.android.com/reference/android/service/notification/NotificationListenerService) before distributing the app.

## Contributing

Contributions and issue reports are welcome. When reporting a detection problem, include:
- Android version and device model.
- The messaging app used.
- Whether Telebirr notifications are enabled.
- A redacted example of the notification format.

Remove phone numbers, names, transaction references, and other personal information before sharing logs or notification examples.

## License

No license has been specified yet.
