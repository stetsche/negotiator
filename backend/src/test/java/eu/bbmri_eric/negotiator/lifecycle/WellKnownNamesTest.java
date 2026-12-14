package eu.bbmri_eric.negotiator.lifecycle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Pins the three Well-known name holders to exactly nine names, and pins those names to the
 * spelling of the v1 seed.
 *
 * <p>The holders keep only names whose existence some behaviour depends on: a visibility rule that
 * excludes drafts, Spawn, and the Override Event. Every other State or Event name is data, read
 * from the column, the request or the Definition Version Pin.
 *
 * <p>The sets are exact. A holder that grows toward declaring every State is a closed enum again
 * and would have to stay in sync with seed data it cannot see, so the test asserts set equality
 * rather than containment. Adding a name means changing this test.
 *
 * <p>Every name is spelled the way the v1 seed spells it. A typo would compile into a comparison
 * that never matches, so the test looks up each name among the States or Events the {@code V40.6}
 * seed declares for its Definition Family. It reads the seed as text from the classpath, so this
 * stays a plain unit test.
 *
 * <p>A holder holds constants and nothing else. What a State means is a read against the Definition
 * Version, which no constant can answer.
 */
class WellKnownNamesTest {

  private static final String SEED = "/db/migration/V40.6__seed_the_v1_lifecycle_definitions.sql";

  private static final String NEGOTIATION_FAMILY = "default-negotiation";

  private static final String RESOURCE_FAMILY = "default-resource";

  /** The first quoted word of a {@code VALUES} row, which the seed makes the row's name. */
  private static final Pattern SEED_ROW_NAME = Pattern.compile("(?:VALUES|,)\\s*\\('([A-Z_]+)'");

  private static final List<Class<?>> HOLDERS =
      List.of(
          WellKnownNegotiationStates.class,
          WellKnownResourceStates.class,
          WellKnownResourceEvents.class);

  /**
   * The five Negotiation States some behaviour depends on. There is a single Negotiation-scope
   * Definition Family, so these names do not vary between definitions.
   */
  private static final Set<String> EXPECTED_NEGOTIATION_STATES =
      new LinkedHashSet<>(
          List.of("DRAFT", "SUBMITTED", "IN_PROGRESS", "PAUSED", "DECLINED", "ABANDONED"));

  /**
   * The three Resource States Spawn writes. Unlike the Negotiation set, these assume a family's
   * vocabulary, and custom Resource-scope Definition Families may not use these names.
   */
  private static final Set<String> EXPECTED_RESOURCE_STATES =
      new LinkedHashSet<>(
          List.of("SUBMITTED", "REPRESENTATIVE_CONTACTED", "REPRESENTATIVE_UNREACHABLE"));

  /**
   * The Override Event, and only it. Every Definition Version carries it, because it is how an
   * admin's direct change of a State appears in history.
   */
  private static final Set<String> EXPECTED_RESOURCE_EVENTS =
      new LinkedHashSet<>(List.of("OVERRIDE"));

  @Test
  @DisplayName("the Negotiation holder carries exactly the five Well-known States")
  void wellKnownNegotiationStates_carriesExactlyTheFiveNames() {
    assertEquals(EXPECTED_NEGOTIATION_STATES, constantsOf(WellKnownNegotiationStates.class));
  }

  @Test
  @DisplayName("the Resource State holder carries exactly the three names Spawn writes")
  void wellKnownResourceStates_carriesExactlyTheThreeNames() {
    assertEquals(EXPECTED_RESOURCE_STATES, constantsOf(WellKnownResourceStates.class));
  }

  @Test
  @DisplayName("the Resource Event holder carries exactly the Override Event")
  void wellKnownResourceEvents_carriesExactlyTheOverrideEvent() {
    assertEquals(EXPECTED_RESOURCE_EVENTS, constantsOf(WellKnownResourceEvents.class));
  }

  @Test
  @DisplayName("every Well-known Negotiation State is a State the v1 Negotiation seed declares")
  void everyNegotiationStateName_isASeededState() {
    assertEveryNameIsSeeded(
        constantsOf(WellKnownNegotiationStates.class),
        seededNames("-- States", NEGOTIATION_FAMILY),
        "a Negotiation State");
  }

  @Test
  @DisplayName("every Well-known Resource State is a State the v1 Resource seed declares")
  void everyResourceStateName_isASeededState() {
    assertEveryNameIsSeeded(
        constantsOf(WellKnownResourceStates.class),
        seededNames("-- States", RESOURCE_FAMILY),
        "a Resource State");
  }

  @Test
  @DisplayName("the Override Event is an Event the v1 Resource seed declares")
  void everyResourceEventName_isASeededEvent() {
    assertEveryNameIsSeeded(
        constantsOf(WellKnownResourceEvents.class),
        seededNames("-- Events", RESOURCE_FAMILY),
        "a Resource Event");
  }

