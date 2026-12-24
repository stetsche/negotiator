package eu.bbmri_eric.negotiator.lifecycle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Pins every State name that production code writes into query text. The scan also looks for Event
 * names, and finds none.
 *
 * <p>Fourteen names sit inside queries, where the compiler cannot see them. Renaming a State breaks
 * none of them at compile time. The query keeps running and matches nothing.
 *
 * <p>The list records the file, the method that runs the query, the name and its spelling. Adding,
 * removing or renaming a literal fails this test in the change that caused it. Moving a query
 * within its file does not.
 *
 * <p>The scan reads the content of Java strings and matches whole words in it, because a search for
 * {@code "DRAFT"} finds none of these names. It also records whether SQL quotes surround the name.
 *
 * <p>The names it looks for are the States and Events of the two v1 Definition Versions, listed
 * here by hand. They mirror the {@code V40.6} seed, and a name the seed adds or renames belongs in
 * that list too.
 *
 * <p>This guard changes no query. It only records them.
 */
class RawStateNamesInSqlGuardTest {

  private static final String PRODUCTION_SOURCE_PATH = "src/main/java";

  private static final String NEGOTIATOR_PACKAGE_PATH = "eu/bbmri_eric/negotiator";

  private static final String NETWORK_STATS_REPOSITORY =
      "eu/bbmri_eric/negotiator/governance/network/stats/NetworkStatsRepositoryImpl.java";

  private static final String NEGOTIATION_REPOSITORY =
      "eu/bbmri_eric/negotiator/negotiation/NegotiationRepository.java";

  /**
   * Well below the real size of the production tree. It still fails when the scan root resolves to
   * the wrong directory or the walk returns nothing.
   */
  private static final int MINIMUM_PRODUCTION_SOURCES = 100;

  /** How a query spells a name. The two spellings fail differently. */
  private enum Spelling {
    /** Wrapped in SQL single quotes: a string constant the database compares against a column. */
    QUOTED,
    /**
     * Bare: an unquoted JPQL word, which Hibernate resolves against the type of the attribute it is
     * compared to. No query uses it, and {@link
     * RawStateNamesInSqlGuardTest#noQuerySpellsANameBare()} reports one that does.
     */
    BARE
  }

  /**
   * Where a query spells a State or Event name, and how.
   *
   * @param file path under {@code src/main/java}, with {@code /} separators on every platform
   * @param method the method that runs the query, either in its body or through its annotation
   * @param name the State or Event the query names
   * @param spelling whether the query quotes the name or leaves it bare
   */
  private record Coordinates(String file, String method, String name, Spelling spelling) {
    @Override
    public String toString() {
      return "%s#%s %s (%s)".formatted(file, method, name, spelling);
    }
  }

  /**
   * One pinned name and why it is there.
   *
   * @param coordinates where the query spells it, and how
   * @param reason what the query filters, who calls it, and what breaks it
   */
  private record PinnedName(Coordinates coordinates, String reason) {

    private PinnedName(String file, String method, String name, Spelling spelling, String reason) {
      this(new Coordinates(file, method, name, spelling), reason);
    }
  }

