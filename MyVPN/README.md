# MyVPN (Android, WireGuard)

A real WireGuard VPN client (official `wireguard-android` tunnel library) with a multi-server,
country-grouped list. No servers are built in — you import WireGuard `.conf` configs from any
provider (Mullvad, ProtonVPN, IVPN, Windscribe, your own VPS via PiVPN / wg-easy / Algo, …).

## Features

- **Connect / disconnect / switch servers live** — tap the big button, or tap another server
  while connected to switch without disconnecting. Live duration, ↓/↑ traffic, and the time of
  the last WireGuard **handshake** are shown; if no handshake arrives within 12s the app warns
  that the server is probably unreachable.
- **Import configs many ways** — multi-select `.conf` files (or a `.zip` of them), paste
  (incl. paste-from-clipboard), scan a QR code with the camera, import a QR from an image,
  or fetch a config from an **https** URL. Duplicates are detected and skipped.
- **Country-grouped server list** — files named `us-nyc-01.conf`, `de-berlin.conf`,
  `jp_tokyo.conf` … are grouped by country with flags. Search by name/country/endpoint,
  **Ping** a server's endpoint host, star **favorites**, rename / change country, delete.
- **Share / QR export** — show any config as a QR code for the official WireGuard app, or
  share it as text (with a private-key warning first).
- **Encrypted storage** — configs (which contain private keys) are stored in encrypted
  preferences; the app never backs them up (`allowBackup=false`).
- **Premium UI (v2.2)** — gradient glass design, animated dotted-globe connect orb with
  pulsing rings + checkmark animation, IP protection card (real public IP/location/ISP
  before and after connecting), bottom navigation (Home/Servers/Tools/Settings),
  premium server cards with latency pills and quality bars, system/light/dark themes
  with dynamic color and accent picker.
- **Smart connection** — ⚡ Quick Connect (pings all servers, connects to the fastest),
  auto-switch to the next-best server when a handshake doesn't complete, network rules
  (auto-connect on untrusted Wi-Fi, disconnect on trusted Wi-Fi, mobile-data-only mode),
  favorites & recent servers on Home, an Android **Quick Settings tile**, a **home-screen
  widget**, and one-tap DNS presets (Cloudflare/Quad9/AdGuard/Google/Mullvad).
- **Tools tab** — speed test (ping/download/upload gauge), leak test (IP change + real
  DNS servers in use), usage stats with a session chart, connection history, diagnostics
  log viewer with shareable report, a WireGuard **config generator wizard**, and
  **Mullvad one-click import** (registers a fresh device key via Mullvad's API and builds
  configs from their public relay list).
- **Premium UI 2.0** — live route map (your IP geo → server geo arc with moving pulse,
  distance in km), Nearby sort, gradient country banners, onboarding flow with sample
  server, alternate launcher icons, tablet two-pane server view, text-size/haptic
  settings, Hindi translations for core UI/widget strings.
- **Smarter automation** — server reputation scoring (handshake success/failure +
  latency history with sparklines; Quick Connect ranks by score), connect schedules,
  geofence home-radius rules, open-Wi-Fi warnings, clipboard config detection,
  Downloads-folder watch (SAF folder grant), favorite-server health alerts.
- **Tools++** — streaming-unlock checks (Netflix/BBC/Hulu/Disney+), IPv6 leak row in the
  leak test, per-server latency charts in server details, scheduled daily encrypted
  WebDAV backup, GitHub release update checker, What's-New dialog.
- **Power features** — Mullvad relays v2 (online/owned/DAITA badges, official port
  ranges + port picker, **multi-hop entry→exit configs**), per-server DNS/MTU/port
  overrides, raw config editor with live validation, share-sheet & file-association
  import, `myvpn://connect|disconnect|toggle` deep links, settings-only profile
  export/import (no keys).
- **Premium 3.0 (v2.4)** — live traffic graph + connection-stage animation + post-session
  server rating on Home, time-aware greeting/tips, country quick-pick chips, smart
  server scoring (handshake history + latency sparklines feed Quick Connect), schedules,
  auto-rotate, captive-portal handling with auto-reconnect, seamless redial after
  network-change errors, geofence home-radius rules, clipboard config detection,
  Downloads-folder watch, favorite health alerts, Connection Profiles + split-tunnel
  presets, Privacy Score, DNS benchmark, speed-test history, Best-speed mode,
  Connection Doctor, per-app traffic (Usage Access), streaming + IPv6 leak checks,
  per-server overrides, raw config editor, Mullvad relays v2 with multi-hop + port
  picker + optional preshared key, daily auto-refresh of free WARP servers, daily
  drives/WebDAV encrypted backups, settings-profile export/import, update checker,
  onboarding, Hindi UI strings, licenses & privacy pages.
