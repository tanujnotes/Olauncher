# PeteOS — Peter's Olauncher fork

Personal fork of [Olauncher](https://github.com/tanujnotes/Olauncher) (GPLv3 — see LICENSE).
Not the official Olauncher app.

## Changes from upstream v6.11.5

- Application ID changed to `app.olauncher.peter` and app name to "Olauncher (Peter)",
  so it installs alongside the original instead of replacing it.
- Home-screen apps can be rearranged: long-press a home app and choose
  **Move up** / **Move down** (or **Change app** for the original app picker).
  Swapping preserves package, activity, user profile and pinned-shortcut details.

## Building

Push to GitHub and run the "Build signed APK" workflow (Actions tab), then download
the `olauncher-peter-apk` artifact. Or locally with JDK 17 + Android SDK 36:

    ./gradlew assembleRelease  # needs KEYSTORE_* env vars, see workflow

Release builds are signed with Peter's own keystore, supplied to GitHub Actions
via repository secrets (KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS,
KEY_PASSWORD) and never committed to this repo. Keep a backup of the keystore
and password: losing them means updates can no longer install over the top.
