# Peter's Olauncher fork

Personal fork of [Olauncher](https://github.com/tanujnotes/Olauncher) (GPLv3 — see LICENSE).
Not the official Olauncher app.

## Changes from upstream v6.11.5

- Application ID changed to `app.olauncher.peter` and app name to "Olauncher (Peter)",
  so it installs alongside the original instead of replacing it.
- Home-screen apps can be rearranged: long-press a home app and choose
  **Move up** / **Move down** (or **Change app** for the original app picker).
  Swapping preserves package, activity, user profile and pinned-shortcut details.

## Building

Push to GitHub and run the "Build debug APK" workflow (Actions tab), then download
the `olauncher-peter-debug-apk` artifact. Or locally with JDK 17 + Android SDK 36:

    ./gradlew assembleDebug

Debug builds are signed with a throwaway debug key; a properly signed release
build (own keystore, kept out of this repo) is needed before relying on updates
installing over the top.
