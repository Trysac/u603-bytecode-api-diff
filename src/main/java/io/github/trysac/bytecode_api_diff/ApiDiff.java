package io.github.trysac.bytecode_api_diff;

import io.github.trysac.bytecode_api_diff.Api.ApiClass;
import io.github.trysac.bytecode_api_diff.Api.Member;
import io.github.trysac.bytecode_api_diff.ApiChange.Kind;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The binary API changes between two versions of a library.
 *
 * @param changes the changes, ordered by element text and then kind
 */
public record ApiDiff(List<ApiChange> changes) {
  private static final String OBJECT = "java/lang/Object";
  private static final String INIT = "<init>";

  /** The semantic version step that a set of changes requires. */
  public enum Step {
    /** At least one change breaks callers. */
    MAJOR,
    /** Only additions. */
    MINOR,
    /** No API change. */
    PATCH
  }

  private record Scope(ApiClass oldClass, ApiClass newClass, Set<String> ancestors) {}

  /**
   * Compares two APIs.
   *
   * @param oldApi the earlier version
   * @param newApi the later version
   * @return the changes from the earlier to the later version
   */
  public static ApiDiff between(Api oldApi, Api newApi) {
    List<ApiChange> out = new ArrayList<>();
    for (ApiClass before : oldApi.classes().values()) {
      ApiClass after = newApi.classes().get(before.name());
      if (after == null) {
        out.add(new ApiChange(Kind.CLASS_REMOVED, Names.dotted(before.name())));
      } else {
        compareClass(before, after, newApi, out);
      }
    }
    for (ApiClass after : newApi.classes().values()) {
      if (!oldApi.classes().containsKey(after.name())) {
        out.add(new ApiChange(Kind.CLASS_ADDED, Names.dotted(after.name())));
      }
    }
    out.sort(Comparator.comparing(ApiChange::text).thenComparing(ApiChange::kind));
    return new ApiDiff(Collections.unmodifiableList(out));
  }

  /**
   * Tells whether any change breaks callers.
   *
   * @return true when at least one change is breaking
   */
  public boolean hasBreaking() {
    return changes.stream().anyMatch(ApiChange::breaking);
  }

  /**
   * Returns the semantic version step the changes require.
   *
   * @return MAJOR with any breaking change, MINOR with only additions, PATCH without changes
   */
  public Step requiredStep() {
    if (hasBreaking()) {
      return Step.MAJOR;
    }
    return changes.isEmpty() ? Step.PATCH : Step.MINOR;
  }

  private static void compareClass(ApiClass o, ApiClass n, Api newApi, List<ApiChange> out) {
    String cls = Names.dotted(o.name());
    if (n.isFinal() && !o.isFinal()) {
      out.add(new ApiChange(Kind.CLASS_NOW_FINAL, cls));
    }
    if (n.isAbstract() && !o.isAbstract()) {
      out.add(new ApiChange(Kind.CLASS_NOW_ABSTRACT, cls));
    }
    if (n.visibility() < o.visibility()) {
      out.add(new ApiChange(Kind.VISIBILITY_REDUCED, cls));
    }
    Set<String> ancestors = ancestors(n, newApi);
    String sup = o.superName();
    if (!sup.isEmpty() && !sup.equals(OBJECT) && !ancestors.contains(sup)) {
      out.add(new ApiChange(Kind.SUPERCLASS_REMOVED, cls + " extends " + Names.dotted(sup)));
    }
    Scope scope = new Scope(o, n, ancestors);
    compareMembers(scope, newApi, false, out);
    compareMembers(scope, newApi, true, out);
  }

  private static void compareMembers(Scope s, Api api, boolean fields, List<ApiChange> out) {
    Map<String, Member> before = members(s.oldClass(), fields);
    Map<String, Member> after = members(s.newClass(), fields);
    String owner = s.oldClass().name();
    for (Member old : before.values()) {
      Member now = after.get(old.key());
      String text = describe(owner, old, fields);
      if (now == null) {
        boolean moved = !old.name().equals(INIT) && inherited(s, api, old.key(), fields);
        if (!moved) {
          out.add(new ApiChange(fields ? Kind.FIELD_REMOVED : Kind.METHOD_REMOVED, text));
        }
        continue;
      }
      if (!fields && now.isFinal() && !old.isFinal()) {
        out.add(new ApiChange(Kind.METHOD_NOW_FINAL, text));
      }
      if (!fields && now.isStatic() && !old.isStatic()) {
        out.add(new ApiChange(Kind.METHOD_NOW_STATIC, text));
      }
      if (now.visibility() < old.visibility()) {
        out.add(new ApiChange(Kind.VISIBILITY_REDUCED, text));
      }
    }
    for (Member now : after.values()) {
      if (!before.containsKey(now.key())) {
        Kind kind = addedKind(s.newClass(), now, fields);
        out.add(new ApiChange(kind, describe(owner, now, fields)));
      }
    }
  }

  private static Kind addedKind(ApiClass owner, Member member, boolean fields) {
    if (fields) {
      return Kind.FIELD_ADDED;
    }
    if (member.isAbstract() && owner.isAbstract()) {
      return Kind.ABSTRACT_METHOD_ADDED;
    }
    return Kind.METHOD_ADDED;
  }

  private static Map<String, Member> members(ApiClass c, boolean fields) {
    return fields ? c.fields() : c.methods();
  }

  private static String describe(String owner, Member member, boolean fields) {
    return fields ? Names.field(owner, member) : Names.method(owner, member);
  }

  private static boolean inherited(Scope s, Api api, String key, boolean fields) {
    for (String name : s.ancestors()) {
      ApiClass c = api.classes().get(name);
      if (c != null && members(c, fields).containsKey(key)) {
        return true;
      }
    }
    return false;
  }

  private static Set<String> ancestors(ApiClass start, Api api) {
    Set<String> seen = new LinkedHashSet<>();
    Deque<String> queue = new ArrayDeque<>();
    enqueue(queue, start);
    while (!queue.isEmpty()) {
      String name = queue.poll();
      if (seen.add(name)) {
        ApiClass c = api.classes().get(name);
        if (c != null) {
          enqueue(queue, c);
        }
      }
    }
    return seen;
  }

  private static void enqueue(Deque<String> queue, ApiClass c) {
    if (!c.superName().isEmpty()) {
      queue.add(c.superName());
    }
    queue.addAll(c.interfaces());
  }
}
