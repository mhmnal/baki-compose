# Baki — current status

**As of 2026-11-30.**

## Release

| | |
|---|---|
| Version | **0.76.0** |
| versionCode | **280** |
| APK | `dist/baki-compose-0.76.0.apk` · R8 |
| SHA-256 | `c668cb5ca44d829e4286c6700a886e545c82eaa58382aff9e6ed9e9d2c6385a1` |
| Signature | Baki release key, SHA-256 `f73c832f0bd750c77571f219049a4db68e72b0e8351e4c7f0889a510b128c9dc` |
| Phone | 0.76.0 installed · `192.168.1.25:36787` |
| Desktop | 0.76.0 installed |

## Design

The current canon is [DESIGN_LAW.md](DESIGN_LAW.md), version 0.76.0. Historical design documents are
indexed in [docs/DESIGN_DOCS.md](docs/DESIGN_DOCS.md) and are not rule sources.

## Data

- encrypted SQLite authoritative
- schema version **4**
- live server ledger: **174 entries · 22 shifts · 4 statements**
- local `data.json` mtime: 2026-11-30 01:44 +08
- portable backup last verified **2026-11-25**: 146 entries · 18 shifts · 4 statements
- the portable backup and passphrase were moved off-device by the user on 25 Nov

## Verification

- **253 JVM tests, 0 failures (full suite)**
- 0.76.0 R8 APK built, signed and installed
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

- The FAB still overlaps mid-scroll content; the dynamic bottom inset only guarantees the end of the list.
- Some phone action colours are not yet semantic (Review vs Import PDFs).
- Today’s top-level `/ TODAY'S TAKE` label is still Archivo rather than Plex Mono.
- Data Health backup age can report recent when no portable file exists.
- Summary chart is oversized for a one-point week.
- Some desktop card typography remains small.
- Single-cipher SQLite dependency unresolved.
- No automatic portable backup.
- TalkBack: broader focus-order/row audit still pending.
