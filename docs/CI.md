# Build and test evidence

The README badges track the latest runs on the main branch. A pull request has its own checks on the proposed merge. Open [Actions](https://github.com/smxhq/action_hub/actions) to compare commits, including [failed runs](https://github.com/smxhq/action_hub/actions?query=is%3Afailure).

|Check|Evidence in the run summary|Download under Artifacts|
|---|---|---|
|[Android build](https://github.com/smxhq/action_hub/actions/workflows/android.yml)|Debug, instrumentation and unsigned release APK checksums, lint totals|**build-reports** with Gradle logs and available lint reports|
|[Kotlin engine tests](https://github.com/smxhq/action_hub/actions/workflows/tests.yml)|JUnit counts by suite|**engine-reports** with the Gradle log, test XML and HTML|
|[Android 11 emulator tests](https://github.com/smxhq/action_hub/actions/workflows/tests.yml)|AndroidJUnitRunner counts|**device-reports** with the build log and instrumentation output|

Choose a run, check its commit and open a job to see individual step logs. Sign in to GitHub to download artifacts from the run summary. The workflows request 30 days of artifact retention. Report uploads run even on failure when files exist. If setup fails first, use the failing step's log. A missing or skipped test suite does not count as a pass.

Both [build](../.github/workflows/android.yml) and [test](../.github/workflows/tests.yml) workflows run on pushes to main, pull requests and manual dispatch. They use read-only repository permissions and do not require signing secrets. No APKs, recordings, full device logs or signing keys are uploaded.

## Reproduce a check

Use the [Android SDK and JDK prerequisites](../README.md#build-test-and-release) and check out the commit shown on the run.

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:assembleRelease
./gradlew :app:lintDebug
./gradlew :engine:test
```

The [device job](../.github/scripts/device-tests.sh) uses a disposable Android 11 x86_64 emulator with host audio disabled. It grants microphone permission to the test installation, exercises screen-off recording and checks per-test status codes. It does not establish real microphone quality or manufacturer-specific key behaviour. See the [validation record](Validation.md) and [device checklist](Device-checks.md) for remaining physical tests.

## Earlier failures

The [first main build](https://github.com/smxhq/action_hub/actions/runs/49250210737) and the original runs on [PR 1](https://github.com/smxhq/action_hub/actions/runs/49250332064), [PR 2](https://github.com/smxhq/action_hub/actions/runs/49250393533) and [PR 3](https://github.com/smxhq/action_hub/actions/runs/49250407187) stopped before Gradle because the runner could not locate sdkmanager. [The corrected run](https://github.com/smxhq/action_hub/actions/runs/49250440272) used the hosted SDK. The [original PR 4 check](https://github.com/smxhq/action_hub/actions/runs/49250651168) failed while applying Kotlin 2.5.0 on Gradle 8.11.1. None of these runs reached test assertions.
