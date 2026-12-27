package io.github.trysac.bytecode_api_diff;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.trysac.bytecode_api_diff.ApiChange.Kind;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.objectweb.asm.Opcodes;

/** Property tests against a simple set-difference oracle. */
class DiffPropertiesTest {
  private static final String OBJ = "java/lang/Object";

  @Provide
  Arbitrary<Set<String>> names() {
    return Arbitraries.strings().alpha().ofMinLength(1).ofMaxLength(5).set().ofMaxSize(6);
  }

  @Property
  void differenceMatches(@ForAll("names") Set<String> a, @ForAll("names") Set<String> b) {
    ApiDiff diff = ApiDiff.between(api(a), api(b));
    Set<String> removed = new HashSet<>(a);
    removed.removeAll(b);
    Set<String> added = new HashSet<>(b);
    added.removeAll(a);
    assertEquals(removed.size(), count(diff, Kind.METHOD_REMOVED));
    assertEquals(added.size(), count(diff, Kind.METHOD_ADDED));
    assertEquals(!removed.isEmpty(), diff.hasBreaking());
  }

  private static long count(ApiDiff diff, Kind kind) {
    return diff.changes().stream().filter(c -> c.kind() == kind).count();
  }

  private static Api api(Set<String> names) {
    Map<String, Api.Member> methods = new TreeMap<>();
    int pub = Opcodes.ACC_PUBLIC;
    for (String name : names) {
      Api.Member member = new Api.Member(name, "()V", pub);
      methods.put(member.key(), member);
    }
    Api.ApiClass c = new Api.ApiClass("p/C", pub, OBJ, List.of(), methods, Map.of());
    return new Api(Map.of(c.name(), c));
  }
}
