# Security

## Contents

- [01] [What ThorBoot can change](#01-what-thorboot-can-change)
- [02] [Report a security issue](#02-report-a-security-issue)
- [03] [Keep private information out of reports](#03-keep-private-information-out-of-reports)

## [01] What ThorBoot can change

ThorBoot runs commands as root. It changes one system property, two folders in
`/data/local` and up to two Magisk modules of its own. It does not write to
partitions and has no internet permission.

Imported `.thorboot` files are treated as untrusted. See the
[file format](Documentation/Technical/FileFormat.md#02-checks-on-import) for
what is checked.

## [02] Report a security issue

Use GitHub's private "Report a vulnerability" action if it is available on this
repository's Security tab. Otherwise open an issue asking for a private contact
method, without including the vulnerability.

For ordinary bugs, use
[GitHub Issues](https://github.com/ChimeraGaming/Thjalfi---ThorBoot/issues).

## [03] Keep private information out of reports

Do not post signing keys, serial numbers, personal files or firmware dumps in
public issues. Remove device identifiers and local paths from logs.
