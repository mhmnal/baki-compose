# Baki — current status

## Release — 0.162.0 (2026-12-24)

| | |
|---|---|
| Version | **0.162.0** |
| versionCode | **389** |
| APK | `dist/baki-compose-0.162.0.apk` · R8 · **8624388 bytes** |
| SHA-256 | `334cd0168fee7d324d539fec5980eb0d2b607853d3beae5a9170169c17aba2ab` |
| Tests | **403 tests, 0 failures** |
| Phone | **0.162.0 R8 installed on Nothing Phone 3a** |
| Desktop | **0.162.0 installed** |
| Handoff | `feat/0.162-calm-off-duty-today-hero` |

### Changed

- feat(today): calm off-duty Spent today Hero mode with cash cushion and operating-loss-only red mood

## Release — 0.161.0 (2026-12-24)

| | |
|---|---|
| Version | **0.161.0** |
| versionCode | **388** |
| APK | `dist/baki-compose-0.161.0.apk` · R8 · **8624388 bytes** |
| SHA-256 | `26d41056357214abba4e2d7aa8a75dae7236a41305e19bc3da61fb233df0c7d7` |
| Tests | **398 tests, 0 failures** |
| Phone | **0.161.0 R8 installed on Nothing Phone 3a** |
| Desktop | **0.161.0 installed** |
| Handoff | `feat/0.161-ops-safety-cents-backup-ux` |

### Changed

- fix(sync,money,backup): serialize /api/ops, restore server sealedRoutes, off-main PBKDF2, and exact UI netCents

## Release — 0.160.0 (2026-12-24)

| | |
|---|---|
| Version | **0.160.0** |
| versionCode | **387** |
| APK | `dist/baki-compose-0.160.0.apk` · R8 · **8624388 bytes** |
| SHA-256 | `dd7936889ef642e813274a2a416f2c51ba75c3f6e8108ae611096dc019326db8` |
| Tests | **393 tests, 0 failures** |
| Phone | **0.160.0 R8 installed on Nothing Phone 3a** |
| Desktop | **0.160.0 installed** |
| Handoff | `feat/0.160-sync-safety-kdf-tests` |

### Changed

- fix(sync): heal read-only Desktop settings sync, verify-lane isolation, dirty push race, and fresh-server merge timestamps
- feat(security): upgrade encrypted backups to salted PBKDF2-HMAC-SHA256 v2 and align Export/Desktop reserves to exact cents
- feat(verify): add live ephemeral-server E2E sync & PBKDF2 interop suite and end-to-end Android SQLCipher restore drill
- fix(export): preserve legacy CSV gross/payout formatting for release gate

## Release — 0.159.1 (2026-12-23)

| | |
|---|---|
| Version | **0.159.1** |
| versionCode | **386** |
| APK | `dist/baki-compose-0.159.1.apk` · R8 · **8624388 bytes** |
| SHA-256 | `c5b31bc225c7953a5bbbea626332aa5e85f5748887b01cac8ec214076cd4b606` |
| Tests | **388 tests, 0 failures** |
| Phone | **0.159.1 R8 installed on Nothing Phone 3a** |
| Desktop | **0.159.1 installed** |
| Handoff | `feat/0.159-hardware-proof-benchmarks` |

### Changed

- fix(android): preserve launcher intent for ActivityScenario and fix device test/perf scripts
- docs(perf): record Nothing Phone 3a 0.159.0 R8 benchmarks and 6/6 Android test proof

## Release — 0.159.0 (2026-12-23)

| | |
|---|---|
| Version | **0.159.0** |
| versionCode | **385** |
| APK | `dist/baki-compose-0.159.0.apk` · R8 · **8624388 bytes** |
| SHA-256 | `7e529ac7886a918e2f8df028441ddaf31c6dec6b8801d6d03b429ecac94d5d76` |
| Tests | **388 tests, 0 failures** |
| Phone | **0.159.0 R8 installed on Nothing Phone 3a** |
| Desktop | **0.159.0 installed** |
| Handoff | `feat/0.159-pure-cents-cleanup-docs` |

### Changed

- refactor(money): migrate aggregate and UI callers to exact integer cents
- refactor(ui): remove retired Week Close stubs and split MoreScreen into 3 modules
- docs: refresh README, PERFORMANCE live JVM benchmarks, and backlog triage

## Release — 0.158.0 (2026-12-21)

| | |
|---|---|
| Version | **0.158.0** |
| versionCode | **384** |
| APK | `dist/baki-compose-0.158.0.apk` · R8 · **8624388 bytes** |
| SHA-256 | `63af5f2f303adc2b2a36ae7d6a69931ae810e562b05fefb216fcb5cda9c1e931` |
| Tests | **387 tests, 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.158.0 installed** |
| Handoff | `feat/0.158-verification-benchmarks-polish` |

### Changed

- Release handoff.

## Release — 0.157.0 (2026-12-21)

| | |
|---|---|
| Version | **0.157.0** |
| versionCode | **383** |
| APK | `dist/baki-compose-0.157.0.apk` · R8 · **8624388 bytes** |
| SHA-256 | `6e9a2cfa5b281ceb1234092b00e179636fce797ecdb46d77ae3bdace69f7c54b` |
| Tests | **384 tests, 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.157.0 installed** |
| Handoff | `feat/0.157-architecture-pure-cents-docs` |

### Changed

- feat(money): add exact integer-cent accounting fields on ShiftMetrics and Statement
- refactor(ui): split DeskScreens, SummaryScreen, and App monoliths into focused modules
- docs: refresh BUGS.md, ACCESSIBILITY.md, and BACKLOG_TRIAGE.md for 0.157

## Release — 0.156.0 (2026-12-21)

| | |
|---|---|
| Version | **0.156.0** |
| versionCode | **382** |
| APK | `dist/baki-compose-0.156.0.apk` · R8 · **8624388 bytes** |
| SHA-256 | `b2ec17708b69c2ee5b467269f9b00d3c13f33c461d0fef107ef9823d00ceb330` |
| Tests | **382 tests, 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.156.0 installed** |
| Handoff | `feat/0.156-desktop-companion-upgrade` |

### Changed

- feat(desktop): persist workspace, Ctrl+K palette, truthful sync status
- feat(desktop): add ReservedFund & Driver Intelligence overview, DeskAudit week filter, and accessible text scaling

## Release — 0.155.0 (2026-12-21)

| | |
|---|---|
| Version | **0.155.0** |
| versionCode | **381** |
| APK | `dist/baki-compose-0.155.0.apk` · R8 · **8608004 bytes** |
| SHA-256 | `a79a6bd55e2195bdc4a1c40f2c6acf33e0dece96c6d708df4024474420e14f63` |
| Tests | **374 tests, 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.155.0 installed** |
| Handoff | `feat/0.155-sync-server-dr-hardening` |

### Changed

- feat(sync): explicit-null wire contract, field-level settings merge, opLog coalescing, HTTPS downgrade guard, and clean-install restore drill
- feat(server): field-level settings merge, timestamped TOMB_MAX eviction, route-bundled encrypted backups, and 26-test server suite
- fix(outbox): coalesce only prior store-replace snapshots while preserving durable entry ops

## Release — 0.154.0 (2026-12-21)

| | |
|---|---|
| Version | **0.154.0** |
| versionCode | **380** |
| APK | `dist/baki-compose-0.154.0.apk` · R8 · **8608004 bytes** |
| SHA-256 | `ab20d7092e16b85317b0a72a5574a73090fdb43ce6eaaf46283617f4c639d08a` |
| Tests | **347 tests, 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.154.0 installed** |
| Handoff | `feat/0.154-speed-lightness-overhaul` |

### Changed

- perf(ui): drop kyant backdrop capture, memoize variable fonts, fix scroll hero, add Compose stability config
- perf(startup): add AnalyticsCache, instant 90ms tabs, RepoPreloader cold-start warmup, and deferred housekeeping

## Release — 0.153.0 (2026-12-21)

| | |
|---|---|
| Version | **0.153.0** |
| versionCode | **379** |
| APK | `dist/baki-compose-0.153.0.apk` · R8 · **8640772 bytes** |
| SHA-256 | `81cf3bd04dee693455db9ce7c6021e363bcb80ff64165dfe87261de44bbc4422` |
| Tests | **344 tests, 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.153.0 installed** |
| Handoff | `feat/0.153-proper-aosp-wallpaper-and-sheet-blur` |

### Changed

- fix(frost): proper AOSP windowIsTranslucent BackgroundBlurDrawable and Compose GPU sheet blur

## Release — 0.152.0 (2026-12-20)

| | |
|---|---|
| Version | **0.152.0** |
| versionCode | **378** |
| APK | `dist/baki-compose-0.152.0.apk` · R8 · **8640548 bytes** |
| SHA-256 | `692abcc667b5fe4334e1b4a09069a4d6227743011399136a6bd45300a9d7e873` |
| Tests | **344 tests, 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.152.0 installed** |
| Handoff | `feat/0.152-instant-frost-frame1` |

### Changed

- fix(atmosphere): apply hardware frost before frame 1 and nudge SurfaceFlinger layout for Atmosphere and sheets

## Release — 0.151.0 (2026-12-20)

| | |
|---|---|
| Version | **0.151.0** |
| versionCode | **377** |
| APK | `dist/baki-compose-0.151.0.apk` · R8 · **8640548 bytes** |
| SHA-256 | `b9e9b37836d509880a24c3c39a2a545f975133ef23cac564efebc7000fd921a4` |
| Tests | **344 tests, 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.151.0 installed** |
| Handoff | `feat/0.151-hardware-wallpaper-frost` |

### Changed

- feat(atmosphere): use SurfaceFlinger FLAG_SHOW_WALLPAPER + hardware FLAG_BLUR_BEHIND on API 31+

## Release — 0.150.0 (2026-12-20)

| | |
|---|---|
| Version | **0.150.0** |
| versionCode | **376** |
| APK | `dist/baki-compose-0.150.0.apk` · R8 · **8640548 bytes** |
| SHA-256 | `593bf6bd183f69b91800c8d73cd6910ffe44ee26ac52ff6e164e3ffec567e965` |
| Tests | **344 tests, 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.150.0 installed** |
| Handoff | `feat/0.150-qs-frost-icon-widgets` |

### Changed

- feat(theme): match Android 17 QS deep frosted wallpaper glass and translucent card borders
- feat(icon): adopt Dynamic Color Material You adaptive launcher icon on API 31+
- feat(widgets): render Bricolage display hero amounts, fix Pebble ratio, and flatten Live Shift pill

## Release — 0.149.0 (2026-12-20)

| | |
|---|---|
| Version | **0.149.0** |
| versionCode | **375** |
| APK | `dist/baki-compose-0.149.0.apk` · R8 · **8640548 bytes** |
| SHA-256 | `18d56eaca2c1a747d50d88992c29b938d16e13db4fa828db07d80a4452e12bb1` |
| Tests | **344 tests, 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.149.0 installed** |
| Handoff | `feat/0.149-envelope-reserve-consolidation` |

### Changed

- feat(reserves): unify envelopes and reserves into ReservedFund with lossless migration
- feat(plan): consolidate Reserved section, Safe-to-Spend deduction toggle, and AddReservedFundSheet

## Release — 0.148.0 (2026-12-20)

