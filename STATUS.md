# Baki — current status

**As of 2026-11-30.**

## Release

| | |
|---|---|
| Version | **0.83.0** |
| versionCode | **287** |
| APK | `dist/baki-compose-0.83.0.apk` · R8 |
| SHA-256 | `e298cde0a5320c555b92438f8b045ade22260649fce40ccb2d559786b061636a` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Phone | 0.83.0 installed; weekly audit verified |
| Desktop | 0.83.0 installed; audit spread build-verified |

## Design

The current canon is [DESIGN_LAW.md](DESIGN_LAW.md), version 0.83.0. Historical design documents are
indexed in [docs/DESIGN_DOCS.md](docs/DESIGN_DOCS.md) and are not rule sources.

## Data

- encrypted SQLite authoritative
- schema version **4**
- live server ledger: **174 entries · 22 shifts · 4 statements**
- local `data.json` mtime: 2026-11-30 01:44 +08
- portable backup last verified **2026-11-25**: 146 entries · 18 shifts · 4 statements
- the portable backup and passphrase were moved off-device by the user on 25 Nov

## Sync behaviour

- Local adds commit to SQLite and return before any network work.
- Full-store push, operation push and route sync run outside the repo state lock.
- The sync loop is serialized separately; a slow server cannot block a local add.
- HTTP request timeout remains 8 s; it no longer bounds UI add latency.

## Verification

- **253 JVM tests, 0 failures (full suite)**
- 0.83.0 R8 APK built, signed and installed
- Android compile passed
- receipts: compact row and dynamic Today bottom inset shipped
- prior 0.74/0.75 motion and content behavior tests passed

## Next gates

1. Trial 0.76 receipts on the phone.
2. Mark or unlink Celcomdigi’s remaining payment.
3. Run a 6+ hour shift soak with screen off.
4. Decide whether to release G6 write-path retirement.
5. Keep R8 and desktop packaging inside capped systemd services.

## Known gaps

- The floating FAB can still overlap mid-scroll content; the dynamic bottom inset guarantees the end of the list. The FAB hides while a snackbar is visible.
- Data Health backup age can report recent when no portable file exists.
- Summary chart is oversized for a one-point week.
- Some desktop card typography remains small.
- Single-cipher SQLite dependency unresolved.
- No automatic portable backup.
- TalkBack: broader focus-order/row audit still 1b53f732bd2d55089d91b676ed87d598671c620949a3271cddbb47e9d3336dde.
