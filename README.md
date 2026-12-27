# Yet Another Audio Mixer App

**Phase 1 experiment · Android 13+**. This is a Shizuku proof of concept. The [Phase 1 listening tests](docs/phase-1.md) passed on an INFINIX X6873 running Android 16, including independent control of YouTube Music and PUBG Mobile. Use a non-rooted test phone, start [Shizuku](https://shizuku.rikka.app/download/) v13 or newer with ADB, then tap **Connect Shizuku** and approve the permission. This grants powerful shell access. Inspect the source before authorizing. Remove authorization in Shizuku when finished.

Start compatible media and game playback in separate apps. The status screen adds one slider per eligible owner and reports requested linear percentages separately from delivery. A 30% target requests 0.30 gain. Focus rules still apply. Disconnect while playing to request unity before closing. This may override another mixer. If authorization is lost, restart affected playback to clear residual gain. Targets stay in memory only. No audio recording, stream fallback or automatic startup.

## Build

Use JDK 21 and Android SDK command-line tools. Set `ANDROID_HOME` to your SDK directory or set `sdk.dir` in an untracked `local.properties`. Put the SDK command-line tools and platform-tools on your PATH. Accept SDK licenses and allow network access for the first dependency download.

```sh
sdkmanager "platforms;android-37.0" "build-tools;36.0.0" "platform-tools"
./gradlew --version
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest :tones:assembleDebug
```

On Windows use `gradlew.bat`. The [version catalog](gradle/libs.versions.toml) pins dependencies. The wrapper uses Gradle 9.4.1 with a distribution SHA-256 check. Debug signing is local to your development environment.

## Install and smoke test

Start an API 33 emulator or authorize a development phone. Pick exactly one transport from `adb devices`. Run the instrumentation commands on the emulator.

```sh
adb devices
SERIAL=emulator-5554
adb -s "$SERIAL" install -r app/build/outputs/apk/debug/app-debug.apk
adb -s "$SERIAL" shell am start -W -n id.my.f1zz.yaama/.MainActivity
adb -s "$SERIAL" install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s "$SERIAL" shell am instrument -w id.my.f1zz.yaama.test/androidx.test.runner.AndroidJUnitRunner
```

The Compose test checks the title and explicit setup screen. Local JUnit tests cover identity, gain bounds, muted preferences, player eligibility and reconciliation. See [device protocol](docs/device-protocol.md) for manual checks and further compatibility testing.

## Independent test sources

The optional `:tones` module builds two separate debug APKs. They are never bundled into YAAMA. Install them with the following commands on your selected test device.

```sh
adb -s "$SERIAL" install -r tones/build/outputs/apk/media/debug/tones-media-debug.apk
adb -s "$SERIAL" install -r tones/build/outputs/apk/game/debug/tones-game-debug.apk
```

Launch each fixture, tap **Silent • one player** or **Silent • two players**, and return to YAAMA. Repeating the action recreates tracks. Use **Stop** to release them. Each run automatically stops after two minutes or when its activity is destroyed. Audible buttons play low-amplitude test tones and require a separate deliberate tap. Start at low speaker volume without headphones. See [Phase 1 evidence and limitations](docs/phase-1.md).

## Design and evidence

- [Phone-only listening test and results checklist](docs/phone-test.md)
- [Product requirements and phase gates](docs/Yet%20Another%20Audio%20Mixer%20App%20-%20PRD.md)
- [Architecture decisions](docs/architecture.md)
- [Framework research, risks and licenses](docs/engine-research.md)
- [Desired-state model](app/src/main/java/id/my/f1zz/yaama/domain/DesiredState.kt) and [engine contract](app/src/main/java/id/my/f1zz/yaama/engine/api/AudioEngine.kt)
- [Phase 0 verification](docs/phase-0.md)
