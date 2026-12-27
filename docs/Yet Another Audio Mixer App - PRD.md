# Product Requirements Document — Yet Another Audio Mixer App

**Version:** 1.0 (initial specification)  
**Working abbreviation:** YAAMA  
**Platform:** Android phones and tablets, Android 13+ (API 33+)  
**Release intent:** Personal APK first; potentially public release later  
**Status:** Proposed requirements, not a claim of implemented or verified functionality

## 1. Product overview

Yet Another Audio Mixer App is a native Android audio management utility that gives users independent control over the volume of simultaneously playing applications, regardless of which app is currently in the foreground. It aims to offer a consistent mixer experience across Android brands where equivalent functionality is absent or inconsistent.

Example: a user plays Honkai: Star Rail while listening to YouTube Music. With the system media volume unchanged, they can set YouTube Music to 30% and the game to 100%, mute either app independently, and recall the same balance next time.

Unlike a foreground-app volume preset utility, YAAMA must adjust the underlying audio players of each selected application. It must not simulate per-app mixing by changing the common media stream each time the foreground app changes.

### Goals

- True independent attenuation of multiple supported media/game applications.
- A clean, native, modern Material 3 Expressive experience.
- No root requirement; support both Shizuku and standalone ADB setup.
- Convenient controls without replacing or intercepting the default Android volume panel.
- Reliable persistence, lifecycle management and transparent compatibility diagnostics.
- Local-first operation, without accounts, advertising, telemetry or cloud dependencies.

### Non-goals for v1

- Volume amplification above 100%, EQ, stereo balance, per-app output routing, audio recording, audio transcoding, or audio reinjection.
- Forcing audio focus coexistence when another app intentionally pauses or ducks playback.
- Controlling calls, emergency sounds, alarms, system alerts or other safety-critical audio.
- Root modules, custom ROM modifications, system-wide audio hooks or replacing SystemUI.
- Guaranteeing support for every ROM, player type or Android release.
- Play Store publication or monetization as a condition of the initial release.

## 2. Users and user stories

- As a gamer, I can balance music and game audio without leaving my game.
- As a listener, I can mute an app and restore its previous volume.
- As a multitasker, I can see currently playing apps and control each one separately.
- As a power user, I can search installed apps and set preferences before they start playing.
- As a returning user, I can keep my custom mix across app restarts and device reboots once the privileged backend reconnects.
- As a user of a phone without native per-app volume, I can choose the supported setup method and understand its limitations.
- As a privacy-conscious user, I can export my mixer settings locally without exporting credentials or audio data.

## 3. Product scope and priorities

All requirements in P0 and P1 are in scope for the initial complete personal-use release. P0 is the minimum functional mixer milestone; P1 follows once the engine is proven. P2 is optional future work.

| ID | Feature | Priority |
| --- | --- | --- |
| F01 | Shizuku setup, permission and connection management | P0 |
| F02 | Standalone ADB setup without requiring Shizuku installed | P1 |
| F03 | Detect active audio players and resolve their owning apps | P0 |
| F04 | Per-app volume slider, 0–100% | P0 |
| F05 | Individual mute and restore | P0 |
| F06 | Global Android media volume control | P0 |
| F07 | Persist per-app settings and automatically reapply | P0 |
| F08 | Search installed apps, including inactive apps | P1 |
| F09 | Floating mixer overlay | P1 |
| F10 | Quick Settings tile | P1 |
| F11 | User-defined named audio profiles | P1 |
| F12 | Compatibility checker and diagnostics | P0, expanded P1 |
| F13 | Local settings import/export | P1 |
| F14 | Automatic dark/light theme; manual override | P0 |
| F15 | Public release hardening and additional ROM validation | P2 |

## 4. Functional requirements

### F01–F02: Setup and privileged backend management

Provide an onboarding flow explaining why Android's normal media volume APIs cannot control other apps independently. Offer two setup paths.

**Shizuku mode (recommended first):**