| | |
|---|---|
| Version | **0.148.0** |
| versionCode | **374** |
| APK | `dist/baki-compose-0.148.0.apk` · R8 · **8607780 bytes** |
| SHA-256 | `fce88b223f6269f87213b460f80d5c4aa0fdc34489a2799d9eddd5645de5aadc` |
| Tests | **337 tests, 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.148.0 installed** |
| Handoff | `feat/0.148-pruning-live-cover-widget` |

### Changed

- refactor(prune): remove Payment QR feature and 3 redundant Android widgets
- feat(widget): add direct-action Start Shift and 1-tap Grab Cover on Live Shift widget and LiveCard
- refactor(review): prune phone settings clutter, server-synced backup nags, and manual Week Close ceremony

## Release — 0.147.0 (2026-12-20)

| | |
|---|---|
| Version | **0.147.0** |
| versionCode | **373** |
| APK | `dist/baki-compose-0.147.0.apk` · R8 · **8649300 bytes** |
| SHA-256 | `6d1db27027e592e82fab26f8b56d83d2bbe4a267c51833442c20670b797599c9` |
| Tests | **336 tests, 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.147.0 installed** |
| Handoff | `feat/0.147-splash-sheet-hd-map` |

### Changed

- fix(splash): hold Android 12+ dynamic splash until ledger opens and align StartupGate
- fix(sheets): add Android 17 frosted blur to BakiSheet and fix CentsField placeholder contrast
- feat(map): stream HD street-level OSM tiles on zoom with sleek strokes and + / - buttons
- fix(map): use MaterialTheme.shapes.extraLarge for zoom pill to satisfy DesignTokensTest

## Release — 0.146.0 (2026-12-20)

| | |
|---|---|
| Version | **0.146.0** |
| versionCode | **372** |
| APK | `dist/baki-compose-0.146.0.apk` · R8 · **8632916 bytes** |
| SHA-256 | `33278f578bf02bf35d91b8080ce17e6551996443260e5612d3e7b57fa2328810` |
| Tests | **334 tests, 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.146.0 installed** |
| Handoff | `feat/0.146-statement-parse-dsh-bridge` |

### Changed

- chore(bridge): add locked one-way Neon -> dsh automation bridge
- chore(bridge): wire deepseek-account patch overlay for headless bridge
- fix(ship): make --dry-run purely read-only by deferring mktemp
- fix(statements): parse split-column Grab PDFs, delivery net, and other payments
- feat(week-review): include standalone earnings and auto-posted statement extras in reconciliation
- chore(bridge): add --fresh session mode for lock-free handoffs alongside dsh web

## Release — 0.145.0 (2026-12-20)

| | |
|---|---|
| Version | **0.145.0** |
| versionCode | **371** |
| APK | `dist/baki-compose-0.145.0.apk` · R8 · **8632916 bytes** |
| SHA-256 | `d04b4e3c9465e5555f55e5ac4fa803c78943fa96307f61860c0e0600c3c02a81` |
| Tests | **330 tests, 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.145.0 installed** |
| Handoff | `feat/0.145-reliability-widgets-envelope-spec` |

### Changed

- fix(reliability): QrActivity async/tabs, Repo SQLite close & statement/commitment sync, Discovery IPv6/mDNS, Desktop polish, and server reserveTxns tombstones
- fix(widgets): harden remaining 4 widget XML layouts for large font scales and narrow bounds
- docs(plan): add Envelope + Reserve consolidation spec and refresh backlog

## Release — 0.144.0 (2026-12-20)

| | |
|---|---|
| Version | **0.144.0** |
| versionCode | **370** |
| APK | `dist/baki-compose-0.144.0.apk` · R8 · **8632916 bytes** |
| SHA-256 | `cda459e4dc02b255200a3bfd068889cd33ffaf733f25d07379bb98979aff8a0d` |
| Tests | **330 tests, 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.144.0 installed** |
| Handoff | `feat/0.144-dynamic-splash-system-craft` |

### Changed

- feat(android,theme): dynamic Color splash screen, exit dissolve, shortcut icons, recents color, and dynamic brand mark
- feat(design): AVD splash dot pop, continuous predictive back, M3E morph chips, and dynamic map tint

## Release — 0.143.0 (2026-12-20)

| | |
|---|---|
| Version | **0.143.0** |
| versionCode | **369** |
| APK | `dist/baki-compose-0.143.0.apk` · R8 · **8624164 bytes** |
| SHA-256 | `1866119b27df0e55a34351bb382609ebe8b21b87204169ca19870a2a75a917af` |
| Tests | **330 tests, 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.143.0 installed** |
| Handoff | `feat/0.143-contrast-desk-microfixes` |

### Changed

- fix(theme,desk): align high-contrast palettes to Braun Chalk & Carbon and polish desktop settings/shortcuts
- fix(ui): CentsField paste cap, Compare negative-zero, ObligationsTimeline month/keying, and read-only week swipe guard
- chore(workflow): add product preferences rule, preview.sh wrapper, refreshed backlog/QA checklist, and gate server tests

## Release — 0.142.0 (2026-12-20)

| | |
|---|---|
| Version | **0.142.0** |
| versionCode | **368** |
| APK | `dist/baki-compose-0.142.0.apk` · R8 · **8624164 bytes** |
| SHA-256 | `44d15e98040a22517dda839b63492617f9904c7d06884867b5e8eb5ff0f9ab38` |
| Tests | **329 tests, 0 failures** |
| Phone | **0.142.0 R8 installed on Nothing Phone 3a** |
| Desktop | **0.142.0 installed** |
| Handoff | `feat/0.142-bug-sweep-fixes` |

### Changed

- fix(core): Wave 1 critical data-loss, crash, mutex, and +Fare Option A fixes
- fix(domain): Wave 2 money math, statement parsing, cover, and date bugs
- fix(sync): Wave 3 server integrity, merge precedence, pairing, and outbox fixes
- fix(ui): Wave 4 phone interaction, state reset, read-only guards, and Bills header alignment
- fix(platform): Wave 5 Android widgets/services, crypto, export, audit, and desktop fixes

## Release — 0.141.0 (2026-12-18)

| | |
|---|---|
| Version | **0.141.0** |
| versionCode | **367** |
| APK | `dist/baki-compose-0.141.0.apk` · R8 · **8607892 bytes** |
| SHA-256 | `742759325a071fc37542bb796cdf9178c459e16f11300bc5c2fbab1744545db6` |
| Tests | **329 tests, 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.141.0 installed** |
| Handoff | `feat/0.141-m3e-fab-menu` |

### Changed

- feat(fab): redesign QuickActionsMenu as M3 Expressive floating pill FAB menu

## Release — 0.140.0 (2026-12-17)

| | |
|---|---|
| Version | **0.140.0** |
| versionCode | **366** |
| APK | `dist/baki-compose-0.140.0.apk` · R8 · **8607892 bytes** |
| SHA-256 | `7e7375a1aca428cc98299b001c07c63c7112577497cacb7975d422da5a8ecb3c` |
| Tests | **329 tests, 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.140.0 installed** |
| Handoff | `feat/0.140-flagship-craft-copilot` |

### Changed

- feat(craft,map): interactive phone route map, crosshair/Bezier charts, 10-lobe M3E FAB, spring odometer, A17 predictive back
- feat(copilot,server): spatial fare hotspots, deadhead & fatigue curve, cover spillover audit, real-pace car runway, /api/insights

## Release — 0.139.0 (2026-12-17)

| | |
|---|---|
| Version | **0.139.0** |
| versionCode | **365** |
| APK | `dist/baki-compose-0.139.0.apk` · R8 · **8575124 bytes** |
| SHA-256 | `0f2744fc5f03eb9f1832c20e1fddfed4f596ba61a09bef93c4fceb5c1c9867aa` |
| Tests | **325 tests, 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.139.0 installed** |
| Handoff | `feat/0.139-cockpit-copilot` |

### Changed

- fix(sync,cover,widgets): preserve reimbursedTolls/loggedAt/odo on server, honor coverAnchorMs, refresh all widgets
- feat(cockpit): 2-stage shift goal, Cover-Cliff advisor, live QR & pass-through tolls, GPS idle-trim wrap-up

## Release — 0.138.0 (2026-12-17)

| | |
|---|---|
| Version | **0.138.0** |
| versionCode | **364** |
| APK | `dist/baki-compose-0.138.0.apk` · R8 · **8542356 bytes** |
| SHA-256 | `20b9ee3bf51b0362a7fbd9bce31bd64a4c7ebcb275a5140bdd408cdbc86d6424` |
| Tests | **320 tests (316 app + 4 server), 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.138.0 installed** |
| Handoff | `feat/0.138-baki-server` |

### Changed

- feat(server): migrate baki-server into repo with per-route chunks, ETag, guards, /latest, /health, encrypted backups
- feat(sync): add X-Baki-Device, route ETag/delta cursor, LAN /api/latest banner, and Desktop server health card

## Release — 0.137.0 (2026-12-17)

| | |
|---|---|
| Version | **0.137.0** |
| versionCode | **363** |
| APK | `dist/baki-compose-0.137.0.apk` · R8 · **8542356 bytes** |
| SHA-256 | `42605d36ee02b948ff8a3673ec2ca25eddd61a7e1455947c140b7ce5958772fa` |
| Tests | **314 tests, 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.137.0 installed** |
| Handoff | `feat/0.137-pixel-craft-typography` |

### Changed

- feat(design): Bricolage Grotesque + Plus Jakarta Sans variable typography, playful Today primaryContainer hero
- fix(stats,routes): clean 30d route overlay, Douglas-Peucker waits, Material You Peak, <1% share
- polish(ui): Today 1-line bills strip, calm close buttons, compact Activity, dock fade, idle widget subtitle

## Release — 0.136.0 (2026-12-16)

| | |
|---|---|
| Version | **0.136.0** |
| versionCode | **362** |
| APK | `dist/baki-compose-0.136.0.apk` · R8 · **8189513 bytes** |
| SHA-256 | `c33da4c599a0123e6d6469db91d58cc42af13fad5e9ad1a971796167244f51a0` |
| Tests | **313 tests, 0 failures** |
| Phone | **0.136.0 R8 installed on Nothing Phone 3a** |
| Desktop | **0.136.0 installed** |
| Handoff | `feat/0.136-driver-intelligence-suite` |

### Changed

- feat(live): inline notification +Fare, back-date shift start, End-of-Shift Debrief, motion analyzer
- feat(stats,plan): Driver Rhythm card, bills shift-milestone, 1-tap batch payout clear
- feat(vehicle,fuel): Smart Fuel calculator and expandable Car Vault with Malaysian presets
- feat(routes): Moving vs Waiting breakdown and 30-day RM/hr route overlay in Stats

## Release — 0.135.0 (2026-12-16)

| | |
|---|---|
| Version | **0.135.0** |
| versionCode | **361** |
| APK | `dist/baki-compose-0.135.0.apk` · R8 · **8,156,745 bytes** |
| SHA-256 | `6c892e65d663564bfeeba988ba473fcd0c18edba1de6f89d409d935f87ab95fb` |
| Tests | **306 tests, 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.135.0 installed** |
| Design | Seamless LAN sync, QR pairing and cellular quiet mode |

### Changed

