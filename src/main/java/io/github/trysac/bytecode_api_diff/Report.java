package io.github.trysac.bytecode_api_diff;

import java.util.HexFormat;

/** Renders an {@link ApiDiff} as text or JSON. */
public final class Report {
  private static final char NL = 10;
  private static final char QUOTE = 34;
  private static final char BACKSLASH = 92;

  private Report() {}

  /**
   * Renders the changes as plain text, one per line, then the required version step.
   *
   * @param diff the changes
   * @return the text, ending with a newline
   */
  public static String text(ApiDiff diff) {
    StringBuilder sb = new StringBuilder();
    for (ApiChange change : diff.changes()) {
      sb.append(change.breaking() ? "BREAKING" : "compatible");
      sb.append(' ').append(change.kind()).append(' ').append(change.text()).append(NL);
    }
    sb.append("Required version step: ").append(diff.requiredStep()).append(NL);
    return sb.toString();
  }

  /**
   * Renders the changes as one JSON object.
   *
   * @param diff the changes
   * @return the JSON text, ending with a newline
   */
  public static String json(ApiDiff diff) {
    StringBuilder sb = new StringBuilder();
    sb.append('{').append(quote("requiredStep")).append(':');
    sb.append(quote(diff.requiredStep().name())).append(',');
    sb.append(quote("breaking")).append(':').append(diff.hasBreaking()).append(',');
    sb.append(quote("changes")).append(":[");
    boolean first = true;
    for (ApiChange change : diff.changes()) {
      if (!first) {
        sb.append(',');
      }
      first = false;
      sb.append('{').append(quote("kind")).append(':').append(quote(change.kind().name()));
      sb.append(',').append(quote("breaking")).append(':').append(change.breaking());
      sb.append(',').append(quote("text")).append(':').append(quote(change.text()));
      sb.append('}');
    }
    sb.append("]}").append(NL);
    return sb.toString();
  }

  private static String quote(String value) {
    StringBuilder sb = new StringBuilder();
    sb.append(QUOTE);
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      if (c == QUOTE || c == BACKSLASH) {
        sb.append(BACKSLASH).append(c);
      } else if (c == 10) {
        sb.append(BACKSLASH).append('n');
      } else if (c == 13) {
        sb.append(BACKSLASH).append('r');
      } else if (c == 9) {
        sb.append(BACKSLASH).append('t');
      } else if (c < 32) {
        sb.append(BACKSLASH).append('u').append(HexFormat.of().toHexDigits((short) c));
      } else {
        sb.append(c);
      }
    }
    return sb.append(QUOTE).toString();
  }
}
