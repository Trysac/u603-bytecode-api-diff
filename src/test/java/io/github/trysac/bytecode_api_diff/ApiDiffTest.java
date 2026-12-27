package io.github.trysac.bytecode_api_diff;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trysac.bytecode_api_diff.ApiChange.Kind;
import io.github.trysac.bytecode_api_diff.ApiDiff.Step;
import java.io.IOException;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Tests of the comparison rules. */
class ApiDiffTest {
  @TempDir Path dir;

  private static void assertBreaking(ApiDiff diff, Kind kind, String text) {
    ApiChange want = new ApiChange(kind, text);
    assertTrue(diff.changes().contains(want), diff.changes().toString());
    assertTrue(want.breaking());
    assertTrue(diff.hasBreaking());
    assertEquals(Step.MAJOR, diff.requiredStep());
  }

  @Test
  void removedMethodIsBreaking() throws IOException {
    ApiDiff diff = Fixtures.fooDiff(dir, "public String bar(int x) { return null; }", "");
    assertBreaking(diff, Kind.METHOD_REMOVED, "com.example.Foo.bar(int): String");
  }

  @Test
  void changedReturnTypeIsRemovedPlusAdded() throws IOException {
    String before = "public int size() { return 0; }";
    String after = "public long size() { return 0; }";
    ApiDiff diff = Fixtures.fooDiff(dir, before, after);
    assertBreaking(diff, Kind.METHOD_REMOVED, "com.example.Foo.size(): int");
    assertTrue(
        diff.changes().contains(new ApiChange(Kind.METHOD_ADDED, "com.example.Foo.size(): long")));
  }

  @Test
  void removedConstructorIsBreaking() throws IOException {
    ApiDiff diff = Fixtures.fooDiff(dir, "public Foo(int x) {}", "public Foo() {}");
    assertBreaking(diff, Kind.METHOD_REMOVED, "com.example.Foo.<init>(int): void");
  }

  @Test
  void removedClassIsBreaking() throws IOException {
    Map<String, String> before =
        Fixtures.srcs("Foo", "public class Foo {}", "Bar", "public class Bar {}");
    Map<String, String> after = Fixtures.srcs("Foo", "public class Foo {}");
    assertBreaking(Fixtures.diff(dir, before, after), Kind.CLASS_REMOVED, "com.example.Bar");
  }

  @Test
  void classNowFinalIsBreaking() throws IOException {
    ApiDiff diff = Fixtures.diffTypes(dir, "public class Foo {}", "public final class Foo {}");
    assertBreaking(diff, Kind.CLASS_NOW_FINAL, "com.example.Foo");
  }

  @Test
  void classNowAbstractIsBreaking() throws IOException {
    String after = "public abstract class Foo {}";
    ApiDiff diff = Fixtures.diffTypes(dir, "public class Foo {}", after);
    assertBreaking(diff, Kind.CLASS_NOW_ABSTRACT, "com.example.Foo");
  }

  @Test
  void methodNowFinalIsBreaking() throws IOException {
    ApiDiff diff = Fixtures.fooDiff(dir, "public void run() {}", "public final void run() {}");
    assertBreaking(diff, Kind.METHOD_NOW_FINAL, "com.example.Foo.run(): void");
  }

  @Test
  void methodNowStaticIsBreaking() throws IOException {
    ApiDiff diff = Fixtures.fooDiff(dir, "public void run() {}", "public static void run() {}");
    assertBreaking(diff, Kind.METHOD_NOW_STATIC, "com.example.Foo.run(): void");
  }

  @Test
  void reducedVisibilityIsBreaking() throws IOException {
    ApiDiff diff = Fixtures.fooDiff(dir, "public void run() {}", "protected void run() {}");
    assertBreaking(diff, Kind.VISIBILITY_REDUCED, "com.example.Foo.run(): void");
  }

  @Test
  void removedFieldIsBreaking() throws IOException {
    ApiDiff diff = Fixtures.fooDiff(dir, "public int count;", "");
    assertBreaking(diff, Kind.FIELD_REMOVED, "com.example.Foo.count: int");
  }

