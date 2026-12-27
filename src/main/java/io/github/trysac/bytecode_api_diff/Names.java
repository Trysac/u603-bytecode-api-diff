package io.github.trysac.bytecode_api_diff;

import java.util.StringJoiner;
import org.objectweb.asm.Type;

/** Renders internal names and descriptors as readable Java text. */
final class Names {
  private static final String JAVA_LANG = "java.lang.";

  private Names() {}

  static String dotted(String internalName) {
    return internalName.replace('/', '.');
  }

  static String type(String descriptor) {
    String name = Type.getType(descriptor).getClassName();
    int bracket = name.indexOf('[');
    String core = bracket < 0 ? name : name.substring(0, bracket);
    if (core.startsWith(JAVA_LANG) && core.indexOf('.', JAVA_LANG.length()) < 0) {
      return name.substring(JAVA_LANG.length());
    }
    return name;
  }

  static String method(String owner, Api.Member member) {
    StringJoiner args = new StringJoiner(", ");
    for (Type arg : Type.getArgumentTypes(member.descriptor())) {
      args.add(type(arg.getDescriptor()));
    }
    String ret = type(Type.getReturnType(member.descriptor()).getDescriptor());
    return dotted(owner) + "." + member.name() + "(" + args + "): " + ret;
  }

  static String field(String owner, Api.Member member) {
    return dotted(owner) + "." + member.name() + ": " + type(member.descriptor());
  }
}
