package io.github.trysac.bytecode_api_diff;

import java.util.List;
import java.util.Map;
import org.objectweb.asm.Opcodes;

/**
 * The public and protected API of one JAR.
 *
 * @param classes the API classes by internal name (slash separated), in name order
 */
public record Api(Map<String, ApiClass> classes) {
  /**
   * One public or protected class.
   *
   * @param name the internal name, for example {@code com/example/Foo}
   * @param access the access flags
   * @param superName the internal name of the superclass, empty when there is none
   * @param interfaces the internal names of the direct interfaces
   * @param methods the API methods by name plus descriptor
   * @param fields the API fields by name, a colon and the descriptor
   */
  public record ApiClass(
      String name,
      int access,
      String superName,
      List<String> interfaces,
      Map<String, Member> methods,
      Map<String, Member> fields) {
    boolean isFinal() {
      return Access.has(access, Opcodes.ACC_FINAL);
    }

    boolean isAbstract() {
      return Access.has(access, Opcodes.ACC_ABSTRACT);
    }

    int visibility() {
      return Access.visibility(access);
    }
  }

  /**
   * One public or protected method or field.
   *
   * @param name the member name
   * @param descriptor the JVM descriptor
   * @param access the access flags
   */
  public record Member(String name, String descriptor, int access) {
    String key() {
      return descriptor.startsWith("(") ? name + descriptor : name + ":" + descriptor;
    }

    boolean isStatic() {
      return Access.has(access, Opcodes.ACC_STATIC);
    }

    boolean isFinal() {
      return Access.has(access, Opcodes.ACC_FINAL);
    }

    boolean isAbstract() {
      return Access.has(access, Opcodes.ACC_ABSTRACT);
    }

    int visibility() {
      return Access.visibility(access);
    }
  }
}
