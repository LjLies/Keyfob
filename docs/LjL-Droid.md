# Publishing on LjL-Droid

The app side is ready: signed releases are published by `.github/workflows/build.yml` (see
[README.md](../README.md)), and `fastlane/metadata/android/` has the texts, changelogs, icon and
screenshots in English and Italian. `tools/screenshots.sh` renders the screenshots again.

The app was called TextRemote (`io.github.ljlies.textremote`) until just before its first
release; it was never published under that name. Its GitHub repository is still
`LjLies/TextRemote` (if renamed, GitHub redirects the old address, API included).

To add the app to [LjLies/LjL-Droid](https://github.com/LjLies/LjL-Droid), once a release exists
(where it was added as TextRemote, replace `metadata/io.github.ljlies.textremote.yml` and
`metadata/io.github.ljlies.textremote/` with the files below):

1. In `apps.yml`, add:

   ```yaml
     - repo: LjLies/TextRemote
   ```

2. Add `metadata/io.github.ljlies.keyfob.yml`:

   ```yaml
   Categories:
     - Phone & SMS
     - Connectivity
   License: GPL-3.0-or-later
   AuthorName: LjL
   SourceCode: https://github.com/LjLies/TextRemote
   IssueTracker: https://github.com/LjLies/TextRemote/issues
   Changelog: https://github.com/LjLies/TextRemote/releases

   # Name, summary, description and screenshots come from the app's fastlane/metadata/android/
   # (see scripts/fetch_releases.py): setting them here would override all its languages.

   # Only APKs signed with LjL's release key (CN=LjL) are published.
   AllowedAPKSigningKeys: d89130456f9839955a2ea4ba5999cb0fffd881c3933142803b950b8ee8bbf549
   ```

3. Add `metadata/io.github.ljlies.keyfob/en-US/icon.png`: the same file as
   `fastlane/metadata/android/en-US/images/icon.png` here (its source is `docs/artwork/icon.svg`).
4. Add the app to the table in LjL-Droid's README.

While the versionName has a hyphen (`0.1.0-beta1`), releases are pre-releases: F-Droid offers
them only with "unstable updates" on.
