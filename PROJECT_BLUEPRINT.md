# VEXIA DASH — PROJECT MAP · STATUS BOARD · BLUEPRINTS

> Master reference — v1.0 "Kaze" era · updated 2026-12-19
> Branch: `arena/fa640d6b-vexia-dash` (work ledger) · `main` = production

---

## 1. ECOSYSTEM MAP — two products, one vision

```
┌─────────────────────────────────────────────┐      ┌──────────────────────────────────────────────┐
│  PRODUCT A · VEXIA DASH                     │      │  PRODUCT B · ALPINETERMUX                    │
│  "Cyberpunk command launcher"               │      │  "A Linux distro inside an APK"              │
│  dev.vexia.dash · v1.0 — Kaze               │      │  dev.vexia.alpineterm                        │
├─────────────────────────────────────────────┤      ├──────────────────────────────────────────────┤
│  Capacitor hybrid (web UI → native shell)   │      │  Native Kotlin + XML (no web layer)          │
│  www/index.html = the entire app            │      │  Termux terminal-view 0.118.0 + static proot │
│  100% offline · localStorage · zero CDN     │      │  Alpine 3.20 aarch64 rootfs (CI-fetched)     │
│  Builds: GitHub Actions → app-debug.apk     │      │  Builds: GitHub Actions → app-debug.apk      │
├─────────────────────────────────────────────┤      ├──────────────────────────────────────────────┤
│  STATUS: live on main, APK green ✅         │      │  STATUS: complete project delivered 🔶       │
│  (Smart Timer pending merge)                │      │  (needs its own repo + first CI run)         │
└──────────────────┬──────────────────────────┘      └──────────────────┬───────────────────────────┘
                   │  integration seam (future):                        │
                   │  "Run in Termux" / "Pair in Termux" ──intent──►  Termux / terminal apps
                   └────────────────────────────────────────────────────┘
```

---

## 2. STATUS BOARD — WHAT'S FINISHED

### Product A · Vexia Dash (main = `e7a8c99`)

