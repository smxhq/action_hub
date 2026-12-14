# Validation protocol

Use fresh test profiles. Record the Android build, phone, competing services, system navigation, power saver and test time. Do not use real private conversations or private screen content. The steps below are acceptance tests, not test results. See Validation.md for actual runs.

## Buttons and service

1. Install and confirm zero permission prompts at startup. Deny setup once. Check that volume remains native and that the recorder and utility menu are available. In Android settings enable the service without in-app consent. Confirm no filtering.
2. Use the disclosure to opt in. Enable the service manually. In the Buttons page verify the live receipt text. Assign Up to quick note, double Up to calculator, triple Up to camera, hold Up to flashlight, both to menu, Up then Down to the shelf. Save. Configure Down family too. Return home and restart the app. Check every label. Use an external camera or stopwatch to record latency.
3. In Normal mode compare the number of volume changes with the service disconnected. In Custom mode check matched gestures have no ordinary volume steps. Remove both single actions, test single misses and unmatched repeats, test both orders around the 140 ms overlap boundary. Check media, ringer, Bluetooth and fixed-volume routes. Confirm native adjustments in a call using test devices, without recording. Verify no unexpected keyboard filtering.
4. Test while in launcher, playing music, in a game, in an excluded app, with secure keyguard, screen off, power saver, and after reboot. Check notification fallback for background UI. Mark an undelivered key as unavailable. Ensure failed conditions are not misreported as successful. Screen-off support requires the OS to deliver keys.
5. On a separate device profile, enable another key filter and monitor the receipt text. Verify no claim of exclusive ownership. Revoke access, toggle airplane mode and reboot. Check stored assignments survive and ongoing sessions do not restart automatically.

## Motion and power

Enable one gesture at a time. Use test mode with each sensitivity. Log ten intentional attempts and ten minutes of walking, stairs, running, placing the phone down, bag and pocket movement. Cover proximity and repeat. Test face-down with the guard off if covered. Check that actions resume only after leaving test mode. Repeat with all gestures, then stop via notification. Compare sensor subscriptions in `adb shell dumpsys sensorservice` and equal-duration battery traces in `adb shell dumpsys batterystats dev.actionhub`. Measure stopped, listening and screen-off cases. Do not extrapolate emulator energy consumption to hardware.

## Microphone and capture

1. Deny the mic and notifications separately. Verify disclosures and no recording. Grant on demand and begin from the app, tile, a key and a gesture. Verify a visible activity or tap-to-continue flow. Confirm Android 12+ microphone indicator, Privacy Dashboard attribution and the immediate ongoing notification with functional Stop, Pause or Resume and Bookmark. Check that the microphone becomes inactive after Stop. Check Android 13+ task manager stop and Android 14+ background-start denial.
2. Record a known test tone, add two marks, pause for ten seconds and resume. Lock and turn off the display for 60 seconds. Unlock, stop via notification, compare file duration minus pause, waveform, audibility and bookmark seeks. Play at all speeds. Test sharing only to a controlled local handler. Test incoming call, permission revocation, low storage and force-stop. Relaunch to test recovery of complete AAC frames and check that capture never resumes automatically.
3. Try screen recording twice. Deny one request. Test app-only capture, rotation, system stop and protected surfaces. Verify silent MP4 output, consent renewal and no reuse of projection tokens.

## Utilities and integrations

Check both tiles from edit mode and request-add-tile on API 33+. Confirm lock-screen behaviour, app shortcuts, widget and persistent controls. Test focus with denied and allowed policy access, plus an unrelated active rule on API 35+. Test charge threshold alerts through a full charging cycle. Scan an offline QR and a retail barcode. Test crop and annotations. Verify strong biometric rejection and successful vault round trip with a disposable file, including an enrolment change only on a lab device. Test local speech with installed and missing English, Hindi and other Indian models, inspect microphone indicator and compare a known phrase against the original.

### Android emulator volume fixture

On an isolated AOSP test emulator with the Android compatibility test tool `hid`, enable the service through the disclosure and Settings, then use the following commands to model a USB volume control. The fixture sends only a volume press and release. It runs on the test host side, never within Action Hub. This exercises the system input path and is not evidence about the physical rocker on any particular handset.

```sh
adb push docs/emulator/volume-up.json /data/local/tmp/hub.json
adb push docs/emulator/volume-down.json /data/local/tmp/hub-down.json
adb shell hid /data/local/tmp/hub.json
adb shell hid /data/local/tmp/hub-down.json
```

Record the foreground activity, receipt label and stream state before and after. The generic Android 11 shell input keyevent command did not reach the filter in this emulator. Testing only that command can give a misleading result. The virtual volume control follows the [Android test tool format](https://android.googlesource.com/platform/frameworks/base/+/android-11.0.0_r1/cmds/hid/README.md).

### Opt-in display sleep check

The instrumentation suite includes a real display-off recorder test. On an unlocked disposable emulator with no PIN, install both debug APKs, grant mic and notification access, and run the following. Never run it on a device in use. It temporarily turns off the test screen, then requests wakeup without dismissing a secure keyguard.

```sh
adb shell am instrument -w -r -e sleepTest true dev.actionhub.test/androidx.test.runner.AndroidJUnitRunner
```

It confirms PowerManager reports a noninteractive device, waits at least five seconds, checks the active temporary audio file has grown and the notification is still present, then requests wakeup. This exercises ongoing recording only. A shortcut starting a new recording while locked is a different operation and should require a user-visible interaction.
