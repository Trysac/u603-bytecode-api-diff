package io.github.trysac.bytecode_api_diff;

import java.io.PrintStream;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Command line: {@code bytecode-api-diff old.jar new.jar [--format text|json]}. */
public final class Main {
  private static final String USAGE =
      "usage: bytecode-api-diff OLD.jar NEW.jar [--format text|json] [--exclude PACKAGE]...";

  private Main() {}

  /**
   * Command-line entry point; exits with 0, 1 or 2.
   *
   * @param args the command-line arguments
   */
  public static void main(String[] args) {
    System.exit(run(args, System.out, System.err));
  }

  /**
   * Runs the command.
   *
   * @param args the command-line arguments
   * @param out where the report goes
   * @param err where error messages go
   * @return 0 without breaking changes, 1 with breaking changes, 2 on a usage or read error
   */
  public static int run(String[] args, PrintStream out, PrintStream err) {
    try {
      return execute(args, out);
    } catch (ApiDiffException e) {
      err.println(e.getMessage());
      return 2;
    }
  }

  private static int execute(String[] args, PrintStream out) {
    List<Path> jars = new ArrayList<>();
    List<String> excludes = new ArrayList<>();
    String format = "text";
    int i = 0;
    while (i < args.length) {
      String arg = args[i];
      if (arg.equals("--format") || arg.equals("--exclude")) {
        if (i + 1 >= args.length) {
          throw usage();
        }
        if (arg.equals("--format")) {
          format = args[i + 1];
        } else {
          excludes.add(args[i + 1]);
        }
        i += 2;
      } else if (arg.startsWith("--")) {
        throw usage();
      } else {
        jars.add(toPath(arg));
        i++;
      }
    }
    if (jars.size() != 2 || !(format.equals("text") || format.equals("json"))) {
      throw usage();
    }
    Api before = ApiReader.read(jars.get(0), excludes);
    Api after = ApiReader.read(jars.get(1), excludes);
    ApiDiff diff = ApiDiff.between(before, after);
    out.print(format.equals("json") ? Report.json(diff) : Report.text(diff));
    out.flush();
    return diff.hasBreaking() ? 1 : 0;
  }

  private static Path toPath(String arg) {
    try {
      return Path.of(arg);
    } catch (InvalidPathException e) {
      throw new ApiDiffException("CANNOT_READ_JAR", "cannot read jar: " + arg, e);
    }
  }

  private static ApiDiffException usage() {
    return new ApiDiffException("USAGE", USAGE);
  }
}