- Detect whether Shizuku is installed and running; request its permission through the supported Shizuku API.
- Support Shizuku running under the ADB shell identity on a non-rooted device.
- Show guidance to start Shizuku if unavailable. Do not silently start or elevate privileges.
- Track permission revocation, service binding, binder death, disconnection and reconnection.

**Standalone ADB mode:**

- Work without the external Shizuku application. Use a purpose-built, shell-authorized helper implementing the same narrow audio control contract.
- Preferred UX: guide the user through Android Wireless Debugging and explicit pairing in the app using a maintained, compatible ADB client implementation. Provide computer-assisted ADB bootstrap as a documented fallback for development or devices where on-device pairing fails.
- Start the helper only after explicit authorization. Validate the helper's identity, protocol version and capabilities before accepting it.
- Prefer authenticated local IPC, restricting the helper to the intended app/client. Never expose a generic shell execution service, unauthenticated network listener, or arbitrary Binder forwarding API.
- Store pairing credentials securely in app-private storage; protect private keys where supported. Provide disconnect, forget pairing and stop-helper actions.
- ADB authorization or a one-time permission grant alone does not make the app a privileged system process. Validate the required audio calls in the actual shell context; do not assume they will work.
- Reboots, revoked debugging authorization and OS restrictions may require reactivation. Clearly explain this and retain preferences while disconnected.
- Standalone ADB helper startup, IPC, callback delivery and background lifetime must pass a real-device proof of concept before this mode is marked supported.

Only one backend owns the live mixer at a time. Changing backends must stop the old session or explicitly handle stale applied gains before reconciliation. Setup screens must accurately distinguish: not configured, permission denied, connecting, connected, limited capability, disconnected, and incompatible.

If neither backend is available, global media controls and saved settings remain available; live per-app controls must be labeled unavailable. No silent global-volume fallback.

### F03: Discover applications and audio players

- Subscribe to playback configuration updates and obtain an initial snapshot when authorized.
- Identify active media/game player instances; associate them with a package and Android user/profile using trusted process and UID information.
- Present one mixer row per application, even when it owns multiple playback instances.
- Show app icon, label, package name when useful, active/inactive status and controllability.
- Update the list when playback starts, stops, changes process or recreates an audio player.
- Unresolved, ambiguous or protected players must not be assigned to an arbitrary app; surface them in diagnostics. Exclude safety-critical audio usages and restrict control to the intended media/game scope.
- Distinguish a device with no active playback from a backend unable to enumerate players.

### F04–F06: Volume and mute controls

- Slider per app, range 0–100%, with numeric value and accessible increment/decrement.
- Volume is a **target linear gain multiplier**, not an SPL or perceived loudness percentage: 30% maps to 0.30 and 100% to unity gain. Never claim that 50% sounds half as loud.
- Apply the target to every eligible, currently active player owned by the app. Changing one app must leave other app targets and the global media volume unchanged.
- Mute sets the effective target to zero while preserving the most recent nonzero level. Unmute restores that level; moving a slider above zero unmutes.
- Provide an individual reset to default (100%, unmuted).
- Global slider controls the regular Android media stream through AudioManager and reflects physical volume button changes. It must not alter saved per-app targets. Actual output remains subject to player gain, system mixer, route and device behavior.
- Do not intercept volume keys, replace the OEM slider, or require accessibility access for this behavior.
- Display requested target separately from application status (applied/request sent, pending, partial, unsupported, disconnected). An IPC call returning successfully is not proof of an audible change; the API may not support readback.
- Coalesce rapid slider movements, but always deliver the latest value. UI should respond immediately to user input without blocking on IPC.

### F07–F08: Persistence and app management

