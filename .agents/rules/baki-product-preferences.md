---
trigger: always_on
description: Settled Baki product preferences, device roles, and UI/Android 17 invariants so future sessions do not re-litigate resolved decisions.
---

# Baki — Settled Product & Device Preferences

- **User role:** e-hailing **driver** (not a rider); copy and workflows serve drivers across e-hailing services.
- **Devices:**
  - **Nothing Phone (3a)** (`001511517000957`, model `A059`, Android 17 / API 37): daily driver phone.
  - **Pixel 8a** (Android 17): reference device for dynamic color, Atmosphere, widgets, and Pixel OS parity.
- **Atmosphere stays automated:** wallpaper extraction is intentionally automatic (works on Pixel 8a). On Nothing 3a / API 34+ where wallpaper read permissions don't grant drawable access, degrade cleanly to color wash without nagging — do **not** replace it with a manual Photo Picker.
- **Theme law:** `Braun Chalk & Carbon` stays neutral in both standard and High Contrast modes (no leftover Pine green overrides). Dynamic Color uses Android 17 luminous tinted surfaces.
- **Android 17 Live Updates:** keep the `Notification.ProgressStyle` promoted ongoing chip for live shifts, and use regular tap actions (`action("payout")`) rather than inline `RemoteInput` (which AOSP suppresses on promoted ongoing notifications).
- **Workflow discipline:** start a fresh thread per feature/bug batch; check [docs/BACKLOG_TRIAGE.md](docs/BACKLOG_TRIAGE.md) before proposing new work; use `./scripts/preview.sh` and `./scripts/fastcheck.sh` for fast targeted checks.
