# The .thorboot file format

A `.thorboot` file holds one saved screen. It is a ZIP file.

## Contents

- [01] [What is inside](#01-what-is-inside)
- [02] [Checks on import](#02-checks-on-import)

## [01] What is inside

| File | Needed | Contents |
| --- | :-: | --- |
| `thorboot.txt` | ✓ | `version=1` and `name=`, one per line |
| `top.zip` | | A 1920 x 1080 Android boot animation |
| `bottom.zip` | | A 1240 x 1080 Android boot animation |

At least one animation must be there. A missing one leaves that screen as stock.
The boot animations use Android's
[normal format](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/cmds/bootanimation/FORMAT.md).

ThorBoot can also import a plain boot animation, if its size matches one of the
screens.

## [02] Checks on import

Only the three names above are read, and nothing is unpacked anywhere else. An
import is refused when:

- the version is not 1
- an animation is the wrong size for its screen, or cannot be read
- a repeating part on the top screen has more than 120 frames, because the
  Thor's player keeps them all in memory
- the parts that must always finish take longer than 60 seconds, because they
  would hold up the start
- a file is larger than 2 GB
