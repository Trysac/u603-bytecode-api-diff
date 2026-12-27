# Architecture

`bytecode-api-diff` compares the binary API of two JARs.

## Components

- `ApiReader` reads a JAR with ASM (class files only, code skipped) into an `Api`: public and protected classes, methods and fields. Synthetic members, `module-info`, `META-INF/` entries and excluded packages are left out. Nested classes take their visibility from the `InnerClasses` attribute. Limits: 100000 entries, 8 MiB per class, 512 MiB in total; every failure is an `ApiDiffException` with a stable code (`CANNOT_READ_JAR`, `TOO_MANY_ENTRIES`, `CLASS_TOO_LARGE`, `TOTAL_TOO_LARGE`, `INVALID_EXCLUDE`, `USAGE`).
- `ApiDiff.between(old, new)` compares two `Api` values and returns `ApiChange` records (kind plus text) sorted by text and kind. `requiredStep()` maps the changes to `MAJOR`, `MINOR` or `PATCH`.
- `Report` renders text or JSON; `Main` is the command line.

## Rules and decisions

- A member that disappears from a class but exists in a superclass or interface that is in the new JAR is not removed.
- Superclass removal is reported when the old superclass is no longer among the transitive supertypes of the new class.
- Reduced visibility within the API (public to protected) is `VISIBILITY_REDUCED`; to package or private it is a removal, because the member leaves the API.
- Type names in change texts drop the `java.lang.` prefix, so `com.example.Foo.bar(int): String`.
- The command-line jar is started with `java -jar` in the tests by a jar built from `target/classes` with a `Main-Class` and `Class-Path` manifest, because the factory-owned `pom.xml` does not configure one.