  /**
   * All fourteen names, each with the query that holds it and what breaks it. This list is the only
   * place they are written down.
   *
   * <p>Two hazards recur in the reasons. <em>Audit column</em> marks a filter on the name of the
   * State a {@code negotiation_resource_lifecycle_record} references through {@code state_id}. It
   * matches that name in whichever Definition Version the Record was written in. Six literals in
   * three queries filter on it, and one of those queries exists in two repositories. <em>No
   * production caller</em> marks a query that only repository tests reach. A bad State name still
   * breaks it, but no user notices.
   */
  private static final List<PinnedName> PINNED_NAMES =
      List.of(
          new PinnedName(
              NETWORK_STATS_REPOSITORY,
              "countIgnoredForNetwork",
              "REPRESENTATIVE_CONTACTED",
              Spelling.QUOTED,
              "Native, filters negotiation_resource_link.current_state for the ignored-negotiations"
                  + " KPI. No production caller."),
          new PinnedName(
              NETWORK_STATS_REPOSITORY,
              "countIgnoredForNetwork",
              "REPRESENTATIVE_UNREACHABLE",
              Spelling.QUOTED,
              "Native, the second half of the same current_state filter. No production caller."),
          new PinnedName(
              NETWORK_STATS_REPOSITORY,
              "getIgnoredForNetwork",
              "REPRESENTATIVE_CONTACTED",
              Spelling.QUOTED,
              "Native, the same current_state filter as countIgnoredForNetwork, returning the ids"
                  + " behind numberOfIgnoredNegotiations."),
          new PinnedName(
              NETWORK_STATS_REPOSITORY,
              "getIgnoredForNetwork",
              "REPRESENTATIVE_UNREACHABLE",
              Spelling.QUOTED,
              "Native, the second half of that filter."),
          new PinnedName(
              NETWORK_STATS_REPOSITORY,
              "getMedianResponseForNetwork",
              "CHECKING_AVAILABILITY",
              Spelling.QUOTED,
              "Native, audit column. A duplicate of the query of the same name in "
                  + NEGOTIATION_REPOSITORY
                  + ", which is the copy the statistics service actually calls. No production caller."),
          new PinnedName(
              NETWORK_STATS_REPOSITORY,
              "getMedianResponseForNetwork",
              "RESOURCE_UNAVAILABLE",
              Spelling.QUOTED,
              "Native, audit column, second half of the same duplicated filter. No production"
                  + " caller."),
          new PinnedName(
              NETWORK_STATS_REPOSITORY,
              "getNumberOfSuccessfulNegotiationsForNetwork",
              "RESOURCE_MADE_AVAILABLE",
              Spelling.QUOTED,
              "JPQL, filters rl.currentState for the successful-negotiations KPI. No production"
                  + " caller."),
          new PinnedName(
              NETWORK_STATS_REPOSITORY,
              "getSuccessfulForNetwork",
              "RESOURCE_MADE_AVAILABLE",
              Spelling.QUOTED,
              "JPQL, the same currentState comparison as getNumberOfSuccessfulNegotiationsForNetwork,"
                  + " returning the ids behind numberOfSuccessfulNegotiations."),
          new PinnedName(
              NETWORK_STATS_REPOSITORY,
              "countStatusDistribution",
              "DRAFT",
              Spelling.QUOTED,
              "JPQL, excludes drafts from the status distribution. The DRAFT visibility rule, in SQL"
                  + " rather than in a Specification."),
          new PinnedName(
              NETWORK_STATS_REPOSITORY,
              "getNumberOfActiveRepresentatives",
              "REPRESENTATIVE_CONTACTED",
              Spelling.QUOTED,
              "Native, audit column, excluding the states Spawn writes so that being spawned is not"
                  + " counted as being active."),
          new PinnedName(
              NETWORK_STATS_REPOSITORY,
              "getNumberOfActiveRepresentatives",
              "REPRESENTATIVE_UNREACHABLE",
              Spelling.QUOTED,
              "Native, audit column, second half of that exclusion."),
          new PinnedName(
              NEGOTIATION_REPOSITORY,
              "getMedianResponseForNetwork",
              "CHECKING_AVAILABILITY",
              Spelling.QUOTED,
              "Native, audit column, marking the first representative response. This is the copy"
                  + " NetworkStatisticsServiceImpl calls."),
          new PinnedName(
              NEGOTIATION_REPOSITORY,
              "getMedianResponseForNetwork",
              "RESOURCE_UNAVAILABLE",
              Spelling.QUOTED,
              "Native, audit column, second half of that filter."),
          new PinnedName(
              NEGOTIATION_REPOSITORY,
              "countAllNotDraftForNetwork",
              "DRAFT",
              Spelling.QUOTED,
              "JPQL, excluding drafts from the network's total. The attribute it is compared to is a"
                  + " String, so the name must be quoted, and it fails as silently as the other"
                  + " thirteen."));

