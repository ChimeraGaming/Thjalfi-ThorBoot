# AYN Thor boot research

Tested on one AYN Thor over USB on 31 December 2026. Every reading comes from the boot that started at 11:35 that day, unless noted. Nothing on the device was changed.

Status labels:

- **Confirmed**: read directly from the device.
- **Reproduced**: seen on more than one boot.
- **Experimental**: the firmware contains the mechanism, but it has not been tried here.
- **Unsupported**: the firmware has no mechanism for it.
- **Unknown**: not established yet.

## Main findings

1. The display service (SurfaceFlinger) crashes at almost the same point on every recorded boot, and Android waits about 5 seconds before restarting it. This is the largest avoidable delay found. **Reproduced.**
2. The stock Thor animation does not force Android to wait. Both of its parts can be interrupted. **Confirmed.** Whether removing it shortens the boot is **Unknown** until it is timed.
3. The firmware has a setting, `persist.sys.customanim.boot`, that points the boot animation at any file path. Standard Android 13 does not have it. **Experimental.**
4. The first AYN logo is a plain image in the `splash` partition. It is separate from the boot animation. Replacing it means writing to a partition. **Experimental.**
5. The firmware can show the same animation on both screens. It has no way to play a different animation on each. **Experimental** for mirroring, **Unsupported** for independent screens.

## Device

| Item | Value |
| --- | --- |
| Model | AYN Thor (`kalama`), Snapdragon 8 Gen 2 |
| Memory and storage | 16 GB class (15,547,444 kB visible), 934 GB data partition, 135 GB free |
| Android | 13 (SDK 33), arm64-v8a with 32-bit support |
| Firmware | `Thor_V1.0.0.377_20260206_165408_user` |
| Fingerprint | `qti/kalama/kalama:13/TKQ1.231222.001/eng.Thor.20260206.163241:user/release-keys` |
| Security patch | 1 January 2024 |
| Kernel | 5.15.123-android13-8 |
| Bootloader | Unlocked. Verified Boot state is orange, AVB 1.2, dm-verity enforcing |
| SELinux | Permissive. An AYN service, `pservice`, calls `setenforce` during startup |
| Root | Magisk 30.7, working from ADB |
| Partitions | A/B with virtual A/B, slot `_a` active. System, product and vendor sit inside `super` |

Permissive SELinux matters. A method that works here could fail if later firmware switches to enforcing.

### Magisk modules

| Module | State | Effect |
| --- | --- | --- |
| `thor_boot_miv` | On | Replaces the boot animation with the "Modded in the Valley" image |
| `nothorbootanim` | Off | Blank boot animation |
| `odin2portal-tweaks` | On | Sets screen density 369 and 15 media volume steps |

### Displays

| | Top | Bottom |
| --- | --- | --- |
| Android display id | 0 | 4 |
| Physical id | 4630946441858561667 | 4630946482288158084 |
| Panel, native portrait | 1080 x 1920 | 1080 x 1240 |
| As used, rotated | 1920 x 1080 | 1240 x 1080 |
| Refresh rates | 60 and 120 Hz | 60 and 120 Hz |
| Panel driver | `icna3520` | `ch13726a` |

The kernel reports the bootloader picture carried over on 1 of 2 displays. That fits the bottom screen starting later.

## Boot animation files

| | Stock | Currently active |
| --- | --- | --- |
| Size | 130,364,544 bytes | 2,825,803 bytes |
| Frames | 201 PNG, 1920 x 1080, 8-bit palette | 1 PNG, 1920 x 1080 |
| Frame rate | 30 | 1 |
| `desc.txt` | `p 1 1 part0`, then `p 0 0 part1` | `p 1 0 part0` |
| Length | 200 frames, 6.67 s, then holds the last frame until Android is ready | 1 s |
| ZIP method | Stored | Stored |
| Audio, trim or per-display files | None | None |
| Owner, mode, context | root:root, 0644, `system_file` | root:root, 0644, `system_file` |

SHA-256, stock: `7dc3f8327a28181f38557661f06fb3ed08785a901401d2d13e6ffe8c175c5ea5`

SHA-256, active: `fd9fce247f08affb88839bf73661e009643a6d0a57a37360b8f9a1531dfd1d3f`

Both paths, `/product/media/bootanimation.zip` and `/system/product/media/bootanimation.zip`, showed the active file. The stock file is still intact underneath the Magisk override. `/system/media`, `/vendor/media`, `/odm/media` and `/oem/media` do not exist.

The active module describes its image as lasting 3 seconds. Its `desc.txt` asks for one frame at 1 frame per second, and the player exited after about 1 second.

### Which file is played

Read from the device's own `libbootanimation.so`. The first readable file wins.

1. `/product/media/bootanimation-encrypted.zip`, then the `/system/media` copy, only while storage is in the old encrypted state
2. The path in `persist.sys.customanim.boot`
3. `/apex/com.android.bootanimation/etc/bootanimation.zip`
4. `/product/media/bootanimation.zip`, or `bootanimation-dark.zip` when `ro.boot.theme` is 1
5. `/oem/media/bootanimation.zip`
6. `/system/media/bootanimation.zip`

