package eu.bbmri_eric.negotiator.lifecycle.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jdk8.Jdk8Module;
import eu.bbmri_eric.negotiator.lifecycle.graph.EvaluationContext;
import eu.bbmri_eric.negotiator.lifecycle.graph.GuardStep;
import eu.bbmri_eric.negotiator.lifecycle.graph.GuardVerdict;
import eu.bbmri_eric.negotiator.lifecycle.graph.InvalidGraphException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The rules for reading a Wiring row's configuration, tested against a lenient {@link
 * ObjectMapper}.
 *
 * <p>Spring Boot's auto-configured mapper, which production injects, disables {@code
 * FAIL_ON_UNKNOWN_PROPERTIES}. A bare {@code new ObjectMapper()} enables it by default, so a test
 * using one would pass whether or not the production reader sets the feature itself. The
 * unknown-field tests here fail as soon as the reader stops setting it.
 */
class StrictWiringConfigurationTest {

  /** Matches Spring Boot's mapper, not Jackson's default. */
  private static ObjectMapper lenientMapper() {
    return new ObjectMapper().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
  }

  private static ActionRegistry actionsUnderALenientMapper(Action<?>... actions) {
    return new ActionRegistry(lenientMapper(), List.of(actions));
  }

  private static GuardRegistry guardsUnderALenientMapper(Guard<?>... guards) {
    return new GuardRegistry(lenientMapper(), List.of(guards));
  }

  private static GuardRegistry guardsReadingOptionals(Guard<?>... guards) {
    return new GuardRegistry(lenientMapper().registerModule(new Jdk8Module()), List.of(guards));
  }

  /**
   * The row is complete apart from the unknown field. A misspelled field alone would be refused for
   * the param it leaves out, whether or not the reader refuses unknown fields.
   */
  @Test
  @DisplayName("an unknown field in a Guard's configuration is refused under a lenient mapper")
  void bind_whenAFieldMatchesNoPropertyOfAGuardsDeclaredType_isRefusedUnderALenientMapper() {
    GuardRegistry registry = guardsUnderALenientMapper(new ThresholdGuard());

    assertThatThrownBy(() -> registry.bind("THRESHOLD", "{\"minimum\":3,\"minimun\":3}"))
        .isInstanceOf(InvalidGraphException.class)
        .hasMessageContaining("THRESHOLD")
        .hasMessageContaining("minimun");
  }

  /**
   * Read as a value, a JSON {@code null} binds Java {@code null}, and the strategy would throw a
   * {@code NullPointerException} at fire time. The reader treats it like an absent column instead.
   */
  @Test
  @DisplayName("a strategy that needs params refuses a JSON null the way it refuses an absent one")
  void bind_whenAStrategyNeedsParamsAndTheRowSpellsNothingAsJsonNull_refusesIt() {
    GuardRegistry registry = guardsUnderALenientMapper(new ThresholdGuard());

    assertThatThrownBy(() -> registry.bind("THRESHOLD", "null"))
        .isInstanceOf(InvalidGraphException.class)
        .hasMessageContaining("THRESHOLD")
        .hasMessageContaining("carries none");
  }

  /**
   * Read as Jackson does by default, a missing scope would make every firing of the Event throw,
   * and a missing enabled would read as {@code false} and turn posting off.
   */
  @ParameterizedTest
  @ValueSource(
      strings = {
        "{}",
        "{\"enabled\":true}",
        "{\"scope\":\"BOTH\"}",
        "{\"scope\":null,\"enabled\":true}",
        "{\"scope\":\"BOTH\",\"enabled\":null}",
        "{\"scope\":\"BOTH\",\"enabled\":\"\"}"
      })
  @DisplayName("post-visibility with a param left out, null or empty is refused, naming its key")
  void bind_whenPostVisibilityDoesNotNameEveryParam_isRefusedNamingItsKey(String paramsJson) {
    ActionRegistry registry =
        actionsUnderALenientMapper(new SetPostVisibilityAction(new RecordingPostVisibility()));

    assertThatThrownBy(() -> registry.bind(SetPostVisibilityAction.TYPE_KEY, paramsJson))
        .isInstanceOf(InvalidGraphException.class)
        .hasMessageContaining(SetPostVisibilityAction.TYPE_KEY);
  }

  /** The mapper needs {@code Jdk8Module} to read an {@code Optional}, and Spring Boot's has it. */
  @Test
  @DisplayName("an optional param written as null binds as empty")
  void bind_whenAnOptionalParamIsNull_bindsItAsEmpty() {
    AtomicReference<OptionalNoteGuard.Params> bound = new AtomicReference<>();
    GuardStep step =
        guardsReadingOptionals(new OptionalNoteGuard(bound))
            .bind("OPTIONAL_NOTE", "{\"note\":null}");

    step.check(null);

    assertThat(bound.get()).isEqualTo(new OptionalNoteGuard.Params(Optional.empty()));
  }

  @Test
  @DisplayName("an optional param left out of the row is refused")
  void bind_whenAnOptionalParamIsLeftOut_isRefused() {
    GuardRegistry registry = guardsReadingOptionals(new OptionalNoteGuard(new AtomicReference<>()));

    assertThatThrownBy(() -> registry.bind("OPTIONAL_NOTE", "{}"))
        .isInstanceOf(InvalidGraphException.class)
        .hasMessageContaining("OPTIONAL_NOTE");
  }

  /** Fails always, and echoes its params into the details so binding is observable. */
  private static final class ThresholdGuard implements Guard<ThresholdGuard.Threshold> {

    record Threshold(int minimum) {}

    @Override
    public String typeKey() {
      return "THRESHOLD";
    }

    @Override
    public Class<Threshold> paramsType() {
      return Threshold.class;
    }

    @Override
    public GuardVerdict check(EvaluationContext context, Threshold params) {
      return GuardVerdict.fail("BELOW_THRESHOLD", Map.of("minimum", params.minimum()));
    }
  }

  /** A Guard with an optional param. It passes always and keeps the params it was bound with. */
  private record OptionalNoteGuard(AtomicReference<Params> bound)
      implements Guard<OptionalNoteGuard.Params> {

    record Params(Optional<String> note) {}

    @Override
    public String typeKey() {
      return "OPTIONAL_NOTE";
    }

    @Override
    public Class<Params> paramsType() {
      return Params.class;
    }

    @Override
    public GuardVerdict check(EvaluationContext context, Params params) {
      bound.set(params);
      return GuardVerdict.pass();
    }
  }

  private static final class RecordingPostVisibility implements PostVisibility {

    private final List<String> calls = new ArrayList<>();

    @Override
    public void setPublicPostsEnabled(String negotiationId, boolean enabled) {
      calls.add("public=" + enabled);
    }

    @Override
    public void setPrivatePostsEnabled(String negotiationId, boolean enabled) {
      calls.add("private=" + enabled);
    }
  }
}