  /** Every State and Event name the {@code V40.6} seed declares, Negotiation and Resource alike. */
  private static final Set<String> LIFECYCLE_NAMES =
      new LinkedHashSet<>(
          List.of(
              // Negotiation States
              "DRAFT",
              "SUBMITTED",
              "APPROVED",
              "DECLINED",
              "IN_PROGRESS",
              "PAUSED",
              "CONCLUDED",
              "ABANDONED",
              // Resource States
              "REPRESENTATIVE_UNREACHABLE",
              "REPRESENTATIVE_CONTACTED",
              "RETURNED_FOR_RESUBMISSION",
              "CHECKING_AVAILABILITY",
              "RESOURCE_UNAVAILABLE_WILLING_TO_COLLECT",
              "RESOURCE_UNAVAILABLE",
              "RESOURCE_AVAILABLE",
              "ACCESS_CONDITIONS_INDICATED",
              "ACCESS_CONDITIONS_MET",
              "RESOURCE_NOT_MADE_AVAILABLE",
              "RESOURCE_MADE_AVAILABLE",
              // Negotiation Events
              "SUBMIT",
              "APPROVE",
              "DECLINE",
              "PAUSE",
              "UNPAUSE",
              "ABANDON",
              "CONCLUDE",
              "AUTO_CONCLUDE",
              // Resource Events
              "CONTACT",
              "MARK_AS_UNREACHABLE",
              "MARK_AS_CHECKING_AVAILABILITY",
              "MARK_AS_AVAILABLE",
              "MARK_AS_UNAVAILABLE",
              "MARK_AS_CURRENTLY_UNAVAILABLE_BUT_WILLING_TO_COLLECT",
              "STEP_AWAY",
              "INDICATE_ACCESS_CONDITIONS",
              "ACCEPT_ACCESS_CONDITIONS",
              "DECLINE_ACCESS_CONDITIONS",
              "GRANT_ACCESS_TO_RESOURCE",
              "OVERRIDE"));

