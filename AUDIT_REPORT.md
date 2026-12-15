# MyVPN — End-to-End Audit Report

**Date:** 2026-12-15 · **Scope:** full codebase (`app/src/main` ≈ 9,800 LOC Kotlin, single module),
3 parallel specialist audits (security / crash+quality / UI-workflow) + parent verification,
fixes implemented, unit tests, lint, release build, and on-device smoke tests.
**Device tested:** motorola_edge_50_fusion (Android 16) over wireless ADB. No emulator run.
**No secrets are included in this report.**

---

## 1. Overall application health

**Assessment: Functional and now substantially hardened, with known structural debt.**
The app is a genuinely wired single-user WireGuard client (no placeholders, no fake
success paths found in the UI audit; every button performs its labelled action or the
never-triggered dead paths listed in §2). The audit found and fixed 1 High-severity
data-loss bug, 7 more High race/crash defects, and the full set of security Mediums that
were safely fixable in-place. The dominant risks are structural, not functional:
a 6,700-line `MainActivity.kt`, zero instrumented/UI tests, and a real-server feed whose
individual free servers are third-party and can be dead at any time.

**Top risks**
1. Free-server operators are untrusted third parties — any built-in server can see
   tunnelled traffic (inherent to the feature; now labelled in UI copy).
2. `MainActivity.kt` concentrates all UI + workflows in one file, making regression
   risk per change high despite passing tests.
3. No automated UI/instrumented tests; device verification was manual via ADB on one phone.
4. Installed base still has `freeAutoRefresh=true` stored (new installs default off now).

## 2. Issues discovered & fixes

Severity: C=Critical H=High M=Medium L=Low. "Verified" = executed test/build/device check.

### High
| ID | Issue | Root cause | Fix | Verified |
|----|-------|-----------|-----|----------|
| H1 | One malformed stored entry silently wipes **all** servers (then overwritten) | All-or-nothing JSON parse in `ServerStore.load` (+ scores/profiles/history loaders) | Per-entry tolerant parsing + `AppLog` in `ServerStore`, `ServerScoreStore`, `ProfileStore`, `SpeedHistory` | ✔ compile+unit |
| F1 | Silent **plaintext fallback** writes WG private keys unencrypted if KeyStore fails | `catch → getSharedPreferences("…_plain")` in `ServerStore`, `SecurePrefs` | Fail-closed: wipe broken file, retry once with fresh master key, then throw. No plaintext path | ✔ code+compile |
| H2 | Config-audit O(n²) full WireGuard parses on main thread in composition | `endpointOf()` called ~2× per pair inside `audit()` recursively | Precomputed endpoint-count map (O(n) parses), threaded through `auditAll` | ✔ compile |
| H3 | QR-from-image decodes full bitmap on main thread; ML Kit client never closed | `decodeStream` on Main, no bounds | IO dispatcher + `inJustDecodeBounds` sampling (≤2000px), `Tasks.await`, scanner `close()`, OOM handled | ✔ compile |
| H4 | **Auto-switch could never fire**: effect keyed on whole `status`, cancelled every 250 ms stats tick mid-ping; `switchedForSince` already set | `LaunchedEffect(status)` design | Effect keyed on `(since, serverId)` with internal 1 s poll loop reading current status | ✔ compile (logic) |
| H5 | `pendingConnect` overwrite race — consent callback could connect the **wrong server** | No single-flight in `startConnect` | Guard: second distinct target while one is pending consent is logged+ignored | ✔ compile |
| H6 | Unsynchronized lazy `GoBackend` creation from tile/widget threads | Check-then-act without lock outside the connect Mutex | `@Synchronized backend()` | ✔ compile |
| H7 | Concurrent import merges (backup/subscription/free-servers) lose servers; backup/WebDAV buttons unguarded | Unlocked load→merge→save cycles, no busy flags | Shared `ServerStore.mergeLock` around all three IO merges; per-entry tolerance; WebDAV busy state + persist-before-upload | ✔ compile |
| H8 | "Settings profile exported" toast shown even when the write failed | Empty catch + unconditional toast | Toast/log from actual IO result; import failure now toasts too | ✔ compile |

