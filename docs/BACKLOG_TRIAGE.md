# Backlog & QA Checklist — 2026-12-20

Current release baseline: **0.144.0** (`6b41b1e`, 330 tests green; Desktop installed, R8 APK published on `/dl`).
In flight on `feat/0.145-reliability-widgets-envelope-spec`: deferred reliability/desktop/sync sweep, remaining 4 widget XML scale/font hardenings, and Envelope + Reserve consolidation spec.

## Fast dev commands

- Targeted unit test: `./scripts/fastcheck.sh app.baki.CompareTest`
- Filtered dark/light/HC preview: `./scripts/preview.sh dark,light,dark-hc settings,plan`
- Clear corrupt Kotlin test IC cache if `source-to-classes.tab` fails: `./scripts/preview.sh --clean-ic ...`
- Server unit tests: `node --test server/server.test.mjs`
- Optional side-by-side debug phone install (Neon): `./scripts/install-debug-device.sh <serial>`

## Deferred / Next work

### 1. Envelope + Reserve consolidation (spec ready)
Design, migration shape, and test matrix are written in [docs/ENVELOPE_RESERVE_DESIGN.md](ENVELOPE_RESERVE_DESIGN.md). Next step after review: implement Phase 1 migration tests first, then dual-read `ReservedFund` without bumping SQLite schema v4.

### 2. Sync wire format (`explicitNulls = true`)
Clearing nullable fields (`Settings` fields, `Entry.odo`) across sync needs an explicit-nulls wire contract that stays backward-compatible with older deployed clients.

### 3. Remaining low-priority sweep items
- `DeskScreens`: `DeskAudit` closed-only weeks filter.
- `ServerDiscovery`: HTTPS→HTTP downgrade guard when auto-rediscovering over an already-HTTPS manual URL.
- Phone polish: `ShiftDebriefSheet` / `RouteMap` / `RouteCards` row wrapping at 360dp + 1.6× scale.
- Repo/Server: `OperationLog` snapshot coalescing, `server.mjs` encrypted backup route blobs & `TOMB_MAX` timestamping.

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
