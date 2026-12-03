# Baki — current status

## In flight — 2026-12-03

**Branch:** `master` · **Pre-handoff HEAD:** `0213529`
**Version:** 0.94.0 / code 301, **not released**

This is an uncommitted AGSL bloom experiment on the three hero covers.

- `Bloom.kt` — Canvas fallback and bloom types
- `BloomShader.android.kt` — active AGSL shader via hardware `ShaderBrush`
- `BloomShader.desktop.kt` — desktop Canvas fallback
- edits to `App.kt`, `Theme.kt`, `CoverBoard.kt`, `TodayScreen.kt`, `Version.kt`, `build.gradle.kts`
- `design-drafts/bloom-review/` and the paper/quiet/soft drafts are untracked

**Verified**

- logcat: `BakiBloom: AGSL active`
- one settled frame is free of the previous rectangular shader artifact
- fixed near-black cover, readable number, AGSL renders on-device
- detached capped build kept the harness alive; no R8 and no release build

**Not verified**

- full test suite after the shader work; last green suite was 0.93, **261 tests**
- R8 APK, signing, install, or desktop build for 0.94
- Spend/Shifts shader covers and the desktop fallback
- motion performance, reduced-motion path, and the rectangle across all animation phases
- **`BakiCoverBoard`'s seal `graphicsLayer` was removed during debugging**, so the seal no longer breathes/stamps; this is a regression, not a decision

**Next step**

Restore the seal animation without the removed `graphicsLayer`, then run the full suite and inspect all three covers.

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
