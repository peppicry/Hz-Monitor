[Hz Monitor](../README.md) / Build and verification

# Build from source

Use JDK 17, Android SDK Platform 37, and Build Tools 36.0.0. Open the repository root in Android Studio or set `ANDROID_HOME` to your SDK directory. The Gradle wrapper is included. The Shizuku client sources live in [the app module](../app/src/main/), so compilation needs no GitHub credentials or running Shizuku service.

## Local builds

On Windows, replace `./gradlew` with `.\gradlew.bat`.

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest :app:lintRelease
./gradlew :app:assembleRelease
```

| Task | Output |
| --- | --- |
| Debug | `app/build/outputs/apk/debug/app-debug.apk` |
| Unit tests | `app/build/reports/tests/testDebugUnitTest/index.html` |
| Lint | `app/build/reports/lint-results-release.html` |
| Unsigned release | `app/build/outputs/apk/release/app-release-unsigned.apk` |

For development, use the debug APK on a separate emulator. It shares the release package name and uses a different signing key.

## Android tests

Run the instrumented suite on a fresh, disposable emulator. The tests exercise notification access, Quick Settings, rotation, and system display overrides. Use a single connected emulator so the test tools have an unambiguous target.

```sh
./gradlew :app:connectedDebugAndroidTest
```

The [CI workflow](../.github/workflows/hz-monitor.yml) also runs [device checks](../tools/verify_device.sh) and collects screenshots and reports. Emulator tests use a simulated Shizuku connection. A physical panel and a live Shizuku service require separate checks.

## Verify the published APK

Download `Hz-Monitor-1.6.0.apk` and `SHA256SUMS.txt` from the [same release](https://github.com/peppicry/Hz-Monitor/releases/tag/v1.6.0). Run these commands in the download directory with Android SDK Build Tools on your path.

```sh
sha256sum -c SHA256SUMS.txt
apksigner verify --verbose --print-certs Hz-Monitor-1.6.0.apk
```

On Windows, use `Get-FileHash .\Hz-Monitor-1.6.0.apk -Algorithm SHA256` in PowerShell and compare the result with `SHA256SUMS.txt`.

The file hash identifies a particular APK. The **signing certificate SHA-256** below identifies the project key across releases.

```text
36A12DB0F9B51603968CFDF76C238F08C2A0F32837CB5D9D829EA079718C50E1
```

The [release signing script](../tools/sign_apk.py) runs outside CI and checks the certificate before accepting the signed file. The project key stays outside the repository.