  @Test
  @DisplayName("no holder declares the same name twice under two field names")
  void noHolder_declaresAnAliasForAName() {
    for (Class<?> holder : HOLDERS) {
      List<String> declared = declaredNamesOf(holder);
      assertEquals(
          declared.size(),
          new LinkedHashSet<>(declared).size(),
          "%s declares two constants with the same value. A set collapses an alias, so it would slip past the exact-set assertions."
              .formatted(holder.getSimpleName()));
    }
  }

  @Test
  @DisplayName("a holder holds constants only, has no behaviour, and cannot be instantiated")
  void everyHolder_isAHolderOfConstantsOnly() {
    for (Class<?> holder : HOLDERS) {
      assertTrue(
          Modifier.isFinal(holder.getModifiers()),
          "%s must be final, because a subclass could add a tenth name out of sight."
              .formatted(holder.getSimpleName()));
      assertEquals(
          List.of(),
          authoredMethodsOf(holder),
          "%s must declare no methods. A State's label, description or Progress Order is a read against the Definition Version, not something a holder of names answers."
              .formatted(holder.getSimpleName()));

      Constructor<?>[] constructors = holder.getDeclaredConstructors();
      assertEquals(
          1,
          constructors.length,
          "%s must declare exactly one constructor, and it must be the one that refuses."
              .formatted(holder.getSimpleName()));
      assertTrue(
          Modifier.isPrivate(constructors[0].getModifiers()),
          "%s must not be instantiable.".formatted(holder.getSimpleName()));

      constructors[0].setAccessible(true);
      InvocationTargetException thrown =
          assertThrows(
              InvocationTargetException.class,
              () -> constructors[0].newInstance(),
              "%s must also refuse reflective instantiation.".formatted(holder.getSimpleName()));
      assertNotNull(thrown.getCause());
    }
  }

  /**
   * Skips synthetic methods, because JaCoCo adds a synthetic {@code $jacocoInit} to every loaded
   * class and an unfiltered count would fail under coverage.
   */
  private static List<String> authoredMethodsOf(Class<?> holder) {
    return Stream.of(holder.getDeclaredMethods())
        .filter(method -> !method.isSynthetic())
        .map(Method::getName)
        .sorted()
        .toList();
  }

  /**
   * The values of a holder's {@code public static final String} fields. It reads values rather than
   * field names, because a {@code DRAFT} field holding {@code "Draft"} would pass a field-name
   * scan.
   */
  private static Set<String> constantsOf(Class<?> holder) {
    return new LinkedHashSet<>(declaredNamesOf(holder));
  }

  private static List<String> declaredNamesOf(Class<?> holder) {
    List<String> declared = new ArrayList<>();
    for (Field field : holder.getDeclaredFields()) {
      int modifiers = field.getModifiers();
      if (field.isSynthetic()
          || !Modifier.isPublic(modifiers)
          || !Modifier.isStatic(modifiers)
          || !Modifier.isFinal(modifiers)) {
        continue;
      }
      assertEquals(
          String.class,
          field.getType(),
          "%s.%s must be a String: a State or an Event is a bare name everywhere outside the Lifecycle."
              .formatted(holder.getSimpleName(), field.getName()));
      try {
        declared.add((String) field.get(null));
      } catch (IllegalAccessException e) {
        throw new AssertionError(
            "Could not read %s.%s".formatted(holder.getSimpleName(), field.getName()), e);
      }
    }
    assertFalse(
        declared.isEmpty(),
        "%s declares no constants. Either the holder is empty or this scan found nothing, and both are failures."
            .formatted(holder.getSimpleName()));
    return declared;
  }

  /**
   * The names of the rows one section of the seed inserts for one Definition Family. A section runs
   * from its comment header to the next one, and holds one {@code INSERT} per family; the first
   * quoted word of each {@code VALUES} row is its name.
   */
  private static Set<String> seededNames(String section, String familyKey) {
    String seed = readSeed();
    int start = seed.indexOf(section);
    assertTrue(start >= 0, "The seed has no %s section.".formatted(section));
    int end = seed.indexOf("\n-- ", start + section.length());
    String body = end < 0 ? seed.substring(start) : seed.substring(start, end);

    Set<String> names = new LinkedHashSet<>();
    for (String insert : body.split("INSERT INTO")) {
      if (!insert.contains("family_key = '%s'".formatted(familyKey))) {
        continue;
      }
      Matcher row = SEED_ROW_NAME.matcher(insert);
      while (row.find()) {
        names.add(row.group(1));
      }
    }
    assertFalse(
        names.isEmpty(),
        "Read no %s rows for %s from the seed. The seed's layout changed, and this test checks nothing."
            .formatted(section, familyKey));
    return names;
  }

  private static String readSeed() {
    try (InputStream in = WellKnownNamesTest.class.getResourceAsStream(SEED)) {
      assertNotNull(in, "The v1 seed %s is not on the classpath.".formatted(SEED));
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static void assertEveryNameIsSeeded(Set<String> names, Set<String> seeded, String kind) {
    for (String name : names) {
      assertTrue(
          seeded.contains(name),
          "\"%s\" is not %s the v1 seed declares. A Well-known name no Definition Version declares is a typo, and it compiles into a comparison that never matches."
              .formatted(name, kind));
    }
  }
}
