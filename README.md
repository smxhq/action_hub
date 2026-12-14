# Action Hub for Android

[![Android build](https://github.com/smxhq/action_hub/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/smxhq/action_hub/actions/workflows/android.yml)
[![Android tests](https://github.com/smxhq/action_hub/actions/workflows/tests.yml/badge.svg?branch=main)](https://github.com/smxhq/action_hub/actions/workflows/tests.yml)

[Build logs](https://github.com/smxhq/action_hub/actions/workflows/android.yml?query=branch%3Amain) · [Test logs](https://github.com/smxhq/action_hub/actions/workflows/tests.yml?query=branch%3Amain) · [All runs, including failures](https://github.com/smxhq/action_hub/actions) · [Reading reports](docs/CI.md)

Action Hub turns volume presses and deliberate movements into local shortcuts. It includes an ambient voice recorder and a small set of Android utilities. This is a development build for evaluation on Android 10 and later. Nothing requires root, an account or an internet connection at runtime.

**Read [the validation log](docs/Validation.md) before relying on a shortcut.** Passing recognition tests cannot establish how a particular phone routes its keys or handles sleeping sensors. The [feasibility assessment and capability matrix](docs/Feasibility.md) links to the public platform APIs. See also the [device checklist](docs/Device-checks.md) and [privacy notice](docs/Privacy.md).

<p>
  <img src="docs/screenshots/Buttons.png" width="29%" alt="Volume button settings">
  <img src="docs/screenshots/Rule.png" width="29%" alt="Shortcut rule editor">
  <img src="docs/screenshots/Disclosure.png" width="29%" alt="Accessibility service disclosure">
</p>

## Install

1. Use a spare Android device for evaluation. Follow the [build instructions](#build-test-and-release), then run `adb install -r app/build/outputs/apk/debug/app-debug.apk` from the repository root with the device connected. The package is `dev.actionhub`. Installation over a build signed with another certificate fails. Preserve important items before uninstalling.
2. Launch Action Hub. No setup is required to browse. Start with **Buttons → Up → Double up**, select **Action → Action menu**, tap **Save**, and return to Buttons. The default Normal mode also adjusts system volume.
3. Choose **Set up service**. Read the disclosure and agree only if you want global key filtering. Under Android Accessibility, select **Action Hub volume shortcuts**, enable the service and return. Settings names vary. Some sideloaded apps cannot enable special access. If Android or a device administrator blocks it, use the widget, tiles or app instead.
4. Press Up twice within the default 320 ms interval. On delivery, the app opens Utilities. Try a single Up on the Buttons page to see the receipt text. For isolated tests, assign a single shortcut at a time. Use **Test action** to check its destination independently from timing and conditions.
5. To switch off filtering, open **Settings → Permission centre → Volume shortcuts → Disconnect and withdraw consent**. Android's service switch also disconnects the service. Turning off only the Android switch preserves in-app consent.

## How presses work

|Input|Behaviour|
|---|---|
|Single, double, triple Up or Down|The recognizer waits only for enabled longer matches. The interval runs from release to next down. A match commits immediately when no longer candidate exists.|
|Hold Up or Down|Default 620 ms. A held key commits once. Holding an unmatched key in Custom mode gives manual steps on system repeats after the hold threshold.|
|Both together|The second key must arrive while the first is held, within 140 ms. An eligible chord has priority. Android's own accessibility shortcuts can take precedence.|
|Up then Down, Down then Up|Release the first key before pressing the second. A longer match wins.|
|Conditions|Screen, lock, charging, minimum battery, active profile, optional excluded packages and elapsed-time cooldown are checked at dispatch. Excluded-app rules require opting into package detection. They fail closed with no known package. The most recent window package can be stale.|

Normal mode returns keys to Android. A successful shortcut can change volume too. Custom mode consumes relevant event pairs. An unsuccessful combination calls AudioManager.adjustVolume with FLAG_SHOW_UI for each missed step. A consumed event cannot be injected back into the original app. Volume stream selection, delay, repeats, Bluetooth, remote sessions, suspended screens and the volume panel can differ. Non-normal audio modes, including calls, bypass new remaps. Android may never deliver some events. Do not use this as an emergency control. If two filters compete, the receipt text is the diagnostic. There is no reliable public ownership query.

## Motion

Choose a card in **Motion**, select an action, enable the rule, save it, and start listening. The session stops from the app or its notification. Try **Test without actions**, which shows the last recognized motion and suppresses actions. Adjust sensitivity and retry. The processor samples requested motion sensors at about 40 Hz, applies pulse separation and a 1.6 second refractory period, and optionally blocks recognition near the proximity sensor. It does not hold a permanent wake lock. Face-down placement can cover proximity.

The defaults for chop, twist, face down, shake and pickup are flashlight, rear camera, priority interruptions, play/pause and the action menu. All are off initially. Twist requires a gyroscope. Other gestures require an accelerometer. Motion tuning is experimental. Back tap and universal three-finger capture are omitted. Use a key combination for the system screenshot.

## Audio and captures

* **Record** starts an ambient note after any needed permission prompts. Background shortcuts may open a confirmation activity or post a tap-to-continue request. The voice tile opens the recorder workflow or stops an active note. The launcher shortcut opens the recorder. Start only when recording is permitted.
* Recording uses MediaRecorder and a microphone foreground service with an immediate notification. Stop, pause, resume or bookmark in the app or notification. The waveform represents sampled peak amplitudes. An active recording can continue with the display asleep, subject to OS and device policy. Android controls privacy indicators.
* The recorder writes AAC frames into a private temporary file. Stop repackages complete frames into M4A without re-encoding. Restart tries the same recovery on an orphaned temporary file. A kill can lose buffered audio and unsaved marks. Elapsed time and bookmarks use a monotonic clock and may diverge from actual media if the device drops samples. Recovery never restarts the microphone.
* In **Audio**, tap an item to play, seek, change speed, edit metadata, add notes, share, move to the vault or delete. Search matches titles, categories and saved transcripts. Mark favourites with the star. Camera photos, document images and screen movies share the library.
* On Android 13+ with a compatible local speech provider, select an installed model and transcribe a 15-second segment. Review and save the appended timestamped text. English and Hindi are prioritized in the reported list. Availability of Tamil, Bengali, Marathi, Telugu and other languages depends entirely on installed models. Some providers may ignore Android's file input and try the microphone. The app warns before use. No remote fallback, speaker separation or summaries.
* The camera action first opens Android’s camera app, which can remember the last lens and saves photos under its own policy. Enable Built-in rear camera in Settings to request the rear lens explicitly. CameraX handles the built-in camera, selfie and scan modes. A Camera2 runtime crash occurred in the emulator on an earlier preview build. Treat the built-in paths as experimental. Scan a centred QR or barcode to save decoded text to the shelf. Document capture produces a JPEG, with no OCR, automatic perspective correction or PDF export. For screenshots, use a mapped system screenshot or Power + Volume Down. **Crop & annotate** works on explicitly chosen images and saves a copy. Screen recording uses fresh MediaProjection consent and saves silent H.264 video. Stop in the app, notification or Android system controls. Secure windows remain protected. Rotation can introduce letterboxing.

## Other tools and access

|Feature|Use and boundaries|
|---|---|
|Quick Settings|Settings offers two tile requests on API 33+. Alternatively use the Quick Settings edit panel. The Hub action defaults to flashlight. Its rule is shared with the widget's bolt. The microphone widget opens a confirmation.|
|App and media shortcuts|Pick a launchable app or music app, an HTTPS website or app link, or a contact via Android's picker. Private launcher shortcuts are unavailable to ordinary apps. App links can fall back to a browser. System media buttons target the session chosen by Android. Calculator, dialer, assistant, timer and contact handling need an installed handler.|
|Focus|Tap the home profile, configure a mode and apply the profile. Focus requests priority interruptions. Policy access is needed for DND and certain ringer changes. Android 15+ manages an app-owned rule. Earlier versions can change global DND. The selected profile is an app setting and can differ from current system sound.|
|Battery assistant|Set the low reminder and charging target. The persisted JobScheduler job checks at roughly 15-minute intervals or later, including full charge. Android can defer or skip transitions. A threshold rule can fire on entry. No hardware charging control.|
|Clipboard and notes|Save explicitly, search, categorize, copy and share. No background clipboard monitoring or notification archive.|
|Private vault|Use the item's detail screen for app-owned media, documents or notes up to 16 MiB. Strong biometric authentication authorizes one Keystore AES-GCM operation. Restoring intentionally returns a plaintext copy to ordinary app storage. Protect your only copy before changing biometrics.|
|Permission centre|Open with the home gear. Microphone, camera and notifications are requested on demand. Notifications are required by this build for visible sessions. Camera permission is also needed for the flash unit. Notification policy, biometric and screen-capture access are separate. No overlay, contact-list read, broad package query, notification reader or internet permission.|

## Build, test and release

Install Android Studio with JDK 17, Android SDK Platform 36, Build Tools 35.0.0 and Platform Tools. Clone this repository and open its root folder in Android Studio. Let Studio set the SDK path or set ANDROID_HOME. The Gradle wrapper downloads pinned Gradle 8.11.1. Initial sync needs access to Google Maven, Maven Central and the Gradle plugin portal. The project uses AGP 8.10.1, Kotlin 2.1.20, KSP, Compose Material 3, Coroutines, DataStore, Room, AndroidX CameraX and ZXing Core.

```sh
./gradlew :engine:test :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug
./gradlew :app:connectedDebugAndroidTest
./gradlew :app:assembleRelease
```

On Windows use gradlew.bat. APKs appear under app/build/outputs/apk. Before running device tests on a clean emulator, install the debug build and explicitly allow microphone and notification access. The recorder test skips without them. Use a disposable device containing no personal data. The test records test-device input, never a call.

The release variant is non-debuggable and unsigned. Use Android Studio's signed bundle workflow with your own protected key. Never distribute the debug key. Confirm the current Play target level and declarations before publishing. The project contains no publisher credentials or claim of Google approval.

## Code map

* **engine** is pure Kotlin. Model contains rules, serialization and the dispatch gate. Buttons is a deterministic uptime-driven event machine. Motions consumes sensor-time samples. JVM tests use explicit timestamps.
* **app** contains Android infrastructure and Compose screens. Hub owns DataStore, Room and process state. Keys binds event ownership to the service. ActionDispatcher handles permitted immediate actions and routes interactive work to a visible activity or notification. MotionService, Voice and DisplayCapture own independent foreground sessions. Integrations contains tiles, the widget and battery checks. The Room schema is versioned under app/schemas.
* The Android app is a single Gradle module with feature-specific files. The separate engine module keeps timing logic testable without the platform. Use the [validation record](docs/Validation.md) to separate automated evidence from remaining device checks.

## Contributing and licensing

Read the [contribution guide](CONTRIBUTING.md) before submitting a change. Report security issues through the [security policy](SECURITY.md). Keep personal recordings and device logs out of public reports.

Original Action Hub code is available under the [MIT license](LICENSE). See [third-party notices](THIRD_PARTY_NOTICES.md) for dependency and wrapper licenses.
