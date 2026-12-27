package io.github.trysac.bytecode_api_diff;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

/** Builds fixture JARs with the JDK compiler API. */
final class Fixtures {
  private static final String PACKAGE = "com.example";

  private Fixtures() {}

  /** Takes alternating names (maybe with a sub-package) and declarations. */
  static Map<String, String> srcs(String... nameAndDeclaration) {
    Map<String, String> sources = new LinkedHashMap<>();
    for (int i = 0; i < nameAndDeclaration.length; i += 2) {
      String name = nameAndDeclaration[i];
      int dot = name.lastIndexOf('.');
      String pkg = dot < 0 ? PACKAGE : PACKAGE + "." + name.substring(0, dot);
      sources.put(PACKAGE + "." + name, "package " + pkg + "; " + nameAndDeclaration[i + 1]);
    }
    return sources;
  }

  static Path compileJar(Path dir, String name, Map<String, String> sources) throws IOException {
    Path src = dir.resolve(name + "-src");
    Path out = dir.resolve(name + "-classes");
    Files.createDirectories(out);
    List<String> args = new ArrayList<>(List.of("-d", out.toString(), "-proc:none", "-nowarn"));
    for (Map.Entry<String, String> entry : sources.entrySet()) {
      Path file = src.resolve(entry.getKey().replace('.', '/') + ".java");
      Files.createDirectories(file.getParent());
      Files.writeString(file, entry.getValue());
      args.add(file.toString());
    }
    JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    if (compiler == null || compiler.run(null, null, null, args.toArray(new String[0])) != 0) {
      throw new IllegalStateException("fixture compilation failed");
    }
    Path jar = dir.resolve(name + ".jar");
    try (JarOutputStream jos = new JarOutputStream(Files.newOutputStream(jar))) {
      addTree(jos, out);
    }
    return jar;
  }

  static Path rawJar(Path dir, String name, Map<String, byte[]> entries) throws IOException {
    Path jar = dir.resolve(name + ".jar");
    try (JarOutputStream jos = new JarOutputStream(Files.newOutputStream(jar))) {
      for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
        jos.putNextEntry(new JarEntry(entry.getKey()));
        jos.write(entry.getValue());
        jos.closeEntry();
      }
    }
    return jar;
  }

  static void addTree(JarOutputStream jos, Path root) throws IOException {
    try (Stream<Path> walk = Files.walk(root)) {
      for (Path file : walk.filter(Files::isRegularFile).sorted().toList()) {
        StringJoiner name = new StringJoiner("/");
        for (Path part : root.relativize(file)) {
          name.add(part.toString());
        }
        jos.putNextEntry(new JarEntry(name.toString()));
        Files.copy(file, jos);
        jos.closeEntry();
      }
    }
  }

  static ApiDiff diff(Path dir, Map<String, String> before, Map<String, String> after)
      throws IOException {
    Api oldApi = ApiReader.read(compileJar(dir, "old", before));
    Api newApi = ApiReader.read(compileJar(dir, "new", after));
    return ApiDiff.between(oldApi, newApi);
  }

  static ApiDiff diffTypes(Path dir, String before, String after) throws IOException {
    return diff(dir, srcs("Foo", before), srcs("Foo", after));
  }

  static ApiDiff fooDiff(Path dir, String before, String after) throws IOException {
    String oldType = "public class Foo { " + before + " }";
    String newType = "public class Foo { " + after + " }";
    return diffTypes(dir, oldType, newType);
  }
}
