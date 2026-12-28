# Phase 3 · Standalone ADB

**Experimental.** The physical-device acceptance gate remains open. Use an Android 13+ owner profile, a non-root shell and a build you trust. ADB authorization gives the authorized client broad power over your device. YAAMA uses it to launch a fixed audio helper. Keep pairing codes private.

## Pair on the phone

1. Install the debug app using the [build instructions](../README.md). Disconnect any current mixer session. In YAAMA open **Settings → Standalone ADB → Wireless**.
2. On a trusted Wi-Fi network, tap **Pair device**. Allow notifications for the code prompt. YAAMA opens Developer options.
3. Enable **Wireless debugging** and select **Pair device with pairing code**. Keep the dialog open. Pull down the notification shade and expand **YAAMA • Wireless pairing**. Tap **Enter code**, type the six digits and send. Keep your phone unlocked and your code private. Android's notification reply may show the digits as you type.
4. Tap the success notification to return to YAAMA. Tap **Start helper**. This separate action finds the current connection port and starts the audio helper. Confirm **Connected** in YAAMA and check **Diagnostics** for playback updates.

**Already paired?** Turn on Wireless debugging and tap **Start helper**. Use **Open Developer options** as a shortcut. No new code is needed while Android still trusts the saved key.

## If discovery or notifications are unavailable

- Pairing discovery expires after two minutes. Cancel it from YAAMA or the notification. Retry with a fresh code if the dialog expired.
- For manual pairing, use split screen with Android's pairing dialog. Choose **Enter manually**, enter the pairing port after the colon and the six digits, then tap **Pair this phone**. No notification permission is required.
- If **Start helper** cannot discover the connection port, choose **Enter manually** and use the port from **IP address & port** on the main Wireless debugging page. This is different from the temporary pairing port. Tap **Start with this port**.
- If your device blocks local ADB connections, use the computer procedure below.

## Computer-assisted startup

Install Android SDK platform-tools. Enable USB debugging, connect a trusted computer and approve the Android prompt after checking its fingerprint. An already authorized wireless ADB transport also works. Run `adb devices` and check the intended device shows `device`. If several are listed, set `ANDROID_SERIAL` to the intended serial. On the phone select **Standalone ADB → Computer → Wait for helper**. Within two minutes, run from the repository root in a POSIX shell or Git Bash.

```sh
./scripts/start-yaama.sh
```

Keep the terminal and transport open. The script launches the installed APK as UID 2000. No root, Shizuku installation, copied executable or permission grant is needed. Use **Disconnect and stop helper** before closing the terminal or unplugging USB. For wired headphones sharing the USB port, use on-device pairing or an authorized wireless transport.

## Stop and reactivate

Disconnect requests 100% for controlled players and ends the helper. Stop before switching backends. After sudden loss, restart affected playback if a level persists. Saved targets remain available offline. After reboot, Android background termination or loss of authorization, reopen YAAMA and tap **Start helper** again or rerun the computer procedure. Android can change ports when Wi-Fi or debugging restarts.

To revoke local pairing, disconnect and choose **Wireless → Forget pairing**, then forget YAAMA under Android's paired devices. Pair again if Android revoked the old authorization. Computer authorization is separate. Revoke it through Developer options when finished as appropriate. Disable debugging when no longer needed.

## Acceptance checklist

Use a non-root phone without Shizuku installed. Record model, API, route, setup method and Diagnostics player types. Keep codes, device serials and private logs out of reports.

- Run the computer command while the app is idle. Expect rejection. Open the wait window, cancel it and confirm a late helper is rejected. Start normally and verify the shell session and callbacks.
- Follow the [listening protocol](phone-test.md) with the standalone connection in place of Shizuku. Test both independent app levels at 100%, 30% and mute, unchanged Android media volume, multiple players, recreation in the background and unity on disconnect. Repeat with music and game apps that coexist. Record unsupported players separately.
- Interrupt the helper, check live rows and capabilities clear and verify saved targets remain. Reactivate and check reapplication. Test pairing, restart with the saved key, forgetting, revocation and wrong ports. Confirm no connection is claimed for a failed handshake.

