package eu.bbmri_eric.negotiator.characterization.guard;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Keeps Spring Statemachine and the four Lifecycle enums out of the characterization suite. Both
 * are deleted, and a test that named either would pin how the Lifecycle used to be built rather
 * than what it does.
 *
 * <p>The test scans the suite's source as text and fails with the file and line of any forbidden
 * reference. No file is exempt.
 */
class CharacterizationImportGuardTest {

  private static final String CHARACTERIZATION_PACKAGE_PATH =
      "eu/bbmri_eric/negotiator/characterization";

  /** Exempt from its own rules, since it cannot state the names it forbids without naming them. */
  private static final String GUARD_FILE = "CharacterizationImportGuardTest.java";

  private static final Pattern STATE_MACHINE_LIBRARY =
      Pattern.compile("org\\.springframework\\.statemachine");

  /**
   * Word boundaries keep the application events {@code NegotiationStateChangeEvent} and {@code
   * ResourceStateChangeEvent}, which the suite observes, from matching the enums.
   */
  private static final List<Pattern> LIFECYCLE_ENUMS =
      List.of(
          Pattern.compile("\\bNegotiationState\\b"),
          Pattern.compile("\\bNegotiationEvent\\b"),
          Pattern.compile("\\bNegotiationResourceState\\b"),
          Pattern.compile("\\bNegotiationResourceEvent\\b"));

  @Test
  @DisplayName("no characterization source imports Spring Statemachine")
  void characterizationSuite_doesNotNameTheStateMachineLibrary() {
    List<Violation> violations = scan(line -> STATE_MACHINE_LIBRARY.matcher(line).find());

    if (!violations.isEmpty()) {
      fail(
          report(
              violations,
              "The characterization suite must not name Spring Statemachine",
              """
              The library is deleted. Reach the Lifecycle services through LifecycleTestAdapter,
              and observe only what the services return, throw, persist or publish."""));
    }
  }

  @Test
  @DisplayName("no characterization source names a Lifecycle enum")
  void characterizationSuite_doesNotNameTheLifecycleEnums() {
    List<Violation> violations =
        scan(line -> LIFECYCLE_ENUMS.stream().anyMatch(enumName -> enumName.matcher(line).find()));

    if (!violations.isEmpty()) {
      fail(
          report(
              violations,
              "The characterization suite must name States and Events as strings only",
              """
              The four Lifecycle enums are deleted. Write the name as a string literal
              ("SUBMITTED", "APPROVE") and go through LifecycleTestAdapter."""));
    }
  }

  @Test
  @DisplayName("the guard scans a real, non-empty source tree")
  void guard_scansTheSuiteItClaimsToProtect() {
    assertTrue(
        sourceFiles().size() >= 2, "No characterization sources found under " + sourceRoot());
  }

  private static List<Violation> scan(Predicate<String> lineBreaksRule) {
    List<Violation> violations = new ArrayList<>();
    for (Path file : sourceFiles()) {
      if (file.getFileName().toString().equals(GUARD_FILE)) {
        continue;
      }
      List<String> code = codeLines(file);
      for (int index = 0; index < code.size(); index++) {
        if (lineBreaksRule.test(code.get(index))) {
          violations.add(new Violation(file, index + 1, code.get(index).strip()));
        }
      }
    }
    return violations;
  }

  private static String report(List<Violation> violations, String headline, String remedy) {
    StringBuilder message = new StringBuilder(headline).append(" (").append(violations.size());
    message.append(violations.size() == 1 ? " violation):\n" : " violations):\n");
    for (Violation violation : violations) {
      message
          .append("  ")
          .append(violation.file().toAbsolutePath())
          .append(':')
          .append(violation.line())
          .append("\n    ")
          .append(violation.text())
          .append('\n');
    }
    return message.append('\n').append(remedy).toString();
  }

  private static List<Path> sourceFiles() {
    try (Stream<Path> tree = Files.walk(sourceRoot())) {
      return tree.filter(Files::isRegularFile)
          .filter(file -> file.getFileName().toString().endsWith(".java"))
          .sorted()
          .toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /**
   * Resolves the source tree from the working directory rather than the classpath, because the
   * rules are about source text and a compiled class no longer shows an import. Surefire runs in
   * the module directory; walking upwards also covers runs from the repository root or an IDE.
   */
  private static Path sourceRoot() {
    Path start = Path.of("").toAbsolutePath();
    for (Path candidate = start; candidate != null; candidate = candidate.getParent()) {
      for (String modulePrefix : List.of("", "backend")) {
        Path root =
            candidate
                .resolve(modulePrefix)
                .resolve("src/test/java")
                .resolve(CHARACTERIZATION_PACKAGE_PATH);
        if (Files.isDirectory(root)) {
          return root;
        }
      }
    }
    throw new IllegalStateException(
        ("Could not locate src/test/java/%s from working directory %s."
                + " The guard must never pass by finding nothing.")
            .formatted(CHARACTERIZATION_PACKAGE_PATH, start));
  }

  /**
   * The file's lines with comments blanked out, so a comment explaining a forbidden name is not a
   * violation. Line numbers stay the same.
   */
  private static List<String> codeLines(Path file) {
    List<String> code = new ArrayList<>();
    boolean insideBlockComment = false;
    for (String line : readLines(file)) {
      String remaining = line;
      if (insideBlockComment) {
        int end = remaining.indexOf("*/");
        if (end < 0) {
          code.add("");
          continue;
        }
        remaining = remaining.substring(end + 2);
        insideBlockComment = false;
      }
      int blockStart = remaining.indexOf("/*");
      if (blockStart >= 0) {
        int end = remaining.indexOf("*/", blockStart + 2);
        if (end < 0) {
          remaining = remaining.substring(0, blockStart);
          insideBlockComment = true;
        } else {
          remaining = remaining.substring(0, blockStart) + remaining.substring(end + 2);
        }
      }
      int lineComment = remaining.indexOf("//");
      code.add(lineComment < 0 ? remaining : remaining.substring(0, lineComment));
    }
    return code;
  }

  private static List<String> readLines(Path file) {
    try {
      return Files.readAllLines(file);
    } catch (IOException e) {
      throw new UncheckedIOException("Could not read " + file.toAbsolutePath(), e);
    }
  }

  private record Violation(Path file, int line, String text) {}
}
