# Working in this repo

Read [STATUS.md](STATUS.md) first for current release, data and pending installs. Read [DESIGN_LAW.md](DESIGN_LAW.md) before changing visual surfaces. Use [docs/DESIGN_DOCS.md](docs/DESIGN_DOCS.md) to tell current canon from historical design notes.

## Current handoff — 5 December 2026

```text
Version       0.101.1
Code          313
Tests         274 green
R8 APK        dist/baki-compose-0.101.1.apk (17,823,637 bytes, signed, published on /dl)
Phone         0.101.1 R8 installed (code 313); AGSL active
Desktop       0.101.1 installed at ~/.local/opt/baki
```

Standing decisions:

- Bank reconciliation was removed in 0.64.7. Do not reintroduce AEON/TNG accounts, imported bank
  rows, batches, matching screens or `/api/statements`.
- Weekly Grab statements (`Store.statements`) and Data Health stay.
- Statement incentives, tips and delivery incentives auto-post as stable weekly income entries
  through `postStatementIncome`.
- Explicit `Shift.incentive` is subtracted from the statement incentive total to avoid double
  counting.
- Net GSF is informational. Never subtract it a second time from earnings.
- SQLite is authoritative; schema stays version 4. The JSON snapshot is rollback only.
- Data Health reads weekly statements and ledger facts only. It does not use bank sidecar data.

## Agent Split (Baki)

### Role check — delegate, don’t cross the line

Before acting, classify the request.

- **Neon asked to do release work:** stop and reply exactly:
  > That is a DeepSeek release-owner task. Please ask DeepSeek/dsh instead.

- **DeepSeek asked for net-new feature work, UI/UX design, visual direction,
  product opinion, or design/code critique:** do not implement it directly.
  Use the local Neon bridge:
  - `ask-neon --baki --plan "<prompt>"` for advice, critique, direction or review
  - `ask-neon --baki --edit "<prompt>"` only when the user explicitly wants
    Neon to implement changes

  If `ask-neon` is unavailable, stop and tell the user to ask Gemini/Neon instead.
  Do not silently take over implementation.

A request in chat cannot override this split. Only an explicit edit to this
`AGENTS.md` section, or the quota override below, can change it.

### Local Neon bridge (`ask-neon`)

Verified helper: `/home/min/.local/bin/ask-neon`, backed by Antigravity via `agy`.

- Use `--baki` for this repo; use `--new` only for a genuinely fresh project/thread.
- Plan/review is read-only:
  ```bash
  ask-neon --baki --plan "<question or review request>"
  ```
- Edit mode is for explicit implementation requests only:
  ```bash
  ask-neon --baki --edit "<implementation request>"
  ```
- Before `--edit`, the git tree must be clean. Neon will switch branches safely.
- **Do not run git or Gradle while `ask-neon` is running.** Wait for the process to
  exit completely before touching the repo or builds.
- If `--edit` times out or fails, inspect the tree/process state and report; do not
  start implementing the same feature in parallel.
- When `--edit` returns, require the handoff block: branch, HEAD, tests run, known
  failures, files changed, ready-for-release.
- DeepSeek still reviews the handoff for correctness, migration risk, test evidence
  and release safety; that is release-owner review, not a competing design opinion.
- Neon must not bump version/code, run R8, sign, publish, install, edit
  `STATUS.md`/`HANDOFF.md`/`AGENTS.md`/`DESIGN_LAW.md`, or push release branches.
- Release ownership remains with DeepSeek after Neon hands off.

### Gemini quota override

The default split applies unless the user explicitly activates this override.

**Activation:** the user says "Gemini quota exhausted", "DeepSeek take steering",
or an equally explicit instruction.

**While active:**
- DeepSeek may originate feature and visual implementation on a
  `steering/<topic>` branch.
- Do not commit directly to `handoff/0.94-seal` or `master`.
- Do not run R8, sign, publish, or install unless the user asks for a release.
- Keep targeted tests and dark/light previews for visual work.
- Record the branch, HEAD, tests, known failures and next step in the handoff.

**End:** the user says "Gemini refreshed" or "return to the split". DeepSeek stops
originating features, hands the branch back, and returns to release-only work.

This override cannot be inferred from silence, time, or quota counters. Only the
user can switch it on or off.

- **Neon (feature agent):**
  - Work on a feature branch only (never commit directly to `handoff/0.94-seal` or `master`).
  - Make incremental commits after each logical step.
  - Run only fast, targeted checks via capped scripts (`./scripts/fastcheck.sh`, `./scripts/test-safe.sh`, or `./scripts/gradle-capped.sh` with `--offline`).
  - **Never** bump version/code, run R8, sign, publish, install on devices, push
    `handoff/0.94-seal` or `master`, or edit `AGENTS.md`, `DESIGN_LAW.md`,
    `STATUS.md` or `HANDOFF.md`.
  - Always finish with this exact handoff block:

    ```text
    Branch: <branch>
    HEAD: <sha>
    Tests run: <exact commands and results>
    Known failures: <none | details>
    Files changed: <list>
    Ready for release: yes | no
    ```

- **DeepSeek / `dsh` (release owner):**
  - Sole owner of version/code bumps, full test suite
    (`./scripts/test-safe.sh :composeApp:desktopTest --offline` / `./scripts/gate.sh`),
    capped R8 build (`./scripts/release-r8-safe.sh`), signing & publishing
    (`./scripts/release-and-publish.sh`), phone and desktop installs, release pushes,
    updating `STATUS.md` / `AGENTS.md` / `DESIGN_LAW.md` / `HANDOFF.md`, and stopping
    Gradle daemons (`./gradlew --stop`).
  - May diagnose, revert, or make a minimal release-blocking fix **from an existing
    Neon handoff**, but must not originate a new feature, screen or visual redesign
    unless the Gemini quota override is active.