- 3-channel LAN discovery, Auto-safe network checks, typed 401 errors.
- Silent DHCP auto-heal, cellular quiet mode, JobScheduler Wi-Fi flush.
- Zero-dependency Desktop Sync QR, Show/Copy token and Android `baki://pair` flow.
- LAN classification, QR decode, auth and auto-heal tests.

## Release — 0.134.0 (2026-12-16)


| | |
|---|---|
| Version | **0.134.0** |
| versionCode | **360** |
| APK | `dist/baki-compose-0.134.0.apk` · R8 · **8,140,361 bytes** |
| SHA-256 | `1b3d00dce62a665ef72df83dfefbc4298b28cefe1a448ad609a5a1ccb04905a0` |
| Tests | **300 tests, 0 failures** |
| Phone | **Mobile install pending — Nothing offline, Pixel not connected** |
| Desktop | **0.134.0 installed** |
| Design | Native Light/Dark responsive widgets, Grab Cover clock anchor, Stats cleanup |

### Changed

- Widgets native Light/Dark and responsive 4×1…8×2 layouts.
- Grab Cover clock anchor.
- Removed WeekCloseCard from Stats.
- Includes all 0.133 emotional-IA work.

## Release — 0.133.0 (2026-12-15)


| | |
|---|---|
| Version | **0.133.0** |
| versionCode | **359** |
| APK | `dist/baki-compose-0.133.0.apk` · R8 · **8,141,034 bytes** |
| SHA-256 | `09e3c02ca5d5d72a4ebbaa278147c1ca6ec80b4d27e8f30bf58143674c04c9f6` |
| Tests | **299 tests, 0 failures** |
| Phone | **0.133.0 R8 installed on Nothing Phone 3a** (code 359); Pixel not connected |
| Desktop | **0.133.0 installed** |
| Design | Emotional IA: 3-tab nav, unified Activity, quiet Today |

### Changed

- Three-tab navigation.
- Unified Activity overlay.
- Stats monthly net and Plan cash truth.
- Quieter Today surface.
- Includes all 0.132 reserves and hero-settle work.

## Release — 0.132.0 (2026-12-15)


| | |
|---|---|
| Version | **0.132.0** |
| versionCode | **358** |
| APK | `dist/baki-compose-0.132.0.apk` · R8 · **8,157,418 bytes** |
| SHA-256 | `bf5b5b072969f092b07b90887c4a828d967f0d9930b662658ffd27bb95a4f3f1` |
| Tests | **297 tests, 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.132.0 installed** |
| Design | Reserves & Caps M3E consolidation, hero settle, shift-end goal split |

### Changed

- Settle HeroAmount on frame 1, A17 Live Update shift pill, Start shift shortcut.
- De-ghost Today–Spend shared hero, settle EasedMoney, sentence-case polish.
- Pre-checked shift-end savings goal split and Shifts Vehicle Pulse card.
- Reserves & Caps M3E ConnectedGroup and Edit monthly caps on Plan.

## Release — 0.131.0 (2026-12-14)


| | |
|---|---|
| Version | **0.131.0** |
| versionCode | **357** |
| APK | `dist/baki-compose-0.131.0.apk` · R8 · **8,141,034 bytes** |
| SHA-256 | `5a58d6ed34e18817dadf6f0e834b03f78b6e605ea9b79bb887954551b7f52163` |
| Tests | **296 tests, 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.131.0 installed** |
| Design | Unified obligations, installment builder, food-cap widget and App.kt split |

### Changed

- Unified Plan Obligations, demoted Week Close, A17 search pill, pruned InstrumentGrid.
- Installment builder, Quick Add recent amounts and Today bills pace.
- Money Bar food-cap fill bar and compact whole-RM widget formatting.
- Split App.kt into LiveShiftCard, SpendScreen, ShiftsScreen and MoreScreen.

## Release — 0.130.0 (2026-12-14)


| | |
|---|---|
| Version | **0.130.0** |
| versionCode | **356** |
| APK | `dist/baki-compose-0.130.0.apk` · R8 · **8,140,810 bytes** |
| SHA-256 | `4df1b3d506fa2297937bcb058e1922696709198ece9da5f6962316eebf38dea4` |
| Tests | **292 tests, 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.130.0 installed** |
| Design | Pixel-OS widget suite and live-shift progress capsule |

### Changed

- Extended `WidgetSummary` with safe-to-spend, food, and next-obligation fields.
- Upgraded Money Bar to a 4×1 Pixel Battery-style split capsule.
- Upgraded Live Shift to a 4×1 live break-even progress capsule.
- Added Today Pebble 2×2 and Daily Pulse 4×2 widgets.
- Dynamic accent theming and automatic refresh.
- Includes all 0.129.9 tactile, hero, widget and predictive-back work.

## Release — 0.129.9 (2026-12-14)


| | |
|---|---|
| Version | **0.129.9** |
| versionCode | **355** |
| APK | `dist/baki-compose-0.129.9.apk` · R8 · **8,111,353 bytes** |
| SHA-256 | `4d58065f582dee7483531aef1a17ee36d42011eed1a20b9af2e2fa476323ed12` |
| Tests | **292 tests, 0 failures** |
| Phone | **0.129.9 R8 installed on Pixel 8a** (code 355); Nothing not connected |
| Desktop | **0.129.9 installed** |
| Design | A17 tactile controls, unified contracting hero, widgets, predictive back |

### Changed

- Pixel LRA haptic compositions, BakiSwitch check-thumb and M3E press shape-morph.
- Unified contracting hero across Today, Spend, Shifts, Stats and Plan.
- LiveRoadTrack wave tapered into the centered lead dot.
- Pixel-matched dynamic home widgets and live-shift progress notification.
- Interactive Obligations Timeline rows and Android predictive back.

## Release — 0.129.8 (2026-12-14)


| | |
|---|---|
| Version | **0.129.8** |
| versionCode | **354** |
| APK | `dist/baki-compose-0.129.8.apk` · R8 · **8,110,961 bytes** |
| SHA-256 | `2916915fbf8d78ffbefd8e2997d974558864af3be5088e95a314d7a2f426703d` |
| Tests | **292 tests, 0 failures** |
| Phone | **0.129.8 R8 installed on Pixel 8a** (code 354); Nothing not connected |
| Desktop | **0.129.8 installed** |
| Design | Cached backdrop layers and spring Today Hero morph |

### Changed

- Cached backdrop grain/blur layers to cut recomposition cost.
- Smooth spring Today Hero expand/collapse.
- Includes all 0.129.7 grain and multicolor-nav work.

## Release — 0.129.7 (2026-12-14)


| | |
|---|---|
| Version | **0.129.7** |
| versionCode | **353** |
| APK | `dist/baki-compose-0.129.7.apk` · R8 · **8,110,961 bytes** |
| SHA-256 | `a49d7e227f74e0b0bebfa0b9428dbdf0a0f08afab6248977e2fe382c02421981` |
| Tests | **292 tests, 0 failures** |
| Phone | **Mobile install pending — no ADB devices enumerated** |
| Desktop | **0.129.7 installed** |
| Design | Backdrop grain, dark lift and multicolor active nav pill |

### Changed

- Subtle backdrop grain texture and slight dark lift.
- Tertiary green/blue multicolor active pill in floating nav.
- Includes 0.129.6 deep dark tint and debug-device delegation workflow.

## Release — 0.129.6 (2026-12-14)


| | |
|---|---|
| Version | **0.129.6** |
| versionCode | **352** |
| APK | `dist/baki-compose-0.129.6.apk` · R8 · **8,110,961 bytes** |
| SHA-256 | `97dbbb05516aa1ee3ceec9b2b3f8526611c51e554e46777540e11f97ce80a326` |
| Tests | **292 tests, 0 failures** |
| Phone | **0.129.6 R8 installed on Nothing Phone 3a** (code 352) |
| Desktop | **0.129.6 installed** |
| Design | Deep T20 `onPrimary` tint on dark surfaces |

### Changed

- Dark surfaces tinted with deep T20 `onPrimary` instead of pale T80 `primary`.
- Includes all 0.129.5 Android 17 luminous-surface work.

## Release — 0.129.5 (2026-12-14)


| | |
|---|---|
| Version | **0.129.5** |
| versionCode | **351** |
| APK | `dist/baki-compose-0.129.5.apk` · R8 · **8,110,961 bytes** |
| SHA-256 | `b0f2a974882e982e878b747bce9c52bcdf9031c59caf3994e5a463db732b8841` |
| Tests | **292 tests, 0 failures** |
| Phone | **0.129.5 R8 installed on Nothing Phone 3a** (code 351) |
| Desktop | **0.129.5 installed** |
| Design | Android 17 luminous tinted dark/light surfaces |

### Changed

- Android 17 luminous tinted dark and light surfaces.
- Includes all 0.129.4 Pixel-native hero and backdrop work.

## Release — 0.129.4 (2026-12-14)


| | |
|---|---|
| Version | **0.129.4** |
| versionCode | **350** |
| APK | `dist/baki-compose-0.129.4.apk` · R8 · **8,110,961 bytes** |
| SHA-256 | `782fbc3aa4518465fad4a9b8eadec3e2bfeb37b0fc388d66453ac375c91f84d8` |
| Tests | **292 tests, 0 failures** |
| Phone | **0.129.4 R8 installed on Nothing Phone 3a** (code 350) |
| Desktop | **0.129.4 installed** |
| Design | Pixel-native hero numerals, LiveCard surface, 92% backdrop scrim |

### Changed

- Pixel-native dark/light hero numerals.
- LiveCard surface.
- 92% backdrop scrim.
- Includes all 0.129.3 surfaceDim/primary-hero work.

## Release — 0.129.3 (2026-12-14)


| | |
|---|---|
| Version | **0.129.3** |
| versionCode | **349** |
| APK | `dist/baki-compose-0.129.3.apk` · R8 · **8,110,961 bytes** |
| SHA-256 | `bbc7d2f9bc4fe32c8cf1376221e68813a2b52be8e0fd6996b63736d09fd02be3` |
| Tests | **292 tests, 0 failures** |
| Phone | **0.129.3 R8 installed on Nothing Phone 3a** (code 349) |
| Desktop | **0.129.3 installed** |
| Design | surfaceDim backdrop and primaryContainer Today hero |

### Changed

- Dark/light backdrop anchored to `surfaceDim`.
- Today Hero moved to `primaryContainer`.
- Includes all 0.129.2 dynamic-color hardening and 0.129.1 motion work.

## Release — 0.129.2 (2026-12-14)


| | |
|---|---|
| Version | **0.129.2** |
| versionCode | **348** |
| APK | `dist/baki-compose-0.129.2.apk` · R8 · **8,110,961 bytes** |
| SHA-256 | `3d1089a28ce6b57816d71b4dbb7deaa756203fe467b5d80c54feb0d71c31c90c` |
| Tests | **292 tests, 0 failures** |
| Phone | **0.129.2 R8 installed on Nothing Phone 3a** (code 348) |
| Desktop | **0.129.2 installed** |
| Design | Luminance-safe Today Hero wash and 10-seed contrast coverage |

### Changed

- Luminance-safe Today Hero wash.
- Ten-seed `ColorContrastTest`.
- Includes all 0.129.1 Live Shift Hero and Weekly Review work.

## Release — 0.129.1 (2026-12-14)


