# Security policy

Action Hub is a development build. Security fixes target the latest code on the default branch. Do not rely on this build as the only place to store sensitive data.

## Report a vulnerability

Use [GitHub private vulnerability reporting](https://github.com/smxhq/action_hub/security/advisories/new) if it is available. If GitHub does not offer private reporting, ask the maintainer for a private channel in a new issue without describing the vulnerability. Keep details out of public issues, pull requests and discussions until a fix is available.

Include the affected commit, Android version, permission state, impact and minimal steps using synthetic data. Remove tokens, personal information, device identifiers, app lists, media and signing material. Do not upload full bug reports or private recordings.

## Review sensitive changes

- Preserve opt-in key filtering and keep window content retrieval disabled. Test revocation and ensure excluded apps remain excluded.
- Require a visible user interaction and notification for microphone sessions, plus new consent for each screen capture. Never suppress Android privacy indicators.
- Use explicit intents for internal routes, immutable pending intents and temporary URI grants limited to the selected file.
- Review vault key handling, biometric enrolment changes and failure recovery before changing storage. See the [privacy notice](docs/Privacy.md).
- Keep signing material outside the repository and untrusted CI jobs. Verify Gradle wrapper changes against [Gradle's published checksums](https://gradle.org/release-checksums/). Review dependency updates before merging.
