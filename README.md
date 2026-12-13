# Ozgy Build Studio v0.30 refined

Android-only source for the tester repository. The private PC companion is
installed separately in the website workspace; it is not included here.

Home focuses on the current operation, next Codex continuation and recent results.
Codex keeps its own primary tab, with upcoming tasks first, a separate scheduling
form, saved drafts and automatic status refresh. Screenshots are allowed by default.

See [REFINEMENTS.md](REFINEMENTS.md) for behavior and verification details and
[RELEASE-0.30.md](RELEASE-0.30.md) for the companion installation requirements.

## Build APK

Push to main or manually run Build APK in GitHub Actions. The workflow runs Android
unit tests, lint and the debug APK build, then uploads ozgy-build-apk and reports.

The workflow requires the existing OZGY_DEBUG_KEYSTORE_BASE64 repository secret.
It refuses to build with a new temporary key. See [SIGNING.md](SIGNING.md).
Install future APKs over the existing app without uninstalling to retain pairing.
An in-place update requires matching application ID and signing identity.

For local builds, use Java 17, Gradle 8.9, Android SDK 35 and the same signing key:

```text
gradle --no-daemon testDebugUnitTest lintDebug assembleDebug
```

APK output: app/build/outputs/apk/debug/app-debug.apk.
Never commit pairing tokens, signing keys, PC companion files or live-server code.
