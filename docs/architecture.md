# Phase 0 decision log

## 001 · Keep the existing Android app

Keep the single Gradle module and application ID `id.my.f1zz.yaama`. Retain minimum API 33 and target 36. Compile against 37.0 because the original 36.1 build fails AAR metadata validation for Core 1.19.1 and Lifecycle Runtime Compose 2.11.0. [AGP 9.2 compatibility](https://developer.android.com/build/releases/agp-9-2-0-release-notes) covers API 37.0, Gradle 9.4.1, Build Tools 36.0.0 and built-in Kotlin 2.2.10. Match the Compose compiler plugin to Kotlin. Keep the existing daemon JDK 21 and Java 11 bytecode settings. The catalog pins the [Compose BOM](https://developer.android.com/develop/ui/compose/bom) and direct libraries.

The launcher has static content only. Introduce a ViewModel when there is state to own. No mock backend, privileged dependency, audio permissions, storage or background service in this phase.

## 002 · Keep intent separate from observations

`domain` holds immutable, framework-free values. Key by package and stable local Android user serial. Resolve the UID's user to its serial before mapping. Skip missing profiles and never transfer serials blindly between devices. A fresh preference means unity, unmuted, with an unset timestamp of zero. Zero requires mute, with a positive restore value (default 100). Muting a positive target preserves it. Gain is linear, with no amplification or perceived-loudness guarantee.

Future flow follows UI → ViewModel → desired-state repository → serialized coordinator → backend → authorized Android engine. Only preferences belong in versioned storage. Playback events and request outcomes flow back through shared state. No PID, proxy, generation or request outcome is durable.

## 003 · Narrow, session-scoped engine API

`engine.api.AudioEngine` defines the Kotlin boundary, version 1. A future authenticated transport must check the caller, protocol, lengths, numeric ranges and ownership independently. Never expose generic Binder forwarding or a command executor. Keep framework-specific adapters on the authorized side.

One coordinator owns one session. Assign a fresh generation on each connection, attach it to callbacks before the initial read, serialize refreshes and writes, and discard stale generations. Treat callbacks as invalidations. Refresh snapshots on changes, including changes during initial discovery. Recheck player ID, PID, UID, package, user, active state and usage against trusted live data before each request. Require an unambiguous intersection of running-process packages and UID packages in the correct profile. Exclude protected players, unresolved identities and everything outside media/game. Group every eligible instance under its owner.

An available empty list means discovery succeeded. Unavailable means no reliable enumeration. Capabilities report independently verified operations. A sent request does not confirm audible gain. Aggregate per-player failures as partial results. Coalesce rapid desired changes and deliver the latest. On disable or switch, attempt unity for controlled players before disconnect and release. On death invalidate handles immediately, warn about possible residual gains and refresh after bounded reconnect. External gains cannot be recovered.

## 004 · Candidate for the next feasibility gate

Start with a Shizuku UserService under ADB shell identity to contain non-SDK access and reuse engine code later. The [source review](engine-research.md) supports testing this approach. Real-device evidence is still required. Defer transport implementation, persistence, UI controls, release branding and standalone ADB choices to their roadmap phases. If the shell path fails, stop and record evidence before changing scope or privileges.

## 005 · Phase 1 Shizuku transport (supersedes 004)

The INFINIX X6873 accepted Shizuku authorization. A v13 UserService attempt failed in the server's bootstrap, before our service was constructed. Logcat showed `ShizukuServiceStarter` → `LoadedApk.makeApplication` → `makeApplicationInner:1536` → NullPointerException. The app timed out binding. See [upstream issue 1198](https://github.com/RikkaApps/Shizuku/issues/1198) and the [server implementation](https://github.com/RikkaApps/Shizuku-API/blob/a27f6e4151ba7b39965ca47edb2bf0aeed7102e5/server-shared/src/main/java/rikka/shizuku/server/UserService.java#L75). This limits the UserService design on this configuration.

Use the PRD's supported privileged Binder alternative under the same explicit Shizuku ADB authorization. The app checks server identity and routing permission. The private Android adapter uses ShizukuBinderWrapper for audio, process and UID package lookups and for the individual player's one-way gain request. The normal app retains its UID. No standalone helper, public Binder gateway or global hook. The protected Shizuku provider handles the initial Binder handoff. No broad package permission. Labels are optional when package visibility is limited.

The callback endpoint accepts only system UID and the expected playback dispatcher token and transaction. Android [13](https://android.googlesource.com/platform/frameworks/base/+/android-13.0.0_r1/media/java/android/media/IPlaybackConfigDispatcher.aidl) and [16](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/media/java/android/media/IPlaybackConfigDispatcher.aidl) define a single one-way method. Ignore the incoming list, conflate invalidations and re-query under the authorized identity. Registration and receiving an actual update are separate observations. The read path requires a started media/game player and a single matching package under the current PID, UID and profile. Each write resolves a fresh matching player. Class or method incompatibility should be reported explicitly.

The ViewModel keeps targets in memory, coalesces changes and serializes connect, refresh, apply and disconnect on an IO worker. Reconciliation skips unchanged successful requests and discards stale generations. Disconnect requests unity for still identifiable eligible players. Unexpected loss can leave residual gain. No persistence, background service, global controls or other Phase 2 work.

## 006 · Phase 2 ownership and persistence

A single application-scoped MixerRepository publishes immutable desired state synchronously and writes conflated snapshots through [DataStore Core](https://developer.android.com/jetpack/androidx/releases/datastore#1.2.1). One writer limits disk writes during a drag and always drains the final pending value. The UI and live coordinator use the same state. A hard kill before a pending write finishes can lose the latest edit. Read failures and write failures surface separately, with retry, without overwriting unreadable settings.

Version 1 in private no-backup storage holds the theme, wallpaper-color preference, engine opt-in and per-package/user-serial records. Each record holds percent, mute, last positive value and edit timestamp. The initial default is System, dynamic colors enabled, engine disabled and no overrides. No previous disk schema exists. Unknown versions are rejected. A later format must decode and migrate this version before changing the writer. PIDs, UIDs, app labels, player handles, master volume and authorization never enter this file.

MixerCoordinator owns one serialized engine session for the process. Player invalidations and target edits trigger conflated refreshes. Neither activity recreation nor navigating away ends the session. Losing the Binder clears live rows and request results, warns about residual gains and ends background work. After opt-in the visible activity can reconnect once when Shizuku is ready and authorized. No automatic permission request or background restart loop. Explicit disconnect clears opt-in and requests unity before releasing the session.

## 007 · Visible background operation and Android controls

A user-enabled session must receive playback callbacks while a game or music app occupies the screen. The non-exported non-sticky service uses [specialUse](https://developer.android.com/develop/background-work/services/fgs/service-types#special-use) on API 34+ with a declared subtype. YAAMA does not render audio. There is no boot receiver, polling loop or wake lock. Review this use case and the service declaration before any Play release. Notification permission is optional and requested only from the live session settings. If denied, Android may show the service only in Active apps. Disconnect remains available inside YAAMA. See [notification permission](https://developer.android.com/develop/ui/views/notifications/notification-permission).

The [AudioManager](https://developer.android.com/reference/android/media/AudioManager#setStreamVolume(int,%20int,%20int)) adapter reads the route's media range and current index. It observes settings and output changes while the UI is resumed, reads back writes and respects fixed-volume outputs. Setting the activity's volume control stream leaves key handling and the native volume panel to Android. The launcher intent query provides app labels and icons for normal launcher apps without QUERY_ALL_PACKAGES. Profiles inaccessible to the app use package names. No installed-app catalog is built.

Navigation Compose and DataStore are AndroidX libraries under Apache 2.0. Only Mixer, Settings and diagnostics ship in this phase.

## 008 · Standalone shell helper and authorization

Version 2 of mixer.dat appends the selected backend. Version 1 reads as Shizuku with existing targets and theme intact. ADB always requires a new user action to start. The same foreground service, coordinator, player reader, revalidation, gain reset and reconciliation logic serve both backends. Only the shell process uses direct framework Binder handles. The normal application retains its sandbox identity.

For the owner profile, the computer script or loopback client runs app_process against the installed APK. The helper checks UID 2000 and the package source path. Its initial provider call requires DUMP, shell caller identity and a pending one-shot setup window. The app verifies the synchronous callback's shell UID and PID, session generation, protocol and required feature flags. The helper limits requests to the installed package UID, registers for system playback changes and enumerates players before accepting a session. One-way callbacks carry invalidations only. The app queries fresh snapshots and reports redacted or unsupported active players as limited.

The interface accepts bounded player identities and integer percentages. Every request checks the live session and resolves the exact player again. Neither commands nor arbitrary Binder transactions are part of this interface. ADB shell is a trusted principal. Other already-authorized shell clients share that UID, so restrict computer access. Binder death invalidates the session. The helper attempts unity and exits when its client dies. Forced helper termination can leave gains in effect.

The private wireless client uses only 127.0.0.1 and numeric user-entered ports. A non-exportable Android Keystore RSA key and a private no-backup marker survive successful pairing. Pairing input is transient and masked. Unbinding ends the dedicated client process, including the library's cached TLS context. Forget deletes the local key. Android's authorization list must be managed separately.

Dependency review for development uses [libadb-android 3.1.1](https://github.com/MuntashirAkon/libadb-android/tree/3.1.1) under its Apache 2.0 option and [Conscrypt](https://github.com/google/conscrypt) 2.5.3. The transitive [spake2-android](https://github.com/MuntashirAkon/spake2-java) 2.2.1 POM declares LGPL 3.0. Before distributing binaries review source and relinking obligations, Bouncy Castle and native dependency notices and target-device compatibility.

## 009 · Wireless discovery and notification pairing

Only explicit setup and start actions trigger [Android network service discovery](https://developer.android.com/develop/connectivity/wifi/use-nsd). Android advertises [separate pairing and connection services](https://android.googlesource.com/platform/packages/modules/adb/+/HEAD/docs/dev/adb_wifi.md). YAAMA accepts a valid port only when an advertised address belongs to this phone. Discovery supplies a port only. A temporary loopback bind checks for unused stale ports without listening or sending any data. Both client operations remain on loopback. Start looks up the connection port again each time, with a ten-second discovery timeout. Manual entry remains available.

A private, short foreground service keeps pairing discovery alive while the user opens Developer options. It waits up to two minutes, revokes the reply action on service loss or cancellation and ends after one pairing attempt. The [direct reply](https://developer.android.com/develop/ui/compose/notifications/create-notification) uses a one-shot mutable PendingIntent with an explicit private destination and a fresh action identifier. Only the active notification may submit a reply. Lock screen visibility is secret, replies require unlock and the code is never echoed in a result. Pairing does not activate the mixer. Manual entry works without notification permission.
