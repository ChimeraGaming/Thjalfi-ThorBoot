# Building

## Contents

- [01] [Requirements](#01-requirements)
- [02] [Build an APK](#02-build-an-apk)
- [03] [Run the tests](#03-run-the-tests)
- [04] [Include your own screens](#04-include-your-own-screens)

## [01] Requirements

- Android Studio, or the Android SDK with platform 37 and a Java 17 or newer JDK
- An AYN Thor with Android 13 and Magisk to try the result

## [02] Build an APK

On Windows:

```powershell
.\gradlew.bat assembleDebug
```

On Linux or macOS:

```bash
sh gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug`. APKs signed with different
keys cannot update each other, so uninstall any other build first. Use
**Restore stock startup** before you do.

## [03] Run the tests

Use the `testDebugUnitTest` task in place of `assembleDebug`. The unit tests
cover the animation layout, stored settings, import checks and display parsing.
They do not need a device. Changes to startup also need a real restart.

## [04] Include your own screens

Put `.thorboot` files in `app/src/main/assets/stock` before building. The app
adds them to **Saved** the first time that tab is opened. Git ignores this
folder, so check that you may redistribute a picture before sharing a build
that includes it.
