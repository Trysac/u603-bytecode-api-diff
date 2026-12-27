package io.github.trysac.bytecode_api_diff;

/**
 * One difference between two versions of an API.
 *
 * @param kind the kind of change
 * @param text the affected element, for example {@code com.example.Foo.bar(int): String}
 */
public record ApiChange(Kind kind, String text) {
  /** The kinds of change. */
  public enum Kind {
    /** A class was added. */
    CLASS_ADDED(false),
    /** A class was removed. */
    CLASS_REMOVED(true),
    /** A class became final. */
    CLASS_NOW_FINAL(true),
    /** A class became abstract. */
    CLASS_NOW_ABSTRACT(true),
    /** A class no longer has a superclass it had. */
    SUPERCLASS_REMOVED(true),
    /** A method was added. */
    METHOD_ADDED(false),
    /** A method was removed. */
    METHOD_REMOVED(true),
    /** A method became final. */
    METHOD_NOW_FINAL(true),
    /** A method became static. */
    METHOD_NOW_STATIC(true),
    /** An abstract method was added to an interface or abstract class. */
    ABSTRACT_METHOD_ADDED(true),
    /** A class, method or field became less visible. */
    VISIBILITY_REDUCED(true),
    /** A field was added. */
    FIELD_ADDED(false),
    /** A field was removed. */
    FIELD_REMOVED(true);

    private final boolean breaking;

    Kind(boolean breaking) {
      this.breaking = breaking;
    }

    /**
     * Tells whether this kind of change breaks callers.
     *
     * @return true for a binary incompatible change
     */
    public boolean breaking() {
      return breaking;
    }
  }

  /**
   * Tells whether this change breaks callers.
   *
   * @return true for a binary incompatible change
   */
  public boolean breaking() {
    return kind.breaking();
  }
}