| | |
|---|---|
| Version | **0.129.1** |
| versionCode | **347** |
| APK | `dist/baki-compose-0.129.1.apk` · R8 · **8,110,961 bytes** |
| SHA-256 | `2db2295bb9aa630aa3b8e4a08ded220a945902bac199e695f7c26aca1b4ef4eb` |
| Tests | **291 tests, 0 failures** |
| Phone | **0.129.1 R8 installed on Nothing Phone 3a** (code 347) |
| Desktop | **0.129.1 installed** |
| Design | Kinetic Live Shift hero and expressive Weekly Review |

### Changed

- Kinetic M3E Live Shift Hero with wavy track and payout pop.
- Expressive Weekly Review narrative summary and pace pill.
- Includes all 0.129.0 hero, chart, motion and obligations work.

## Release — 0.129.0 (2026-12-14)


| | |
|---|---|
| Version | **0.129.0** |
| versionCode | **346** |
| APK | `dist/baki-compose-0.129.0.apk` · R8 · **8,110,961 bytes** |
| SHA-256 | `8069c0d425451390995b394a254f84d8306b655f73421c25d5aa49045b477db9` |
| Tests | **291 tests, 0 failures** |
| Phone | **0.129.0 R8 installed on Nothing Phone 3a** (code 346) |
| Desktop | **0.129.0 installed** |
| Design | M3E hero contraction, charts, motion and obligations timeline |

### Changed

- Today hero scroll contraction and shared-hero de-ghosting.
- M3E chart overhaul and desktop audit plates.
- Sentence-case section labels; refreshed goldens.
- Retired `PixelFlatExperiment` and `InstrumentShape`; `extraLarge = 28.dp`.
- BakiSheet spring entrance, expressive goal-bar shape morph, empty/loading primitives.
- Chronological Obligations Timeline on Plan.
- Includes 0.128.8 commitments and audit hardening.

## Release — 0.128.8 (2026-12-13)


| | |
|---|---|
| Version | **0.128.8** |
| versionCode | **345** |
| APK | `dist/baki-compose-0.128.8.apk` · R8 · **8,094,577 bytes** |
| SHA-256 | `8bb6f02625d4a04a606db601722c802146d8399b0e27f49f689259baf95e39e1` |
| Tests | **288 tests, 0 failures** |
| Phone | **0.128.8 R8 installed on Nothing Phone 3a** (code 345) |
| Desktop | **0.128.8 installed** |

### Changed

- One-off dated commitments in Plan, separate from recurring bills and goals.
- Mark-paid creates a linked ordinary expense; remove is a soft delete.
- Commitments count against Safe to Spend only in their due month.
- Normalized SQLite/JSON/sync persistence; schema remains v4.
- Sync server preserves and merges commitments.

## Release — 0.128.7 (2026-12-12)


| | |
|---|---|
| Version | **0.128.7** |
| versionCode | **344** |
| APK | `dist/baki-compose-0.128.7.apk` · R8 · **8,094,577 bytes** |
| SHA-256 | `2ea1f638a96ff0779242ed84bb5ababfb878e2412e23f284ea79fb686190785e` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **284 tests, 0 failures** |
| Phone | **0.128.7 R8 installed on Pixel** (code 344) |
| Desktop | **0.128.7 installed** |
| Style tested | Bold, Bright, Soft · dark and light · Nothing dynamic seed |

### Changed

- Strict M3E color roles: primary actions, tertiary hero/FAB, neutral surfaces.
- Fixed semantic success token for income and covered states.
- 90% QS-style dark backdrop; calmer light scrim.
- Connected groups for receipts, shifts, bills, goals and settings.
- Scaled success-tested shared hero + scroll-revealed compact Today summary.
- Detached FAB restored; unified capsule rejected.

## Release — 0.128.6 (2026-12-10)


| | |
|---|---|
| Version | **0.128.6** |
| versionCode | **343** |
| APK | `dist/baki-compose-0.128.6.apk` · R8 · **8,061,809 bytes** |
| SHA-256 | `52b9619b972fc9fc8004791c21a25276aa9c772cbbbd2038f60d846321025e2b` |
| Tests | **279 tests, 0 failures** |
| Phone | **0.128.6 R8 installed on Pixel** (code 343); Nothing not connected |
| Desktop | **0.128.6 installed** |

### Fixed

- ANR/crash after launch/scroll: route crypto and sync were running on the main dispatcher.
- `BakiRepo.sync` and `pullRoutes` now run on `Dispatchers.Default`.

## Release — 0.128.5 (2026-12-10)


| | |
|---|---|
| Version | **0.128.5** |
| versionCode | **342** |
| APK | `dist/baki-compose-0.128.5.apk` · R8 · **8,061,809 bytes** |
| SHA-256 | `a0b14fd189fe407e0b8de04b1179d4505b0d40451c4f33886c00391a7ff5194b` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **279 tests, 0 failures** |
| Phone | **0.128.5 R8 installed on Pixel** (code 342); Nothing not connected |
| Desktop | **0.128.5 installed** at `~/.local/opt/baki` |

### Changed

- Final M3E polish: 3 dp card elevation, stronger tonal card tint, more opaque nav glass, desktop M3E naming.
- M3E canon and tonal hierarchy retained.

## Release — 0.128.4 (2026-12-10)


| | |
|---|---|
| Version | **0.128.4** |
| versionCode | **341** |
| APK | `dist/baki-compose-0.128.4.apk` · R8 · **8,061,809 bytes** |
| SHA-256 | `38816ac05890287dff474537fb4a8ab2d19af7cb2a532d2f1111c6f3538ca8cd` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **279 tests, 0 failures** |
| Phone | **0.128.4 R8 installed on Pixel** (code 341); Nothing not connected |
| Desktop | **0.128.4 installed** at `~/.local/opt/baki` |

### Changed

- Full M3E surface pass: flat heroes, 28 dp cards, 20 dp receipts.
- Sans typography; removed Plex Mono UI labels.
- Removed Braun board, cut, lime edge, seal, ticks, notches and dashed receipt rules.
- Rounded 8 dp accounting bars.
- Tonally tiered dynamic surfaces: solid hero, related card containers.
- Hue/chroma accent selection and flat color-monitoring experiment.
- M3E canon recorded in `DESIGN_LAW.md`; historical Braun notes retained.

## Release — 0.128.3 (2026-12-10)


| | |
|---|---|
| Version | **0.128.3** |
| versionCode | **340** |
| APK | `dist/baki-compose-0.128.3.apk` · R8 · **8.06 MB** (`8,061,809` bytes) |
| SHA-256 | `dce4e277d0439d251726c113095259f54d4c2ecfed8a635fc712cbfef3050e30` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **279 tests, 0 failures** |
| Phone | **0.128.3 installed on Nothing** (code 340); Pixel not connected |
| Desktop | **0.128.3 installed** at `~/.local/opt/baki` |

### Changed

- Added opt-in **Wallpaper Atmosphere**: literal wallpaper, cached Gaussian blur, Dynamic Color tint, light/dark scrims.
- Wallpaper changes refresh the Dynamic Color palette and background.
- Glass bottom sheets and glass alert dialogs over the atmosphere.
- Braun mode uses a Carbon/Chalk wash so the photo never competes with the matte instrument identity.
- Permission fallback is explained in Settings and via toast.
- Added Atmosphere preview modes.

## Release — 0.128.2 (2026-12-10)


| | |
|---|---|
| Version | **0.128.2** |
| versionCode | **339** |
| APK | `dist/baki-compose-0.128.2.apk` · R8 · **8.05 MB** (`8,045,425` bytes) |
| SHA-256 | `434cddcb24ded50254a375d59d70c48f51797a2b7a4ee70f407ef4861722de60` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **279 tests, 0 failures** |
| Phone | **0.128.2 R8 installed on Pixel** (code 339); Nothing not connected |
| Desktop | **0.128.2 installed** at `~/.local/opt/baki` |

### Changed

- Cash on Hand now uses the anchored cash figure on phone and desktop.
- `CashTruthBridge` cash line matches the anchored hero.
- Safe to Spend and Cash on Hand now share the same base.

## Release — 0.128.1 (2026-12-10)


| | |
|---|---|
| Version | **0.128.1** |
| versionCode | **338** |
| APK | `dist/baki-compose-0.128.1.apk` · R8 · **8.06 MB** (`8,061,809` bytes) |
| SHA-256 | `2b311d46f1ea1d497055624d80efa13f1fc03a43850c156debd2663aa8048c8f` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **279 tests, 0 failures** |
| Phone | **published, not installed** — ADB lost during install; install from `/dl` |
| Desktop | **0.128.1 installed** at `~/.local/opt/baki` |

### Changed

- Dynamic Color now survives High contrast: wallpaper palette retained with stronger text/outlines.
- Live Today cover no longer applies the fixed dark scrim in Dynamic Color.
- Added dynamic high-contrast preview modes.

## Release — 0.128.0 (2026-12-09)


| | |
|---|---|
| Version | **0.128.0** |
| versionCode | **337** |
| APK | `dist/baki-compose-0.128.0.apk` · R8 · **8.05 MB** (`8,045,425` bytes) |
| SHA-256 | `0e0308c62f36e8283b89a226db1d3da35945852f50ddcf014725a57876566e38` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **279 tests, 0 failures** |
| Phone | **0.128.0 R8 installed on Nothing** (code 337); Pixel on 0.126.1 test build |
| Desktop | **0.128.0 installed** at `~/.local/opt/baki` |

### Changed

- Floating nav and FAB lifted 14 dp, with content insets following measured dock height.
- FAB one-shot specular sweep, 300 ms at 16% alpha.
- Dock key press travel: 0.95 scale, 1 dp drop, M3E spatial spring.
- BakiSheet one-shot top seam, 460 ms at 34% alpha.
- Live cockpit glow driven by the existing road phase; fixed needle, dashes, ticks and pulse unchanged.
- Live glow is soft radial, right-to-left, live-only, stopped on pause/background/reduced motion.
- Updated live golden baseline, verified deterministic twice.

## Release — 0.127.2 (2026-12-09)


| | |
|---|---|
| Version | **0.127.2** |
| versionCode | **336** |
| APK | `dist/baki-compose-0.127.2.apk` · R8 · **8.05 MB** (`8,045,425` bytes) |
| SHA-256 | `c3c99afb50a83da9212de80a95db18a662297840eec0ced61cb15de577b394a7` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **279 tests, 0 failures** |
| Phone | **0.127.2 R8 installed on Nothing** (code 336); Pixel on 0.126.1 test build |
| Desktop | **0.127.2 installed** at `~/.local/opt/baki` |

### Changed

- Dynamic Color coverage previews for closed-week foil, sheet and snackbar.
- Desktop `VaultMastheadBoard` now uses dynamic `primaryContainer`/ink/edge under Dynamic Color.
- Braun desktop hero remains matte Carbon.

## Release — 0.127.1 (2026-12-09)


| | |
|---|---|
| Version | **0.127.1** |
| versionCode | **335** |
| APK | `dist/baki-compose-0.127.1.apk` · R8 · **8.05 MB** (`8,045,425` bytes) |
| SHA-256 | `d114ddaf73d836adb69fc152cbbf2b2514bd23e8cf3af3c86a344011e5d7ecbb` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **279 tests, 0 failures** |
| Phone | **0.127.1 R8 installed on Nothing** (code 335); Pixel untouched on 0.126.1 test build |
| Desktop | **0.127.1 installed** at `~/.local/opt/baki` |

