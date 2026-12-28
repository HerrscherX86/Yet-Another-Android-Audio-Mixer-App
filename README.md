# Yet Another Audio Mixer App

**Phase 3 · Android 13+**. Control Android media volume, save per-app levels, and mute or restore an app independently. The [Phase 1 listening tests](docs/phase-1.md) passed on an INFINIX X6873 running Android 16 with YouTube Music and PUBG Mobile. See the [Phase 2 verification record](docs/phase-2.md) for separate test results and limitations.

[Standalone ADB setup and test guide](docs/phase-3.md) · Experimental. Select it in Settings after disconnecting Shizuku. Wireless pairing and the computer fallback both require explicit authorization.

## Use the mixer

1. **Media volume** follows the current Android output. The slider works without Shizuku. Volume buttons still open Android’s own panel.
2. For [standalone ADB](docs/phase-3.md), select it in **Settings** and follow the pairing or computer instructions. For the default backend, start [Shizuku](https://shizuku.rikka.app/download/) v13 or newer using ADB. Tap **Connect** in YAAMA and approve access. This grants powerful shell access. Inspect the source before authorizing. You can revoke permission in Shizuku.
3. Start music or a game. Each supported active app has one slider for all its eligible players. A 30% target requests a linear gain of 0.30. A sent request does not guarantee audible change. See **Diagnostics** for player status.
4. **Unmute** restores the level saved by **Mute**. Moving the slider to zero remembers the last positive setting, and moving above zero unmutes. **Reset** sets 100% and clears mute for that app and Android profile. You can edit previously saved levels while disconnected or inactive.
5. In **Settings**, choose System, Light or Dark and optionally use wallpaper colors. While connected you can allow notifications for a quick Disconnect action.

**Background operation** — Connect starts a foreground service. Saved levels are reapplied on playback changes while the session is live. Disconnect requests unity for controlled players, stops the service and disables reconnection. This can override another mixer. Android may stop the process or revoke access. Restart affected playback if gains remain. Settings are private to the installation and survive restarts. Reopen the app after a reboot and restore Shizuku authorization if needed. No automatic boot launch, recording or stream fallback.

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

The Compose smoke test covers the media slider, settings and diagnostics. Local JUnit tests cover identity, gain bounds, mute and restore, reset, serialization, v1 migration, ADB message bounds, pairing input, backend switching, batching, connection loss and reconciliation. See [device protocol](docs/device-protocol.md) for manual checks and further compatibility testing.

## Independent test sources

The optional `:tones` module builds two separate debug APKs. They are never bundled into YAAMA. Install them with the following commands on your selected test device.

```sh
adb -s "$SERIAL" install -r tones/build/outputs/apk/media/debug/tones-media-debug.apk
adb -s "$SERIAL" install -r tones/build/outputs/apk/game/debug/tones-game-debug.apk
```

Launch each fixture, tap **Silent • one player** or **Silent • two players**, and return to YAAMA. Repeating the action recreates tracks. Use **Stop** to release them. Each run automatically stops after two minutes or when its activity is destroyed. Audible buttons play low-amplitude test tones and require a separate deliberate tap. Start at low speaker volume without headphones. See [Phase 1 evidence and limitations](docs/phase-1.md).

## Design and evidence

- [Phase 2 implementation and tests](docs/phase-2.md)

- [Phone-only listening test and results checklist](docs/phone-test.md)
- [Product requirements and phase gates](docs/Yet%20Another%20Audio%20Mixer%20App%20-%20PRD.md)
- [Architecture decisions](docs/architecture.md)
- [Framework research, risks and licenses](docs/engine-research.md)
- [Desired-state model](app/src/main/java/id/my/f1zz/yaama/domain/DesiredState.kt) and [engine contract](app/src/main/java/id/my/f1zz/yaama/engine/api/AudioEngine.kt)
- [Phase 0 verification](docs/phase-0.md)
