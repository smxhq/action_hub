# Action Hub · validation record

**Status** — Development build. Physical-device acceptance and store approval remain open. Android 11 was tested in a software-emulated AOSP x86_64 device with a simulated camera and no physical audio input. No root access was used for the app.

## Pre-publication build and emulator results

|Check|Observed result|
|---|---|
|Build|Gradle 8.11.1, JDK 17, Kotlin 2.1.20, AGP 8.10.1, platform 36 and Build Tools 35.0.0. Debug, test APK and unsigned release assembled. Release vital lint passed. An offline clean build from an extracted project ZIP with cached dependencies ran all 40 debug build and engine test tasks successfully. The final archives passed ZIP validation and APK alignment checks. The debug APK has a verified v2 signature.|
|JVM tests|19 passed. Thirteen cover press patterns, timing, volume misses, cancellations, dispatch conditions, cooldown and serialization. Six cover synthetic motion including reversal, rest, proximity lockout and debouncing.|
|Android instrumentation|Four tests passed on API 30. The tests exercise a persisted double-press rule and actual dispatcher, DataStore and Room, service manifest metadata and initial consent defaults, and a live recorder service with permission granted.|
|Recorder|Observed immediate ongoing notification with a Stop action, pause/resume, bookmark saved in Room, M4A finalization, Android playback position advancing, and recovery from a deliberately truncated AAC copy. FFmpeg also decoded a recorded M4A as 44.1 kHz mono AAC-LC. The first playback check used a fixed 500 ms wait and failed. The revised test waits for playback to advance with a timeout.|
|Accessibility|On the emulator, saved a single Volume Up camera rule and Custom mode through Compose, accepted the disclosure, then enabled the service through Android Settings. Confirmed binding with capability 8 (key filtering) and no subscribed window events. A simulated USB volume control reached the service. Service binding and the rule survived app process death and an in-place APK update.|
|Custom action from launcher|On the updated build, Volume Up launched Action Hub's private route, which started the Android camera app. Camera service logs confirmed the external camera client. The music stream was 5 before and after. Unassigned Volume Down generated both native edges and an Android ADJUST_LOWER request. No exact audible change was measured.|
|Screen-off voice recording|The final device suite ran with sleepTest enabled. After starting recording in a visible activity, the test confirmed noninteractive power state, waited at least five seconds, verified that AAC file size increased and the notification remained active, woke the emulator and finished the recorder checks. This checks continuity in the emulator, not audible quality.|
|Screen-off keys|With the emulator asleep, the assigned key left the display asleep and produced no observed camera launch or shortcut notification. No universal screen-off key support is claimed.|
|UI|Inspected the dashboard, button settings, rule editor, action chooser, disclosure, Settings flow and built-in camera preview at 360 × 720 dp. The software emulator repeatedly exceeded the normal launch wait. The UI subsequently rendered. This is not a performance benchmark.|

## Limits and outstanding risks

* The earlier in-app camera path opened rear camera 0 and rendered a live preview. The app process later crashed in Android 11's JIT-compiled HeapByteBuffer code while Camera2 unmarshalled metadata. The system reconnected the service and the next shortcut worked. The final default delegates to Android's camera app. The optional built-in preview implementation changed, but a long stability run on actual hardware remains necessary. Selfie and scanning share this risk.
* Emulator audio overruns occurred. It had no physical microphone or audible output. Fidelity, real-world timing, prolonged screen-off capture, privacy indicator behaviour on Android 12+, Bluetooth and call interruptions require physical devices. A truncated file test does not simulate every possible process kill.
* Normal-mode ownership and uncommon sequences were tested in the engine. Competing accessibility services, a secure lock screen, reboot, deactivation, manufacturer-specific pass-through and key timing under load still require the device checklist. A generic ADB keyevent was not delivered through the accessibility path. Use the included volume fixtures on a disposable emulator.
* Gestures and cooldowns have synthetic test coverage only. Flash hardware, OEM wakeup sensors, battery drain, calibrated thresholds and accidental motion rates are unverified.
* Quick Settings interaction, widget, launcher actions, DND policy access and rule interactions, projection, camera scanning, the image editor, app handlers, speech provider compatibility, sleep-mode restrictions on recent Android, biometric vault and battery scheduling have implementation code but lack full device verification. No successful end-to-end claim is made for those workflows.
* Unsupported or omitted features include universal back tap, three-finger global gestures, arbitrary private launcher shortcuts, unrestricted notification archiving, speaker attribution, generated summaries, automatic document correction, OCR and hardware charging limits. The app cannot bypass Android capture, restricted settings or background-start rules.
* No Play submission, declaration approval, production signing or manufacturer certification has been performed. See Play-review.md and Device-checks.md.

## Reproducing the checks

See the [build and test commands](../README.md#build-test-and-release) and the [device checklist](Device-checks.md). The emulator screenshots show the [button editor](screenshots/Buttons.png), [rule](screenshots/Rule.png) and [disclosure](screenshots/Disclosure.png). Generate fresh test reports locally. Raw logs, machine-specific test reports and recordings are excluded from the repository.

The initial source publication adds explicit Android 12+ cloud backup and device transfer exclusions and isolates the legacy Quick Settings call for Android 10–13. The earlier emulator results do not verify those changes. Test both tile paths and confirm that recordings, vault data and settings stay off a replacement device before release.
