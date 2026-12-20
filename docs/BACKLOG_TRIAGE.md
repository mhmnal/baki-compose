# Backlog & QA Checklist — 2026-12-20

Current release baseline: **0.142.0** (`f1ea081`, 329 tests green; Nothing Phone 3a + Desktop installed).
In flight on `feat/0.143-contrast-desk-microfixes`: Braun Chalk & Carbon High Contrast fix, desktop shortcut focus guard & Settings draft/export polish, plus micro-bug fixes.

## Fast dev commands

- Targeted unit test: `./scripts/fastcheck.sh app.baki.CompareTest`
- Filtered dark/light/HC preview: `./scripts/preview.sh dark,light,dark-hc settings,plan`
- Clear corrupt Kotlin test IC cache if `source-to-classes.tab` fails: `./scripts/preview.sh --clean-ic ...`
- Server unit tests: `node --test server/server.test.mjs`
- Optional side-by-side debug phone install (Neon): `./scripts/install-debug-device.sh <serial>`

## Deferred / Next work

### 1. Envelope + Reserve consolidation (research first)
Do not delete envelopes — they cover manual sinking funds (tyres, registration, road tax) that automatic reserves do not replace. Next step is UX/migration design before touching storage:
1. Inventory existing envelope balances and movements.
2. Define one `Reserved` model covering manual envelopes + automatic reserves.
3. Write migration tests before editing storage; preserve all balances.

### 2. Sync wire format (`explicitNulls = true`)
Clearing nullable fields (`Settings` fields, `Entry.odo`) across sync needs an explicit-nulls wire contract that stays backward-compatible with older deployed clients.

### 3. Deferred low-priority sweep items
- `DeskScreens`: `DeskStatementPreview` toolbar `Surface`, `DeskAudit` closed-only weeks filter, `DeskRoutes` theme color key, `DeskApp` stale init IDs.
- `BloomShader.desktop.kt`: SkSL/Shader object reuse.
- `QrActivity`: `onNewIntent`, async bitmap decode, tab scroll.
- `ServerDiscovery`: mDNS continue-after-fail, TLS downgrade guard, IPv6 `isPrivateLanUrl`.
- Widgets XML: check `baki_widget_expanded`, `baki_pulse_widget`, `baki_pebble_widget`, `baki_widget` heights at large font scales.
- Phone polish: `ShiftDebriefSheet` / `RouteMap` / `RouteCards` row wrapping at 360dp + 1.6× scale, `LiveShiftCard` inline dialog validation, `App.kt` Undo restoring linked `Commitment`.
- Repo/Server: `BakiRepo.close()` closing SQLite, re-running `postStatementIncome` after shift edits, `OperationLog` snapshot coalescing, `server.mjs` encrypted backup route blobs & `reserveTxns` `deletedIds` & `TOMB_MAX` timestamping.

### 4. JSON runtime-engine removal (deferred)
Keep JSON engine until clean-install encrypted restore + real-snapshot JSON → SQLite migration + rollback are proven.

### 5. Watchlist
- Post-launch frame burst and Liquid Glass nav cost on lower-end hardware.

## Post-`ship` Hardware Smoke Checklist

Previews prove layout and palette; tap through these on real hardware after a release:

- [ ] **Nothing 3a (API 37) Live Shift notification:** start a shift, verify Live Update chip + `+ Fare` tap opens payout sheet, `Pause`/`Resume` and `+ Expense` work.
- [ ] **Android widgets (dark & light):** check `BakiQuickWidget` contrast and `BakiLiveWidget` expanded sizing without bottom clipping.
- [ ] **Quick Settings tile (`BakiTile`):** tap while locked (prompts unlock) and unlocked.
- [ ] **GPS (`DistanceTracker`):** short drive verifies distance accumulation and route trace save.
- [ ] **Pixel 8a:** verify automatic Atmosphere wallpaper extraction + Dynamic Color parity.
- [ ] **Desktop:** toggle High Contrast (no Pine green clash), confirm `Pair phone` + API token `Copy`/`Show`, type `/` and `?` inside Ledger search & Settings fields without triggering shortcuts, test CSV/GPX export toast.
