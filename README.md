# Thjalfi - ThorBoot

[![Release v1.0.0](https://img.shields.io/badge/release-v1.0.0-8957e5?style=for-the-badge&logo=github)](https://github.com/ChimeraGaming/Thjalfi---ThorBoot/releases)
![Android](https://img.shields.io/badge/Android-13-3DDC84?style=for-the-badge&logo=android&logoColor=white)
[![Star this repository](https://img.shields.io/github/stars/ChimeraGaming/Thjalfi---ThorBoot?style=for-the-badge&logo=github&label=STAR%20THIS%20REPOSITORY&color=f5c542)](https://github.com/ChimeraGaming/Thjalfi---ThorBoot)

<img src="Documentation/Images/Logo.png" alt="ThorBoot logo" width="200">

**Your boot. Your way.**

**ThorBoot** changes how the AYN Thor starts up. Skip the stock animation, or
show your own picture or video on each screen.

> [!WARNING]
> ThorBoot is **experimental**. It uses root to change how your device starts.
> **Use it at your own risk.** Back up anything you cannot lose first.

It needs root through Magisk. It has been tested on one AYN Thor with
Android 13, firmware V1.0.0.377.

<img width="800" alt="ThorBoot on the top screen" src="Documentation/Images/TopScreen.png">
<img width="517" alt="ThorBoot on the bottom screen" src="Documentation/Images/BottomScreen.png">

## Features

| Feature | Top screen | Bottom screen |
| --- | :-: | :-: |
| Your own picture | ✓ | Preview |
| Your own video or GIF | ✓ | Preview |
| Full-screen preview before you restart | ✓ | ✓ |
| Skip the stock animation | ✓ | ✓ |
| Save, share, import and export screens | ✓ | ✓ |

ThorBoot also fixes a display crash that adds about 4 seconds to most starts,
records your startup times, and can restore the stock startup.

✓ means the feature works on the tested device.  
Preview means the feature works in tests but is still being verified.

## Startup times

| Setup | Average | Saved |
| --- | :-: | :-: |
| Stock | 18.2 s | |
| Fast Boot | 8.9 s | 9.3 s (51%) |

Measured from the kernel starting to Android reporting that it has started.
Time in the bootloader is not included, and it stays the same. See
[Startup times](Documentation/Research/BootResearch.md#startup-times) for every
setup that was measured.

## Undoing changes

Use **Restore stock startup** in the app, then restart. Do this before
uninstalling.

If the Thor does not start properly, see
[If something does not work](First_Steps.md#03-if-something-does-not-work).

<details>
<summary><strong>License</strong></summary>

Copyright (c) 2026 ChimeraGaming.

Original ThorBoot project material is licensed under
[GNU GPL version 3 only](LICENSE) (`GPL-3.0-only`).

ThorBoot is open source. Anyone may use, edit, change, fork and share it, as
long as any version they share stays open source under the same license. The
license has the full terms.

Third-party libraries keep their own licenses, and the bundled pictures belong
to their owners. The GPL does not cover those pictures. See
[NOTICE.md](NOTICE.md).

</details>

<details>
<summary><strong>Open Source</strong></summary>

Source, build instructions and device research are available in this
repository. Start with [Getting started](First_Steps.md) or the
[full guide index](Documentation/README.md).

### How it works

| What do you want to understand? | Start here |
| --- | --- |
| What happens while the Thor starts | [Boot stages](Documentation/Research/BootResearch.md#boot-stages) |
| Where the boot animations are stored | [Boot animation files](Documentation/Research/BootResearch.md#boot-animation-files) |
| Why most starts lose 4 seconds | [The 5 second delay](Documentation/Research/BootResearch.md#the-5-second-delay) |
| What was found about the AYN logo | [Initial AYN logo](Documentation/Research/BootResearch.md#initial-ayn-logo) |
| How each screen gets its own animation | [Two screens at boot](Documentation/Research/BootResearch.md#two-screens-at-boot) |
| What is inside a `.thorboot` file | [File format](Documentation/Technical/FileFormat.md) |
| Where the code for a feature lives | [Architecture](Documentation/Development/Architecture.md) |

### Build and contribute

Clone the repository and follow
[Building](Documentation/GettingStarted/Building.md). See
[CONTRIBUTING.md](CONTRIBUTING.md) before opening a pull request. Use GitHub
Issues for bugs, compatibility problems and feature requests.

See [Security](SECURITY.md) for reporting security issues and
[Changelog](CHANGELOG.md) for release notes.

### Repository layout

```text
app/                      Android app, bundled screens and unit tests
Documentation/            Setup, development and device research guides
gradle/                   Gradle wrapper
.github/                  Issue and pull request templates
```

</details>

## References

<details>
<summary><strong>Android and Magisk</strong></summary>

- [Boot animation format](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/cmds/bootanimation/FORMAT.md)
- [Magisk module guide](https://topjohnwu.github.io/Magisk/guides.html)

</details>

<details>
<summary><strong>Related projects</strong></summary>

- [BootStudio](https://github.com/gauthier1024/BootStudio)
- [KitsuneBoot](https://github.com/Yervant7/KitsuneBoot)

No code was taken from either project.

</details>

## Disclaimer

ThorBoot is independent and is not affiliated with or endorsed by AYN, Google or
the Magisk project. Names and trademarks belong to their respective owners.

ThorBoot is experimental and changes how your device starts. Use it at your own
risk. It comes without any warranty, as the license explains.
