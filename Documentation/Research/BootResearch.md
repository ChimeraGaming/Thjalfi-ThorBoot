# AYN Thor boot research

Tested on one AYN Thor over USB on 31 December 2026. The boot stage readings come from the cold start at 11:35 that day, with the "Modded in the Valley" module on. The startup times come from 15 later restarts with the stock animation or a blank one. All test changes were removed afterwards.

Status labels:

- **Confirmed**: read directly from the device.
- **Reproduced**: seen on more than one boot.
- **Experimental**: the firmware contains the mechanism, but it has not been tried here.
- **Unsupported**: the firmware has no mechanism for it.
- **Unknown**: not established yet.

## Main findings

1. The display service (SurfaceFlinger) crashed on 19 of 20 boots without the fix, and Android waits about 5 seconds before restarting it. Naming the graphics driver earlier stopped the crash on all 22 boots that used it and saved about 4.2 seconds. **Reproduced.**
2. The stock Thor animation does hold up the boot, by about 5.8 seconds compared with a blank one. **Reproduced.**
3. With both changes, the time from kernel start to boot completed fell from 18.2 to 8.9 seconds. **Reproduced.**
4. The firmware has a setting, `persist.sys.customanim.boot`, that points the boot animation at any file path. Standard Android 13 does not have it. It worked on all 22 boots that used it. **Reproduced.**
5. The first AYN logo is a plain image in the `splash` partition. It is separate from the boot animation. **Confirmed.** It can be replaced and put back with root, but this saves no time, so ThorBoot leaves it alone. **Reproduced.**
6. Screen captures show the same animation on both screens, cropped on the bottom one. The Thor's own player cannot play a different animation on each, but ThorBoot can draw the bottom one itself. Both are **Experimental**.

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

State during the restarts:

| Module | State | Effect |
| --- | --- | --- |
| `thor_boot_miv` | Off (on for the 11:35 cold start) | Replaces the boot animation with the "Modded in the Valley" image |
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

| | Stock | Modded in the Valley |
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

SHA-256, Modded in the Valley: `fd9fce247f08affb88839bf73661e009643a6d0a57a37360b8f9a1531dfd1d3f`

Both paths, `/product/media/bootanimation.zip` and `/system/product/media/bootanimation.zip`, showed the replacement while its module was on. The stock file is still intact underneath the Magisk override. `/system/media`, `/vendor/media`, `/odm/media` and `/oem/media` do not exist.

The replacement module describes its image as lasting 3 seconds. Its `desc.txt` asks for one frame at 1 frame per second, and the player exited after about 1 second.

### Which file is played

Read from the device's own `libbootanimation.so`. The first readable file wins.

1. `/product/media/bootanimation-encrypted.zip`, then the `/system/media` copy, only while storage is in the old encrypted state
2. The path in `persist.sys.customanim.boot`
3. `/apex/com.android.bootanimation/etc/bootanimation.zip`
4. `/product/media/bootanimation.zip`, or `bootanimation-dark.zip` when `ro.boot.theme` is 1
5. `/oem/media/bootanimation.zip`
6. `/system/media/bootanimation.zip`

Step 2 is absent from the Android 13 source. It was tested with a file in `/data/local`, and the player used it ahead of the stock file. A matching `persist.sys.customanim.shutdown` exists for shutdown and has not been tried. Both are empty by default. The player refuses archives with compressed entries.

## Boot stages

