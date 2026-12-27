# Project record

## Objective

Compares two versions of a JAR and lists the binary API changes that break callers, with the semantic version step they require.

## Scope

- In scope: the binary API of public and protected classes, methods and fields read from two JARs; the rules that classify changes as breaking; the required MAJOR, MINOR or PATCH step; a text or JSON report; and a command line with exit codes 0, 1 and 2.
- Out of scope: source compatibility, behaviour changes, generics-only changes and downloading artifacts.

## Timeline

| Date | Event                                                 |
| ---- | ----------------------------------------------------- |
| 2026 | Repository created from the factory utility template. |

## Effort metrics

Measured values only; a value that has not been measured stays "pending measurement".

| Metric                  | Value               |
| ----------------------- | ------------------- |
| Tokens (input / output) | 277355 / 217789     |
| Hours (human)           | pending measurement |
| Cost (USD)              | 1.2451              |
