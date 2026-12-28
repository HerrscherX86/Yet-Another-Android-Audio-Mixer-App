# YAAMA Phase 1 listening test

Keep this guide open on the computer while the phone is unplugged. The three apps are already installed on the Infinix. You can use wired earphones or the phone speaker. No computer commands are needed during the test.

For Phase 3, use the [standalone ADB setup](phase-3.md) in place of steps 1–3 below. Keep the authorized transport connected. If you need the USB port for earphones, choose a wireless transport. Record the selected backend in your results.

## 1. Check the connection

1. Check that Shizuku says it is running. Unplug the computer cable, connect your wired earphones and confirm the phone has selected them. Avoid rebooting.
2. Check Shizuku again. If it stopped, use Shizuku's **Start via Wireless debugging** instructions on Wi-Fi, or reconnect USB to restart it and test on the speaker. Do not continue until YAAMA connects.
3. Open **Yet Another Audio Mixer App**, tap **Connect** and check for **Connected**. Open **Diagnostics** to confirm shell UID 2000. An empty list is normal before playback.
4. Pause other audio. Check the media volume for this output. The speaker was at zero in the earlier test, and wired volume may be different. Start low with earphones out of your ears. Use **Home** or **Recents** to switch apps. Back can close a player.

## 2. Listen for independent control

1. Open **YAAMA • 440 Hz** and tap **Audible • one tone**. This is the lower note, identified as `id.my.f1zz.tones.media` in Diagnostics.
2. Switch to **YAAMA • 880 Hz** and tap **Audible • one tone**. This adds a higher note, labeled `id.my.f1zz.tones.game`.
3. Return to the mixer. Confirm there are two sliders. Set both to 100%. Adjust Android media volume only enough to hear both comfortably. Note its position and leave it fixed for this table. If anything is uncomfortable, stop immediately.

Each test app stops after **two minutes**. Tap its audible button again if needed. The two notes are an octave apart and may blend. The zero settings help you identify each one.

| Lower 440 Hz | Higher 880 Hz | What you should hear |
| --- | --- | --- |
| 100% | 100% | Both notes together |
| 30% | 100% | Lower note quieter, higher unchanged |
| 0% | 100% | Higher note alone |
| 100% | 100% | Both return |
| 100% | 30% | Higher note quieter, lower unchanged |
| 100% | 0% | Lower note alone |
| 100% | 100% | Both return |

Check the Android media slider again without moving it. Record what you heard separately from **Request sent**. A 30% setting is a gain target. There is no exact perceived loudness to match.

## 3. Check multiple players and recreation

1. Stop the 880 Hz app using **Stop**. In the 440 Hz app tap **Audible • two tones**. You should hear 440 and 660 Hz together.
2. Return to the mixer. One media slider should control both notes. Set it to 30%, then 0%. Look for **Request sent to 2** and listen for both notes to disappear.
3. Leave it at 0%. Reopen the 440 Hz app and tap **Audible • two tones** again. This creates new players. Return to the mixer without tapping Refresh. Check that the player IDs changed under Diagnostics and both notes stay silent after reapplication. Note any brief sound or delay.
4. Move the slider to 70% and confirm both return. Tap **Disconnect** while playing at a low system level. Expect both to return to full source gain and live sliders to disappear. Reconnect in the same app session and check whether 70% returns.
5. Set the target back to 100% and tap **Stop** in both test apps before trying other audio.

## 4. Check a music app and game

Start with low system volume again. Real audio may be much louder than the test tones. Play music, then open a game with continuous sound. Confirm both play together before adjusting anything. Use split screen if the game pauses when you switch apps and both apps allow it.

Reduce music to 30%, then 0%, while the game stays at 100%. Restore music to 100%, then repeat with the game. Check whether the other source and Android media level stay unchanged. If one app pauses automatically, record when it paused and mark the pair inconclusive. YAAMA cannot force apps to share audio focus.

### Quick check with YouTube Music and PUBG Mobile

Use a song and continuous PUBG lobby audio. With both playing, set YouTube Music to 0% in YAAMA. Only PUBG should remain audible. Restore YouTube Music to 100% and set PUBG to 0%. Only the song should remain audible. If the game stops playing when you switch to YAAMA, the missing game sound alone cannot prove that the slider worked.

### Repeat the disconnect check

At low system volume, start one audible 440 Hz tone. Confirm you hear it at 100%, move its YAAMA slider to 0%, then immediately tap **Disconnect** while the player is still running. The tone should return without restarting the player. Stop it afterward.

## 5. Finish and report

Return each active target to 100% at a comfortable system level, then disconnect and stop playback. Restore your preferred media level for the wired output. If a gain remains after a lost connection, stop and restart the affected player. You can reconnect the computer cable now.

If a slider is missing, first check that playback is still running. Note the connection state, playback update count and any unsupported or unmapped entries. Try **Refresh** once and report whether it helped. Do not report a pass based only on an on-screen request.

Copy this checklist into your reply. Use pass, fail or inconclusive and add any unexpected behavior.

- Output and Shizuku status after unplugging —
- Lower tone at 30% and 0%, higher unchanged —
- Higher tone at 30% and 0%, lower unchanged —
- Android media level before and after —
- Two players controlled together —
- Recreated players, any initial sound or delay —
- Disconnect and reconnect —
- Music app and game names, coexistence and independent changes —
- Missing rows, errors, or Refresh needed —