- Key persistent records by package name plus Android user/profile identity, not transient PIDs or player IDs.
- Save volume, mute state and last nonzero volume locally; retain these values across process death, restart and reboot.
- Automatically apply the current target on new eligible playback instances while the engine is enabled and connected.
- Inactive apps may be edited in advance; show "applies when playback starts" rather than implying active control.
- All Apps screen: search by app name or package, filter active/adjusted/all, sort alphabetically, and reset entries.
- Use the minimum package visibility appropriate to the feature. If broad package visibility is necessary for the sideloaded build, document the reason and review Play policy before any public release.
- Handle uninstalled or renamed apps without crashing. Allow explicit deletion of stored records; do not apply stale PID mappings after process reuse.

### F09: Floating mixer

- Optional overlay opens on user request and is usable over other apps, including a landscape game.
- Compact panel with master media volume and active per-app sliders, mute controls and close action.
- Require explicit overlay permission only when enabling this feature. Provide a clear route to revoke it; never cover system permission dialogs or bypass overlay restrictions.
- Offer a draggable, dismissible launcher or open the panel directly from the Quick Settings tile when permitted. Respect screen insets, orientation, keyboards and display cutouts.
- Keep touch targets accessible; do not steal touches outside the panel.
- If overlays are blocked, offer the main app as fallback. The default system volume panel remains untouched.

### F10: Quick Settings tile

- Tile opens the compact mixer if available; otherwise launches the main mixer screen using the supported platform mechanism.
- Tile reflects service availability. Disconnected users receive a setup/reconnect action.
- Tile, overlay and main app share a single source of truth; changes are synchronized.
- Adding the tile is user-controlled. Support removal without disabling the main mixer.

### F11: Profiles

- Create, name, rename, duplicate, apply and delete named profiles (e.g., Gaming, Music, Default).
- Profile holds a snapshot of per-app targets and mute states; may include an optional master media volume target, off by default.
- Applying a profile updates all included apps immediately and stores settings for inactive apps. Unlisted app targets remain unchanged, and the UI explains this merge behavior.
- A user may save the current mix as a profile. Manual changes after application do not silently overwrite the saved profile.
- Show active/last-applied profile and distinguish a modified mix from the saved snapshot.
- No automatic profile triggers or schedules in v1.

### F12–F13: Diagnostics and portability

Compatibility screen shows Android API/version, manufacturer/model, backend, authorization state, capability checks, detected eligible players, mapping results, callback status, last request results and actionable recovery steps. Provide a user-initiated test that checks a selected noncritical app and restores its previous target afterward. Redact credentials, device identifiers and unnecessary app information from exported diagnostic logs.

Settings import/export:
- Use Android Storage Access Framework for a local, versioned JSON file; no broad filesystem access.
- Include mixer preferences, profiles and app targets. Exclude ADB keys, tokens, live PIDs, raw logs and audio.
- Validate schema, numeric ranges and file size before applying. Preview conflicts and allow merge or replace; require confirmation for destructive actions.
- Invalid imports must leave existing settings intact. Import settings for missing apps as inactive entries. Warn when user/profile identities cannot be mapped safely.

### F14: Theme and preferences

Follow Android light/dark theme by default. Provide System, Light and Dark options; support dynamic colors on compatible devices. Settings include backend selection, engine enable/disable, overlay settings, backup, diagnostics and About.

## 5. UX and visual direction

Use Jetpack Compose and Material 3 Expressive-inspired components (choose stable compatible APIs; use standard Material 3 fallback where expressive components are experimental). Distinct, polished interface, clean typography, rounded cards, large sliders, subtle transitions, restrained color and clear states. Avoid gradients or decorations at the expense of readability.

| Screen | Required content |
| --- | --- |
| Onboarding | Explanation, backend selection, connection steps, capability result |
| Mixer (home) | Media volume, active app rows, mute, reset, quick profile selector, connection indicator |
| All Apps | Search, filters, saved levels and inactive state, app detail/reset |
| Profiles | Named profiles, edit and apply actions, modified state |
| Settings | Backend, engine, overlay, theme, data portability, About |
| Diagnostics | Capabilities, player details, recovery suggestions, copy/export |
| Overlay | Compact synchronized mixer, quick close, fallback to full screen |

