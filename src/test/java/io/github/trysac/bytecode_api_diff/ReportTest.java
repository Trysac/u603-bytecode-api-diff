package io.github.trysac.bytecode_api_diff;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.trysac.bytecode_api_diff.ApiChange.Kind;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests of the text and JSON reports. */
class ReportTest {
  private static final char NL = 10;
  private static final char Q = 34;
  private static final char BS = 92;

  private static String q(String s) {
    return s.replace('~', Q);
  }

  @Test
  void textListsChangesAndStep() {
    ApiChange removed = new ApiChange(Kind.METHOD_REMOVED, "com.example.Foo.bar(int): String");
    ApiChange added = new ApiChange(Kind.CLASS_ADDED, "com.example.New");
    ApiDiff diff = new ApiDiff(List.of(removed, added));
    StringBuilder expected = new StringBuilder();
    expected.append("BREAKING METHOD_REMOVED com.example.Foo.bar(int): String").append(NL);
    expected.append("compatible CLASS_ADDED com.example.New").append(NL);
    expected.append("Required version step: MAJOR").append(NL);
    assertEquals(expected.toString(), Report.text(diff));
  }

  @Test
  void jsonOfEmptyDiff() {
    String expected = q("{~requiredStep~:~PATCH~,~breaking~:false,~changes~:[]}") + NL;
    assertEquals(expected, Report.json(new ApiDiff(List.of())));
  }

  @Test
  void jsonListsChanges() {
    ApiDiff diff = new ApiDiff(List.of(new ApiChange(Kind.METHOD_REMOVED, "x")));
    String head = q("{~requiredStep~:~MAJOR~,~breaking~:true,~changes~:[");
    String item = q("{~kind~:~METHOD_REMOVED~,~breaking~:true,~text~:~x~}");
    assertEquals(head + item + "]}" + NL, Report.json(diff));
  }

  @Test
  void jsonEscapesSpecialCharacters() {
    String text = "a" + Q + "b" + BS + "c" + NL + (char) 13 + (char) 9 + (char) 1;
    ApiDiff diff = new ApiDiff(List.of(new ApiChange(Kind.CLASS_ADDED, text)));
    String escaped = "a" + BS + Q + "b" + BS + BS + "c" + BS + "n" + BS + "r" + BS + "t";
    String expectedText = q("~") + escaped + BS + "u0001" + q("~");
    String head = q("{~requiredStep~:~MINOR~,~breaking~:false,~changes~:[");
    String item = q("{~kind~:~CLASS_ADDED~,~breaking~:false,~text~:") + expectedText + "}";
    assertEquals(head + item + "]}" + NL, Report.json(diff));
  }
}
