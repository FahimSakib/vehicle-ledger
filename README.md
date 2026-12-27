# Vehicle Ledger (যানবাহন হিসাব)

Lightweight, local-only Android app for fast daily vehicle cost and income tracking.

## Features

- **Home screen**: Separated Dusk vehicle plates (**no avatars**) with Name, Number/Token, optional note tag, Archive button (no Delete on Home), and all-time totals in consistent order: **Net | Cost | Income**.
- **Excel-style Sheet**: Full-height scrollable sheet (no footer button) with uneditable `Date`, editable whole-number `Cost`, and editable whole-number `Income` cells. Debounced auto-save (`280ms`) with immediate flush on focus loss, pause, or leaving the screen.
- **Zero-cron month expansion**: Starts from when each vehicle is added through the end of the current month. On the last day of any month, the next month automatically appears on open/resume — zero background services or battery drain.
- **Auto-scroll to Today**: Opens directly at today's row with a left rail highlight and a quick **Today** jump pill.
- **Collapsible months**: Older months collapse cleanly with a single-state **Expand all / Collapse all** toggle. The current month always stays expanded.
- **Opening balance rule**: Optional opening cost and income live in Add/Edit Vehicle (not cluttering the sheet). Once any date-wise non-zero entry exists, both opening inputs are disabled (enforced in both UI and repository).
- **Archive & safe Delete**: Vehicles archive from Home. Inside Archive, vehicles can be restored or permanently deleted after a confirmation dialog.
- **Bilingual (`en` / `bn`)**: Instant switch between English and Bengali (labels, month names, Bengali numerals `০-৯`, accepting both English and Bengali keypad input). Remembered locally via DataStore.
- **In-app GitHub Release updater (`v0.0.x` beta)**: Tap the download button on Home to check GitHub Releases (including prereleases), download the `.apk` with live progress, and launch Android's package installer in one click. Zero background polling.
- **Hallmark Dusk theme**: Dark slate smoked-glass plates with lit top rim, light mode bone wells, periwinkle (income) and apricot (cost) signals. Follows system Light/Dark automatically.

## Zero-data-loss updates (IMPORTANT)

Android preserves all Room SQLite data and DataStore preferences across updates **only if every release APK shares the exact same signing key and `applicationId`**.

Before pushing `v0.0.2` (so your first beta users never need to uninstall), generate one release keystore locally and save it as GitHub Actions secrets:

```bash
keytool -genkeypair -v -keystore release.jks -alias vehicleledger \
  -keyalg RSA -keysize 2048 -validity 10000
base64 -w 0 release.jks
```

Add these 4 repository secrets (**Settings → Secrets and variables → Actions**):
- `KEYSTORE_BASE64` — base64 output of `release.jks`
- `KEYSTORE_PASSWORD` — keystore password
- `KEY_ALIAS` — `vehicleledger`
- `KEY_PASSWORD` — key password

Keep `release.jks` backed up privately (never commit it to git).

## Publishing a Beta Release

Push a tag starting with `v0.` (for example `v0.0.1`, `v0.0.2`):

```bash
git tag v0.0.2
git push origin v0.0.2
```

GitHub Actions builds the R8-minified APK, computes `versionCode` automatically, and publishes a prerelease on GitHub Releases with `vehicle-ledger-v0.0.2.apk` attached.

## Tech stack

- Kotlin 2.0.21 + Jetpack Compose (BOM 2024.12.01) + Material 3
- Room 2.6.1 (SQLite, sparse non-zero storage)
- DataStore Preferences 1.1.1 (language choice)
- Manual DI (`AppContainer`), hand-authored vector icons, zero extra networking libs (`HttpURLConnection` + `FileProvider`)