## Verification record · 2026-12-28

Both checks used the computer script, UID 2000 and silent static PCM tracks. AudioFlinger L/R values describe player gains. These checks provide no listening result.

| Check | Android 13 emulator, API 33, no Shizuku | Infinix X6873, Android 16, API 36 |
| --- | --- | --- |
| Startup | Idle handoff rejected, explicit wait connected | Connected through an authorized wireless computer transport. Shizuku remained installed, with the ADB backend selected |
| Independent levels | Game at 71% measured −3 dB while both media tracks stayed at unity. Media at 30% measured −10 dB, then mute measured −∞ while game stayed at −3 dB | Both media tracks at 30% measured −10 dB while game remained at unity. Game at 70% measured −3.1 dB with media unchanged |
| Background | Playback recognized after switching apps | Recreated both media players in the fixture. Both measured −10 dB before reopening YAAMA. Diagnostics showed 23 playback updates, two media and one game player, all type 1 |
| Disconnect | All three returned to 0 dB. Media index stayed 5/15 | All three returned to 0 dB. Media index stayed 0/15 |
| Unexpected loss | — | Reconnected, reset both saved test rows to 100% and terminated only the YAAMA helper. The UI reported disconnected with a residual gain warning |

The emulator passed the Compose navigation smoke test after a System UI timeout during startup. These checks preceded the final handling changes for pending authorization and transport loss. A physical run with Shizuku uninstalled remains outstanding. Do not infer support from the earlier Shizuku results.

## Build and security review

The debug APK built, 19 local tests passed and lint completed with zero errors and 24 warnings. Eight warnings concern non-SDK reflection. Two flag the empty TLS certificate trust checks in libadb 3.1.1. The other warnings concern dependency and target versions. The app limits the library to loopback and uses Android's pairing-code exchange. A TLS connection alone cannot establish a mixer session. The helper must pass the separate Binder identity and protocol checks. When using manual entry, enter only the ports shown by Android. Reassess this dependency before distribution. See [decision 008](architecture.md) for the trust boundary and licensing notes.

A second emulator run verified that cancelling setup rejected a late helper and that a fresh explicit authorization connected afterward. The first on-device pairing attempt on the Infinix failed during TLS signing with a Keystore padding error. The key configuration was updated for Conscrypt's TLS signing operation, retaining a non-exportable key.

After installing the updated build, the tester confirmed successful on-device pairing and helper startup on the Infinix. A separate process check showed YAAMA's wireless client under the app UID, AudioHelper under shell and the mixer service in the foreground. The session was left connected. The silent gain measurements above used the computer bootstrap. The later fresh-data run below covers revocation, forgetting and key reuse after reboot.

## Automatic discovery checks · Infinix X6873

Android advertised three connection ports. Taking the first local advertisement failed to reconnect. After filtering unused local ports, **Start helper** connected using the existing key without any typed port or code. YAAMA showed Connected and the helper ran as shell. The manual connection field was available after disconnect. Forget pairing deleted the local key and restored the initial Pair device prompt.

The tester then confirmed pairing via the notification reply and connecting with **Start helper** on the updated build. No manual ports or split screen were required. The separate Android 13 emulator rerun for this update was interrupted by a System UI timeout during installation.

## Fresh-data listening test · Infinix X6873

The tester cleared YAAMA data and used standalone ADB with Shizuku installed and stopped. No issues were reported.

| Check | Tester result |
| --- | --- |
| First launch, backend selection, Developer options shortcut and notification permission | Pass |
| Automatic pairing port, notification code submission, automatic connection port, helper startup and UID 2000 | Pass |
| Independent 440 Hz and 880 Hz levels, unchanged system media volume, automatic reapplication and YouTube Music with PUBG Mobile | Pass |
| Multiple simultaneous players in one app | Pass. The tester confirmed both tones responded together |
| Disconnect restores volume, reconnect without manual input, saved levels and reconnection after reboot | Pass |
| Revoked authorization, forget pairing and re-pairing | Pass |

All reported listening checks passed. The PRD also requires a physical run with Shizuku uninstalled.