Primary navigation: Mixer, Apps, Profiles, Settings. Diagnostics reachable from Settings and connection error states. Support portrait/landscape, large font sizes, TalkBack semantics, minimum 48dp interactive targets, accessible contrast, and slider labels/values beyond color alone. Empty states must be actionable and never show fake active applications.

## 6. Technical design

### Recommended stack

| Layer | Choice |
| --- | --- |
| Language | Kotlin |
| UI | Jetpack Compose, Material 3, Navigation Compose |
| Architecture | Unidirectional state flow; ViewModels + repositories + testable domain layer |
| Concurrency | Kotlin Coroutines, StateFlow/Flow |
| Storage | DataStore (typed/versioned schema); Room only if justified by complexity |
| IPC | Narrow versioned interface (e.g., AIDL/Binder); authenticated local transport if required for ADB helper |
| Privilege | Shizuku API and separately bootstrapped shell helper |
| Tooling | Gradle Kotlin DSL, version catalog, Android Studio, Android SDK |
| Testing | JUnit, coroutine tests, Compose UI/instrumentation, physical devices |

Set minSdk 33. Choose compileSdk/targetSdk and pin compatible stable dependency versions after verifying current toolchain documentation. Use Java/Kotlin versions supported by the selected Android Gradle Plugin. Do not guess versions or depend on unmaintained hidden-API libraries without evaluation.

### Proposed audio engine (validate before committing)

Based on the supplied AppVolMgr reference, the candidate implementation is a direct per-player gain adjustment, not capture/replay:

1. In a suitably authorized execution context, query playback configurations using the AudioManager/audio service playback interface.
2. Read player identity, PID and UID where available; resolve process/package mappings using ActivityManager and PackageManager. Group eligible players by package and Android user; check ambiguity rather than assuming PID uniquely identifies an app.
3. Obtain the hidden player-control proxy and set the internal volume multiplier via the player proxy / IPlayer control path. Exact calls, signatures, caller identity and access permissions vary by API/ROM; verify against applicable AOSP source and the reference implementation.
4. Register a playback callback through an appropriately privileged path. Reconcile fresh player snapshots, remove stale handles, and apply saved gains only to eligible new players or changed targets.
5. On binder failure or service restart, invalidate handles, reconnect, refresh the snapshot and reapply current targets when safe.

Do not assume normal app-context calls return unredacted playback identities. Implement sensitive discovery/control on the shell-authorized side or via supported privileged Binder calls; verify identity propagation and callback registration. Keep non-SDK API declarations, adapters and compatibility checks isolated in the engine. AppVolMgr notes that this control path cannot read current player gain back; therefore display YAAMA's saved target, not an alleged measurement of OEM or other mixer state.

No additional audio capture, buffering or rendering pipeline is intended. This avoids introducing a capture/replay stage, but actual control latency and player coverage must be measured. Some direct/offloaded/native players may not respond, and OEM mixing utilities may overwrite the same gains.

### Architecture boundaries

Suggested modules/packages (start simple; split Gradle modules when useful):

- app/ui: Compose screens, navigation, overlay, tile, onboarding and ViewModels.
- domain: app identity, target gain/mute rules, profile application, capability and connection models.
- data: persistent preferences, profile repository, app catalog, JSON validation.
- engine-api: shared models and narrow backend operations (connect/disconnect, query capabilities, snapshot, observe playback changes, apply player gain, release).
- engine-android: shell-authorized playback reader, app resolver, player gain adapter, reconciliation logic.
- backend-shizuku: Shizuku permission/session and transport integration.
- backend-adb: explicit pairing/bootstrap and authenticated helper lifecycle; reuse engine logic rather than duplicate it.
- testing: fake backend, deterministic fixtures, unit/UI tests; fake mode must be explicit and must never be shipped as functional live control.

Data flow: UI action -> ViewModel -> desired-state repository -> serialized reconciler -> selected backend -> authorized engine. Playback events flow back to reconciler and shared state. Keep device-specific code behind interfaces; don't bind UI directly to hidden framework classes.

