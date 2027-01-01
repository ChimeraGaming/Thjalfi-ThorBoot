# Contributing

ThorBoot development, bug reports and feature requests are handled through
[GitHub Issues](https://github.com/ChimeraGaming/Thjalfi---ThorBoot/issues) and pull
requests.

## Contents

- [01] [Make a change](#01-make-a-change)
- [02] [Code and documentation](#02-code-and-documentation)
- [03] [Report a problem or request](#03-report-a-problem-or-request)
- [04] [Licenses and attribution](#04-licenses-and-attribution)

## [01] Make a change

1. Fork the repository and clone your fork.
2. Follow [Building](Documentation/GettingStarted/Building.md). Keep your own
   signing key outside Git.
3. Find the relevant code with the
   [architecture guide](Documentation/Development/Architecture.md).
4. Make a focused change and run the unit tests.
5. Test on a real device when the change affects startup. State the device,
   firmware and what you actually saw.
6. Open a pull request describing the problem, change, tests and remaining
   limitations.

## [02] Code and documentation

Use straightforward code and ordinary comments. Avoid adding a framework or
dependency for a small change.

Every change to the startup must be undone by **Restore stock startup**. Do not
write to partitions, turn off security features or touch files Android needs to
start.

Record device findings in the
[boot research](Documentation/Research/BootResearch.md) with the firmware
version, how it was measured and what is still unknown. Use its status labels,
and report only numbers you measured.

## [03] Report a problem or request

For a bug, provide the app version, firmware version, Magisk version, other
modules, reproduction steps, expected behavior and actual behavior. Include
screenshots where useful. Do not attach firmware files, signing keys or serial
numbers.

## [04] Licenses and attribution

Original project contributions are licensed under GPL-3.0-only. Before adding
third-party code or artwork, record its source and license in
[NOTICE.md](NOTICE.md). Finding a picture online is not permission to
redistribute it.
