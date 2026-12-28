# Phase 2 · Persistent mixer and core UI

## What changed

- The app loads versioned, typed DataStore preferences before enabling a live session. A package and Android user serial identify each target. Previously adjusted apps can be edited offline. Reset stores an unmuted unity target.
- Mixer, Settings and Diagnostics share a single process coordinator. Mixer shows the route's Android media index separately from per-app linear targets. Theme choices are System, Light and Dark, with an independent wallpaper-color switch.
- A user-enabled foreground service keeps the Shizuku callback alive across activity changes. Disconnect in the app or notification requests unity and disables reconnect. No background launch at boot. Reopen YAAMA to resume an enabled session after restarting Shizuku.
- [Architecture decisions 006–007](architecture.md) cover lifecycle, storage, package visibility, permission handling and Android service constraints.

## Checks on 2026-12-28

The INFINIX X6873 on API 36 used the installed Shizuku shell backend and USB headset route. Only silent PCM tracks were used. The phone's Android media index remained 2/15. No acoustic test was performed in this phase.

| Action | Observed |
| --- | --- |
| Connect, then play two media tracks | One app row with icon and two eligible players. Android reported an active foreground service |
| Set 70%, then mute | Both AudioFlinger track L/R readings changed from −3.1 dB to −∞ |
| Select Dark, force-stop YAAMA while muted and relaunch | Authorized session reconnected, 0% displayed and Unmute offered 70%. Dark was stored |
| Unmute | Both tracks returned to −3.1 dB |
| Recreate both tracks with the fixture in front | The two new tracks already showed −3.1 dB before returning to YAAMA |
| Reset | Both readings returned to 0 dB |
| Disconnect | Service stopped. Test playback was stopped and theme returned to System |
| Navigation smoke test | Passed on the phone |

## Android 13 emulator · no Shizuku

The read-only API 33 emulator passed the Compose navigation test and displayed the missing-Shizuku guidance. With emulator audio disabled, the Android media index started at 5 of 15. Volume-down key events moved it to 4, and YAAMA reflected 4. The YAAMA slider set it to 8, confirmed by `adb shell cmd media_session volume --stream 3 --get`. Further volume-down input showed the native System UI volume panel and 7 in both YAAMA and Android. The index was restored to 5. System UI and Digital Wellbeing showed timeout dialogs on this slow emulator. These observations do not establish physical key behavior on other OEM builds.

## Build and automated checks

```sh
./gradlew --max-workers=2 -Pkotlin.compiler.execution.strategy=in-process :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :app:lintDebug --continue
```

All 14 JVM tests passed. The tests cover gain and identity invariants, per-profile reset, mute/restore, zero and positive edits, serialization, unsupported versions, truncated input, batching, reconciliation, simulated denial and simulated backend death. Lint reported zero errors and 17 warnings about SDK/dependency versions and non-SDK reflection. The local default NDK installation lacked source.properties, so Gradle packaged the two dependency native libraries without stripping. The app contains no custom native code.

## Repeat on another phone

Use the [build and installation instructions](../README.md). Select **Silent • two players** in the media test app. Repeat the actions in the table and check the requested targets and diagnostics. The debug package can be stopped with `adb shell am force-stop id.my.f1zz.yaama`. Use Recents to return to the test fixture and tap the same silent button to recreate both players. Check the track rows with `adb shell dumpsys media.audio_flinger` while YAAMA is still in the background. Stop the fixture after testing.

On a dedicated test device, deny Shizuku permission, then grant it and start a session. Stop Shizuku and check that live rows disappear, the residual gain warning is visible, settings remain editable and the service stops. Restart Shizuku and reopen YAAMA to verify fresh discovery. Check notification permission granted and denied, test its Disconnect action, reboot and check that preferences survive without a boot launch.

## Limits

Actual Shizuku revocation and server termination were not forced on the shared phone. Those failure paths were exercised with a test backend at the coordinator boundary. Reboot, OEM process killing, notification shade actions, extended battery testing and other ROMs still need device coverage. Storage is local to this installation. Uninstalling or clearing app data removes it.