### State and lifecycle

A single engine coordinator owns live state. Use a serialized actor/mutex or equivalent for ordered gain application, backend switching and player updates. Use generation IDs to reject stale callbacks. Cache app labels/icons, not stale player proxies. Persist changes promptly and batch high-frequency writes.

Background auto-reapplication requires a live authorized session. Use an appropriate user-visible foreground service only when justified by Android's current service-type and start restrictions; do not misdeclare media playback service types. Document the ongoing notification if required and provide stop controls. Do not promise automatic service launch at boot; preserve settings and guide the user to restore authorization. Avoid constant polling and wakelocks; use event-driven callbacks and bounded retries.

On explicit engine disable/reset, attempt to return controlled live players to unity before releasing the session. Explain that this may supersede another mixer and that prior external gain cannot be reconstructed. If authorization is lost, do not claim gains have reset—some may remain until the player is recreated or the backend reconnects. Provide a visible recovery/reset action.

### Data model (conceptual)

- AppKey: packageName, user/profile key.
- AppVolumePreference: AppKey, targetPercent (0–100), muted, lastNonzeroPercent, modifiedAt.
- PlayerSession: transient player ID, PID, UID, resolved AppKey, usage, state, support/result.
- AudioProfile: stable UUID, name, version, map of AppKey to target/mute, optional global target.
- EngineState: backend selection, connection, capability set, last error, current generation.
- AppSettings: schema version, theme, overlay options, engine preference, last profile.

Use domain validation at UI, persistence, import and IPC boundaries. Never persist live player handles. Define migrations and default values.

## 7. Nonfunctional requirements and safeguards

- **Performance:** target visible slider response in the next UI frame; last gain request sent within 250ms under normal conditions, and newly detected eligible players receive saved gain within 1s of callback delivery (initial engineering targets, not promised device-wide results).
- **Stability:** no crashes or ANRs during rapid slider changes, player churn, orientation changes or backend loss. Reconnection retries must be bounded with useful errors.
- **Battery:** event-driven updates, no high-frequency background polling; test at least 30 minutes with background playback and compare baseline vs mixer. Document observed overhead.
- **Privacy:** no recording, audio contents, advertising SDKs, analytics, accounts or external transmission; network use limited to user-authorized local ADB pairing/connection when needed.
- **Privileges:** request only necessary permissions. Overlay and notification permissions are feature-scoped. Restrict IPC caller identity and allowed operations; validate payloads and lengths. Do not log pairing secrets, expose command execution or modify system partitions.
- **Accessibility:** TalkBack, accessible sliders, focus order, responsive layouts, readable text.
- **Compatibility:** graceful unsupported/partial states; no fake results. Test Android 13+ across API levels and OEM builds; do not advertise untested devices as confirmed.
- **License:** AppVolMgr is a technical reference, not a requirement to copy its UI or source. Check upstream and dependency licenses before incorporating code; preserve required notices and comply with applicable source-distribution obligations before release.

## 8. Implementation roadmap and phase gates

Build in order. Keep each phase buildable and commit-sized. P0 core validation is deliberately ahead of polished UI.

### Phase 0 — Project foundation and research

**Target:** Reproducible build and evidence-based engine design.
- Set up native Kotlin Compose app, Git, Gradle wrapper, version catalog, basic tests, README, and architectural decision log.
- Verify AOSP APIs/permissions for selected test Android versions, Shizuku shell context, reference approach and relevant licenses.
- Define engine contract, desired-state model and device test protocol.
**Passing conditions:** debug APK builds/installs; unit tests run; risks and API assumptions documented; no volume control claims yet.

### Phase 1 — Shizuku audio engine proof of concept

