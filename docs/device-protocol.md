# Device test protocol

## Phase 0 · Build and launch

Use the [README](../README.md) commands. Pick the API 33 emulator explicitly when multiple transports are present. Record SDK, model, OS, build variant and result without serials. Verify the APK installs, the real activity starts, its name and unavailable status are readable, and there are no controls or authorization prompts. Check the physical Android 13+ development phone separately. Check portrait, landscape, large text and TalkBack manually. Do not grant audio privileges or infer compatibility from this smoke test.

For a read-only permission inventory run the following on each target. Compare requested and granted entries. This checks the ADB session and package grant only.

```sh
adb -s "$SERIAL" shell id -u
adb -s "$SERIAL" shell dumpsys package com.android.shell | grep MODIFY_AUDIO_ROUTING
```

## Phase 1 gate · Use silent tracks unless audible checks are authorized

1. Use a non-rooted Android 13+ phone with Shizuku started by ADB. Record OS/build, backend version, route, player implementations and foreground/background state. Keep listening levels low and disable competing mixers. Start with a fixed route and note the master media index. Use only noncritical media/game sources.
2. Check missing, stopped and denied Shizuku before explicit authorization. Require honest unavailable states. Verify Shizuku server UID 2000 and the app UID, callback registration, initial snapshot, identifiers, usage and ownership with a known playing source. Start another source after registration to prove callback delivery. Compare silence with unavailable or redacted data.
3. Play two separate constant-gain test apps with distinct steady frequencies (for example 440 and 880 Hz). Confirm simultaneous baseline playback at unity. Measure each frequency separately with a fixed external measurement setup where feasible. Repeat a baseline to estimate variability and record the noise floor. Avoid automatic gain changes. YAAMA must never capture audio.
4. Hold B at unity and set A to 30%, then zero, then unity. Expect A's linear amplitude near 0.30 of baseline on a linear path, then silence, then restoration. B should stay within baseline variability and the Android media index must be unchanged. Swap A and B. Record heard and measured results separately from IPC outcomes. Check restoration from mute at 70% even if active status changes.
5. Repeat with multiple players in one app, recreate a player and restart its process. Verify every eligible instance receives the target, no stale PID is reused, and callback-to-request time is recorded (goal ≤1 s). Test rapid changes (last request within 250 ms under normal conditions). Repeat with a coexisting game and music app. Record focus pauses separately.
6. Verify ambiguous, protected, non-media and unsupported sources receive no requests. Check route changes and native/offloaded players where available. Disconnect or revoke permission, then reconnect. Check stale callbacks are rejected and residual gains are disclosed. Restore controlled players to unity when authorized, or recreate the test players after loss.
7. Record failures and stop if independent attenuation cannot be demonstrated. A successful call, emulator run or subjective check alone cannot establish support. Repeat the shared tests on another OEM/API and the standalone backend when available.

| Date / device / OS | Backend / UID | Apps / players / route | Action / expected | Actual A / B / master | Callback / request / timing | Verdict / evidence |
| --- | --- | --- | --- | --- | --- | --- |
| 2026-12-27 · INFINIX X6873 · API 36 | Shizuku · 2000 | Silent media and game AudioTracks · speaker | A 30%, B and master unchanged | A −10 dB, B 0 dB, master 0 | Callback and request observed, latency unmeasured | [Silent track checks passed](phase-1.md) |
| 2026-12-28 · INFINIX X6873 · API 36 | Shizuku | YouTube Music, PUBG Mobile and 440 Hz fixture · route unconfirmed | Independent control and restoration on disconnect | Both apps played together, each independently adjustable. Tone restored on disconnect | User listening test, latency unmeasured | [Pass](phase-1.md) |

Use one row per action. Redact device identifiers, pairing material and unrelated packages. Extend coverage using the PRD section 9 matrix as features become available.
