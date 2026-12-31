# Thjalfi - ThorBoot

<img src="docs/images/logo.png" alt="ThorBoot logo" width="200">

Your boot. Your way.

ThorBoot changes how the AYN Thor starts up. It needs root through Magisk.

This is an early version. It can:

- Skip the Thor animation
- Show your own picture or video while the Thor starts, with a full-screen preview
- Show a different picture or video on each screen (experimental)
- Save pairs of screens, and share, export and import them as one `.thorboot` file
- Fix a display crash that adds about 4 seconds to most starts
- Hide the AYN logo (experimental)
- Restore stock startup
- Record startup times and compare them with stock

It has been tested on one AYN Thor with Android 13, firmware V1.0.0.377. The measurements are in [docs/device-research.md](docs/device-research.md).

## Undoing changes

Use **Restore stock startup** in the app, then restart. Do this before uninstalling.

If the Thor does not start properly, the display fix turns itself off after two unfinished starts. You can also start in Magisk's safe mode, which turns off all modules.

Hiding the AYN logo writes to its own partition, so safe mode does not undo it. ThorBoot saves the original logo first, and **Restore stock startup** puts it back.

## Building

Install the Android SDK, then run `gradlew assembleDebug`.

Any `.thorboot` files in `app/src/main/assets/stock` come with the app as saved screens.

## Credits

The logo image was generated with Gemini AI.
