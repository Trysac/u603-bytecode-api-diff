package io.github.trysac.bytecode_api_diff;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Tests of the JAR reader. */
class ApiReaderTest {
  private static final String FIELDS = "public int a; protected int b; int c; private int d; ";
  private static final String METHODS =
      "public void pub() {} protected void prot() {} void pkg() {} private void priv() {} ";
  private static final String NESTED =
      "public static class In {} protected static class Prot {} private static class Priv {}";

  @TempDir Path dir;

  private static ApiDiffException failure(Path jar) {
    return assertThrows(ApiDiffException.class, () -> ApiReader.read(jar));
  }

  @Test
  void keepsOnlyPublicAndProtectedMembers() throws IOException {
    String foo = "public class Foo { " + FIELDS + METHODS + NESTED + " }";
    Map<String, String> sources = Fixtures.srcs("Foo", foo, "Hidden", "class Hidden {}");
    Api api = ApiReader.read(Fixtures.compileJar(dir, "lib", sources));
    Set<String> classes = Set.of("com/example/Foo", "com/example/Foo$In", "com/example/Foo$Prot");
    assertEquals(classes, api.classes().keySet());
    Api.ApiClass cls = api.classes().get("com/example/Foo");
    assertEquals(Set.of("<init>()V", "pub()V", "prot()V"), cls.methods().keySet());
    assertEquals(Set.of("a:I", "b:I"), cls.fields().keySet());
  }

  @Test
  void leavesOutSyntheticBridgeMethods() throws IOException {
    String a =
        "public class A implements Comparable<A> { public int compareTo(A o) { return 0; } }";
    Api api = ApiReader.read(Fixtures.compileJar(dir, "lib", Fixtures.srcs("A", a)));
    Set<String> keys = api.classes().get("com/example/A").methods().keySet();
    assertEquals(Set.of("<init>()V", "compareTo(Lcom/example/A;)I"), keys);
  }

  @Test
  void leavesOutExcludedPackagesButNotNeighbours() throws IOException {
    Map<String, String> sources =
        Fixtures.srcs(
            "internal.Secret", "public class Secret {}",
            "internal2.Other", "public class Other {}",
            "Pub", "public class Pub {}");
    Path jar = Fixtures.compileJar(dir, "lib", sources);
    assertEquals(3, ApiReader.read(jar).classes().size());
    Api api = ApiReader.read(jar, List.of("com.example.internal"));
    Set<String> expected = Set.of("com/example/Pub", "com/example/internal2/Other");
    assertEquals(expected, api.classes().keySet());
  }

  @Test
  void ignoresNonClassEntries() throws IOException {
    byte[] junk = new byte[] {1, 2, 3};
    Map<String, byte[]> entries = new LinkedHashMap<>();
    entries.put("dir/", new byte[0]);
    entries.put("readme.txt", junk);
    entries.put("module-info.class", junk);
    entries.put("x/module-info.class", junk);
    entries.put("META-INF/versions/9/com/example/X.class", junk);
    Path jar = Fixtures.rawJar(dir, "raw", entries);
    assertEquals(0, ApiReader.read(jar).classes().size());
  }

  @Test
  void reportsUnreadableJars() throws IOException {
    Path missing = dir.resolve("missing.jar");
    ApiDiffException error = failure(missing);
    assertEquals("CANNOT_READ_JAR", error.code());
    assertEquals("cannot read jar: " + missing, error.getMessage());
    Path text = dir.resolve("plain.jar");
    Files.writeString(text, "not a zip");
    assertEquals("CANNOT_READ_JAR", failure(text).code());
    Map<String, byte[]> entries = Map.of("com/example/Bad.class", new byte[] {1, 2, 3, 4});
    Path corrupt = Fixtures.rawJar(dir, "corrupt", entries);
    assertEquals("CANNOT_READ_JAR", failure(corrupt).code());
  }

  @Test
  void enforcesSizeLimits() throws IOException {
    Map<String, byte[]> entries = new LinkedHashMap<>();
    entries.put("a.txt", new byte[0]);
    entries.put("b.txt", new byte[0]);
    entries.put("c.txt", new byte[0]);
    Path raw = Fixtures.rawJar(dir, "raw", entries);
    ApiReader.Limits few = new ApiReader.Limits(2, 1000, 1000L);
    ApiDiffException tooMany =
        assertThrows(ApiDiffException.class, () -> ApiReader.read(raw, List.of(), few));
    assertEquals("TOO_MANY_ENTRIES", tooMany.code());
    Path jar = Fixtures.compileJar(dir, "lib", Fixtures.srcs("Foo", "public class Foo {}"));
    ApiReader.Limits small = new ApiReader.Limits(10, 10, 1_000_000L);
    ApiDiffException big =
        assertThrows(ApiDiffException.class, () -> ApiReader.read(jar, List.of(), small));
    assertEquals("CLASS_TOO_LARGE", big.code());
    ApiReader.Limits total = new ApiReader.Limits(10, 1_000_000, 10L);
    ApiDiffException all =
        assertThrows(ApiDiffException.class, () -> ApiReader.read(jar, List.of(), total));
    assertEquals("TOTAL_TOO_LARGE", all.code());
  }

  @Test
  void rejectsBlankExcludedPackage() {
    Path jar = dir.resolve("x.jar");
    List<String> blank = List.of(" ");
    ApiDiffException error = assertThrows(ApiDiffException.class, () -> ApiReader.read(jar, blank));
    assertEquals("INVALID_EXCLUDE", error.code());
  }

  @Test
  void rejectsNullJar() {
    assertThrows(NullPointerException.class, () -> ApiReader.read(null));
  }

  @Test
  void errorMessagesAreCutAndKeepTheirCause() {
    ApiDiffException cut = new ApiDiffException("X", "a".repeat(500));
    assertEquals(200, cut.getMessage().length());
    assertEquals("X", cut.code());
    assertNull(cut.getCause());
    IOException cause = new IOException("io");
    assertEquals(cause, new ApiDiffException("Y", "m", cause).getCause());
  }
}