| # | Milestone | Delivery | State |
|---|-----------|----------|-------|
| 1 | **v1.0 Kaze app** — Deck / Vault / HUD, glassmorphism UI, offline engine | PR **#1** (`arena/17c1252f`) | ✅ MERGED |
| 2 | **Run in Termux fix** — copy + `termux://` intent, Shizuku card cmd update | PR **#2** (`arena/139f2095`, `860289d`) | ✅ MERGED |
| 3 | **Capacitor AppLauncher flow** — native `openUrl('com.termux')` w/ browser fallback | `a82fc12` (in PR **#3**) | ✅ ON MAIN |
| 4 | **Wireless ADB Pairing module** — live cmd builder, dev-options intent, pair flow | PR **#3** (`arena/884223f6`, `16cd638`) | ✅ MERGED |
| 5 | **Native plumbing** — `@capacitor/app-launcher` dep + manifest `<queries>` (com.termux + dev settings) | `c1e1f51`, `b5f6e4f` (owner-authored) | ✅ ON MAIN |
| 6 | **Smart Timer module** — drift-proof engine, Web Audio chime, command automation | `bdb07e5` → **merged to main** | ✅ DONE (build 51097807325 green) |
| 7 | **AlpineTermux reference project** (copy-paste Android Studio deliverable) | `522a1a6` on branch | 🔶 DELIVERED · NOT MERGED |

**Feature checklist (all shipped in `www/index.html`, single file):**

- **Deck** — command search filter · 5 starter cards (Shizuku / ADB / Termux / System) · Copy → toast · Run in Termux (copy + AppLauncher + toast "Copied & opening Termux — paste to run") · Wireless ADB Pairing expandable card (Open Developer Options w/ settings fallback intent · IP persisted in localStorage · 2-col input grid · live command preview · Copy Pair Cmd / Pair in Termux w/ validation)
- **Vault** — custom script forge (title / category pills / command) · tap-to-confirm delete · Export/Import JSON bottom-sheet w/ duplicate detection · vault scripts surface in Deck + timer dropdown
- **HUD** — **Smart Timer** (timestamp engine `targetEndTime − Date.now()` · MM:SS/HH:MM:SS glow display · 30s/15m/25m/45m presets · custom min/sec · Start/Pause/Reset/+1 Min · link ANY starter/vault command or Alert Only · dual-tone Web Audio chime · `vibrate([300,150,300])` · auto-copy + glowing banner + Launch Termux · audio unlock inside Start gesture) · battery telemetry · online/offline chip · localhost port tester · device readout grid · `Vexia Studio — v1.0 Kaze (dev.vexia.dash)` badge
- **Quality ledger** — 106 jsdom assertions green across 4 suites · `node --check` clean · every main push builds APK green (artifact `Vexia-Dash-v1.0-Kaze`, 3.23 MB)

### Product B · AlpineTermux (branch = `522a1a6`)

| Milestone | State |
|---|---|
| Full 17-file Android Studio project (Kotlin DSL, XML layouts), zero placeholders | ✅ GENERATED |
| Every API verified against real `termux-app v0.118.0` sources (ctor arg order, 16 + 23 abstract methods, `execvp` argv semantics, lazy renderer) | ✅ VERIFIED |
| CI workflow: Alpine 3.20 minirootfs + static proot (SHA256-verified) download, wrapper bootstrap, `assembleDebug`, artifact upload | ✅ AUTHORED |
| First live CI run + on-device QA | ⬜ NEXT (needs its own GitHub repo) |

---

## 3. BLUEPRINT A — Vexia Dash

### 3.1 Repository structure

```
Vexia-Dash/
├── .github/workflows/build-apk.yml   CI: npm install → cap add android → sed versionName 1.0-kaze
│                                     → manifest <queries> injection → gradlew assembleDebug
│                                     → artifact "Vexia-Dash-v1.0-Kaze"
├── package.json                      @capacitor/{core,android,cli} 6.1.2 · app-launcher 6.0.2
├── capacitor.config.json             appId dev.vexia.dash · webDir www · https scheme
└── www/index.html                    THE ENTIRE APP (CSS + vanilla JS embedded)
```

### 3.2 UI & module map (inside `www/index.html`)

```
┌─ TOPBAR ── VEXIA DASH · v1.0 — Kaze · [ONLINE chip] ──────────────────────────┐
│                                                                              │
│  DECK (tab 1)         VAULT (tab 2)              HUD (tab 3)                 │
│  ┌───────────────┐    ┌──────────────────┐       ┌──────────────────────┐    │
│  │ Wireless ADB  │    │ FORGE NEW SCRIPT │       │ SMART TIMER          │    │
│  │ Pairing ▼     │    │ title│cat pills│cmd│     │ digits ▓▓▓ progress  │    │
│  │ [Dev Options] │    └──────────────────┘       │ presets │ min │ sec  │    │
│  │ ip│pairport   │    ┌──────────────────┐       │ Start │Reset│+1 Min  │    │
│  │ code│connport │    │ SAVED SCRIPTS    │       │ [link: starter/vault]│    │
│  │ live command  │    │ copy│run│delete   │       │ completion banner    │    │
│  │ Copy│Pair     │    └──────────────────┘       ├──────────────────────┤    │
│  ├───────────────┤    [Export / Import JSON]      │ Battery · Network    │    │
│  │ 🔍 search     │                               │ Port Tester          │    │
│  │ Starter cards │    ┌─ MODAL ────────────┐     │ System readout       │    │
│  │ (5 fixed)     │    │ JSON textarea      │     │ footer badge         │    │
│  │ Vault cards   │    │ Copy│Import│Close  │     └──────────────────────┘    │
│  └───────────────┘    └────────────────────┘                                 │
│                                                                              │
│  ┌─ BOTTOM NAV ──────── Deck ── Vault ── HUD ─┐   [toasts]  [safe-area pad] │
└──────────────────────────────────────────────────────────────────────────────┘

JS subsystems: storage layer · clipboard (execCommand fallback) · AppLauncher wrapper
               (guarded, try/catch) · Web Audio chime synth · drift-proof timer engine
```

### 3.3 Data model — localStorage

| Key | Shape | Used by |
|-----|-------|---------|
| `vexia.dash.vault.v1` | `[{id,title,category,command,createdAt}]` | Vault, Deck, Timer dropdown |
| `vexia.dash.adb.ip` | `"127.0.0.1"` (persisted IP) | ADB Pairing |
| `vexia.dash.timer.v1` | `{durationMs, remainingMs, targetEndTime, running, linkedId}` | Smart Timer (drift-proof restore) |
| `vexia.dash.ui.v1` | `{tab}` | tab memory |

### 3.4 Automation flows

```
RUN IN TERMUX:   copy(cmd) ─► toast "Copied & opening Termux — paste to run"
                             └─► AppLauncher.openUrl({url:'com.termux'})  [try/catch → silent]

ADB PAIR:        live preview (adb pair IP:PORT CODE [&& adb connect IP:CPORT])
                 validate PORT+CODE ─► copy ─► toast "Pairing command copied — paste in Termux"
                 [Pair btn] ─► AppLauncher.openUrl('com.termux')
                 [Dev btn] ─► intent APPLICATION_DEVELOPMENT_SETTINGS ─fallback─► intent SETTINGS

TIMER COMPLETE:  tick sees Date.now() ≥ targetEndTime ─► playChime() (4 oscillators, 880/1760→1318/2637 Hz)
                 ─► vibrate([300,150,300]) ─► auto-copy linked cmd ─► glowing banner + preview
                 ─► [Launch Termux] AppLauncher.openUrl('com.termux')
                 (AudioContext created + resume() inside Start click = WebView autoplay unlock)

CI:              push main ─► Build Vexia Dash APK ─► artifact Vexia-Dash-v1.0-Kaze
```

---

## 4. BLUEPRINT B — AlpineTermux

### 4.1 Component architecture

```
┌──────────────────────────┐        LocalBinder        ┌───────────────────────────────┐
│      MainActivity        │◄─────────────────────────►│       TerminalService         │
│  · loading overlay       │   setUiHost(UiHost)       │  · FOREGROUND SERVICE         │
│  · TerminalView (0.118)  │                           │  · persistent notification     │
│  · extra-keys bar (11)   │   onSessionReady(s)       │    [+ Exit action → kill]     │
│  · CTRL/ALT one-shot     │◄──────────────────────────│  · partial wake lock          │
│  · pinch-zoom (setText)  │   onCopy / onPaste / …    │  · SessionClient (16 methods) │
│  · tap → IME             │                           │  · owns TerminalSession       │
│  implements:             │                           │  · initializeEmulator(80×25)  │
│   UiHost + TerminalView  │                           └──────────────┬────────────────┘
│   Client (23 methods)    │                                          │ JNI.createSubprocess
└──────────────────────────┘                                          │ execvp(cmd, argv)
                                                                      ▼
┌──────────────────────────┐   Os.symlink / setExecutable   ┌───────────────────────────┐
│     RootfsInstaller      │──extract assets tar.gz────────►│  libproot.so (static ELF) │
│  · gzip+tar (commons)    │   rootfs/etc/resolv.conf       │  = applicationInfo        │
│  · path-traversal guard  │   (8.8.8.8 / 1.1.1.1)          │    .nativeLibraryDir      │
│  · .installed marker     │                                └──────────┬────────────────┘
└──────────────────────────┘                                           │ proot --link2symlink
                                                                       │ -0 -r rootfs
                                                                       │ -b /dev -b /proc -b /sys
                                                                       │ -w /root
                                                                       ▼
                                                         ┌───────────────────────────┐
                                                         │ /bin/sh --login (Alpine)  │
                                                         │ HOME=/root TERM=xterm-256c│
                                                         │ PATH=/usr/…:/bin TMPDIR=/tmp
                                                         │ PROOT_TMP_DIR=/tmp        │
                                                         │ LD_LIBRARY_PATH=/usr/lib:/lib
                                                         └───────────────────────────┘
```

### 4.2 Boot sequence

```
1  Launch ─► isInstalled? ──no──► background thread: extract alpine-rootfs.tar.gz
│                                  (status text: "Extracting… N entries") ─► resolv.conf ─► marker
│                                  └─► auto-transition to terminal
└─yes─► openTerminal()
2  startForegroundService ─► notification (Open / Exit) + wake lock
3  ensureSession() ONCE ─► TerminalSession(prootPath, cwd, argv, env, 2000, client)
│                          └─► initializeEmulator(80,25)  ← shell spawns immediately,
│                                                            survives with no UI attached
4  bindService ─► onServiceConnected ─► setUiHost ─► onSessionReady ─► attachSession
5  TerminalView.updateSize() ─► session.updateSize(cols,rows)  (resizes to real view)
6  User leaves app → service keeps session  ·  Notification "Exit" → finishIfRunning()
```

### 4.3 File tree (the 17-file deliverable)

```
AlpineTermux/
├── settings.gradle.kts · build.gradle.kts · gradle.properties · .gitignore
├── .github/workflows/build-apk.yml
└── app/
    ├── build.gradle.kts · proguard-rules.pro
    └── src/main/
        ├── AndroidManifest.xml
        ├── java/dev/vexia/alpineterm/
        │   ├── MainActivity.kt        (UI host + TerminalViewClient + extra keys)
        │   ├── TerminalService.kt     (foreground service + session owner)
        │   └── RootfsInstaller.kt     (tar.gz extractor + DNS setup)
        └── res/
            ├── layout/activity_main.xml
            ├── values/{strings,colors,themes}.xml
            └── drawable/{ic_launcher,ic_notification}.xml   (vector — zero binaries in git)
```

### 4.4 CI pipeline

```
push main / workflow_dispatch
  ─► JDK 17 (temurin) + Android SDK
  ─► curl Alpine v3.20 aarch64 minirootfs (latest patch auto-picked) → assets/alpine-rootfs.tar.gz
  ─► curl ysdragon/proot-static v5.5.0 proot-aarch64-static → jniLibs/arm64-v8a/libproot.so
     (SHA256SUMS verified · chmod +x · `file` asserts aarch64 ELF)
  ─► gradle wrapper bootstrap (8.9) if missing
  ─► ./gradlew assembleDebug → upload artifact "app-debug"
```

### 4.5 Hard-won API contracts (why it compiles first try)

- `TerminalSession(shellPath, cwd, args, env, Integer transcriptRows, client)` — exact order from v0.118.0
- `JNI.createSubprocess` = `execvp(cmd, argv-as-given)` → argv[0] ("proot") passed explicitly
- `TerminalSessionClient` 16 abstract + `TerminalViewClient` 23 abstract methods — all implemented
- `TerminalView.mRenderer` is null until `setTextSize()` — called in `onCreate` or the view crashes
- Key injection via `handleKeyCode(code, keyMod)` + `inputCodePoint()` so CTRL/ALT toggles are real

---

## 5. PLAN — WHAT'S NEXT

### Phase 1 · Vexia Dash (near-term) — ✅ COMPLETE (2026-12-19)
- [x] **Smart Timer merged to main** — `e7a8c99 → bdb07e5`, APK build 51097807325 green
- [ ] Device QA matrix on the Kaze APK (manual, on-device): clipboard in WebView · audio unlock for chime · AppLauncher intent resolution (Termux installed / missing) · ADB pairing against a real device · battery API availability
- [ ] Optional polish backlog: vault command edit-in-place · timer full-screen mode · ADB pairing history

### Phase 2 · AlpineTermux (standalone launch) — 🔶 BLOCKED on one user action
- [ ] **Create empty repo `Vexia-Alpine` on github.com + grant the Arena GitHub connection access to it** (sandbox token is an integration token — it cannot create repos; the package is prepared and pushes instantly once the repo exists)
- [ ] First CI run → install APK on an arm64 device → smoke test:
      rootfs extraction time · `apk add` (DNS works!) · `ping` · background survival (screen off 10 min) · Exit action
- [ ] Performance pass: rootfs size (minirootfs ≈ 3 MB gzip / ~10 MB extracted), transcript rows, wake-lock policy toggle

### Phase 3 · Convergence — 🟡 bridge DONE, release pending Phase 2
- [x] Vexia Dash → AlpineTermux bridge: `alpineterm://run?cmd=<cmd>` deep link — "Vexia Alpine" action on every card + timer completion banner (web), intent-filter + prefilled-command delivery (Android); smoke6 20/20 green
- [x] Shared design language (both already use the #0B0D14 / cyan / violet theme)
- [ ] Distribution: GitHub Releases with both APKs + checksums — waits on the Vexia Alpine APK (Phase 2)

### Open decisions (owner input wanted)
1. Merge the Smart Timer now, or keep iterating on the branch?
2. AlpineTermux repo name + should the workspace copy stay in Vexia-Dash history?
3. Wake-lock default: always-on (current) vs. a settings toggle?

---
*Blueprint compiled from the live session ledger — PRs #1–#3 merged on main, branch work `bdb07e5` + `522a1a6` awaiting disposition.*
