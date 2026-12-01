# Baki — current status

**As of 2026-12-02.**

## Release

| | |
|---|---|
| Version | **0.88.1** |
| versionCode | **293** |
| APK | `dist/baki-compose-0.88.1.apk` · R8 |
| SHA-256 | `97ca8e8b57317fb0fbedfec97a21c78e7eae3879d2aeafc05735ccb8f55ce8c4` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Phone | **0.88.1 installed** (code 293); device audit passed |
| Desktop | **0.88.1 installed**; 0.86.0 kept at `~/.local/opt/baki-0.86.0-backup-20261202` |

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

- **259 JVM tests, 0 failures (full suite)**
- Preview rendered dark/light, phone, phone-xl (1.6×) and desk (`composeApp/build/preview/`); sparse
  Month in Ink, the More/Data Health backup copy and the XL receipt headers checked in both palettes
- Android compile and R8 release build passed; 0.88.0 APK signed with the Baki release key
- Phone install verified over wireless adb (Nothing A059); app launched to Today with live data
- Desktop app image installed and relaunched; jar hash matches the 0.88.1 build


## Next gates

1. Build and install 0.88.0 when asked; run the phone audit spread after it.
2. Keep R8 and desktop packaging inside capped systemd services.
3. G6 is closed: SQLite is the only production writer; JSON remains a test seam.

## Known gaps

- At rest the action tab still floats over the ledger's lower edge; the scroll retreat keeps the page
  readable while moving, and the end inset guarantees the last record clears it.
- Some desktop card typography remains small.
- Single-cipher SQLite dependency unresolved.
- No automatic portable backup.
- TalkBack: broader focus-order/row audit still 9b9414f7bf7eaf6cdeaa2b27496b38e08fde03f9bfba17aca5a8c4981aed974e.