**Target:** Real independent per-app gain on a non-rooted physical device.
- Add authorized Shizuku connection, playback enumeration, app mapping, player gain updates and event callback.
- Minimal diagnostics screen and two app sliders. Use a music app and game that coexist, plus two controlled test players with distinct tones as a repeatable check.
**Passing conditions:** changing app A from 100% to 30% or 0% changes its audible output while app B and system media volume remain unchanged; app B can be adjusted independently; multiple players from one app are included; new player instances receive target; disconnect and unsupported cases are honest. Record phone/OS/player types and outcomes. If this fails, stop and investigate—do not proceed by mocking success.

### Phase 2 — Persistent mixer and core UI

**Target:** Usable P0 mixer.
- Implement repository, mute/restore, reset, global slider, shared state, theme, engine lifecycle and diagnostic statuses.
**Passing conditions:** restart preserves settings; mute/unmute restores correctly; global keys still show native panel; global media changes reflect in app; background playback auto-reapplies while connected; permission denial and binder death do not crash.

### Phase 3 — Standalone ADB backend

**Target:** Functional alternative without Shizuku installed.
- Spike secure pairing/bootstrap and shell-helper IPC with a minimal audio test. Build user flow, status handling, reactivation instructions and disconnect/forget controls.
**Passing conditions:** on a compatible non-rooted device without Shizuku, explicitly authorize via ADB and repeat Phase 1 tests using this backend; callback and privilege loss are handled; no generic shell endpoint, leaked credentials or falsely connected state. Document required reactivation and computer fallback. If on-device pairing is not viable, label that limitation and obtain user approval before reducing scope.

### Phase 4 — App catalog and profiles

**Target:** Prepare and recall mixes for active/inactive apps.
**Passing conditions:** search/filter apps; update inactive record then start playback and verify effective target; create/edit/apply/duplicate/delete profiles; unlisted app behavior matches spec; settings survive restart.

### Phase 5 — Floating mixer and Quick Settings

**Target:** Access mixer during gameplay without replacing Android's volume panel.
**Passing conditions:** tile opens correct UI; optional overlay operates in portrait/landscape on supported apps; permission denial falls back gracefully; app, tile and overlay share current values; normal volume buttons behave unchanged.

### Phase 6 — Import/export and diagnostics

**Target:** Portable configuration and troubleshooting.
**Passing conditions:** round-trip settings/profile export and import; malformed, incompatible or oversized files cannot corrupt settings; merge/replace behavior verified; capability statuses and redacted diagnostic export work; no credentials are included.

### Phase 7 — Compatibility, QA and personal release

**Target:** Reliable signed APK for personal installation.
**Passing conditions:** full release checklist completed; tested ROM/API/device support recorded separately from untested combinations; install/upgrade/reboot workflows documented; APK reproducibly builds; no placeholder live controls, critical crashes, secret logs or unresolved critical issues. Package README, license/attributions, known limitations and setup instructions. Public release is optional and requires separate review of permissions, policies, update distribution and licensing.

## 9. Acceptance test matrix

Record expected and actual results, device/OS, backend, app/player, route and pass/fail. Run shared engine tests under both backends where available.

| Test | Expected result |
| --- | --- |
| Two concurrent apps, set A to 30% | A attenuated; B and master unchanged |
| A at 70%, mute then unmute | A silent, then restored to 70% |
| A at 0%, move slider to 40% | Muted state cleared; A receives 40% |
| Global media slider / physical keys | Both apps follow media stream; individual targets unchanged |
| One app, multiple player instances | All eligible mapped instances receive target |
| Player recreated or track changes | Current target applied to new instance |
| Inactive app configured then launched | Saved level applied when eligible playback begins |
| Process exits or PID reused | No gain applied to unrelated app |
| App intentionally takes exclusive audio focus | Other app may pause; mixer does not promise coexistence |
| Unsupported/unknown player | Explicit limited/unsupported state; other apps unaffected |
| External OEM mixer modifies gain | YAAMA reports saved target, not unverifiable actual gain |
| Backend not installed / denied / killed | Live controls unavailable; preferences retained |
| Backend reconnect / reboot | Refresh and reapply after authorization; no false ready status |
| Engine stop / reset | Best-effort unity reset and correct residual-gain warning |
| Rapid sliders, app churn | Latest target wins; no crash, freeze or stale update |
| Apply named profile | Included targets updated; other values retained |
| Overlay revoked / tile removed | Main app works; native volume panel unchanged |
| Export then import / malformed import | Valid round-trip; invalid input makes no changes |
| Normal calls/alarms/system alerts | Not targeted by mixer |
| Wired, Bluetooth, speaker, route changes | Verify supported playback; report route-specific limits |
| Light/dark, landscape, TalkBack | Readable, operable controls and accessible names |