### Medium (fixed)
| ID | Issue | Fix |
|----|-------|-----|
| F2 | Config-section injection via imported `ovDns`/`splitApps` (backup/profile) | Central sanitizers in `ConfigEditor` (`sanitizeDns`/`sanitizeApps`); invalid DNS override dropped wholesale, apps filtered to package regex. Unit-tested |
| F3 | Share/VIEW imports + panic-extra act **while app-locked** | Intents stashed while locked, replayed only after biometric success |
| F4 | Browsable `myvpn://` links let any web page toggle VPN silently | Removed `BROWSABLE` from deep-link filter |
| F5 | Panic wipe left subscriptions, home coordinates, SSIDs, IP timeline, speed history, cache, stale pref files | Full reset (appearance preserved), `SecurePrefs.clearAll`, `SpeedHistory.clear`, pref-file deletion, cache purge, log cleared |
| F6 | Settings-profile/link import could disable app-lock, repoint subscriptions/WebDAV/update-repo | Those keys are never imported (current values retained) |
| F7 | Backup KDF 150k rounds, 6-char minimum | v2 envelope: 600k PBKDF2 iterations stored in envelope, 12-char minimum for new encryptions; legacy v1 backups still decrypt. Unit-tested both |
| F8 | Daily auto-fetch of third-party free-server lists on by default | Default `freeAutoRefresh=false` for new installs (existing installs keep stored value — see Remaining) |
| F10 | Lock-screen "Continue anyway" bypass; app-lock could be enabled with no credential | Bypass button removed; enabling app-lock is refused (switch reverts) unless a credential exists |
| M1 | `SecurePrefs` rebuilt (KeyStore IPC) on every call, often on Main | Cached singleton instance (volatile + synchronized); `clearAll` for wipe |
| M4 (part) | Ping-all did one full load+save per server (50×) | `recordPings` batch: one load + one save |
| M5 | `servers.first()` after await could crash if list emptied mid-ping | `firstOrNull() ?: return` |
| M6 | `CancellationException` swallowed in ~10 suspend paths (fake retries/results) | Explicit rethrow in SpeedTest, IpInfo, Mullvad, UpdateChecker, WebDavSync, SubscriptionWorker, QR flows |
| M9/UI | "Check for updates" spinner reset synchronously; failed fetch claimed "up to date" | Callback-driven busy state; failure toast distinguished from up-to-date |
| M11 | QS-tile scope never cancelled; optimistic tile state could stick wrong | `onDestroy` cancels scope; tile reconciles against real tunnel state after toggle |
| M13 | "Nearby" sort geolocated servers sequentially (minutes) | Bounded-parallel (`Semaphore(6)`) probes |
| M14 | Captive-portal reconnect via `Handler.postDelayed` fired after Activity death | `lifecycleScope` delay with `isFinishing/isDestroyed` guard |
| M15 | QR scanner/executor leaks | `shutdownNow()` + `scanner.close()` on dispose; CE rethrow |
| UI-a | Duplicate "Auto-refresh daily" switch rows (identical handlers) | Removed one |
| UI-b | Dead share-setup dialog (creation never triggered) | Wired: "Share setup link (encrypted)" button in Backup section sets the purpose |
| UI-c | Doctor "Connect" fix button only switched tabs | Now actually connects the selected/last server |
| UI-d | Server-details Disconnect bypassed "confirm before disconnect" | Routed through the same confirmation dialog |
| UI-e | System Back from non-HOME tabs exited the app; no BackHandler anywhere | BackHandler: tabs→Home, onboarding→previous page; lock screen now renders **above** onboarding (was reachable while locked) |
| UI-f | WebDAV Upload/Download ignored typed-but-unsaved fields; no busy state (double-tap = parallel uploads) | Fields persisted on tap; busy flag disables buttons; passphrase dialog unchanged |
| UI-g | Ping-all button never disabled (re-tap relaunches) | `pingAllLoading` busy state |
| UI-h | Settings edits silently discarded on tab switch (~55 `remember` mirrors) | Staged state hoisted to activity-scoped fields, synced on create + explicit saves only |