  /**
   * Tells query text from prose. Requiring both keywords of a statement separates queries from the
   * OpenAPI examples, {@code @Operation} descriptions and exception messages that also name a
   * State.
   */
  private static final Pattern LOOKS_LIKE_A_QUERY =
      Pattern.compile(
          "\\bselect\\b.*\\bfrom\\b|\\binsert\\s+into\\b|\\bdelete\\s+from\\b"
              + "|\\bupdate\\b.*\\bset\\b",
          Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

  /**
   * A whole word inside query text, so that RESOURCE_UNAVAILABLE never matches inside the longer
   * RESOURCE_UNAVAILABLE_WILLING_TO_COLLECT.
   */
  private static final Pattern WORD = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

  @Test
  @DisplayName("the State names embedded in queries are exactly the fourteen recorded here")
  void queriesNameExactlyThePinnedStates() {
    List<Coordinates> found = scanProductionQueries();
    List<Coordinates> pinned = PINNED_NAMES.stream().map(PinnedName::coordinates).toList();

    List<Coordinates> unrecorded = withoutOneOccurrenceOfEach(found, pinned);
    List<Coordinates> vanished = withoutOneOccurrenceOfEach(pinned, found);
    if (unrecorded.isEmpty() && vanished.isEmpty()) {
      return;
    }
    fail(report(unrecorded, vanished));
  }

  @Test
  @DisplayName("every pinned name says why it is there")
  void everyPinnedName_saysWhy() {
    for (PinnedName pinned : PINNED_NAMES) {
      assertFalse(
          pinned.reason().isBlank(),
          """
          %s has no reason recorded.

          The coordinates alone say where to look and nothing about what is there. Say what the
          query filters, who calls it and what breaks it, such as a filter on the State a Lifecycle
          Record holds, or a KPI no production path reaches."""
              .formatted(pinned.coordinates()));
    }
  }

  @Test
  @DisplayName("no query spells a State name as a bare word")
  void noQuerySpellsANameBare() {
    List<Coordinates> bare =
        scanProductionQueries().stream()
            .filter(found -> found.spelling() == Spelling.BARE)
            .toList();

    assertTrue(
        bare.isEmpty(),
        """
        A query spells a State or Event name as a bare word: %s

        No compared attribute is enum-typed, so a bare name has nothing to resolve against.
        A JPQL @Query then fails at startup, and any other query fails when it runs.

        Quote the name if the comparison is meant to be against a literal, or bind it as a
        parameter from a Well-known name holder if it is meant to be visible to the compiler."""
            .formatted(bare));

    assertFalse(
        PINNED_NAMES.stream().anyMatch(pinned -> pinned.coordinates().spelling() == Spelling.BARE),
        """
        A pinned name is recorded as BARE while the scan finds none, so the record and the tree
        disagree about the one distinction this guard draws between them.""");
  }

  @Test
  @DisplayName("the guard scans a real production tree and a rule that matches something")
  void guard_scansTheTreeItClaimsToPin() {
    List<Path> sources = sourceFiles();
    assertTrue(
        sources.size() >= MINIMUM_PRODUCTION_SOURCES,
        "Only %d production sources found under %s; the guard must never pass by scanning nothing."
            .formatted(sources.size(), productionRoot()));

    for (String file : List.of(NETWORK_STATS_REPOSITORY, NEGOTIATION_REPOSITORY)) {
      assertTrue(
          Files.isRegularFile(productionRoot().resolve(file)),
          """
          %s no longer exists. Every name this guard pins lives in it or in its sibling, so a
          rename leaves the guard reporting fourteen deletions and pinning nothing. Update the
          paths above to wherever the queries went."""
              .formatted(file));
    }

    assertFalse(
        LIFECYCLE_NAMES.isEmpty(),
        "There are no Lifecycle names to look for, so the scan is looking for nothing.");
    assertFalse(
        scanProductionQueries().isEmpty(),
        """
        The scan found no State name in any query, in a tree that holds fourteen of them. The walk,
        the string reader or the query rule has stopped working, and a green result from this guard
        would mean nothing.""");
  }

  @Test
  @DisplayName("a scan root that resolves wrongly refuses rather than scanning nothing")
  void resolvingTheScanRoot_failsRatherThanFindingNothing() {
    IllegalStateException refused =
        assertThrows(
            IllegalStateException.class,
            () -> moduleHolding("src/main/nowhere", NEGOTIATOR_PACKAGE_PATH),
            """
            Asked for a source directory that does not exist, the resolution step returned a path
            instead of refusing. Everything this guard reports is relative to that path, so a wrong
            one walks an empty tree, finds no literal, and reports green over a codebase it never
            looked at.""");
    assertTrue(
        refused.getMessage().contains("src/main/nowhere"),
        "The refusal must name the path it could not find, or it cannot be acted on: "
            + refused.getMessage());

    assertEquals(
        moduleRoot().resolve(PRODUCTION_SOURCE_PATH),
        productionRoot(),
        "The real scan root must still resolve through the same step the wrong one was refused by.");
  }

  @Test
  @DisplayName("the spelling detector tells a quoted name from a bare one")
  void theSpellingDetector_distinguishesQuotedFromBare() {
    assertEquals(
        Spelling.QUOTED,
        spellingOfTheNameIn("where n.current_state = 'DRAFT' and x = 1"),
        "A name inside SQL quotes is a literal the database compares against.");
    assertEquals(
        Spelling.BARE,
        spellingOfTheNameIn("where n.currentState != DRAFT and x = 1"),
        """
        A name with no quotes around it reads as QUOTED, so the detector cannot tell the two apart.

        The exactness check runs through this method, so a detector stuck on one answer would pass
        a query whose quoting changed.""");
  }

  private static Spelling spellingOfTheNameIn(String query) {
    Matcher words = WORD.matcher(query);
    while (words.find()) {
      if (LIFECYCLE_NAMES.contains(words.group())) {
        return spellingAt(query, words.start(), words.end());
      }
    }
    return fail("No Lifecycle name in: " + query);
  }

  @Test
  @DisplayName("a query belongs to the method it annotates or sits in")
  void theMethodRule_namesTheAnnotatedOrEnclosingMethod() {
    String source =
        """
        @Repository
        interface Queries {
          Optional<Negotiation> findById(String id);

          // DRAFT (in a comment)
          @Lock(LockModeType.READ)
          @Query(value = "annotated;{", nativeQuery = true)
          List<Object[]> annotatedMethod(@Param("id") String id);

          default int bodyMethod(LocalDate since) {
            if (since == null) {
              return 0;
            }
            return run("enclosed");
          }

          String CONSTANT = "constant";
        }
        """;

    assertEquals("annotatedMethod", methodHolding(source, source.indexOf("annotated;")));
    assertEquals("bodyMethod", methodHolding(source, source.indexOf("enclosed")));
    assertEquals("CONSTANT", methodHolding(source, source.indexOf("constant\"")));
  }

  @Test
  @DisplayName("the query rule separates query text from prose that names a State")
  void theQueryRule_matchesQueriesAndNotProse() {
    assertTrue(
        looksLikeAQuery("SELECT n.id FROM negotiation n WHERE n.current_state = 'DRAFT'"),
        "The rule must match a native query.");
    assertTrue(
        looksLikeAQuery("select count(n) from Negotiation n\n where n.currentState != DRAFT"),
        "The rule must match a query spread over several lines, as every text block here is.");
    assertTrue(
        looksLikeAQuery("update negotiation set current_state = 'ABANDONED'"),
        "The rule must match a write, or a seed correction could slip past it.");

    assertFalse(
        looksLikeAQuery("SUBMITTED"),
        "An OpenAPI example is a State name and nothing else, and names one legitimately.");
    assertFalse(
        looksLikeAQuery("The operation is allowed only if the negotiation is in DRAFT state"),
        "Prose describing an endpoint is not a query, even when it mentions a State.");
    assertFalse(
        looksLikeAQuery("Cannot delete a Negotiation that is not in DRAFT state"),
        "An exception message is not a query either.");
  }

  /**
   * Every State or Event name spelled inside query text anywhere in the production tree.
   *
   * <p>String literals joined by {@code +} are read as one query, because {@code
   * NegotiationRepository} builds two queries that way and the chunk holding {@code != 'DRAFT'} has
   * no {@code SELECT} of its own.
   */
  private static List<Coordinates> scanProductionQueries() {
    List<Coordinates> found = new ArrayList<>();
    for (Path file : sourceFiles()) {
      String source = read(file);
      String relative = relativeToProductionRoot(file);
      for (List<StringLiteral> query : concatenatedRuns(source, stringLiterals(source))) {
        String text = query.stream().map(chunk -> chunk.content(source)).reduce("", String::concat);
        if (!looksLikeAQuery(text)) {
          continue;
        }
        for (StringLiteral chunk : query) {
          found.addAll(namesIn(source, chunk, relative));
        }
      }
    }
    return found;
  }

  private static List<Coordinates> namesIn(String source, StringLiteral chunk, String file) {
    List<Coordinates> found = new ArrayList<>();
    Matcher words = WORD.matcher(source).region(chunk.contentStart(), chunk.contentEnd());
    while (words.find()) {
      if (!LIFECYCLE_NAMES.contains(words.group())) {
        continue;
      }
      found.add(
          new Coordinates(
              file,
              methodHolding(source, words.start()),
              words.group(),
              spellingAt(source, words.start(), words.end())));
    }
    return found;
  }

  /**
   * {@code from} with one occurrence removed for each element of {@code subtract}, so that two uses
   * of the same name in one method cannot cancel each other out. {@code List.removeAll} would
   * remove both.
   */
  private static List<Coordinates> withoutOneOccurrenceOfEach(
      List<Coordinates> from, List<Coordinates> subtract) {
    List<Coordinates> remaining = new ArrayList<>(from);
    subtract.forEach(remaining::remove);
    return remaining.stream().sorted(Comparator.comparing(Coordinates::toString)).toList();
  }

  /**
   * Quoted when the database sees quotes around the name, which is SQL's {@code '}, never Java's.
   */
  private static Spelling spellingAt(String source, int start, int end) {
    boolean quoted =
        start > 0
            && source.charAt(start - 1) == '\''
            && end < source.length()
            && source.charAt(end) == '\'';
    return quoted ? Spelling.QUOTED : Spelling.BARE;
  }

  private static boolean looksLikeAQuery(String text) {
    return LOOKS_LIKE_A_QUERY.matcher(text).find();
  }

  /** Splits the mismatch into added and removed names, because each needs a different fix. */
  private static String report(List<Coordinates> unrecorded, List<Coordinates> vanished) {
    StringBuilder message =
        new StringBuilder("The State names embedded in queries no longer match what is pinned.\n");
    section(
        message,
        "In a query but not pinned",
        unrecorded,
        """
        A query has started naming a State. Pin it: say what it filters, whether that is the State
        a Lifecycle Record holds, and whether any production path reaches it.""");
    section(
        message,
        "Pinned but no longer there",
        vanished,
        """
        A query has stopped naming a State. If that was deliberate, drop its entry here in the
        same change. If it was not, the query has quietly stopped filtering on anything and the
        number behind it has moved without anyone asking it to.""");

    return message
        .append(
            """

            Do not loosen this rule. The compiler cannot see any of these names, so this list is
            the only place they are written down.""")
        .toString();
  }

  private static void section(
      StringBuilder message, String heading, List<Coordinates> entries, String remedy) {
    if (entries.isEmpty()) {
      return;
    }
    message.append('\n').append(heading).append(" (").append(entries.size()).append("):\n");
    entries.forEach(entry -> message.append("  ").append(entry).append('\n'));
    message.append(remedy.indent(2));
  }

  /**
   * One Java string literal's content, as offsets into the source; a text block is one of these.
   */
  private record StringLiteral(int rawStart, int contentStart, int contentEnd, int rawEnd) {
    private String content(String source) {
      return source.substring(contentStart, contentEnd);
    }
  }

  /**
   * A comment, a character literal, a text block or a string, whichever starts first. An apostrophe
   * or a quote inside one of the others therefore starts nothing.
   */
  private static final Pattern COMMENT_OR_LITERAL =
      Pattern.compile(
          "//[^\\n]*|/\\*.*?\\*/|'(?:[^'\\\\]|\\\\.)*'"
              + "|\"\"\".*?\"\"\"|\"(?:[^\"\\\\\\n]|\\\\.)*\"",
          Pattern.DOTALL);

  /** The content of every string literal in a Java source, comments and characters skipped. */
  private static List<StringLiteral> stringLiterals(String source) {
    return COMMENT_OR_LITERAL
        .matcher(source)
        .results()
        .filter(token -> token.group().startsWith("\""))
        .map(
            token -> {
              int quotes = token.group().startsWith("\"\"\"") ? 3 : 1;
              return new StringLiteral(
                  token.start(), token.start() + quotes, token.end() - quotes, token.end());
            })
        .toList();
  }

  /**
   * The name of a method where it is declared. An annotation has an {@code @} before its name, and
   * a call in a field's initializer usually has a dot.
   */
  private static final Pattern METHOD_NAME = Pattern.compile("(?<![@.\\w])(\\w+)\\s*\\(");

  private static final Pattern FIELD_NAME = Pattern.compile("(\\w+)\\s*=");

  /**
   * The method, or else the field, that the text at {@code offset} belongs to: the member of the
   * top-level type whose annotations, signature or body contain it.
   *
   * <p>Members end at a semicolon or a closing brace directly inside the type. Comments and
   * literals are blanked first, so that punctuation inside them does not count.
   */
  private static String methodHolding(String source, int offset) {
    String code =
        COMMENT_OR_LITERAL
            .matcher(source)
            .replaceAll(token -> " ".repeat(token.end() - token.start()));
    int braces = 0;
    int parentheses = 0;
    int memberStart = 0;
    for (int index = 0; index < code.length(); index++) {
      char current = code.charAt(index);
      if (current == '(') {
        parentheses++;
      } else if (current == ')') {
        parentheses--;
      }
      if (parentheses > 0) {
        continue;
      }
      if (current == '{') {
        braces++;
      } else if (current == '}') {
        braces--;
      }
      boolean typeOpens = current == '{' && braces == 1;
      boolean memberEnds = (current == ';' || current == '}') && braces == 1;
      if (typeOpens || memberEnds) {
        if (index > offset) {
          return memberName(code.substring(memberStart, index));
        }
        memberStart = index + 1;
      }
    }
    return "(unknown)";
  }

  private static String memberName(String member) {
    return Stream.of(METHOD_NAME, FIELD_NAME)
        .map(pattern -> pattern.matcher(member))
        .filter(Matcher::find)
        .map(name -> name.group(1))
        .findFirst()
        .orElse("(unknown)");
  }

  /**
   * String literals grouped into the expressions they belong to: consecutive literals with nothing
   * but whitespace and {@code +} between them are one string as far as the database is concerned.
   */
  private static List<List<StringLiteral>> concatenatedRuns(
      String source, List<StringLiteral> literals) {
    List<List<StringLiteral>> runs = new ArrayList<>();
    List<StringLiteral> run = new ArrayList<>();
    StringLiteral previous = null;
    for (StringLiteral literal : literals) {
      if (previous != null && !isConcatenation(source, previous, literal)) {
        runs.add(run);
        run = new ArrayList<>();
      }
      run.add(literal);
      previous = literal;
    }
    if (!run.isEmpty()) {
      runs.add(run);
    }
    return runs;
  }

  private static boolean isConcatenation(
      String source, StringLiteral previous, StringLiteral next) {
    return BETWEEN_CONCATENATED_LITERALS
        .matcher(source.substring(previous.rawEnd(), next.rawStart()))
        .matches();
  }

  /** Nothing but whitespace and a {@code +} separates two halves of one concatenated string. */
  private static final Pattern BETWEEN_CONCATENATED_LITERALS = Pattern.compile("[\\s+]*");

  private static String relativeToProductionRoot(Path file) {
    return productionRoot().relativize(file).toString().replace(File.separatorChar, '/');
  }

  private static List<Path> sourceFiles() {
    try (Stream<Path> tree = Files.walk(productionRoot())) {
      return tree.filter(Files::isRegularFile)
          .filter(file -> file.getFileName().toString().endsWith(".java"))
          .sorted()
          .toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /**
   * The production tree, resolved from the working directory instead of the classpath, because the
   * rule reads source text. Surefire runs in the module directory, and walking upwards keeps the
   * guard working from the repository root or an IDE.
   *
   * <p>Only {@code src/main/java} is scanned. The Flyway migrations name States in their check
   * constraints, but Flyway checksums forbid changing an applied migration, so pinning them tells
   * nobody anything to act on.
   */
  private static Path moduleRoot() {
    return moduleHolding(PRODUCTION_SOURCE_PATH, NEGOTIATOR_PACKAGE_PATH);
  }

  /**
   * Takes both path parts as arguments so that {@link
   * #resolvingTheScanRoot_failsRatherThanFindingNothing()} can ask for a missing directory and
   * check that it throws.
   */
  private static Path moduleHolding(String sourcePath, String packagePath) {
    Path start = Path.of("").toAbsolutePath();
    for (Path candidate = start; candidate != null; candidate = candidate.getParent()) {
      for (String modulePrefix : List.of("", "backend")) {
        Path module = candidate.resolve(modulePrefix);
        if (Files.isDirectory(module.resolve(sourcePath).resolve(packagePath))) {
          return module;
        }
      }
    }
    throw new IllegalStateException(
        ("Could not locate a module holding %s/%s from working directory %s."
                + " The guard must never pass by finding nothing.")
            .formatted(sourcePath, packagePath, start));
  }

  private static Path productionRoot() {
    return moduleRoot().resolve(PRODUCTION_SOURCE_PATH);
  }

  private static String read(Path file) {
    return String.join("\n", readLines(file));
  }

  private static List<String> readLines(Path file) {
    try {
      return Files.readAllLines(file);
    } catch (IOException e) {
      throw new UncheckedIOException("Could not read " + file.toAbsolutePath(), e);
    }
  }
}
