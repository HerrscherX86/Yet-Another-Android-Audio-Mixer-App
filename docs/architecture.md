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