- **Premium 4.0 (v2.5)** — reorderable Home sections, shareable “Protected” image card,
  first-connection confetti, personalized greeting, theme packs + glass slider + font
  picker, smart scoring with post-session 👍/👎 ratings, slowdown auto-switch, schedules,
  geofence + per-network profile auto-apply, remember-network prompt, panic wipe
  (Settings button, QS tile, `myvpn://panic`), data-cap alerts, Config Audit (A–F grades),
  Privacy Score history, IP timeline, port checker, scheduled speed tests, best-speed
  mode, Connection Doctor, per-app traffic, server-side hub_Conf generator + multi-peer
  builder, share-my-setup encrypted links, IPv6-only toggle, category split presets.
- **Settings**
  - Auto-connect on launch, and connect on boot (after reboot; needs one manual consent first)
  - Optional confirm-before-disconnect, **biometric app lock**, auto-switch toggle
  - **Kill-switch status**: shows the real system Always-On VPN / Lockdown state and opens
    Android's VPN settings where lockdown can be enabled
  - DNS presets/override, MTU override, endpoint-port preset (443/51820/53) applied at connect time
  - Split tunneling: all apps / only selected apps / selected apps bypass the VPN
    (`IncludedApplications` / `ExcludedApplications`)
  - **Subscription URLs with daily auto-refresh** (WorkManager; fetched servers replace
    previous ones from the same URL)
  - Export / import backups: plain JSON, **passphrase-encrypted** (AES-256-GCM), and
    **encrypted WebDAV sync** (payload is always encrypted before upload)
- Android 15/16 ready: targetSdk 35, current WireGuard tunnel library
  (`1.0.20260102`, 16 KB-page-aligned native libs), runtime notification permission handling.

## Build locally

You need JDK 17 and the Android SDK (platform 35). Then, from this folder:

```
gradlew assembleDebug        # Windows: gradlew.bat assembleDebug
```

APK lands in `app/build/outputs/apk/debug/app-debug.apk`.
Unit tests: `gradlew testDebugUnitTest`.

### Release signing (so updates install over previous versions)

Android only updates an installed app if the new APK is signed with the **same** key.
This repo uses one stable release key for local and CI builds:

- Locally it's `myvpn.keystore` + `keystore.properties` (both gitignored, kept on this PC).
  `gradlew assembleRelease` produces a signed `app/build/outputs/apk/release/app-release.apk`.
- In GitHub, the identical keystore is stored in the `KEYSTORE_BASE64`,
  `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` action secrets. The workflow
  builds the signed release when the secret exists, otherwise a debug APK.
- Never commit the keystore or `keystore.properties`. If you ever lose them, old installs
  must be uninstalled once before a new-key build can be installed.

## Build the APK on GitHub

Pushing to `main`/`master` (or running the workflow manually) builds the APK
(signed release when the signing secret is configured, debug otherwise), uploads it
as a workflow artifact, and publishes it to Releases as `MyVPN.apk`.
(Android will ask you to allow installs from your browser.)

## Project layout

Standard single-module Android project:

- `app/src/main/java/com/example/myvpn/MainActivity.kt` — Compose UI and workflows
- `…/VpnManager.kt` — drives the WireGuard `GoBackend`, exposes status/handshake/stats flows
- `…/ServerStore.kt` — encrypted config storage, country helpers, endpoint parsing, ping
- `…/ConfigEditor.kt` — DNS/MTU/split-tunneling rewrites of `[Interface]` at connect time
- `…/AppSettings.kt` — non-secret preferences (auto-connect, split apps, last server, …)
- `…/QrScanActivity.kt` — CameraX + ML Kit QR scanner
- `…/BootReceiver.kt` — connect-on-boot receiver
- `…/VpnTileService.kt` / `MyVpnWidgetProvider.kt` / `VpnToggle.kt` — Quick Settings tile,
  home-screen widget, and the shared toggle logic behind them
- `…/NetworkRules.kt` — Wi-Fi/mobile detection + trusted-network rules engine
- `…/IpInfo.kt` / `SpeedTest.kt` — public-IP lookup and Cloudflare speed test
- `…/Subscriptions.kt` — subscription fetch/parse/merge + daily WorkManager refresh
- `…/Mullvad.kt` — Mullvad device registration + relay list + config builder
- `…/EncryptedBackup.kt` / `WebDavSync.kt` — passphrase-encrypted backups + WebDAV sync
- `…/AppLog.kt` — in-app diagnostics log (Tools tab, shareable)
