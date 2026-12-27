package io.github.trysac.bytecode_api_diff;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Reads the binary API (public and protected classes, methods and fields) of a JAR. */
public final class ApiReader {
  /** Maximum number of entries read from one JAR. */
  public static final int MAX_ENTRIES = 100_000;

  /** Maximum size in bytes of one class file. */
  public static final int MAX_CLASS_BYTES = 8 * 1024 * 1024;

  /** Maximum total size in bytes of the class files read from one JAR. */
  public static final long MAX_TOTAL_BYTES = 512L * 1024 * 1024;

  /** Size limits of one read. */
  record Limits(int entries, int classBytes, long totalBytes) {}

  private ApiReader() {}

  /**
   * Reads the API of a JAR.
   *
   * @param jar the JAR file
   * @return the public and protected API, without synthetic members
   * @throws ApiDiffException with code {@code CANNOT_READ_JAR} when the JAR cannot be read
   */
  public static Api read(Path jar) {
    return read(jar, List.of());
  }

  /**
   * Reads the API of a JAR, leaving out some packages.
   *
   * @param jar the JAR file
   * @param excludedPackages packages (with their subpackages) left out, such as {@code
   *     a.b.internal}
   * @return the public and protected API, without synthetic members
   * @throws ApiDiffException when the JAR cannot be read, exceeds a size limit or an excluded
   *     package is blank
   */
  public static Api read(Path jar, Collection<String> excludedPackages) {
    return read(jar, excludedPackages, new Limits(MAX_ENTRIES, MAX_CLASS_BYTES, MAX_TOTAL_BYTES));
  }

  static Api read(Path jar, Collection<String> excludedPackages, Limits limits) {
    Objects.requireNonNull(jar, "jar");
    Objects.requireNonNull(excludedPackages, "excludedPackages");
    List<String> prefixes = prefixes(excludedPackages);
    Map<String, Api.ApiClass> classes = new TreeMap<>();
    try (ZipFile zip = new ZipFile(jar.toFile())) {
      int count = 0;
      long total = 0;
      Enumeration<? extends ZipEntry> entries = zip.entries();
      while (entries.hasMoreElements()) {
        ZipEntry entry = entries.nextElement();
        count++;
        if (count > limits.entries()) {
          throw failure("TOO_MANY_ENTRIES", jar, null);
        }
        if (!isCandidate(entry, prefixes)) {
          continue;
        }
        byte[] bytes = readEntry(zip, entry, jar, limits.classBytes());
        total += bytes.length;
        if (total > limits.totalBytes()) {
          throw failure("TOTAL_TOO_LARGE", jar, null);
        }
        parse(bytes).ifPresent(c -> classes.put(c.name(), c));
      }
    } catch (ApiDiffException e) {
      throw e;
    } catch (IOException | RuntimeException e) {
      throw failure("CANNOT_READ_JAR", jar, e);
    }
    return new Api(Collections.unmodifiableMap(classes));
  }

  private static ApiDiffException failure(String code, Path jar, Throwable cause) {
    return new ApiDiffException(code, "cannot read jar: " + jar, cause);
  }

  private static List<String> prefixes(Collection<String> excludedPackages) {
    List<String> result = new ArrayList<>();
    for (String pkg : excludedPackages) {
      String trimmed = pkg.strip();
      if (trimmed.isEmpty()) {
        throw new ApiDiffException("INVALID_EXCLUDE", "excluded package is blank");
      }
      result.add(trimmed.replace('.', '/') + "/");
    }
    return result;
  }

  private static boolean isCandidate(ZipEntry entry, List<String> prefixes) {
    String name = entry.getName();
    if (entry.isDirectory() || !name.endsWith(".class") || name.startsWith("META-INF/")) {
      return false;
    }
    if (name.equals("module-info.class") || name.endsWith("/module-info.class")) {
      return false;
    }
    for (String prefix : prefixes) {
      if (name.startsWith(prefix)) {
        return false;
      }
    }
    return true;
  }

  private static byte[] readEntry(ZipFile zip, ZipEntry entry, Path jar, int maxBytes)
      throws IOException {
    try (InputStream in = zip.getInputStream(entry)) {
      byte[] data = in.readNBytes(maxBytes + 1);
      if (data.length > maxBytes) {
        throw failure("CLASS_TOO_LARGE", jar, null);
      }
      return data;
    }
  }

  private static Optional<Api.ApiClass> parse(byte[] bytes) {
    Collector collector = new Collector();
    new ClassReader(bytes)
        .accept(
            collector, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
    return collector.result();
  }

  private static boolean isApi(int access) {
    boolean visible =
        Access.has(access, Opcodes.ACC_PUBLIC) || Access.has(access, Opcodes.ACC_PROTECTED);
    return visible && !Access.has(access, Opcodes.ACC_SYNTHETIC);
  }

  /** Collects the API members of one class. */
  private static final class Collector extends ClassVisitor {
    private final Map<String, Api.Member> methods = new TreeMap<>();
    private final Map<String, Api.Member> fields = new TreeMap<>();
    private String name = "";
    private int access;
    private boolean hasInner;
    private int innerAccess;
    private String superName = "";
    private List<String> interfaces = List.of();

    Collector() {
      super(Opcodes.ASM9);
    }

    @Override
    public void visit(int v, int acc, String n, String sig, String sup, String[] itf) {
      this.name = n;
      this.access = acc;
      this.superName = sup == null ? "" : sup;
      this.interfaces = itf == null ? List.of() : List.of(itf);
    }

    @Override
    public void visitInnerClass(String n, String outer, String inner, int acc) {
      if (n.equals(this.name)) {
        this.hasInner = true;
        this.innerAccess = acc;
      }
    }

    @Override
    public MethodVisitor visitMethod(int acc, String n, String d, String sig, String[] ex) {
      if (isApi(acc)) {
        Api.Member member = new Api.Member(n, d, acc);
        methods.put(member.key(), member);
      }
      return null;
    }

    @Override
    public FieldVisitor visitField(int acc, String n, String d, String sig, Object val) {
      if (isApi(acc)) {
        Api.Member member = new Api.Member(n, d, acc);
        fields.put(member.key(), member);
      }
      return null;
    }

    Optional<Api.ApiClass> result() {
      int effective = hasInner ? innerAccess : access;
      if (!isApi(effective) || Access.has(access, Opcodes.ACC_SYNTHETIC)) {
        return Optional.empty();
      }
      int visibility = Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED;
      int stored = (access & ~(visibility | Opcodes.ACC_PRIVATE)) | (effective & visibility);
      Map<String, Api.Member> m = Collections.unmodifiableMap(methods);
      Map<String, Api.Member> f = Collections.unmodifiableMap(fields);
      return Optional.of(new Api.ApiClass(name, stored, superName, interfaces, m, f));
    }
  }
}
