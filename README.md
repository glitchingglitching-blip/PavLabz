# PavLabz Installer v0.27

[Download PavLabz Installer v0.27](https://github.com/glitchingglitching-blip/PavLabz/releases/download/installer-v0.27/PavLabz-Installer-v0.27.apk)

## Repair Pavlov Shack 2483

The Pavlov option now repairs the standalone PAK layout for Pavlov Shack **1.0.32 (build 2483)**. It uses your own saved 2483 backup PAKs as individual files or in a ZIP saved on the headset. The release contains the installer and its source. Game PAKs are supplied by the user.

1. Copy your backup ZIP or loose PAKs to a folder you can open in the Quest file picker, such as Downloads. Keep the original filenames.
2. Close Pavlov. Open PavLabz, choose **Reconnect access** to refresh the helper, and select **Pavlov**.
3. Choose **Select backup ZIP or PAKs for Pavlov 2483** and choose your ZIP or the individual PAKs. A folder inside the ZIP is fine. The installer reads only the needed entries. Some file providers require a temporary copy of the ZIP, which the app removes when finished. Select all eight PAKs in the repair set; the installer transfers each to its matching filename.

The installer checks the installed game build and the eight PAKs in the repair set. Other expected PAKs, including pakchunk1011, do not require a backup selection. It stages selected repair files in the game folder, and replaces each matching filename directly, without comparing their sizes or hashes against the reference. It cannot confirm their contents match the saved reference. Existing overflow files remain in place. The installer removes an empty `update` folder. If it contains files, use **View Pavlov OBB folder** to inspect it before retrying. Each replacement is atomic. If the headset powers off during the final replacements, reopen the installer and repeat the same selection to finish the set.

The reference hashes came from a saved Quest 2483 install before the local changes. They were not independently confirmed against a fresh store download. If your headset has a different build or fingerprint, obtain the correct files through the original game source.

## Other games

The Contractors 181 and Airsoft 491 options retain their existing download sources. Interrupted GitHub reads can now resume within the same install if GitHub confirms the requested byte range. The installer checks both the parts and the assembled file.

## Verification

The APK build, lint, repair and download regression tests, and upgrade signing certificate check passed. The Quest accepted the 2483 version check and exposes a file picker. A complete repair through the released APK and an in-game launch remain untested on a physical headset.

## Build

From `source`, use JDK 17 and Android SDK 35:

```sh
./gradlew assembleDebug lintDebug
```
