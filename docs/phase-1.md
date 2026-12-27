# Phase 1 · Shizuku feasibility record

**Phase 1 passed on the INFINIX X6873 running Android 16.** Android mixer diagnostics showed independent per-player gain changes. The user confirmed audible control with the test tones and with YouTube Music and PUBG Mobile. Phase 2 has not started.

## Physical setup · 2026-12-27

INFINIX X6873, Android 16 / API 36, November 2026 patch. Shizuku 13.6.0.r1086.2650830c running under ADB shell UID 2000. No root used or required by this test. The phone's overall root status was not independently audited. Built-in speaker route, system media index already 0 of 15. No master volume writes. Debug YAAMA plus two separate debug fixtures using 48 kHz mono PCM16 static looping AudioTracks with zero-valued samples. Media had two simultaneous tracks and game had one. No microphone, capture, playback interception or audio export.

The user approved Android's Shizuku prompt. The initial UserService attempt failed during OEM framework bootstrap. See [decision 005](architecture.md). The tested build uses supported Shizuku Binder forwarding. After connection, the initial empty snapshot was available. Launching the silent players produced 11 observed playback updates, three eligible player IDs grouped under two packages in profile 0, and two independently adjustable sliders. No manual refresh was needed.

## Results

The observations below are the fixture tracks' L/R dB columns from `adb -d shell dumpsys media.audio_flinger`, paired with `adb -d shell dumpsys audio` for the route and media stream index. Both channels matched. These are rounded track-level diagnostics from outside the app. They do not measure acoustic output or provide a supported in-app gain getter. The system output stayed muted. The UI showed requested percentages and per-player delivery status.

| Action | Expected | Media tracks | Game track | Master | Result |
| --- | --- | --- | --- | --- | --- |
| Start at defaults | Unity on all | 0, 0 dB | 0 dB | 0 | Pass |
| Media to 30% | Both media tracks about −10.46 dB, game unchanged | −10, −10 dB | 0 dB | 0 | Pass |
| Media to zero | Both media tracks silenced, game unchanged | −∞, −∞ | 0 dB | 0 | Pass |
| Game to 30% | Only game changes | −∞, −∞ | −10 dB | 0 | Pass |
| Media to 70% | Both media tracks about −3.10 dB | −3.1, −3.1 dB | −10 dB | 0 | Pass |
| Recreate both media tracks | Callback reapplies 70% | −3.1, −3.1 dB | −10 dB | 0 | Pass |
| Disconnect | Unity, no live controls | 0, 0 dB | 0 dB | 0 | Pass |
| Reconnect with players running | New session restores in-memory targets | −3.1, −3.1 dB | −10 dB | 0 | Pass |
| Disconnect again | Unity before stopping fixtures | 0, 0 dB | 0 dB | 0 | Pass |

The two media player IDs changed from 4239 and 4247 to 4263 and 4271. The game player remained 4255. The UI reported 25 playback updates by the recreation check. Session 2 reported zero updates when its initial snapshot restored both targets. No callback latency measurement was taken. Both fixtures were stopped after the final reset.

## Reproduce

Follow the [README](../README.md) to install all three debug APKs. Connect YAAMA, select **Silent • two players** in the media fixture and **Silent • one player** in the game fixture. Return to YAAMA and repeat the table. To recreate tracks, revisit the media fixture and tap its silent two-player button again. Compare only the fixture rows using their current process IDs and UIDs. Do not save unfiltered device dumps. Compare master index and route after each action.

## Follow-up listening test · User report

Shizuku stayed connected. The user reported passes for independent adjustment of both 440 Hz and 880 Hz sources, unchanged system media volume, controlling multiple players together and automatic reapplication. No issues were reported. The listening route was not explicitly confirmed.

### Final listening checks · Reported 2026-12-28

The user confirmed all four follow-up checks from the [phone guide](phone-test.md).

| Check | User-reported result |
| --- | --- |
| YouTube Music and PUBG Mobile played simultaneously | Pass |
| Adjusting YouTube Music left PUBG Mobile unchanged | Pass |
| Adjusting PUBG Mobile left YouTube Music unchanged | Pass |
| Disconnecting YAAMA restored the muted 440 Hz tone | Pass |

## Remaining compatibility coverage

Permission denial and revocation, actual server death, unsupported native/offload playback, shared UIDs, other profiles, different routes and callback latency still need separate testing. Manual disconnect and simulated failures do not establish behavior under forced privilege loss.

## Build and test evidence

```sh
./gradlew --max-workers=2 -Pkotlin.compiler.execution.strategy=in-process :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest :app:lintDebug --continue
./gradlew :tones:assembleDebug
./gradlew :tones:lintMediaDebug :tones:lintGameDebug
adb -d install -r app/build/outputs/apk/debug/app-debug.apk
adb -d install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -d shell am instrument -w id.my.f1zz.yaama.test/androidx.test.runner.AndroidJUnitRunner
```

Both fixture builds and the app build passed. Local JUnit passed 7/7. The physical phone passed the Compose setup smoke test (1/1). App lint reported 0 errors, 15 warnings, including non-SDK reflection, older target SDK and version updates. Fixture lint reported 0 errors and 10 warnings per variant, including test UI string localization. The APK requests Shizuku authorization and an AndroidX app-local receiver permission. No network, microphone or package inventory permission.

Tested YAAMA debug APK SHA-256 is `b3c762002ecf3cc2598dd38c44684731dff6c78de65f66d421653d536ad261b4`.

An Android 13 API 33 x86_64 emulator without Shizuku also passed the setup test (1/1). The launcher showed “NOT CONFIGURED” and “Install Shizuku, then start it with ADB.” No live controls were shown. The read-only emulator had slow startup and unrelated Digital Wellbeing and System UI timeout dialogs during manual inspection. These checks cover setup only.
