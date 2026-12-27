package io.github.trysac.bytecode_api_diff;

/** Base error of this library, carrying a stable machine-readable code. */
public final class ApiDiffException extends RuntimeException {
  private static final long serialVersionUID = 1L;
  private static final int MAX_MESSAGE = 200;

  private final String code;

  /**
   * Creates an error.
   *
   * @param code the stable machine-readable code
   * @param message the message, cut to 200 characters
   * @param cause the cause, or null
   */
  public ApiDiffException(String code, String message, Throwable cause) {
    super(cut(message), cause);
    this.code = code;
  }

  /**
   * Creates an error without a cause.
   *
   * @param code the stable machine-readable code
   * @param message the message, cut to 200 characters
   */
  public ApiDiffException(String code, String message) {
    this(code, message, null);
  }

  private static String cut(String message) {
    return message.length() > MAX_MESSAGE ? message.substring(0, MAX_MESSAGE) : message;
  }

  /**
   * Returns the machine-readable code.
   *
   * @return the code, for example {@code CANNOT_READ_JAR}
   */
  public String code() {
    return code;
  }
}
