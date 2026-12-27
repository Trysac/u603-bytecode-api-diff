# bytecode-api-diff

Compares two versions of a JAR and lists the binary API changes that break callers, with the semantic version step they require.

## Problem

A library can compile and still break the programs already built against it. This tool reads the class files of two JARs, compares the public and protected API and reports which changes are binary incompatible.

## Install

The package is not published yet; build it from the repository (Java 21 and Maven):

```
git clone https://github.com/Trysac/u603-bytecode-api-diff
cd u603-bytecode-api-diff
mvn -q package -DskipTests
mvn -q dependency:build-classpath -Dmdep.includeScope=runtime -Dmdep.outputFile=target/cp.txt
```

## Usage

As a library (`ApiReader`, `ApiDiff`, `ApiChange`):

```java
import io.github.trysac.bytecode_api_diff.*;
import java.nio.file.Path;

public class Demo {
  public static void main(String[] args) {
    Api before = ApiReader.read(Path.of("old.jar"));
    Api after = ApiReader.read(Path.of("new.jar"));
    System.out.println(ApiDiff.between(before, after).requiredStep());
  }
}
```

From the command line (exit code 0 without breaking changes, 1 with them, 2 when a JAR cannot be read, printed as `cannot read jar: <path>`):

```
java -cp "target/bytecode-api-diff-0.1.0.jar:$(cat target/cp.txt)" io.github.trysac.bytecode_api_diff.Main old.jar new.jar --format text
```

Options: `--format text|json` and `--exclude PACKAGE` (repeatable; the package and its subpackages are left out).

## Public API

- `ApiReader.read(Path jar)` and `ApiReader.read(Path jar, Collection<String> excludedPackages)` return an `Api`. Synthetic members, `module-info`, `META-INF/` entries and excluded packages are left out. Errors are `ApiDiffException` with codes `CANNOT_READ_JAR`, `TOO_MANY_ENTRIES`, `CLASS_TOO_LARGE`, `TOTAL_TOO_LARGE` and `INVALID_EXCLUDE`.
- `ApiDiff.between(Api before, Api after)` returns an `ApiDiff`; `hasBreaking()` and `requiredStep()` (`MAJOR`, `MINOR` or `PATCH`) summarise it.
- `ApiChange` has a `Kind` and a text such as `com.example.Foo.bar(int): String`; `breaking()` tells whether it breaks callers.
- `Report.text(ApiDiff)` and `Report.json(ApiDiff)` render a diff.
- Limits: 100000 entries, 8 MiB per class file and 512 MiB of class files in total.

## Rules

Breaking: `CLASS_REMOVED`, `CLASS_NOW_FINAL`, `CLASS_NOW_ABSTRACT`, `METHOD_REMOVED`, `METHOD_NOW_FINAL`, `METHOD_NOW_STATIC`, `ABSTRACT_METHOD_ADDED` (interfaces and abstract classes), `VISIBILITY_REDUCED`, `FIELD_REMOVED`, `SUPERCLASS_REMOVED`. Not breaking: `CLASS_ADDED`, `METHOD_ADDED` (including default methods), `FIELD_ADDED`.

`requiredStep()` is `MAJOR` with any breaking change, `MINOR` with only additions and `PATCH` without API changes.

A changed return type is a removal of the old descriptor plus an addition of the new one. A method or field that moved to a superclass or interface that is also in the new JAR is not reported as removed.

The tool does not compare source compatibility, behaviour or generics-only changes, and it does not download artifacts.

## Security

See [docs/SECURITY.md](docs/SECURITY.md) for the threat model.

## How to verify

```
git clone https://github.com/Trysac/u603-bytecode-api-diff
cd u603-bytecode-api-diff
mvn test
java scripts/Check.java
```

The tests compile their fixture JARs with the JDK compiler API and start the CLI as a separate process with `java -jar`. No test uses the network.