### Changed

- Encrypted store now opens off the first composition, behind a static branded startup gate.
- Added a device-captured Android startup baseline profile: 2,268 app rules.
- AGP merged the profile into the R8 APK; validated startup at 183–232 ms / 5 janky frames in the local R8 validation build.
- Published-install startup measured 134 ms to first frame on Nothing.
- No new dependencies or macrobenchmark module.

## Release — 0.127.0 (2026-12-09)


| | |
|---|---|
| Version | **0.127.0** |
| versionCode | **334** |
| APK | `dist/baki-compose-0.127.0.apk` · R8 · **8.05 MB** (`8,045,425` bytes) |
| SHA-256 | `23f6f60419b08e69fab2a72e0b9ec702182bff0a2a598bd7be9c3e97a3a3a650` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **279 tests, 0 failures** |
| Phone | **not installed** — Pixel and Nothing remain on 0.126.1 steering test builds |
| Desktop | **0.127.0 installed** at `~/.local/opt/baki` |

### Changed

- Deterministic Dynamic Color preview fixture with light/dark modes.
- Test-only `LocalBakiDynamicSchemeOverride`; production uses platform Dynamic Color.
- Dynamic-aware Summary delta badge.
- Dynamic-aware `FoilSecurityStrip` face, ink, outline and LED.
- Dynamic-aware quick-entry signal LEDs.
- LiveCard adopts Dynamic Color through colors only: `primaryContainer` face, `onPrimaryContainer` ink, dynamic signal/badge/rail roles; layout and motion unchanged.
- Added a test-only LiveCard preview image.

## Release — 0.126.1 (2026-12-09)


| | |
|---|---|
| Version | **0.126.1** |
| versionCode | **333** |
| APK | `dist/baki-compose-0.126.1.apk` · R8 · **8.05 MB** (`8,045,425` bytes) |
| SHA-256 | `c2f7b683ff5293835252e9566373cd4bd28f5e6a3451871f1d5a92e462317b13` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **279 tests, 0 failures** |
| Phone | **0.126.1 R8 installed on Pixel 8a** (code 333); Dynamic Color verified |
| Desktop | **0.126.1 installed** at `~/.local/opt/baki` |

### Changed

- Steering: Hero Board now uses dynamic `primaryContainer`/`onPrimaryContainer` with Dynamic Color.
- Steering: dynamic seal ring, hairline and calibrated ticks.
- Steering: borderless tonal desktop cards.
- Steering: FAB harmonization.
- Release-blocking fix: hero ink now reads the board local **inside** `BakiCoverBoard` on Today, Summary and Spend/Shifts heroes, restoring contrast on light dynamic containers.
- `0.126.0` was superseded by this contrast fix.

## Release — 0.125.0 (2026-12-09)


| | |
|---|---|
| Version | **0.125.0** |
| versionCode | **331** |
| APK | `dist/baki-compose-0.125.0.apk` · R8 · **8.05 MB** (`8,045,425` bytes) |
| SHA-256 | `4bff0b66ae2618390355fd20f33e4918625549ad1b2c8501ad1bade11d643b1c` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **279 tests, 0 failures** |
| Phone | **0.125.0 R8 installed on Pixel 8a** (code 331); dynamic-color device check opened |
| Desktop | **0.125.0 installed** at `~/.local/opt/baki` |

### Changed

- Pixel Android 17 depth pass: frosted dock, living hero sheen.
- Tonal cards and Dynamic Color setting.
- Platform dynamic-color plumbing on Android and desktop fallback.
- Updated core screen goldens.

## Release — 0.124.0 (2026-12-08)


| | |
|---|---|
| Version | **0.124.0** |
| versionCode | **330** |
| APK | `dist/baki-compose-0.124.0.apk` · R8 · **8.03 MB** (`8,029,041` bytes) |
| SHA-256 | `69494479bd7bfbce40f9110b150041612a4bf898146ce7c1a106f81b46cdf622` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **279 tests, 0 failures** |
| Phone | **0.124.0 R8 installed** (code 330); Braun launcher icon checked |
| Desktop | **0.124.0 installed** at `~/.local/opt/baki` |

### Changed

- Braun launcher icon: Carbon plate, Chalk B and Signal Vermilion LED.
- Refreshed adaptive foreground/background/monochrome and round mipmaps.

## Release — 0.123.0 (2026-12-08)


| | |
|---|---|
| Version | **0.123.0** |
| versionCode | **329** |
| APK | `dist/baki-compose-0.123.0.apk` · R8 · **8.09 MB** (`8,090,593` bytes) |
| SHA-256 | `e17ac69516c4c3fd953e328969c8c953b4d901aac51f6f38ab7902b6a8531bce` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **279 tests, 0 failures** |
| Phone | **0.123.0 R8 installed** (code 329); Braun Quick Entry tray checked |
| Desktop | **0.123.0 installed** at `~/.local/opt/baki` |

### Changed

- Braun Quick Entry instrument selector tray.
- ET66 signal LEDs and numbered instrument rows for Spending, Income, Shift and Payment QR.

## Release — 0.122.0 (2026-12-08)


| | |
|---|---|
| Version | **0.122.0** |
| versionCode | **328** |
| APK | `dist/baki-compose-0.122.0.apk` · R8 · **8.09 MB** (`8,090,593` bytes) |
| SHA-256 | `0c16f9dce5b88293f9ca10292702f4a3f7fb4a0b810dead0783ecefb890eaaf6` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **279 tests, 0 failures** |
| Phone | **0.122.0 R8 installed** (code 328); Braun matte hero; idle settles to 0 |
| Desktop | **0.122.0 installed** at `~/.local/opt/baki` |

### Changed

- Braun Phase 6A: desktop panels, segmented keys, audit badges and buttons.
- Braun Phase 6B: Extended FAB, rail, matte Dock, sheets, snackbar and gauges.
- Braun Phase 6C: Carbon/Chalk Android widgets and launcher background.
- Refreshed golden screenshots.

### Note

A post-launch burst of ~273 frames / 4 s was measured once, then settled to 0 frames / 5 s. Watch this transient in future performance checks.

## Release — 0.121.0 (2026-12-08)


| | |
|---|---|
| Version | **0.121.0** |
| versionCode | **327** |
| APK | `dist/baki-compose-0.121.0.apk` · R8 · **8.09 MB** (`8,090,593` bytes) |
| SHA-256 | `062fedc75f16dbf11d681e49a3c26df84358dece74d3dfff43dd85d624ec5f71` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **279 tests, 0 failures** |
| Phone | **0.121.0 R8 installed** (code 327); Braun matte hero; idle ~1 frame / 4 s |
| Desktop | **0.121.0 installed** at `~/.local/opt/baki` |

### Changed

- Braun Phase 1: Chalk/Carbon theme, matte Hero Boards, Hardware Dock, ET66 Yellow FAB.
- Braun Phase 2: hairline receipts, instrument borders, calibrated gauges, LED parity.
- Braun Phase 3: Swiss/Rams calibrated charts and heatmaps.
- Braun Phase 4: geometric brand mark, card unity, Braun stamps and gauge fix.
- Braun Phase 5: final hardware/badge sweep.
- Matte hero boards replace the shader covers by design; no AGSL active on the hero.

## Release — 0.120.0 (2026-12-08)


| | |
|---|---|
| Version | **0.120.0** |
| versionCode | **326** |
| APK | `dist/baki-compose-0.120.0.apk` · R8 · **8.11 MB** (`8,106,977` bytes) |
| SHA-256 | `11e410da8cf8777ded0adb9a3700d6ae9738eafd9bf7cfdfd8a1eb4e8d73cc79` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **279 tests, 0 failures** |
| Phone | **0.120.0 R8 installed** (code 326); AGSL active; idle 0 frames |
| Desktop | **0.120.0 installed** at `~/.local/opt/baki` |

### Changed

- Dieter Rams matte Warm Carbon live cockpit.
- Calibrated vernier live road track and dynamic live hero.
- Updated live Today golden.

## Release — 0.119.0 (2026-12-08)


| | |
|---|---|
| Version | **0.119.0** |
| versionCode | **325** |
| APK | `dist/baki-compose-0.119.0.apk` · R8 · **8.11 MB** (`8,106,977` bytes) |
| SHA-256 | `a8a8f2f6d8c2cb0e1da8b87d0e3c9dddb4cdf9828ff49e8c5e2076a3f2dd5db9` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **279 tests, 0 failures** |
| Phone | **0.119.0 R8 installed** (code 325); `BakiBloom: AGSL active` |
| Desktop | **0.119.0 installed** at `~/.local/opt/baki` |

### Changed

- Split LiveCard into a kinetic Cover hero with animated road track.
- Added LIVE pulse, elapsed clock, net-so-far and break-even telemetry.
- Moved payout/break-even details into a flat Instrument plate.
- Updated live Today golden.

## Release — 0.118.0 (2026-12-07)


| | |
|---|---|
| Version | **0.118.0** |
| versionCode | **324** |
| APK | `dist/baki-compose-0.118.0.apk` · R8 · **8.11 MB** (`8,106,977` bytes) |
| SHA-256 | `4c148cd4e79321d72677044627fa7de07b7c04b8a4e131f63dcb72cf2a45b825` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **279 tests, 0 failures** |
| Phone | **0.118.0 R8 installed** (code 324); AGSL active; idle ~1 frame / 5 s |
| Desktop | **0.118.0 installed** at `~/.local/opt/baki` |

### Changed

- Added Sync real cash anchor with offset and anchored date.
- Added Settle bill dialog: custom paid amount or link an existing expense.
- Excluded `grabfee` expenses from bill links.
- Added link feedback and desktop cash-anchor parity.
- Added coverage for cash anchor, variable bill payment and unlinked expense ranking.

## Release — 0.117.0 (2026-12-07)


| | |
|---|---|
| Version | **0.117.0** |
| versionCode | **323** |
| APK | `dist/baki-compose-0.117.0.apk` · R8 · **8.09 MB** (`8,090,593` bytes) |
| SHA-256 | `2d3bf16461b302ff562573af9d03dce48a21b04388967ccab6928ea58a27a542` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **275 tests, 0 failures** |
| Phone | **0.117.0 R8 installed** (code 323); AGSL active; idle ~1 frame / 5 s |
| Desktop | **0.117.0 installed** at `~/.local/opt/baki` |

### Changed

- Fixed Plan bill outstanding amounts to use `Bills.due/unpaid`.
- Preserved Savings Goals and reserve baseline through merges.
- Sanitized RM goal input and fixed FundsSection padding/dividers.
- Eliminated double nested Liquid Glass backdrop pass; scoped the backdrop to tab content.
- Offloaded storage writes to `Dispatchers.Default`; coalesced background pushes and unblocked edit writes.
- Added PhaseThreeDataTest.

## Release — 0.115.0 (2026-12-07)


| | |
|---|---|
| Version | **0.115.0** |
| versionCode | **322** |
| APK | `dist/baki-compose-0.115.0.apk` · R8 · **8.09 MB** (`8,090,593` bytes) |
| SHA-256 | `9240016ee0b0075c15adda5004633d68b5ceb7b07f89a84c005859b1c087d725` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **274 tests, 0 failures** |
| Phone | **0.115.0 R8 installed** (code 322); AGSL active; Plan tab checked |
| Desktop | **0.115.0 installed** at `~/.local/opt/baki` |