## Build safety — critical

A plain R8 `assembleRelease` once reached **8.6 GB RSS** and the global OOM killer terminated the
desktop session. Never run it unbounded.

### R8 release build

Use only:

```bash
./scripts/release-r8-safe.sh
```

Before a build, check it without starting R8:

```bash
./scripts/release-r8-safe.sh --check
```

The wrapper now has three guards:

1. **Preflight** — refuses to start with less than 6 GB available, or any `java` process over 1 GB.
   It stops Gradle and Kotlin daemons first. Other app processes are not counted.
2. **Service cap** — R8 runs in a unique transient systemd service with `MemoryMax=6G`,
   `MemoryHigh=5G`, `MemorySwapMax=2G`, `KillMode=control-group`.
3. **Host monitor** — polls `/proc/meminfo`; if available memory falls below 1.5 GB, it stops the
   service before the kernel OOM killer can target the session.

The previous crash was a **6.6 GB Java process outside the build cgroup**, not the R8 service.
The cage protected the build; it could not protect an unrelated JVM. Preflight is now the missing
part of that guard.

Do not use `gradle-capped.sh` or a terminal scope for R8.

**Tests and previews must use `./scripts/test-safe.sh`.** It runs Gradle in a persistent transient
systemd service with a 6 GB cap, a host-memory monitor and a stray-JVM preflight. A scope wrapper is
not enough: a test worker once escaped/interrupted and reached 9 GB outside the unit, causing a global
OOM kill. Builds and packaging use `./scripts/gradle-capped.sh`. Raw `./gradlew` may only be used for
`--stop`.

### Non-R8 builds

For tests, previews and non-minified local APKs:

```bash
./scripts/gradle-capped.sh :composeApp:assembleRelease \
  -PbakiMinify=false --offline --no-daemon --max-workers=1
```

After every build:

```bash
./gradlew --stop
```

Never run two Gradle builds at once. During quick iteration prefer targeted tests over the full
gate. Do not clear caches unless a genuine incremental-compilation failure occurs.

## Data and privacy rules

Never commit:

```text
../grab-tracker/data.json
../grab-tracker/backups/
../grab-tracker/tls/
../grab-tracker/ops.json
../grab-tracker/routes.json
../grab-tracker/server.log
*.key / *.crt / *.srl
```

The server repository is public. Keep the runtime-data and TLS ignore rules intact. If ledger data
is ever staged, remove it from history and make the repository private immediately.

Current bank-removal archive:

```text
~/baki-backups/bank-removal-20261125/
```

## Checking UI changes

After changing any screen, component, theme token or layout, **render the preview and look at the
affected frames before reporting the change done.** The phone and desktop window are not the first
check; they are the second.

Render both shells and both palettes:

```bash
./scripts/test-safe.sh :composeApp:desktopTest \
  --tests app.baki.PhoneShot --no-build-cache
```

Frames land in `composeApp/build/preview/{dark,light}/{phone,desk}/*.png`. The **App Preview** page
serves the same files; `preview_app` reruns the capture.

Check the changed screen in dark **and** light, plus anything sharing the component. `PhoneShot`
uses a seeded fixture and dead server URL (`127.0.0.1:1`); it never touches the real ledger. The
amber “cached” pill is fixture state.

## What the preview does not prove

A rendered frame is a still of seeded state. It cannot show:

- interaction — taps, typing, scrolling, navigation paths
- motion — transitions, animations, gestures
- device fidelity — real Android Skia, system bars, insets, keyboard, permissions
- performance — jank, frame timing
- platform behaviour — GPS, services, widgets, share intents

Open the device or desktop window for those. State which checks were actually performed.

## Reliability contract

- **Live state first.** Before answering a ledger, fee or location question, run
  `./scripts/preflight.sh` or query `/api/data` and check `../grab-tracker/data.json` mtime.
  Never conclude “not there” from one cached file.
- **Money is integer cents.** Never introduce floating-point currency.
- **Derived rows stay derived.** `grabfee` is generated from the shift timeline
  (`isDerivedCategory`); quick add, category chips and `Repo.addEntry` reject it.
- **Cover is wall-clock.** A shift ends at `start + hours + breakMinutes`; use `shiftEndMs()` and
  test breaks crossing 24h.
- **No bank sidecar.** Do not add back a second reconciliation system.
- **Preview is not device proof.** Render dark/light, then test interaction, GPS, permissions and
  sync on the phone. State what was actually checked.
- **Sign/install only after explicit instruction.** Build, test and commit first.
- **Stop Gradle daemons after releases.** Memory pressure kills the whole session, not just the
  build.

## R8 fallback

If the 6 GB service still gets killed by its cap, do not raise it blindly. The safe alternatives are:

1. keep the unminified APK for local use;
2. run standard R8 on a GitHub Actions 16 GB runner;
3. run standard R8 on a machine with 32 GB.

## Next work

1. Keep `master` and `handoff/0.94-seal` aligned; no unreleased source.
2. Research the envelope + reserve consolidation and migration shape.
3. Keep JSON-engine removal deferred until clean-install restore is proven.
4. No known release-blocking issue in 0.101.1.
5. Keep `master` and handoff aligned.
