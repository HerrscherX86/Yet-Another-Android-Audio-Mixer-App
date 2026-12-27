# Phase 0 verification · 2026-12-27

Scope covers the foundation only. No Shizuku connection, audio discovery, callback or gain test was attempted.

## Build environment

Linux x86-64, OpenJDK 21, Gradle 9.4.1, AGP 9.2.1, SDK platform 37.0 revision 2. The initial build failed on Core and Lifecycle Compose metadata. See [decision 001](architecture.md). The checked-in wrapper JAR matches the [Gradle 9.4.1 checksum](https://services.gradle.org/distributions/gradle-9.4.1-wrapper.jar.sha256). The [binary distribution checksum](https://services.gradle.org/distributions/gradle-9.4.1-bin.zip.sha256) is pinned.

```sh
./gradlew --version
./gradlew --max-workers=2 -Pkotlin.compiler.execution.strategy=in-process :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest :app:lintDebug --continue
```

## Device evidence

Read-only checks using the [device protocol](device-protocol.md) showed ADB UID 2000 and `android.permission.MODIFY_AUDIO_ROUTING: granted=true` for com.android.shell on both the Android 13 emulator and INFINIX X6873 running Android 16 (API 36, November 2026 security patch). This does not establish the identity, capabilities or behavior of a future Shizuku service.

| Check | Result |
| --- | --- |
| Debug app and instrumentation APK builds | Passed |
| SDK Build Tools `apksigner verify` and `aapt dump badging` | Passed, minimum 33, target 36, compile 37 |
| Local JUnit | 4 passed, 0 skipped |
| Debug lint | 0 errors, 9 warnings for available upgrades and target SDK 36. No suppressions added |
| API 33 x86_64 emulator | ADB install and cold launch succeeded. AndroidJUnitRunner reported 1 passing Compose test |
| INFINIX X6873, API 36 | USB ADB install and cold launch succeeded. No instrumentation on the phone |

Install, launch and instrumentation commands are in the [README](../README.md). The emulator ran in read-only mode without saving snapshots. Physical phone verification used `adb -d` to select USB.

Manual checks still open include TalkBack, large fonts, rotation and other OEMs. No evidence here establishes audio support. The next gate, once requested, is the non-rooted physical Shizuku proof of concept.

## Repeat verification

After template resource cleanup the Gradle command passed again. Both installs succeeded. The phone cold launch reported 593 ms. One emulator launch during lint timed out in `am start -W`. ActivityTaskManager recorded the activity displayed after 18.757 s and the Compose test passed again. After the build finished, `adb -s emulator-5554 shell am start -S -W -n id.my.f1zz.yaama/.MainActivity` returned status OK (cold launch, 7.730 s). Emulator startup was slow and variable. These checks establish launch only.

Local debug APK SHA-256 for this run is `a27a6be3358bc694cf0ba5c9a26af8299ad01af37ca2dd2bd7e87589aa911252`. Other debug signing keys will change this digest.