### Changed

- Added Plan tab with Safe to Spend, Savings Goals, Bills, and Reserves & Caps.
- Moved More to the top-right Settings gear; Plan is the fifth phone tab.
- Added reserve baseline date and zero-fund reset.
- Added 1-tap Split shift action and Today upcoming-bill pill.
- Desktop Overview shows Safe to Spend and Savings Goals.
- Reduce motion bypasses the Liquid Glass refraction shader.

## Release — 0.113.0 (2026-12-07)


| | |
|---|---|
| Version | **0.113.0** |
| versionCode | **321** |
| APK | `dist/baki-compose-0.113.0.apk` · R8 · **8.07 MB** (`8,074,209` bytes) |
| SHA-256 | `c73c2146a818f7ac15ce8da115006d63c027b7801435f285d3d74f18df8f3459` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **274 tests, 0 failures** |
| Phone | **0.113.0 R8 installed** (code 321); AGSL active; idle effectively static |
| Desktop | **0.113.0 installed** at `~/.local/opt/baki` |

### Changed

- Added real Liquid Glass floating nav bar via Backdrop 2.0.1.
- Optical blur/refraction lens, caustic light and specular rim.
- Drag-to-scrub liquid lens between tabs.

### Performance note

- Idle: ~1 frame / 4 s.
- Tab-switch p50: **18 ms** (was 14 ms), GPU p50 9 ms, jank 7.74%.
- The glass material adds measurable tab-switch cost; idle rendering is still gone.

## Release — 0.112.0 (2026-12-07)


| | |
|---|---|
| Version | **0.112.0** |
| versionCode | **320** |
| APK | `dist/baki-compose-0.112.0.apk` · R8 · **8.06 MB** (`8,057,825` bytes) |
| SHA-256 | `cebdf8a72c34878b2cf179d809ddb6c4c7924d3beb734bea9b33eef3934a28d9` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **274 tests, 0 failures** |
| Phone | **0.112.0 R8 installed** (code 320); AGSL active; settled idle checked |
| Desktop | **0.112.0 installed** at `~/.local/opt/baki` |

### Changed

- M3E connected keycap dock with sliding selected pill and morphing squircle FAB.
- Unified Reserves & Caps model; compacted envelopes to warning pills.
- M3E motion springs for phone tab transitions.
- Archivo variable-width statement and shift-pay totals.
- M3E shapes, connected buttons, segmented Settings/Audit lists.
- Removed concave FAB shadowElevation to prevent a Skia crash.
- Corrected the stale nav geometry contract test for the FAB beside the dock.

## Release — 0.107.0 (2026-12-06)


| | |
|---|---|
| Version | **0.107.0** |
| versionCode | **319** |
| APK | `dist/baki-compose-0.107.0.apk` · R8 · **8.06 MB** (`8,057,825` bytes) |
| SHA-256 | `5f14438aed6386c385ddb7b59070c0f5020c989381455ce774f4994f2e1c11e0` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **274 tests, 0 failures** |
| Phone | **0.107.0 R8 installed** (code 319); AGSL active; idle 0 frames |
| Desktop | **0.107.0 installed** at `~/.local/opt/baki` |

### Changed

- Detached M3 Expressive floating nav pill.
- New scroll-collapsing Extended "Log / Expense / Shift" FAB above the dock.
- FAB rotates to close the quick-action menu.
- Updated UiContractTest for the detached FAB.

## Release — 0.106.0 (2026-12-06)


| | |
|---|---|
| Version | **0.106.0** |
| versionCode | **318** |
| APK | `dist/baki-compose-0.106.0.apk` · R8 · **8.06 MB** (`8,057,825` bytes) |
| SHA-256 | `f8c71b00ad1f46334b3dc39429e71cd682760e5202f4b1fc57f4c1b8aebccb73` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **274 tests, 0 failures** |
| Phone | **0.106.0 R8 installed** (code 318); AGSL active; settled idle 0 frames |
| Desktop | **0.106.0 installed** at `~/.local/opt/baki` |

### Changed

- Removed the redundant monthly net caption above CashTruthBridge on Phone Stats.
- Desktop Shift Yield vs Floor bars are now tappable to select a shift.
- Refreshed summary goldens.

## Release — 0.105.1 (2026-12-06)


| | |
|---|---|
| Version | **0.105.1** |
| versionCode | **317** |
| APK | `dist/baki-compose-0.105.1.apk` · R8 · **8.06 MB** (`8,057,825` bytes) |
| SHA-256 | `9883d174557b31ca73661470b4c9226ee3136e04aa03fb98c279870b01927021` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **274 tests, 0 failures** |
| Phone | **0.105.1 R8 installed** (code 317); AGSL active; idle 0 frames |
| Desktop | **0.105.1 installed** at `~/.local/opt/baki` |

### Changed

- Replaced the offset neon edge block with a 1.5 dp matte ink border.
- Quieted FoilSecurityStrip stipple density so mono banner text stays crisp.
- Refreshed Today and Summary goldens.

## Release — 0.105.0 (2026-12-06)


| | |
|---|---|
| Version | **0.105.0** |
| versionCode | **316** |
| APK | `dist/baki-compose-0.105.0.apk` · R8 · **8.06 MB** (`8,057,825` bytes) |
| SHA-256 | `06b40cffcb3f894c0486b187f384fcc5703b85fc7eb54b72e8eb8ffa9a20df7d` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Tests | **274 tests, 0 failures** |
| Phone | **0.105.0 R8 installed** (code 316); `BakiBloom: AGSL active` |
| Desktop | **0.105.0 installed** at `~/.local/opt/baki` |

### Changed

- Replaced continuous 20-second cover shader animation and UI-rate accelerometer tilt
  with static 1px stochastic stippled Botanical / Vault Prism shaders.
- Compressed Today cover/header spacing and added desktop Shift Yield vs Floor strip.
- Applied Archivo variable-width hierarchy on desktop money metrics.
- Release APK trimmed to arm64 and excludes unused BouncyCastle PQC resources.

### Performance verification

| Metric | Before | 0.105.0 |
|---|---|---|
| Today idle | 352 frames / 4 s, ~70% CPU | **0 frames / 4 s, ~0–4% CPU** |
| More idle | 0 frames | **0 frames** |
| Tab-switch p50 | 18 ms | **14 ms** |
| Tab-switch GPU p50 | 12 ms | **8 ms** |
| APK | 17.8 MB | **8.06 MB** |

Tab-switch jank remains around 6.4% during animated navigation; idle/rendering regression is fixed.

## Release — 0.103.0 (2026-12-06)


| | |
|---|---|
| Version | **0.103.0** |
| versionCode | **315** |
| APK | `dist/baki-compose-0.103.0.apk` · R8 · 17.00 MB (`17,823,637` bytes) |
| SHA-256 | `2a4b2fa5be724938d72738ae1a66601af9024d42db4e3750acdf02717ba4d0c3` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Download page | Published to `/dl` & `/apk` (`http://192.168.1.32:8787/dl` → `baki-compose-0.103.0.apk`) |
| Tests | **274 tests, 0 failures** |
| Phone | **0.103.0 R8 installed** (code 315); AGSL active; Cash Truth Bridge checked |
| Desktop | **0.103.0 installed** at `~/.local/opt/baki` |

### Changed

- Added Cash Truth Bridge: earned − unpaid − spent = cash on Phone Stats and Desktop Overview.
- Added desktop Year 12-month skyline and Compare verdict/spend-delta bars.
- Compressed Spend header spacing and balanced the All chip padding.
- Updated summary goldens.

## Release — 0.102.0 (2026-12-06)


| | |
|---|---|
| Version | **0.102.0** |
| versionCode | **314** |
| APK | `dist/baki-compose-0.102.0.apk` · R8 · 17.00 MB (`17,823,637` bytes) |
| SHA-256 | `25f2c89540e0ebd89341b826483912b1b0f9c4926bafae682728e17dfda73123` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Download page | Published to `/dl` & `/apk` (`http://192.168.1.32:8787/dl` → `baki-compose-0.102.0.apk`) |
| Tests | **274 tests, 0 failures** |
| Phone | **0.102.0 R8 installed** (code 314); AGSL active |
| Desktop | **0.102.0 installed** at `~/.local/opt/baki` |

### Changed

- Fixed Unicode minus detection and RM geometry in the hero amount.
- Replaced the stretched cut-corner desktop cover with a horizontal Vault masthead.
- Trimmed desktop rail/footer copy, added a one-line shortcuts bar.
- Cleaned desktop Ledger filters, Audit semantic badges, Shifts waterfall key,
  Routes slider and Running Net label clearance.
- Updated summary goldens.

## Release — 0.101.1 (2026-12-06)


| | |
|---|---|
| Version | **0.101.1** |
| versionCode | **313** |
| APK | `dist/baki-compose-0.101.1.apk` · R8 · 17.00 MB (`17,823,637` bytes) |
| SHA-256 | `2ff000fec58d69f5fc0ef8f75dc7354744382e0bf93b967244ce7576a471826a` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Download page | Published to `/dl` & `/apk` (`http://192.168.1.32:8787/dl` → `baki-compose-0.101.1.apk`) |
| Tests | **274 tests, 0 failures** |
| Phone | **0.101.1 R8 installed** (code 313); AGSL active; cash hero checked |
| Desktop | **0.101.1 installed** at `~/.local/opt/baki` |

### Changed

- Integrated the separate A4 launcher icon branch.
- Integrated the 0.101 design-craft branch: Week Close alignment, Spend/Shifts spacing, waterfall colors, tile icon.
- Cash on Hand Vault Prism cover from 0.101.0 retained.
- Summary goldens regenerated from the composite tree.

## Release — 0.101.0 (2026-12-06)


| | |
|---|---|
| Version | **0.101.0** |
| versionCode | **312** |
| APK | `dist/baki-compose-0.101.0.apk` · R8 · 16.94 MB (`17,766,125` bytes) |
| SHA-256 | `17bbfeb487fb3be49cf960a4f259dee005bed9670538acdca9705fc85d6ae750` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Download page | Published to `/dl` & `/apk` (`http://192.168.1.32:8787/dl` → `baki-compose-0.101.0.apk`) |
| Tests | **274 tests, 0 failures** |
| Phone | **0.100.1 installed; 0.101.0 install pending** — `192.168.1.25:43709` unreachable |
| Desktop | **0.101.0 installed** at `~/.local/opt/baki` |

### Changed

- Cash on Hand promoted to a multicolor Vault Prism cover on Stats and Overview.
- Vault shader variants for Android and desktop; golden baselines updated.

### Not included

- `feat/app-icon-a4` — new A4 launcher icon, separate branch
- `polish/0.101-craft` — Week Close/Spend/Shifts polish, separate branch

Both are based on `ef3fe51` and were not merged into this release.

## Release — 0.100.1 (2026-12-05)


| | |
|---|---|
| Version | **0.100.1** |
| versionCode | **311** |
| APK | `dist/baki-compose-0.100.1.apk` · R8 · 16.94 MB (`17,766,125` bytes) |
| SHA-256 | `6f23313c79c9aef42c1e390c2f3a3f67f6bf51e53f450a3b41ebc6dd4cc0db05` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Download page | Published to `/dl` & `/apk` (`http://192.168.1.32:8787/dl` → `baki-compose-0.100.1.apk`) |
| Tests | **274 tests, 0 failures** |
| Phone | **0.100.1 R8 installed** (code 311); AGSL active; eye control removed |
| Desktop | **0.100.1 installed** at `~/.local/opt/baki` |

