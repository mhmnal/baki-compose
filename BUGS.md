# Known issues / parked work

Updated 2026-12-21 for **0.157.0**. Ordered by impact on money accuracy, data safety, and daily driver trust.

## Security & Sync Operations

- **Server `data.json` is plaintext at rest on the laptop host.** Local Android/Desktop databases use SQLCipher encryption and daily server backups (`~/.local/share/baki-server/encrypted-backups/*.bakienc`) use AES-256-GCM (`BAKI-BACKUP-1`), while the live server `data.json` stays JSON for fast inspection/recovery. Keep `BAKI_TOKEN` set in `~/.config/baki-sync.env` and serve remote access only over private Tailscale / LAN.
- **Off-machine backup mirroring is manual unless `BAKI_BACKUP_MIRROR_DIR` is configured.** Server creates daily encrypted `.bakienc` snapshots (now bundling sealed route blobs), but automated remote upload to Google Drive still requires a configured mirror folder or scheduled upload.
- **Android manifest permits cleartext HTTP (`usesCleartextTraffic="true"`).** Needed for local LAN `http://192.168.x.x:8787` and Tailscale WireGuard IP sync; HTTPS→HTTP silent downgrade during auto-discovery is now blocked (`0.155.0`).

## Phone

- **Atmosphere wallpaper extraction on Nothing Phone (3a) / API 34+:** AOSP restricts `WallpaperManager.getDrawable()` without privileged permissions; Baki intentionally degrades cleanly to hardware AOSP `BackgroundBlurDrawable` frost / color wash without adding a manual Photo Picker.
- **Statement PDF import is Grab-formatted and manual weekly.** Multi-platform e-hailing drivers still enter non-Grab weekly summaries manually.
- **Real-device smoke verification is still manual.** Preview snapshots (`PhoneShot`) cover visual layout and contrast, while Android 17 Live Update notifications, GPS `DistanceTracker`, QS tile, and widget sizing still require hardware checks on Pixel 8a and Nothing Phone (3a).
- **Small-screen (`360dp`) + `1.6×` font scale edge wrapping** in `ShiftDebriefSheet` / `RouteMap` / `RouteCards` is tracked for Wave 4 polish.

## Desktop

- **Read-only by design.** Capture happens on the phone; Desktop focuses on overview, audit, search (`Ctrl+K`), route review, exports, and backup management.
- **Scrollbars remain hidden by preference**; mouse wheel/trackpad and keyboard shortcuts (`Ctrl+1–7`, `Ctrl+K`, `Ctrl+F`, `?`) drive navigation.
- **Wayland synthetic input limitation:** Automated desktop clicking is blocked by the Wayland compositor; visual regression uses `PhoneShot` / `scripts/preview.sh`.

## Parked, deliberately

- Bank reconciliation (AEON/TNG imports, matching screens, `/api/statements`) — permanently removed in `0.64.7`.
- Payment QR screen & 3 redundant Android widgets — pruned in `0.148.0`.
- Manual Week Close ceremony — simplified out in `0.148.0`.
- Legacy JSON runtime engine removal — deferred until clean-install encrypted restore is also verified on real Android hardware alongside the automated JVM drill added in `0.155.0`.
