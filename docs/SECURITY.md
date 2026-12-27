# Security notes

## Threat model

`io.github.trysac:bytecode-api-diff` is a library that reads JAR files from the local file system and parses class files with ASM. It opens no network connections.

Defended:

- **Oversized or malformed input**: the reader limits the JAR to 100000 entries, each class file to 8 MiB and the class files of one JAR to 512 MiB in total; a violation or an unreadable JAR raises `ApiDiffException` with a stable code. Class code is skipped while parsing.
- **Invalid arguments**: a blank excluded package raises `INVALID_EXCLUDE`; null arguments raise `NullPointerException`; unknown CLI options and missing values print usage and exit with 2.
- **Error text**: exception messages are cut to 200 characters.
- **Supply chain**: the only runtime dependency is ASM (`>=9.8,<10`); plugins and dependencies are pinned in `pom.xml`, and OSV-Scanner runs in the gates.
- **Leaked secrets**: `gitleaks` runs in the local gates and in CI.

Not defended:

- The library does not sandbox or verify class file contents beyond what ASM parses; it does not load or execute classes.
- Limits are not configurable through the public API; the reader uses the fixed constants above.
- A JAR whose superclass is outside the input is compared without that superclass; members moved into a non-public superclass are reported as removed.
- Archive path traversal is not checked, because entries are only read as bytes and never written to disk.

To report a vulnerability, see [SECURITY.md](../SECURITY.md).
