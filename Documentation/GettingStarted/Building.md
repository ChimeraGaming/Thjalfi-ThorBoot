# Building

## Contents

- [01] [Requirements](#01-requirements)
- [02] [Build an APK](#02-build-an-apk)
- [03] [Run the tests](#03-run-the-tests)
- [04] [Include your own screens](#04-include-your-own-screens)
- [05] [Sign a release](#05-sign-a-release)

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
adds each one to **Saved** once, when that tab is opened. Check that you may
redistribute a picture before sharing a build that includes it.

## [05] Sign a release

Create your own key with `keytool`, then put a `keystore.properties` file next
to `settings.gradle.kts`:

```text
storeFile=C:/path/to/your-key.jks
storePassword=
keyAlias=
keyPassword=
```

Run the `assembleRelease` task. Git ignores this file and `.jks` files. Keep both
private, and back up the key: Android only accepts updates signed with the same
one. Without this file the release APK is unsigned.
