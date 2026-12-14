# Contributing to Action Hub

Start from the latest main branch and use a topic branch. For a bug, include the Android version, device family, trigger, mode and expected behaviour. Use [private reporting](SECURITY.md) for security issues. Be respectful and keep reports free of personal data.

## Before opening a pull request

1. Follow the [build instructions](README.md#build-test-and-release). Use JDK 17 and the checked-in Gradle wrapper.
2. Keep timing and motion logic in the engine module. Cover changes with deterministic timestamps, including missed matches and volume pass-through.
3. Run `./gradlew :engine:test :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug`. Review lint findings and run `git diff --check`.
4. For platform changes, exercise the relevant [device checks](docs/Device-checks.md) on a disposable device. Describe which checks passed, failed or could not run. Use simulated inputs or recordings you have permission to make.
5. Explain new permissions and data flows. Update the privacy and compatibility notes when behaviour changes. Keep secrets in user-level Gradle properties or a protected external store. Do not commit local recordings, APKs, keys, SDK paths or device logs.

Keep changes focused and describe the user-visible result, test evidence and any limitations. Submit only code you have the right to contribute under the [MIT license](LICENSE). Preserve third-party license notices.