  @Test
  void removedSuperclassIsBreaking() throws IOException {
    String base = "public class Base {}";
    Map<String, String> before =
        Fixtures.srcs("Base", base, "Sub", "public class Sub extends Base {}");
    Map<String, String> after = Fixtures.srcs("Base", base, "Sub", "public class Sub {}");
    ApiDiff diff = Fixtures.diff(dir, before, after);
    assertBreaking(diff, Kind.SUPERCLASS_REMOVED, "com.example.Sub extends com.example.Base");
  }

  @Test
  void newAbstractInterfaceMethodIsBreaking() throws IOException {
    String before = "public interface Foo { void a(); }";
    String after = "public interface Foo { void a(); void b(); }";
    ApiDiff diff = Fixtures.diffTypes(dir, before, after);
    assertBreaking(diff, Kind.ABSTRACT_METHOD_ADDED, "com.example.Foo.b(): void");
  }

  @Test
  void newDefaultInterfaceMethodIsNotBreaking() throws IOException {
    String before = "public interface Foo { void a(); }";
    String after = "public interface Foo { void a(); default void c() {} }";
    ApiDiff diff = Fixtures.diffTypes(dir, before, after);
    assertTrue(
        diff.changes().contains(new ApiChange(Kind.METHOD_ADDED, "com.example.Foo.c(): void")));
    assertFalse(diff.hasBreaking());
    assertEquals(Step.MINOR, diff.requiredStep());
  }

  @Test
  void additionsRequireMinor() throws IOException {
    Map<String, String> before = Fixtures.srcs("Foo", "public class Foo {}");
    String foo = "public class Foo { public int x; }";
    Map<String, String> after = Fixtures.srcs("Foo", foo, "Extra", "public class Extra {}");
    ApiDiff diff = Fixtures.diff(dir, before, after);
    assertTrue(diff.changes().contains(new ApiChange(Kind.FIELD_ADDED, "com.example.Foo.x: int")));
    assertTrue(diff.changes().contains(new ApiChange(Kind.CLASS_ADDED, "com.example.Extra")));
    assertFalse(diff.hasBreaking());
    assertEquals(Step.MINOR, diff.requiredStep());
  }

  @Test
  void identicalApisRequirePatch() throws IOException {
    ApiDiff diff = Fixtures.fooDiff(dir, "public void run() {}", "public void run() {}");
    assertTrue(diff.changes().isEmpty());
    assertEquals(Step.PATCH, diff.requiredStep());
  }

  @Test
  void methodMovedToSuperclassInSameJarIsNotRemoved() throws IOException {
    String subOld = "public class Sub extends Base { public void run() {} public int count; }";
    String baseNew = "public class Base { public void run() {} public int count; }";
    Map<String, String> before = Fixtures.srcs("Base", "public class Base {}", "Sub", subOld);
    Map<String, String> after =
        Fixtures.srcs("Base", baseNew, "Sub", "public class Sub extends Base {}");
    ApiDiff diff = Fixtures.diff(dir, before, after);
    for (ApiChange change : diff.changes()) {
      assertFalse(change.kind() == Kind.METHOD_REMOVED, change.toString());
      assertFalse(change.kind() == Kind.FIELD_REMOVED, change.toString());
    }
    assertFalse(diff.hasBreaking());
  }

  @Test
  void breakingKindsAreExactlyTheDocumentedOnes() {
    EnumSet<Kind> expected = EnumSet.noneOf(Kind.class);
    expected.add(Kind.CLASS_REMOVED);
    expected.add(Kind.CLASS_NOW_FINAL);
    expected.add(Kind.CLASS_NOW_ABSTRACT);
    expected.add(Kind.SUPERCLASS_REMOVED);
    expected.add(Kind.METHOD_REMOVED);
    expected.add(Kind.METHOD_NOW_FINAL);
    expected.add(Kind.METHOD_NOW_STATIC);
    expected.add(Kind.ABSTRACT_METHOD_ADDED);
    expected.add(Kind.VISIBILITY_REDUCED);
    expected.add(Kind.FIELD_REMOVED);
    EnumSet<Kind> actual = EnumSet.noneOf(Kind.class);
    for (Kind kind : Kind.values()) {
      if (kind.breaking()) {
        actual.add(kind);
      }
    }
    assertEquals(expected, actual);
  }
}
