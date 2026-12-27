package io.github.trysac.bytecode_api_diff;

import org.objectweb.asm.Opcodes;

/** Access flag helpers. */
final class Access {
  private Access() {}

  static boolean has(int access, int flag) {
    return (access & flag) != 0;
  }

  static int visibility(int access) {
    if (has(access, Opcodes.ACC_PUBLIC)) {
      return 2;
    }
    if (has(access, Opcodes.ACC_PROTECTED)) {
      return 1;
    }
    return 0;
  }
}
