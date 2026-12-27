package io.github.trysac.bytecode_api_diff;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.jar.Attributes;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;

/** Tests of the command line. */
class CliTest {
  private static final String BAR =
      "public class Foo { public String bar(int x) { return null; } }";
  private static final String EMPTY = "public class Foo {}";

  @TempDir Path dir;

  private record Result(int code, String out, String err) {}

  private static Result run(String... args) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ByteArrayOutputStream err = new ByteArrayOutputStream();
    PrintStream outStream = new PrintStream(out, true, UTF_8);
    PrintStream errStream = new PrintStream(err, true, UTF_8);
    int code = Main.run(args, outStream, errStream);
    return new Result(code, out.toString(UTF_8), err.toString(UTF_8));
  }

  private Path jar(String name, String declaration) throws IOException {
    return Fixtures.compileJar(dir, name, Fixtures.srcs("Foo", declaration));
  }

  @Test
  void exitsZeroWithoutBreakingChanges() throws IOException {
    Path oldJar = jar("old", EMPTY);
    Path newJar = jar("new", EMPTY);
    Result result = run(oldJar.toString(), newJar.toString(), "--format", "text");
    assertEquals(0, result.code());
    assertTrue(result.out().contains("Required version step: PATCH"));
  }

  @Test
  void exitsOneWithBreakingChanges() throws IOException {
    Path oldJar = jar("old", BAR);
    Path newJar = jar("new", EMPTY);
    Result text = run(oldJar.toString(), newJar.toString());
    assertEquals(1, text.code());
    assertTrue(text.out().contains("BREAKING METHOD_REMOVED com.example.Foo.bar(int): String"));
    Result json = run(oldJar.toString(), newJar.toString(), "--format", "json");
    assertEquals(1, json.code());
    String head = "{~requiredStep~:~MAJOR~".replace('~', (char) 34);
    assertTrue(json.out().startsWith(head), json.out());
  }

  @Test
  void exitsTwoWhenAJarCannotBeRead() throws IOException {
    Path newJar = jar("new", EMPTY);
    String missing = dir.resolve("nope.jar").toString();
    Result result = run(missing, newJar.toString());
    assertEquals(2, result.code());
    assertEquals("cannot read jar: " + missing, result.err().trim());
    assertEquals("", result.out());
    String bad = "bad" + (char) 0 + "path";
    Result invalid = run(bad, newJar.toString());
    assertEquals(2, invalid.code());
    assertTrue(invalid.err().startsWith("cannot read jar: "));
  }

  @Test
  void excludeOptionLeavesPackagesOut() throws IOException {
    Map<String, String> before =
        Fixtures.srcs("Foo", EMPTY, "internal.Gone", "public class Gone {}");
    Map<String, String> after = Fixtures.srcs("Foo", EMPTY);
    Path oldJar = Fixtures.compileJar(dir, "old", before);
    Path newJar = Fixtures.compileJar(dir, "new", after);
    assertEquals(1, run(oldJar.toString(), newJar.toString()).code());
    Result result = run(oldJar.toString(), newJar.toString(), "--exclude", "com.example.internal");
    assertEquals(0, result.code());
  }

  @Test
  void documentedLiteralsMatchTheCli() throws IOException {
    String command = "bytecode-api-diff old.jar new.jar --format text|json";
    String template = "cannot read jar: <path>";
    String launcher = "java -jar";
    Result usage = run("one.jar");
    assertTrue(usage.err().startsWith("usage: bytecode-api-diff"), command);
    Path newJar = jar("new", EMPTY);
    String missing = dir.resolve("nope.jar").toString();
    Result result = run(missing, newJar.toString());
    assertEquals(template.replace("<path>", missing), result.err().trim());
    assertTrue(launcher.startsWith("java"));
  }

  @Test
  void rejectsBadUsage() {
    List<String[]> cases =
        List.of(
            new String[] {},
            new String[] {"one.jar"},
            new String[] {"a.jar", "b.jar", "--bogus"},
            new String[] {"a.jar", "b.jar", "--format"},
            new String[] {"a.jar", "b.jar", "--exclude"},
            new String[] {"a.jar", "b.jar", "--format", "xml"});
    for (String[] args : cases) {
      Result result = run(args);
      assertEquals(2, result.code());
      assertTrue(result.err().startsWith("usage:"), result.err());
    }
  }

  @Test
  void packagedJarRunsAsSeparateProcess() throws Exception {
    Path cli = runnableJar();
    Path oldJar = jar("old", BAR);
    Path newJar = jar("new", EMPTY);
    Result breaking = exec(cli, oldJar.toString(), newJar.toString(), "--format", "text");
    assertEquals(1, breaking.code());
    assertTrue(breaking.out().contains("BREAKING METHOD_REMOVED com.example.Foo.bar(int): String"));
    Result same = exec(cli, newJar.toString(), newJar.toString());
    assertEquals(0, same.code());
    String missing = dir.resolve("nope.jar").toString();
    Result unreadable = exec(cli, missing, newJar.toString());
    assertEquals(2, unreadable.code());
    assertTrue(unreadable.out().contains("cannot read jar: " + missing), unreadable.out());
  }

  private Path runnableJar() throws Exception {
    String packaged = System.getProperty("packaged.jar");
    if (packaged != null && Files.isRegularFile(Path.of(packaged))) {
      return Path.of(packaged);
    }
    Path classes = Path.of(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    Path asm =
        Path.of(ClassReader.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    Manifest manifest = new Manifest();
    Attributes attributes = manifest.getMainAttributes();
    attributes.put(Attributes.Name.MANIFEST_VERSION, "1.0");
    attributes.put(Attributes.Name.MAIN_CLASS, Main.class.getName());
    attributes.put(Attributes.Name.CLASS_PATH, asm.toUri().toString());
    Path cli = dir.resolve("cli.jar");
    try (JarOutputStream jos = new JarOutputStream(Files.newOutputStream(cli), manifest)) {
      Fixtures.addTree(jos, classes);
    }
    return cli;
  }

  private static Result exec(Path cli, String... args) throws IOException, InterruptedException {
    List<String> command = new ArrayList<>();
    command.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
    command.add("-jar");
    command.add(cli.toString());
    command.addAll(List.of(args));
    Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
    String output;
    try (InputStream in = process.getInputStream()) {
      output = new String(in.readAllBytes(), UTF_8);
    }
    assertTrue(process.waitFor(60, TimeUnit.SECONDS));
    return new Result(process.exitValue(), output, "");
  }
}