### Changed

- Removed the unused discreet hide-amounts mode, its `Ctrl+H` shortcut,
  stored config field, header controls and `PrivacyTest`.

## Post-release audit — 0.100.0


- `master`, `handoff/0.94-seal` and their origins are all at `6bb7c56`.
- Phone: all five tabs inspected; per-tab palettes and five-digit Shifts render.
- Desktop: 0.100.0 installed; dark/light previews rendered. Live Year/Compare,
  Settings and hover tilt remain a QA task.
- APK signature verified with the release key; SHA-256 matches `a802e72c…`.
- Release preflight was rechecked and passed; no release-script defect found.
- Backlog triage: [docs/BACKLOG_TRIAGE.md](docs/BACKLOG_TRIAGE.md).

## Release — 0.100.0 (2026-12-05)

| | |
|---|---|
| Version | **0.100.0** |
| versionCode | **310** |
| APK | `dist/baki-compose-0.100.0.apk` · R8 · 16.94 MB (`17,766,125` bytes) |
| SHA-256 | `a802e72c7fc4d3187936b4755cb83011d35a18c1aac2e471c1c7707d9a4e3bfa` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Download page | Published to `/dl` & `/apk` (`http://192.168.1.32:8787/dl` → `baki-compose-0.100.0.apk`) |
| Tests | **275 tests, 0 failures** |
| Phone | **0.100.0 R8 installed** (code 310); logcat `BakiBloom: AGSL active` |
| Desktop | **0.100.0 installed** at `~/.local/opt/baki` |

### Changed

- Desktop Overview uses the Botanical Prism cover; Year adds a foil strip and animated sub-tab transition.
- Covers and foil strip gain pointer hover tilt; Today pay uses `RollingMoneyText`.
- DeskSettings indentation and `largeText` Today wrapping parity fixed.

## Release — 0.99.0 (2026-12-04)


| | |
|---|---|
| Version | **0.99.0** |
| versionCode | **309** |
| APK | `dist/baki-compose-0.99.0.apk` · R8 · 16.94 MB (`17,766,125` bytes) |
| SHA-256 | `94635bf549389c5e81359d48b48db9bb7f5d6be214a6202a307b25b3f885c7fd` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Download page | Published to `/dl` & `/apk` (`http://192.168.1.32:8787/dl` → `baki-compose-0.99.0.apk`) |
| Tests | **275 tests, 0 failures** after merge |
| Phone | **0.99.0 R8 installed** (code 309); AGSL active; Today and Vehicle plate checked |
| Desktop | **0.99.0 installed** at `~/.local/opt/baki` |

### Changed — cohesion pass

- Target progress moved inside Shift pay; duplicate Operating caption removed.
- Phone Preview gated behind `BAKI_DEV=1` / `-Dbaki.dev=true`.
- Repeated disclaimers removed; rail read-only contract retained.
- Vehicle blocks unified into one plate; duplicate desktop wear card removed.
- Desktop Compare folded into Year with `Year | Compare`; 7 rail tabs and `Ctrl+1–7`.

## Release — 0.98.2 (2026-12-04)


| | |
|---|---|
| Version | **0.98.2** |
| versionCode | **308** |
| APK | `dist/baki-compose-0.98.2.apk` · R8 · 16.94 MB (`17,766,125` bytes) |
| SHA-256 | `ccf2a59461d813cc9c34b938a2d69f8cd4cfaf86a5771b6ae075b8f36a1f4c5f` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Download page | Published to `/dl` & `/apk` (`http://192.168.1.32:8787/dl` → `baki-compose-0.98.2.apk`) |
| Tests | **275 recorded green** |
| Phone | **0.98.2 R8 installed** (code 308); logcat `BakiBloom: AGSL active` |
| Desktop | **0.98.2 installed** at `~/.local/opt/baki` |

### Changed

- Semantic per-tab banknote palettes and iridescent prism sheen.

## Release — 0.98.1 (2026-12-04)


| | |
|---|---|
| Version | **0.98.1** |
| versionCode | **307** |
| APK | `dist/baki-compose-0.98.1.apk` · R8 · 16.94 MB (`17,766,125` bytes) |
| SHA-256 | `71a11f38944c07fc2779c619bccb9b95104dc5022a1a992930670b506f8a072a` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Download page | Published to `/dl` & `/apk` (`http://192.168.1.32:8787/dl` → `baki-compose-0.98.1.apk`) |
| Tests | **275 recorded green** |
| Phone | **0.98.1 R8 installed** (code 307); logcat `BakiBloom: AGSL active` |
| Desktop | **0.98.1 installed** at `~/.local/opt/baki` |

### Changed

- Reactive AGSL and Skiko Botanical Prism shader pass across phone and desktop.

## Release — 0.98.0 (2026-12-04)


| | |
|---|---|
| Version | **0.98.0** |
| versionCode | **306** |
| APK | `dist/baki-compose-0.98.0.apk` · R8 · 16.94 MB (`17,766,125` bytes) |
| SHA-256 | `4924369fd42a5309c8e8974553795f75d77fb32988d1d7c1d3df853807e2e0bd` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Download page | Published to `/dl` & `/apk` (`http://192.168.1.32:8787/dl` → `baki-compose-0.98.0.apk`) |
| Tests | **275 recorded green** |
| Phone | **0.98.0 R8 installed** (code 306); logcat `BakiBloom: AGSL active`; Today render checked |
| Desktop | **0.98.0 installed** at `~/.local/opt/baki` |

## Release — 0.97.0 (2026-12-04)


| | |
|---|---|
| Version | **0.97.0** |
| versionCode | **305** |
| APK | `dist/baki-compose-0.97.0.apk` · R8 · 16.92 MB (`17,737,453` bytes) |
| SHA-256 | `320f336d97a85f7fed4c1f39c13b02a927d963691c718bb60540b49a4a93d359` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Download page | Published to `/dl` & `/apk` (`http://192.168.1.32:8787/dl` → `baki-compose-0.97.0.apk`) |
| Tests | **273 tests, 0 failures** (`./scripts/test-safe.sh :composeApp:desktopTest --rerun-tasks --offline`) |
| Phone | **0.97.0 R8 installed** (code 305); logcat `BakiBloom: AGSL active`; five-digit Shifts hero checked |
| Desktop | **0.97.0 installed** at `~/.local/opt/baki` |

### Fixed

- Five-digit Shifts all-time hero now moves `RM` to the top-left of the cover and uses full-ink decimal rendering; no `RM`/number collision.

## Release — 0.96.0 (2026-12-04)


| | |
|---|---|
| Version | **0.96.0** |
| versionCode | **304** |
| APK | `dist/baki-compose-0.96.0.apk` · R8 · 16.92 MB (`17,737,453` bytes) |
| SHA-256 | `f8160118cf0fa4cedfef9c8e7299ac0f607531b5e17e77859db11cb2ffbfab83` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Download page | Published to `/dl` & `/apk` (`http://192.168.1.32:8787/dl` → `baki-compose-0.96.0.apk`) |
| Tests | **272 tests, 0 failures** (`./scripts/test-safe.sh :composeApp:desktopTest --rerun-tasks --offline`) |
| Phone | **0.96.0 R8 installed** on `app.baki.compose` (code 304); logcat `BakiBloom: AGSL active`; Today and Spend checked |
| Desktop | **0.96.0 installed** at `~/.local/opt/baki` |

### Known issue

- **Shifts all-time hero overlaps at five digits.** With `RM 2,047.52`, the `RM` label is crowded under the leading `2`, and the grey decimal `.52` loses contrast on the lime field. Not fixed in 0.96.0.

## Changed in 0.96.0

- Reliability/accounting wave across `Repo`, sync/merge, live shifts, widgets, GPS and SQLite paths.
- Faster test/preview loop and capped safe scripts; central version in `gradle.properties`.
- AGSL Botanical Prism cover verified active after R8.

## Release — 0.95.0 (2026-12-03)

| | |
|---|---|
| Version | **0.95.0** |
| versionCode | **303** |
| APK | `dist/baki-compose-0.95.0.apk` · R8 · 16.92 MB (`17,737,453` bytes) |
| SHA-256 | `c06b5354cb4e2b20142a404d0ee9944aed2a4d4e06339087c058b6677b5a5e40` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Download page | Published to `/dl` & `/apk` (`http://192.168.1.32:8787/dl` → `baki-compose-0.95.0.apk`) |
| Tests | **262 tests, 0 failures** (`./scripts/test-safe.sh :composeApp:desktopTest --offline`) |
| Phone | **0.95.0 R8 installed** on `app.baki.compose` (`versionCode=303`, `A059`); logcat `BakiBloom: AGSL active`; live Botanical Prism AGSL ribbon, `BakiSeal`, solid recessed dock, flat gauges, and `COVER` shield verified on-device |
| Desktop | **0.93.0 installed**; 0.95.0 design system verified across all dark/light previews |

## Changed in 0.95.0

- **Botanical Prism AGSL + soft Canvas fallback.** Shifted Android AGSL ramp to obsidian pine (`#07110B`) → deep forest → luminous emerald → Baki acid lime (`#DFF56A`) → warm cream core (`#FFF6DC`) across all 3 distinct `uKind` ribbon geometries (`TODAY`, `SPEND`, `SHIFTS`), widened the decimal keepout and added a top-right `BakiSeal` pocket; rewrote Desktop/fallback `CanvasBloom` into soft multi-stop radial glows matching the 3 `uKind` placements.
- **Single signature palette & typography cleanup.** Removed alternate editions (`Bone & Ink`, `Clay & Olive`, `Slate & Brass`), dead shape tokens, and unused `archivo_expanded_800.ttf`; kept **Oat & Pine** (light) / **Roast & Pine** (dark) + High Contrast; baked display negative tracking + `tnum` into `bakiTypography()` and mapped Plex Mono Bold to SemiBold.
- **Solid dock socket, pill tab indicator, receipts & icons.** Replaced the `BlendMode.Clear` transparent dock moat with a solid 6 dp machined recessed socket + hairline dock border; replaced `SoftBurst` on active dock/rail tabs with a calm pill indicator (reserving `SoftBurst` for Brand Mark + Cover Seal); fixed dark-mode receipt shadow to true black (52%); added `LocalReducedMotion` guard on `BakiStamp`; replaced Unicode `◎`/`◉` privacy toggle with vector `BakiIcons.Visibility` / `VisibilityOff`.
- **Flat accounting gauges, charts, dark cartography & More layout.** Replaced wavy progress bars across Today and Stats with flat `LinearProgressIndicator` (`gapSize = 0.dp`, no trailing stop dot); replaced `✓`/`×` `CoverMark` with `BakiIcons.Shield` + `COVER`; upgraded Stats `Monthly Statement` numeral to bold `displayMedium`, removed grid behind `CHART PENDING`, added Y-axis RM ticks + 30D area fill to `MonthInkChart`, replaced `HoursHeatmap` text legend with a 5-swatch scale bar, and added desaturated roast-charcoal dark cartography tinting to `RouteMap`; upgraded Desktop `DeskRunningCard` (negative unclamping, area fill, Y-axis ticks, hover crosshair) and rail logo/shortcut hint; removed decorative `MoreHero` banner, grouped `VEHICLE & TARGET` under **Work**, and moved `BACKUP` above `ABOUT & DEVELOPER` under **App**. Updated `DESIGN_LAW.md` to canon `0.95.0` and refreshed all 7 golden baselines.