Minimum testing: API 33 emulator for UI; at least one non-rooted physical Android 13+ device (primary development phone), then other API levels and at least one distinct OEM skin when available. A successful emulator test is not sufficient evidence for real-device audio behavior.

For objective attenuation checks use controlled test apps producing separate frequencies at constant source gain and, where feasible, an external or approved measurement path. Subjective checks with YouTube Music and a game supplement controlled tests rather than replace them. Record whether requested gain is audibly effective and whether the other source remains unchanged.

## 10. Risks and open decisions

| Risk | Mitigation |
| --- | --- |
| Hidden API signatures or permissions vary | Per-version adapters, capability probes, isolate engine |
| ADB shell/helper cannot access required methods | Early real-device spike; explicitly limited mode, no silent fallback |
| OEM restrictions or native/offloaded players | Test matrix; report partial coverage; no universal support promise |
| New player briefly starts at default gain | Callback-driven reapplication; measure delay, disclose |
| Gain has no reliable readback / competing mixer | Separate desired target from result; avoid simultaneous mixer conflict |
| Backend or service killed in background | Clear disconnected state, bounded reconnect, retain settings |
| Work profile/shared UID ambiguity | Validate user/package association; skip unknown ownership |
| Public distribution constraints | Review hidden APIs, package visibility, ADB, overlays, FGS and licenses before release |

Open implementation decisions: exact ADB library and secure IPC transport, supported Android API/ROM adapter matrix, initial package/application ID, app icon/branding, and final version naming. Choose and record these during the relevant phase rather than inventing support in advance.

## 11. Instructions for the implementation agent

1. Read this PRD and inspect the existing repository before changing anything.
2. Implement only the requested phase; preserve working features and user workflow.
3. Start with the real audio feasibility gate, not a polished mockup. Investigate actual APIs, permission behavior and upstream source references.
4. Do not copy proprietary UI or blindly paste upstream code. Track licenses and decisions.
5. Use fake backends only for explicit tests/previews; production UI must accurately represent backend capability.
6. Prefer small coherent changes and testable boundaries. Avoid speculative frameworks and unnecessary dependencies.
7. Run the relevant build, lint/test commands and document results. Never claim a real-device test was run unless it was actually performed.
8. For every phase, report implemented requirements, changed files, commands/test outcomes, manual tests still needed, known limitations and recommended next phase.
9. If a phase gate fails due to platform restrictions, pause and explain the blocker with evidence. Ask before changing the privilege model, scope or release requirements.

## 12. Reference material

- AppVolMgr / VolumeManager (technical precedent, including per-player API approach and no gain readback): https://github.com/yume-chan/VolumeManager
- Shizuku API (Binder forwarding, UserService and ADB versus root privileges): https://github.com/RikkaApps/Shizuku-API
- Android audio output and stream handling: https://developer.android.com/media/platform/output
- AOSP framework source (validate against the release matching test device): https://android.googlesource.com/platform/frameworks/base/
- Android Debug Bridge documentation: https://developer.android.com/tools/adb
- Android developer documentation for platform-specific permissions, foreground services, Compose and package visibility: https://developer.android.com/

The above is a proposed design grounded in the reference approach. Backend support, permissions, API compatibility and actual audio behavior remain subject to implementation and testing.
