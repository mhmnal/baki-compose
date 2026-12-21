# Accessibility

Updated 2026-12-21 for **0.157.0**. Baki runs across two surfaces sharing one Compose Multiplatform codebase: Android Material 3 Expressive + Dynamic Color on phone, and Braun Chalk & Carbon on Linux Desktop. Accessibility is enforced in automated tests wherever possible and documented honestly where real hardware checks are still needed.

## Enforced by tests

| Check | Test | Threshold |
|---|---|---|
| Body text on every palette | `ContrastTest.bodyTextIsReadable` | WCAG AA 4.5:1 (`onSurface`, `muted`, `up`, `down`, `warn`) |
| Dynamic & custom surface contrast | `ColorContrastTest` / `ContrastTest` | WCAG AA 4.5:1 text, 3:1 boundaries |
| Control touch target floors | `AccessibilityTest.interactiveControlFloorsMeet48dp` | 48 dp minimum |
| Design token & shape law | `DesignTokensTest` | Enforced token usage across screens |
| Golden & 2× font scale screens | `GoldenScreensTest` | 7 screens including `2×` scale |
| Desktop read-only contract | `ReadOnlyShellTest` | Repository write-block assertion |
| Desktop typography scaling | `DeskWave2Test.deskFontScaleClampsAndPersistsInClientConfig` | `100%` / `115%` / `130%` clamp & persistence |

Run with `./scripts/test-safe.sh :composeApp:desktopTest --offline`.

## Phone

- **48 dp interactive targets:** Primary/secondary controls, header actions, widget actions (`BakiLiveWidget`), and bottom dock items meet 48 dp touch floors.
- **Gesture-free ledger actions:** `RowCard` and Today/payout rows expose custom accessibility actions (`Open`, `Edit`, `Delete`) and spoken summaries so TalkBack users never depend on swipe gestures alone.
- **Dynamic Color & High Contrast:** Android 12–17 Dynamic Color uses luminous tinted surfaces while `Braun Chalk & Carbon` stays strictly neutral in both standard and High Contrast modes.
- **Reduce Motion:** Disables expressive overshoots, slides, and live-shift pulse animations across both phone and desktop.
- **Large font previews:** `PhoneShot` renders `phone-xl` (1.6×) preview frames alongside standard dark/light/high-contrast sets.

## Desktop

- **Accessible text scaling (`0.156.0`):** `Settings → Appearance → Text size` lets Desktop users scale typography cleanly (`100%`, `115%`, `130%`) via `LocalDensity` font-scale override, persisted in `ClientConfig.deskFontScale`.
- **Keyboard-first navigation:** Full keyboard support including `Ctrl+K` command palette, `Ctrl+1–7` section jumps, `Ctrl+F` / `/` ledger search, `Ctrl+B` rail collapse, `Alt+←/→` period stepping, `F5`/`Ctrl+R` sync, and `?` shortcuts sheet (safely suppressed while text fields hold focus).
- **Reduce Motion & High Contrast:** Both toggles are live in `DeskSettings` and applied globally.
- **Spoken chart summaries:** Canvas charts expose semantic summaries (`running net`, `week bars`, `net-by-hour`).

## Still open (hardware verification)

- **Full TalkBack walkthrough on Android 17** (Pixel 8a & Nothing Phone 3a) for sheet focus order, frost backdrop announcements, and widget screen-reader descriptions.
- **360 dp + 1.6× wrapping audit** on `ShiftDebriefSheet`, `RouteMap`, and `RouteCards` (scheduled in Wave 4).
- **Per-point keyboard/screen-reader readout** on Desktop canvas charts (currently summary-level).