Step 2 is absent from the Android 13 source. A matching `persist.sys.customanim.shutdown` exists for shutdown. Both are empty on this device. The player refuses archives with compressed entries.

## Boot stages

Times are seconds since the kernel started. Time before that is not visible to Android and needs filming.

| Time | Stage | Controlled by |
| --- | --- | --- |
| Before 0 | Power-on, bootloader, AYN logo appears | Bootloader (`xbl`, `uefi`, `abl`) and `splash` |
| 0.0 | Kernel starts | Kernel |
| 2.3 | Both display panels attached | Kernel display driver |
| 4.30 | Zygote starts | Android init |
| 4.59 | SurfaceFlinger starts | Android init |
| 4.95 | SurfaceFlinger aborts, Zygote is killed | See below |
| 5.07 | Graphics driver name is set to `adreno` | Qualcomm startup script |
| 5.08 | Zygote starts again | Android init |
| 9.60 | SurfaceFlinger starts again | Android init, 5 second restart limit |
| 9.70 | Boot animation service starts | SurfaceFlinger |
| 10.42 | First animation frame | Boot animation service |
| 11.45 | Active animation finishes by itself | Its `desc.txt` |
| 12.35 | Android stops the boot animation | Window manager |
| 12.39 | Boot completed | Android |

Nothing else was found drawing to the top screen before 10.42, so the AYN logo probably stays visible until then. If so, much of the AYN logo time is really the kernel and Android starting behind it. Filming will settle this.

### The 5 second delay

SurfaceFlinger aborts with `no suitable EGLConfig found, giving up`. It starts at 4.59, but the property that names the graphics driver, `ro.hardware.egl`, is not applied until 5.07. Android then waits until 5 seconds after the first start before trying again. System startup sits in `WaitForDisplay` for 3.9 seconds of that.

The same crash is in 20 of the 32 crash records kept on the device, from 14 November to 31 December. It is present for all five of the most recent recorded boots.

- Crash and restart delay: **Reproduced**.
- Late driver property as the cause: likely from the timing, not proven.
- Setting `ro.hardware.egl=adreno` earlier through a Magisk module: **Experimental**. If the cause is right, it could save up to about 5 seconds.

It is not known whether the crash also happens without Magisk.

## Initial AYN logo

- `splash` is 32 MB and has one shared copy, not one per slot.
- It holds a `DDPH` header and one 1080 x 1920, 32-bit BMP at offset `0x4000`. The image is the AYN logo, turned sideways to match the panel.
- The UEFI settings have `EnableDisplayImageFv = 0x0` and `EnableSecurityHoleForSplashPartition = 0x1`, which point to `splash` as the logo source.
- No copy of the AYN logo was found in `imagefv`, which holds the battery and temperature pictures.

A black image of the same size should hide the logo, but this is **Experimental**. It writes to a real partition, so Magisk cannot undo it, and a firmware update may restore the logo. It would hide the logo without saving time. ThorBoot should keep this option unavailable until a backup, write, reboot and restore have been tested.

## Two screens at boot

| Mode | Status | Reason |
| --- | --- | --- |
| Top only | Reproduced | Default. The display list setting is empty |
| Both, mirrored | Experimental | The player supports `persist.service.bootanim.displays` with physical ids |
| Bottom only | Unsupported by the player | The top screen is always included |
| Independent animations, sizes or timing | Unsupported by the player | It loads one archive and draws one surface |

How a 1920 x 1080 animation is fitted to the 1240 x 1080 bottom screen is **Unknown**.

## Startup times

| Measure | Result |
| --- | --- |
| Kernel start to boot completed | 12.39 s, one boot |
| Power-on to launcher | Not measured |
| Stock animation | Not measured |
| Earlier figures (24 s stock, 14 s modified) | Not reproduced yet |

## References

- Android 13 boot animation source and `FORMAT.md`: read. `FORMAT.md` lists two file locations, which is incomplete for this device.
- Android init documentation: read. A service that exits is restarted 5 seconds after its last start by default.
- Magisk module guide: read. Files for `/product` belong under `system/product` in a module.
- [BootStudio](https://github.com/gauthier1024/BootStudio): exists, GPL-3.0, active. README reviewed. Mounts animations from a module script.
- [KitsuneBoot](https://github.com/Yervant7/KitsuneBoot): exists, GPL-3.0, active. README reviewed. Converts video with MediaCodec and warns above 90 MB. The stock Thor file is 130 MB, so that limit is not a Thor limit.
- YouTube short: page and visible comments read. No technical detail there.
- The four Reddit links: not read, the site blocked access.

Using code from either project would require releasing ThorBoot under GPL-3.0. No code has been taken from them.

## Next tests

1. Reboot several times with no changes, to get a baseline.
2. Try the graphics driver fix and compare.
3. Time the stock, blank and custom animations over several boots each.
4. Try the custom path setting and the two-screen setting.
5. Film a cold start to time the stages Android cannot see.
