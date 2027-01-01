# ThorBoot - Getting started

## Contents

- [01] [Before you install](#01-before-you-install)
- [02] [Install and set up](#02-install-and-set-up)
- [03] [If something does not work](#03-if-something-does-not-work)
- [04] [For developers](#04-for-developers)

## [01] Before you install

ThorBoot is experimental. Use it at your own risk, and back up anything you
cannot lose first.

You need an AYN Thor with Android 13 and root through Magisk. ThorBoot has been
tested on firmware V1.0.0.377. It does not unlock the bootloader or root the
device for you.

Remove or turn off other boot animation modules first. ThorBoot tells you when
it finds one.

## [02] Install and set up

1. Download the APK from
   [GitHub Releases](https://github.com/ChimeraGaming/Thjalfi---ThorBoot/releases) and
   install it.
2. Open ThorBoot and allow root when Magisk asks.
3. For the fastest start, turn on **Fast Boot**. For your own picture or video,
   open **Image** or **Video** instead and choose the top or bottom screen.
4. Tap **Preview** to check it, then **Use at startup**.
5. Restart the Thor.

Pictures can be JPG, PNG, WebP, BMP or AVIF. Videos can be MP4, MOV, MKV, WebM or
GIF. H.264 MP4 is the safest choice.

Fast Boot shows a black screen, so turning it on replaces your own picture or
video. Save your screens in **Saved** first if you want to come back to them.

To see both screens working, open **Saved** and use **Startup time test**. It
counts to 8.8 seconds on the top screen and 18.3 on the bottom: the average
startup with Fast Boot and with stock on the Thor it was made on. Tapping
its picture previews the count. In a real start both clips play to the end, so
that start takes about 25 seconds.

Videos play to the end by default, and the start lasts until both screens have
finished. Android ends the animation after about 32 seconds, so keep videos
shorter than that. For a faster start, choose **Stop early** on the **Ending**
page for the top screen and **Loop until then** for the bottom.

## [03] If something does not work

Open ThorBoot, tap **Restore stock startup** and restart.

If the Thor does not finish starting, the display fix turns itself off after two
unfinished starts. You can also start in Magisk's safe mode, which turns off all
modules.

If the problem remains,
[open an issue](https://github.com/ChimeraGaming/Thjalfi---ThorBoot/issues) with the app
version, firmware version, Magisk version, your other modules and the steps to
reproduce it. Leave serial numbers and personal files out of public reports.

## [04] For developers

Start with [Building](Documentation/GettingStarted/Building.md) and
[Contributing](CONTRIBUTING.md). The
[architecture guide](Documentation/Development/Architecture.md) explains where
the code lives.