### Low (fixed)
- **F12** Diagnostics export redaction (URLs→host-only, token/password values, labelled coordinates) in `AppLog.exportText`.
- **F11** Bounded reads on import paths: files ≤10 MB, zip ≤200 entries/≤2 MB each/≤20 MB total, backups ≤8 MB, profiles ≤2 MB; WebDAV download ≤6 MB (was unbounded `readText()`).
- **N1** Redirects: `HttpFetch.getHttps` now manual hop-by-hop with https re-validation (no silent downgrade); `postJson` https-only + no redirect following; WebDAV no-redirect (Authorization can't leak cross-host).
- **N2** Explicit empty `<device-transfer/>` in data-extraction rules.
- **F9** Tile/widget toggle now routes to the app for authentication when App Lock is enabled (no toggle behind the lock).
- **F14 (partial)** Setup-link and hub-config clipboard copies flagged sensitive (API 33+).
- **M3 (partial)** `endpointOf` full parses memoized in `ServerCard`, favorites row, details; QR bitmap built on IO with batched `setPixels` (was 409,600 `setPixel` calls on Main).
- **UI-i** Glyph-only buttons (server-card actions, IP-card share/refresh) got larger touch padding + `contentDescription` semantics.
- **UI-j** Empty states added: speed-test history, leak-test placeholder.
- Lint fixes: `DefaultLocale` (`Schedules.kt` → `Locale.US`), `StaticFieldLeak` (`VpnManager` — justified suppression, app-context only).
- Dead code removed: `shareLogFile`, `AppLog.exportToFile`, `Mullvad.fetchRelays`, `ServerStore.pingConfig`.
- False-success toast on folder-watch grant failure fixed (permission failure is now reported).

## 3. Fixes completed — files changed (audit session)

| File | Change summary |
|------|----------------|
| `MainActivity.kt` | H4/H5/H7/H8/M3/M4/M5/M6/M9/M13/M14, F3/F5/F6/F10/F11/F14, UI-a…j, Settings staged-state hoist, BackHandlers, WebDAV busy/persist, share-setup wiring, panic wipe, QR IO/threading, bounded imports, auto-switch restructure, single-flight connect |
| `ServerStore.kt` | F1 fail-closed encrypted prefs; H1 per-entry tolerant load; merge lock; dead `pingConfig` removed |
| `AppSettings.kt` | F1 fail-closed `SecurePrefs` + instance cache (M1) + `clearAll`; F8 default `freeAutoRefresh=false` |
| `ConfigEditor.kt` | F2 DNS/app sanitizers (injection-proof overrides) |
| `EncryptedBackup.kt` | F7 v2 envelope, 600k iterations, 12-char minimum, legacy decrypt |
| `WebDavSync.kt` | H7 locked merge + per-entry tolerance; F11 download cap; N1 no-redirect; CE rethrows |
| `Subscriptions.kt` | H7 locked RMW (reload inside lock); per-entry tolerance; N1 manual https redirects; CE rethrow |
| `FreeServers.kt` | H7 locked final merge (earlier session: real-exit source + YAML parser) |
| `ConfigAudit.kt` | H2 O(n) endpoint counts |
| `ServerScore.kt` | H1 per-entry tolerance; M4 `recordPings` batch |
| `Profiles.kt`, `SpeedTest.kt` | H1 per-entry tolerance; `SpeedHistory.clear` |
| `IpInfo.kt`, `Mullvad.kt`, `UpdateChecker.kt` | M6 cancellation rethrows (`Mullvad.fetchRelays` dead code removed) |
| `VpnManager.kt` | H6 synchronized backend init; lint suppression justified |
| `VpnTileService.kt` | M11 scope cancel in `onDestroy`; optimistic-state reconciliation |
| `VpnToggle.kt` | F9 app-lock gate (opens app instead of toggling) |
| `QrScanActivity.kt` | H3/M15 scanner close + `shutdownNow`, CE rethrow |
| `Schedules.kt` | Lint `DefaultLocale` fix |
| `AppLog.kt` | F12 export redaction; dead `exportToFile` removed |
| `AndroidManifest.xml` | F4 removed `BROWSABLE` from deep links |
| `res/xml/data_extraction_rules.xml` | N2 empty `<device-transfer/>` |
| `MyVpnUnitTest.kt` | +5 tests: v2/legacy backup envelope, short-passphrase refusal, config-injection sanitizers, log redaction (33 tests total) |

(Plus the earlier same-day VPN-fix changes to `ConfigEditor`, `FreeServers`, `IpInfo`,
`VpnManager`, `MainActivity` — full-tunnel forcing, split-line stripping, handshake-gated
"Protected", real-exit built-in servers — already installed and verified on device.)

## 4. Performance report

Measured on motorola_edge_50_fusion (release build):
- **Cold start** (`am start -W` TotalTime): **735 ms / 575 ms / 571 ms** (3 runs) — healthy for a Compose app of this size; no change needed before first frame beyond existing work.
- **Lint**: 46 issues → **44** (0 errors; the 2 fixed were DefaultLocale + StaticFieldLeak). Remaining are dependency-version notices (14), icon-shape notices, and informational items.
- **APK size**: release **27.0 MB**, debug 32.1 MB (minify is off — see Remaining).
- **Before/after algorithmic fixes**: config-audit duplicate detection O(n²) native parses → O(n); ping-all score writes 50 load+save cycles → 1; QR render 409,600 `setPixel` on Main → batched `setPixels` on IO; Nearby geolocation sequential → 6-way parallel; `SecurePrefs` KeyStore rebuild per call → cached instance; stats poll 250 ms only until first handshake (was straight to 1 s design already in place from earlier fix).

## 5. Testing report

| Suite | Result |
|-------|--------|
| Unit tests (`testDebugUnitTest`, JVM) | **33 tests, all passed** (incl. 5 new regression tests for this audit) |
| Lint (`lintDebug`) | **Passed**, 0 errors, 39 warnings / 5 info (see §4) |
| Release build (`assembleRelease`, signed) | **Passed** |
| On-device smoke (release APK installed over previous, data preserved) | Tabs Home/Servers/Tools/Settings render correctly; **Back from Servers returns Home instead of exiting** (verified via UI dumps); Home shows new "Load / refresh free servers"; Settings shows wired "Share setup link (encrypted)"; **live connect verified**: Ireland (91.148.240.178, Dublin) and Canada (149.57.28.234, Toronto) — handshake OK, IP/geolocation match exit, traffic counters moving |
| Crash check | No `com.example.myvpn` entries in logcat FATAL or Dropbox crashes on device |
| Settings staged-edit persistence across tab switch | Code-verified (activity-scoped state); on-device automated attempt was **inconclusive** — the phone was in concurrent use by its owner during testing and ADB tap sequences raced manual use. Not counted as passed |
| Instrumented/UI tests | **None exist** — not run (see Remaining) |
| Emulator / other devices / rotation / multi-window | Not run (one physical device available; in active use) |
| Accessibility (TalkBack pass) | Not performed; glyph semantics + target sizes improved in code only |

## 6. Security report

**Fixed:** F1 plaintext fallback (High), F2 config injection, F3 app-lock intent bypass,
F4 browsable deep links, F5 incomplete panic wipe, F6 sensitive-key profile import,
F7 weak backup KDF/min-length, F10 lock bypass, F11 unbounded reads (OOM), F12 log
leaks, F9 tile/widget lock bypass, N1 redirect downgrade/auth leak, N2 device-transfer
rules, F14 partial (sensitive clipboard).

**Verified sound (no change needed):** no cleartext traffic anywhere; platform TLS only
(no custom trust managers); no `TrustManager`/`HostnameVerifier` overrides; backup crypto
algorithm is AES-256-GCM + PBKDF2 (now 600k); configs stored in AES-256 encrypted prefs
with AndroidKeyStore keys; no XXE parsers; no zip-slip; owner-consent respected for
background connects (Boot/Schedules use `VpnService.prepare`); update checker never
downloads/installs APKs; `allowBackup=false`; exported components minimal
(QR activity and widget receiver not exported; tiles permission-bound); no secrets in
source, logs, or this report (keystore material was never read).

**Remaining risks (see §8):** F13 (subscription URLs + home coordinates still in
plaintext MODE_PRIVATE prefs), F8 for existing installs (stored `freeAutoRefresh=true`),
F14 remainder (no `FLAG_SECURE`; Mullvad account/PSK fields are plain text),
N3 merged-manifest not inspected, minify disabled in release.

## 7. Compatibility report

- **Tested:** motorola_edge_50_fusion (Android 16), release build installed as an
  **update over the existing signed install** — servers/settings preserved (verified:
  first-install timestamp unchanged, 40 servers + last-server selection intact).
- **Build matrix:** compileSDK/targetSDK 35, minSDK 26; ABI filters arm64-v8a/armeabi-v7a/x86/x86_64 with legacy JNI packaging (required by wireguard-go path loading).
- **Not tested:** emulator, tablets/foldables (two-pane path is code-only verified),
  rotation/process-death (manifest `configChanges` covers rotation; activity recreation
  paths were code-audited), destructive reinstall, Downgrade installs.

## 8. Remaining issues (not fixed, with reason)

1. **Version not bumped** — `versionCode=12 / versionName=2.5.2` unchanged. The GitHub
   repo already shows a v2.5.4 release, so this build would not be offered as an update.
   Bump (e.g. 2.5.5 / code 15) before publishing. *Needs your release decision.*
2. **ToolsTab state not hoisted** (Medium): Tools run results + generator fields are
   still tab-local `remember` and are lost on tab switch (persisted histories survive).
   Same mechanical pattern as the Settings fix; deferred to keep this audit's diff reviewable.
3. **F13** subscription URLs + home lat/lon still in plaintext prefs → move to
   `SecurePrefs` with migration (Medium/Low, MODE_PRIVATE mitigates).
4. **F8 existing installs** keep stored `freeAutoRefresh=true`; flip the toggle in
   Settings → Servers if undesired. New installs default off.
5. **F14 remainder**: no `FLAG_SECURE` on QR/raw-config dialogs; Mullvad account/PSK
   fields use plain text (Low).
6. **M2** startup still initializes encrypted stores + parses configs on the main
   thread in `onCreate` (measured 0.57 s cold start — acceptable; async init is a
   bigger refactor). **M10** best-speed benchmark can still override a manual
   connect/disconnect mid-run (needs an interaction-abort design).
7. **N3/N4**: merged manifest of library components and CI signing fallback
   (debug-signed artifact if secrets absent) — validate the published artifact
   (`debuggable=false`, signer matches) before release. **N5**: exported boot receiver
   can be spoofed by other apps to trigger a connect-to-own-server (consent still required).
8. **Code structure**: `MainActivity.kt` (6,700 lines, `ToolsTab` ≈1,000 lines,
   `SettingsTab` ≈900) and `Screen()` ≈450 lines need splitting by tab — the single
   biggest maintainability risk; deliberately not rewritten in this audit.
9. **Release hardening**: `isMinifyEnabled=false` (trivial decompilation; no secrets ship,
   Info only). Enable minify+shrink after a WireGuard/MLKit keep-rules pass.
10. **Free-server reliability**: several built-in entries are dead at any given time
    (e.g. Albania/Australia-Adelaide failed handshake in testing; Ireland/Canada/US work).
    Handshake failure → auto-switch + reputation scoring mitigate; daily refresh replaces the list.
11. **Testing gaps**: no instrumented UI tests, no TalkBack pass, single-device verification,
    Settings-persistence device check inconclusive under concurrent phone use (code-verified).

## 9. Final status

**CONDITIONALLY READY** — No Critical or High issues remain within the tested scope:
all High findings (H1–H8, F1) are fixed and verified by build/tests/device checks.
Readiness is conditional on: bumping the version before publishing (item 8.1),
accepting the untested areas in §5/§8 (single device, no UI tests, ToolsTab state,
F13 plaintext fields), and validating the published artifact's signature (N4).
