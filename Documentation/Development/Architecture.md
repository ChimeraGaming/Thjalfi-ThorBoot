# Architecture

ThorBoot is one Android app written in Kotlin with Jetpack Compose. It runs
short shell scripts as root and does not keep a service running.

## Contents

- [01] [Where features live](#01-where-features-live)
- [02] [What is written to the device](#02-what-is-written-to-the-device)
- [03] [The bottom screen player](#03-the-bottom-screen-player)

## [01] Where features live

Paths are relative to `app/src/main/java/com/chimeragaming/thorboot`.

| Feature | Files |
| --- | --- |
| Main page and Fast Boot | `MainActivity.kt`, `Actions.kt`, `Panes.kt` |
| Root commands | `RootShell.kt`, `Scripts.kt`, `BottomScripts.kt` |
| Reading and changing the setup | `BootManager.kt`, `BootConfig.kt` |
| Startup times | `BootReceiver.kt`, `BootTimes.kt` |
| Pictures | `ImageScreen.kt`, `ImageEdit.kt`, `AnimationPlan.kt` |
| Videos and GIFs | `VideoScreen.kt`, `VideoSource.kt`, `VideoConverter.kt`, `VideoPlan.kt`, `FrameRenderer.kt` |
| Writing and reading animations | `BootAnimationArchive.kt`, `AnimationReader.kt` |
| Preview | `Simulator.kt` |
| Saved screens | `SavedTab.kt`, `SavedScreens.kt` |
| Bottom screen at startup | `BottomPlayer.kt`, `Lengths.kt` |

## [02] What is written to the device

| Location | Purpose |
| --- | --- |
| `persist.sys.customanim.boot` | Tells the Thor which animation to play |
| `/data/local/thorboot` | The top animation, or a blank one for Fast Boot |
| `/data/adb/modules/thorboot` | The display fix |
| `/data/local/thorboot-bottom` | The bottom animation and its player |
| `/data/adb/modules/thorboot_bottom` | Starts the bottom player |

**Restore stock startup** removes all of these.

## [03] The bottom screen player

`BottomPlayer.kt` is not part of the app's own process. Magisk starts it early
as root with `app_process`, from a copy of the APK. It draws on the bottom
screen until the top animation ends, then hands the screen back. See
[the research](../Research/BootResearch.md#a-separate-animation-on-the-bottom-screen)
for why it works this way.
