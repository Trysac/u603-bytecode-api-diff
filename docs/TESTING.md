# Testing

## Running

```sh
mvn test                  # JUnit 5 and jqwik tests, with a JaCoCo report in target/site/jacoco/
java scripts/Check.java   # every gate, as CI and the factory run it
```

## Test files

- `ApiDiffTest`: example-based tests of the comparison rules (removed, changed and added methods, constructors, classes, fields and superclasses; final, abstract, static and visibility changes; default versus abstract interface methods; the MAJOR, MINOR and PATCH steps; moved members; the exact set of breaking kinds).
- `ApiReaderTest`: the JAR reader (public and protected filtering, synthetic bridge methods, excluded packages, ignored entries, unreadable JARs, size limits, blank exclusions, null input, error message cutting).
- `CliTest`: the command line (exit codes 0, 1 and 2, JSON and text output, `--exclude`, usage errors, and a test that starts a runnable jar with `java -jar` as a separate process).
- `DiffPropertiesTest`: a jqwik property test comparing method removal and addition counts with a set-difference oracle.
- `ReportTest`: text and JSON rendering, including escaping of special characters.
- `Fixtures`: a helper that compiles fixture sources with the JDK compiler API and builds JARs; it is not a test.

## Policy

- Line coverage of the library (measured by JaCoCo) must stay at or above 80 %; the gate fails below it.
- Tests exercise the public API and assert returned values, thrown exceptions and their codes.
- Property tests state invariants against an oracle.
- Tests use no network.

## Layout

Tests live in `src/test/java/io/github/trysac/bytecode_api_diff/`, one `*Test.java` class per area, plus the `Fixtures` helper.