## Release — 0.94.1 (2026-12-03)

| | |
|---|---|
| Version | **0.94.1** |
| versionCode | **302** |
| APK | `dist/baki-compose-0.94.1.apk` · R8 · 16.92 MB |
| SHA-256 | `7bdd4cc958de6d13b03af3a485544c1f3ec77b2b7a53733b40836827b2df146a` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Download page | Published to `/dl` & `/apk` (`http://192.168.1.32:8787/dl` → `baki-compose-0.94.1.apk`) |
| Tests | **262 tests, 0 failures** (`./scripts/test-safe.sh :composeApp:desktopTest --offline`) |
| Phone | **0.94.1 R8 installed** on `app.baki.compose` (`versionCode=302`); logcat `BakiBloom: AGSL active`; all 3 distinct `uKind` AGSL ribbons (`Today`, `Spend`, `Shifts`) + restored `BakiSeal` visually verified on-device with zero rectangular artifact |
| Desktop | **0.93.0 installed**; 0.94.1 desktop fixes, shortcuts, and `desk/audit.png` verified in dark/light previews |

## Changed in 0.94.1

- **Distinct AGSL ribbon geometries per tab (`uKind`).** Today (horizon pair), Spend (opposing outflow currents), and Shifts (diagonal road ribbon + slipstream) now render three distinct AGSL compositions on Android while keeping the fixed near-black grained face, thermal ramp, and center digit keepout; unused uniforms/helpers removed.
- **Phone & Desktop review bugfix sweep.** Aligned Desktop Shifts & Compare headers, replaced coral/rust `FilledTonalButton`s with `primaryContainer` tonal colors, stacked `WeekCloseCard` at ≥1.3× XL type, centered wrapped `MonthBar` titles, fixed dark-mode heatmap legend (`brighter = higher`), added dark casing to bright route strokes on OSM tiles, unified Desktop Compare `RM/h` & `RM/km` to `operatingNet`, fixed Ledger negative `RUNNING` format & Title-Cased fallback categories, surfaced all used category filter chips, removed `RM 0.00` bar stubs on Desktop Year, fixed stale `NO BILLS` / Desktop Settings copy, bumped desktop `packageVersion` to `0.94.1`, and fixed `PhoneShot` to render `desk/audit.png`.
- **Driver road QoL & Desktop shortcuts.** Tappable status-pill sync on phone & desktop, fuel/service odometer carry-forward with live `+Δ km` hint, mid-shift `+ Toll / + Fuel / + Food` quick-log bar inside `LiveCard`, Desktop `Ctrl+1..8` / `Ctrl+R` / `F5` / `Alt+←/→` shortcuts, Year → Overview month drill-down, and deterministic `BakiSeal` motion regression test in `MotionContractTest`.
- **Pruned `dist/`.** Removed 90 experimental debug files while keeping all final release APKs intact.

## Changed in 0.94.0

- **AGSL cover bloom on Today, Spend and Shifts.** Fixed near-black grained hero face, two edge-bleeding warped ribbons (green → coral → violet/ice ramp), hardware `ShaderBrush` on Android 13+, Canvas fallback on desktop (`Bloom.kt`, `BloomShader.android.kt`, `BloomShader.desktop.kt`).
- **Restored `BakiSeal` animation without `graphicsLayer`.** Replaced the nested `Box`es with `Spacer` + `drawWithCache` (`drawOutline`, `scale`, `translate`, alpha) in `CoverBoard.kt`, restoring entrance press, live-shift breathing, and shift-stop stamp with no rectangular shader artifact across all animation frames.
- **Goldens & verification.** Updated the four Today golden baselines; **261/261 JVM tests green**; dark and light `PhoneShot` previews checked; real AGSL confirmed active on-device (`BakiBloom: AGSL active`) across Today, Spend, Shifts, entrance, and multi-frame motion; R8 release built safely via `./scripts/release-r8-safe.sh`, signed, and published to `/dl`.

---

**As of 2026-12-02.**

## Release

| | |
|---|---|
| Version | **0.93.0** |
| versionCode | **300** |
| APK | `dist/baki-compose-0.93.0.apk` · R8 |
| SHA-261 | `f0572c0c81eec801b031c8d28eebba7e6e71772108319821497fca6babf229cb` |
| Signature | Baki release key, SHA-261 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Phone | **0.93.0 installed** (code 300); moat, tap guard and slip verified |
| Desktop | **0.93.0 installed**; older installs kept as backups |

## Changed in 0.93.0

- **Transparent moat.** The action tab sits in a 4 dp hole punched through the dock with
  `BlendMode.Clear`; ledger content passes behind the seam. The moat consumes taps so it can never
  open a receipt underneath.
- **Action slip.** The menu is a receipt-style slip: `/ QUICK ENTRY`, mono labels, dashed rules,
  staggered rows, press squish, over the existing 28% scrim.
- **The dock is flat.** A `Surface` with a transparent colour plus elevation drew a shadow slab over
  the fill on Android — caught on device, not in preview. The pill is drawn directly and carries no
  shadow; the moat provides the depth.
- 261 tests, 0 failures.

## Changed in 0.90.0

- **One live moment on Today.** While a shift runs, the cover seal breathes (1.00 → 1.06, 2.2 s,
  reverse); when the shift stops it stamps back in (1.55 → 1 on a spring, alpha 0.2 → 1). Motion only
  — no colour, no extra chrome. Reduced motion keeps it still.
- The seal is shared with Spend/Shifts covers; the default stays inert, so only Today moves.

## Changed in 0.89.2

- **Action tab press feedback.** Squish to 0.92, radius tightens to 22 dp, spring rotation to `×`,
  and a haptic on every toggle.
- **Menu scrim + dismissal.** A 28% scrim dims the ledger while the menu is open; outside tap and
  Back close it; the dock stays crisp above the scrim. Scrim is labelled "Dismiss quick actions".
- **Menu choreography.** Blossoms from the tab's bottom-right corner, items stagger right-to-left
  (70/35/0 ms) with their own press squish; all of it snaps when reduced motion is on.
- **Menu width capped** at 280 dp so XL type cannot run off the left edge.
- **Preview coverage.** New `menu.png` (open menu) and `narrow.png` (360 dp) frames per palette;
  `UiContractTest.quickMenuOpensAboveTheDock` asserts the menu clears the dock at 48 dp.
- 261 tests, 0 failures.

## Changed in 0.89.1

- **The docked tab is rounded.** 48 dp with the 16 dp `shapes.large` token, solid primary, 22 dp
  semibold plus, inset 14 dp. The cut corner is retired inside the dock — it belongs to the cover
  board, and two corner languages met at the pill's cap.
- Tried the notch first: at the right end it eats the pill's cap, and making it read as a notch needs
  the tab to crest above the bar, which reintroduces the content overlap docking removed.
- `DesignTokensTest` caught the raw `RoundedCornerShape(16.dp)`; the tab now uses the theme token.

## Changed in 0.89.0

- **The action tab is docked.** It is the sixth slot of the bottom dock, 52 dp with its cut corner,
  inset 12 dp from the dock's right edge. It no longer floats over a record, so the scroll-retreat
  machinery (`FabScrollTest`, `fabHiddenForScroll`) is gone. Menu still opens above the dock.
- Today's end inset drops from dock + 128 dp to dock + 24 dp because nothing hovers above it.
- Canon rewritten: "Floating action tab" is now "Action tab in the dock".
- 255 tests, 0 failures (four scroll-retreat tests removed with the mechanism).

## Changed in 0.88.1

- **48 dp touch targets on the device audit.** Bill row actions (`Mark paid`, `Link`) measured
  30 dp and Spend's repeat chips 40 dp on a real phone. Both are now 48 dp; re-measured on the
  device at 86x48, 58x48 and 48 dp respectively.

## Changed in 0.88.0

- **XL preview coverage.** `PhoneShot` now renders a 1.6× frame set per tab
  (`build/preview/<mode>/phone-xl/`), so large-type layout is inspected rather than assumed.
- **Receipt headers reflow at XL.** Week and spend-day receipts stack the total under the title at
  ≥1.3× type; a wrapped title no longer collides with the total. DESIGN_LAW updated.
- **Header touch target.** The privacy toggle is a 48 dp target around its 40 dp disc, and the header
  grows with type instead of pinning 64 dp.
- **ACCESSIBILITY.md re-audited** against the current interface (the 0.37.3 notes were stale and
  described liquid glass and a glass nav that no longer exist).

## Changed in 0.87.0

- **Backup honesty.** More → Backup, Data Health and the desktop footer now say the last export is no
  longer on the device instead of reporting it as recent. Data Health shows `file missing`, not
  `none yet`, when a timestamp survives without a file.
- **Action tab retreats.** The quick-add tab hides while the ledger scrolls down and returns on
  scroll-up or at the top of the ledger, so records are not read through it. DESIGN_LAW updated.
- **Sparse Month in Ink.** The 0.85 `CHART PENDING` placeholder is kept; the unreachable duplicate
  block and the stale `sparse` branches around the chart are removed.

## Design

The current canon is [DESIGN_LAW.md](DESIGN_LAW.md), version 0.88.0. Historical design documents are
indexed in [docs/DESIGN_DOCS.md](docs/DESIGN_DOCS.md) and are not rule sources.

## Data

- encrypted SQLite authoritative
- schema version **4**
- live server ledger: **174 entries · 22 shifts · 4 statements**
- local `data.json` mtime: 2026-11-30 01:44 +08
- portable backup last verified **2026-11-25**: 146 entries · 18 shifts · 4 statements
- the portable backup and passphrase were moved off-device by the user on 25 Nov, which is what the
  new missing-file state now reports instead of a stale age

## Sync behaviour

- Local adds commit to SQLite and return before any network work.
- Full-store push, operation push and route sync run outside the repo state lock.
- The sync loop is serialized separately; a slow server cannot block a local add.
- HTTP request timeout remains 8 s; it no longer bounds UI add latency.

## Verification

- **255 JVM tests, 0 failures (full suite)**
- Preview rendered dark/light, phone, phone-xl (1.6×) and desk (`composeApp/build/preview/`); sparse
  Month in Ink, the More/Data Health backup copy and the XL receipt headers checked in both palettes
- Android compile and R8 release build passed; 0.88.0 APK signed with the Baki release key
- Phone and desktop both on 0.89.0; docked tab and menu verified on the device
- Desktop jar hash matches the 0.89.0 build


## Next gates

1. Build and install 0.88.0 when asked; run the phone audit spread after it.
2. Keep R8 and desktop packaging inside capped systemd services.
3. G6 is closed: SQLite is the only production writer; JSON remains a test seam.

## Known gaps

- Some desktop card typography remains small.
- Single-cipher SQLite dependency unresolved.
- No automatic portable backup.
- TalkBack: broader focus-order/row audit still 9b9414f7bf7eaf6cdeaa2b27496b38e08fde03f9bfba17aca5a8c4981aed974e.