Times are seconds since the kernel started. Time before that is covered under [Initial AYN logo](#initial-ayn-logo).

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

A temporary Magisk module set these values before the display service started, using only `system.prop`:

```
ro.hardware.egl=adreno
ro.hardware.vulkan=adreno
ro.opengles.version=196610
vendor.gralloc.disable_ubwc=0
vendor.display.gpu_rendering=true
```

They are the same values the firmware sets for itself moments later. The crash did not happen on any of the 7 boots with the module, and happened on all 8 restarts without it. **Reproduced.**

It is not known whether the crash also happens without Magisk. Longer use with the module, including games and sleep, has not been tested.

### Why the stock animation costs time

Android asks the animation to stop, then waits for the player to exit. On the stock animation, the player still ran through all of its first part, about 6.9 seconds, before moving on. The parts are marked as interruptible, so by the standard rules it should have stopped sooner. The tests below explain it.

### When the animation can stop

Six test animations, each a still image at 30 fps, one start each with the graphics fix on.

| Layout | Animation started | Animation ended |
| --- | --- | --- |
| One part, `p 300 0` (10 s) | 5.8 | 16.0 |
| One part, `c 1 149` (5 s) | 5.9 | 10.9 |
| One endless part, `p 0 0` | 5.9 | 38.4 |
| One endless part, JPEG frames | 6.0 | 38.3 |
| `c 1 0`, then `p 0 0` | 5.9 | 8.7 |
| `c 1 0`, then `p 300 0` | 6.0 | 8.9 |

The first part always plays in full, even when it is marked `p`. The player notices that Android is ready only from the second part on. An endless first part holds up the start until Android gives up after about 30 seconds. **Reproduced.**

Animations made in the app, with the graphics fix on:

| Animation | Boots | Boot completed |
| --- | --- | --- |
| Still image, 3 s, with fades | 2 | 9.10, 9.22 |
| Video, 3 s, stop early | 1 | 8.73 |
| Video, 6 s, stop early | 1 | 8.99 |
| Video, 3 s, looping | 1 | 8.90 |

A video that can stop early or loop took no longer to start than a blank screen. The 6 second video was cut off after about 2.9 seconds, when Android was ready.

ThorBoot therefore puts a single short part first and the main image second. JPEG frames also work.

### Playing videos to the end

A part marked `c` plays in full even after Android is ready. The bottom screen's player stops when the top animation ends, so ThorBoot adds a last `c` part to a shorter top animation. It holds the final frame until the bottom video is done. One or two starts each:

| Top | Bottom | Top animation started | Top animation ended |
| --- | --- | --- | --- |
| 8.9 s | 18.4 s | 6.0 | 25.0 |
| 10 s at 30 fps | 20 s at 30 fps | 6.1, 6.3 | 26.7, 27.0 |
| 45 s | 20 s at 30 fps | 6.3 | 38.8 |

In the second row the bottom player showed all 600 frames. **Reproduced.** In the last row Android logged `BOOT TIMEOUT: forcing display enabled` and ended the animation after 32.5 seconds, so longer videos are cut off. One start. **Confirmed.**

### Time until the home screen

Seconds since the kernel started, on the test device's own launcher.

| Setup | Starts | Boot animation ends | Home screen drawn |
| --- | --- | --- | --- |
| Stock | 4 | 18.13 to 18.24 | 19.03 to 19.19 |
| Fast Boot | 4 | 8.67 to 8.93 | 9.63 to 9.96 |
| Fast Boot, home app, System UI and Settings fully precompiled | 3 | 8.83 to 8.91 | 9.97 to 10.02 |

Android already loads much of this side by side. System UI starts about 7.8 seconds in, while other services are still starting. The home app has to wait until storage is unlocked, and then takes about 0.6 seconds to draw. About 30 more processes start after the home screen is on.

Full precompiling did not help and was undone.

## Initial AYN logo

- `splash` is 32 MB and has one shared copy, not one per slot.
- It holds a 16 KB header block that starts with `DDPH`, then one BMP at offset `0x4000`. The BMP is 1080 x 1920, 32-bit and uncompressed, with 54 bytes of headers and 8,294,402 bytes of pixels. The image is the AYN logo, turned sideways to match the panel.
- The SHA-256 of the whole partition on firmware V1.0.0.377 is `ecdcb1ddbd99a8edf550753645f77a3d0b2a3aaf938d453e9aead0d6581082e7`.
- The UEFI settings have `EnableDisplayImageFv = 0x0` and `EnableSecurityHoleForSplashPartition = 0x1`, which point to `splash` as the logo source.
- No copy of the AYN logo was found in `imagefv`, which holds the battery and temperature pictures.

### Replacing the logo

ThorBoot had an option to hide the logo during development. It was removed because it saved no time and writes to a real partition. These are the findings from it.

| Finding | Status |
| --- | --- |
| Root can write to `splash`, and the change survives restarts | Reproduced |
| With only the pixels set to zero, and the header block and BMP headers unchanged, the Thor starts normally | Reproduced |
| Writing the original back restores the partition exactly, by checksum | Reproduced |
| The start is no faster without the logo | Reproduced |
| What the screens show with the pixels set to zero | Unknown, nobody has reported watching it |
| Whether a firmware update puts the logo back | Unknown |

The method, for anyone who continues this:

1. Compare the checksum of the whole partition with a known version, and stop if it differs.
2. Copy the whole partition somewhere safe and check the copy.
3. Write only the 4096-byte blocks that hold the BMP, blocks 4 to 2029.
4. Drop the page cache, read the partition back and compare checksums. Put the original back if they differ.

`splash` has no second copy to fall back on, and Magisk's safe mode does not undo a change to it. Keep the backup off the device as well.

### Time spent before the kernel

The kernel log includes the bootloader's own clock readings:

| Stage | Logo shown (40 starts) | Logo black (5 starts) |
| --- | --- | --- |
| Firmware, before the Android bootloader | 2.55 to 2.71 | 2.72 to 2.78 |
| Android bootloader | 0.49 to 0.51 | 0.49 to 0.50 |
| Handover to the kernel | 0.40 to 0.41 | about 0.40 |

The bootloader took the same time either way, so no wait is tied to the logo. The firmware stage grew slowly over the day, before and after the logo change. The cause is not known. The clock may not cover the first moments after the power button is pressed.

The logo stays up while the kernel and Android start. Fixing the display crash shortens that: the first animation frame moved from 10.42 to about 5.7 seconds after the kernel starts.

Turning the animation player off completely (`debug.sf.nobootanimation=1`) gave 8.64, 8.72 and 8.76 seconds, against 8.70 to 8.96 with a blank animation. The gain is too small to separate from normal variation, so ThorBoot does not use it.

## Two screens at boot

| Mode | Status | Reason |
| --- | --- | --- |
| Both, same animation | Experimental | Screen captures of both displays show it with the display list setting empty |
| Top only | Unknown | No setting for it has been found |
| Bottom only | Unsupported by the player | The top screen is always included |
| Different animation on each | Experimental | ThorBoot adds its own player for the bottom screen, see below |

In captures taken at 1240 x 1080, the bottom screen shows the left part of a 1920 x 1080 animation without scaling, so the right side is cut off. Setting `persist.service.bootanim.displays` made no visible difference in one test. These are screen captures. The panel itself has not been watched during a start, so what the eye sees on the bottom screen is not confirmed.

### A separate animation on the bottom screen

Each screen shows one layer stack. Early in the start both screens show stack 0, which is where the Thor's player draws. ThorBoot starts a second player that moves the bottom screen to stack 4, the one Android gives it later, and draws there. Magisk starts it about 5.1 seconds after the kernel, and its first frame appears at about 5.9, together with the top one.

- Around 7 seconds, Android points the bottom screen back at stack 0, once. The player repeats its own setting until the top animation ends, see below.
- The bottom screen is mounted sideways, so the player has to set its rotation as well.
- Asking Android's display service for its settings at the end of the start blocked it for about 2 seconds in one start. The player now waits 10 seconds after the start before checking them.
- The player removes its picture when the top animation ends, and stops itself if anything goes wrong.

#### Keeping the top picture off the bottom screen

Android's change shows the top picture on the bottom screen for a moment. Someone watching a start with an early version saw this. SurfaceFlinger uses the last setting it received before each frame, and a call that sets it waits for the next frame. So the timing matters more than how often it is repeated.

This was measured on a running Thor at 120 Hz. A second process made the same change as Android about 40 to 45 times per test, at random moments, while SurfaceFlinger's layer trace recorded each frame.

| When the setting is repeated | Frames showing the wrong screen |
| --- | :-: |
| 16 ms after the last one (early version) | 19 |
| 4 ms after the last one | 20 |
| 1 ms after the last one | 33 |
| As soon as possible | 36 |
| 3 ms before each frame | 13 |
| 2 ms before each frame | 8 |
| 1 ms before each frame | 5 |
| 0.3 ms before each frame, often too late | 20 |
| 1.5, 1.0 and 0.5 ms before each frame, from three threads | 2 |

ThorBoot uses the last method, with a fourth thread that follows the frame timing. In a real start recorded with the layer trace, the bottom screen kept its own picture in every recorded frame from 6.05 to 10.16 seconds. That is one start, and the test above suggests a single wrong frame can still happen now and then.

#### Timing

| Bottom screen | Starts | Boot completed | Home screen drawn |
| --- | --- | --- | --- |
| Picture, early version | 2 | 8.80, 8.86 | 9.81, 9.85 |
| Picture, current version | 3 | 8.79, 8.85, 8.87 | 9.79, 9.85, 9.84 |
| Video, 30 fps, looping, early version | 1 | 9.03 | 9.99 |

The video played 88 frames in 3.1 seconds. The starts with a picture were made without captures or traces running. Captures from other starts show a different picture on each screen. The current version has not been checked by eye yet.

## Startup times

Restarts through ADB. Times are seconds from kernel start to boot completed, as reported by Android.

| Setup | Boots | Average | Best | Worst | Saved |
| --- | --- | --- | --- | --- | --- |
| Stock | 4 | 18.23 | 18.17 | 18.28 | |
| Stock animation with graphics fix | 4 | 14.08 | 13.87 | 14.23 | 4.2 s (23%) |
| Blank animation | 3 | 12.42 | 12.27 | 12.54 | 5.8 s (32%) |
| Blank animation with graphics fix | 3 | 8.90 | 8.82 | 8.96 | 9.3 s (51%) |
| Stock, after removing all test changes | 1 | 18.43 | 18.43 | 18.43 | |

Eleven later stock boots, made while testing the app, took 18.18 to 18.48 seconds when the display service crashed (10 boots) and 14.34 when it did not (1 boot).

"Stock" means the stock boot animation with Magisk and `odin2portal-tweaks` still installed.

These times leave out the bootloader. Power-on to launcher has not been measured, so the earlier 24 and 14 second figures are not directly comparable.

## References

- Android 13 boot animation source and `FORMAT.md`: read. `FORMAT.md` lists two file locations, which is incomplete for this device.
- Android init documentation: read. A service that exits is restarted 5 seconds after its last start by default.
- Magisk module guide: read. Files for `/product` belong under `system/product` in a module.
- [BootStudio](https://github.com/gauthier1024/BootStudio): exists, GPL-3.0, active. README reviewed. Mounts animations from a module script.
- [KitsuneBoot](https://github.com/Yervant7/KitsuneBoot): exists, GPL-3.0, active. README reviewed. Converts video with MediaCodec and warns above 90 MB. The stock Thor file is 130 MB, so that limit is not a Thor limit.
- YouTube short: page and visible comments read. No technical detail there.
- The four Reddit links: not read, the site blocked access.

Both projects use GPL-3.0, as ThorBoot does. No code has been taken from them.

## Next tests

1. Film a cold start to time the stages Android cannot see.
2. Watch or film the bottom screen during a start.
3. Use the graphics fix for longer, including games, sleep and both screens.
4. Find the shortest custom animation that still looks right.
