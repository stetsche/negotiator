package eu.bbmri_eric.negotiator.lifecycle.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jdk8.Jdk8Module;
import eu.bbmri_eric.negotiator.lifecycle.graph.ActionContext;
import eu.bbmri_eric.negotiator.lifecycle.graph.ActionStep;
import eu.bbmri_eric.negotiator.lifecycle.graph.CompiledTransition;
import eu.bbmri_eric.negotiator.lifecycle.graph.EvaluationContext;
import eu.bbmri_eric.negotiator.lifecycle.graph.EvaluationContext.Caller;
import eu.bbmri_eric.negotiator.lifecycle.graph.EvaluationContext.Subject;
import eu.bbmri_eric.negotiator.lifecycle.graph.GuardStep;
import eu.bbmri_eric.negotiator.lifecycle.graph.GuardVerdict;
import eu.bbmri_eric.negotiator.lifecycle.graph.InvalidGraphException;
import eu.bbmri_eric.negotiator.lifecycle.graph.RequiredAuthority;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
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

  /** Well-formed configuration that no strategy taking none would read. */
  private static final String TERMINAL_STATES_OVERRIDE =
      "{\"terminalStates\":[\"RESOURCE_MADE_AVAILABLE\"]}";

  /** The parent States the seeded Resource definition gates on. */
  private static final String IN_PROGRESS_ONLY = "{\"parentStates\":[\"IN_PROGRESS\"]}";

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
   * A lenient mapper silently ignores a field it does not know, so the reader must refuse the field
   * itself. The row is complete apart from that field.
   */
  @Test
  @DisplayName(
      "a field matching no property of the declared type is refused under a lenient mapper")
  void bind_whenAFieldMatchesNoPropertyOfTheDeclaredType_isRefusedUnderALenientMapper() {
    ActionRegistry registry =
        actionsUnderALenientMapper(new SetPostVisibilityAction(new RecordingPostVisibility()));

    assertThatThrownBy(
            () ->
                registry.bind(
                    SetPostVisibilityAction.TYPE_KEY,
                    "{\"scope\":\"BOTH\",\"enabled\":false,\"enabeld\":false}"))
        .isInstanceOf(InvalidGraphException.class)
        .hasMessageContaining(SetPostVisibilityAction.TYPE_KEY)
        .hasMessageContaining("enabeld");
  }

  /**
   * Ignoring the configuration would let an administrator believe a Guard uses it, so the refusal
   * names both the type key and the configuration.
   */
  @Test
  @DisplayName("configuration handed to a Guard that takes none is refused, naming key and blob")
  void bind_whenAGuardThatTakesNoParamsIsHandedConfiguration_isRefusedNamingKeyAndBlob() {
    GuardRegistry registry = guardsUnderALenientMapper(new TerminalAggregationGuard());

    assertThatThrownBy(
            () -> registry.bind(TerminalAggregationGuard.TYPE_KEY, TERMINAL_STATES_OVERRIDE))
        .isInstanceOf(InvalidGraphException.class)
        .hasMessageContaining(TerminalAggregationGuard.TYPE_KEY)
        .hasMessageContaining(TERMINAL_STATES_OVERRIDE);
  }

  /**
   * Guards and Actions share one reader, so this also checks that the refusal names an Action. A
   * refusal naming the wrong kind would send an administrator to the wrong Wiring rows.
   */
  @Test
  @DisplayName("configuration handed to an Action that takes none is refused, naming its own kind")
  void bind_whenAnActionThatTakesNoParamsIsHandedConfiguration_isRefusedNamingItsOwnKind() {
    ActionRegistry registry = actionsUnderALenientMapper(new ParameterlessAction());

    assertThatThrownBy(() -> registry.bind("PARAMETERLESS", TERMINAL_STATES_OVERRIDE))
        .isInstanceOf(InvalidGraphException.class)
        .hasMessageContaining("Action")
        .hasMessageContaining("PARAMETERLESS")
        .hasMessageContaining(TERMINAL_STATES_OVERRIDE);
  }

  /**
   * None of the four forms of empty configuration may be an error. The empty object matters most,
   * because a {@code JSONB} column holds it when someone writes one.
   */
  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "null", "{}"})
  @DisplayName("a strategy that takes no params accepts every spelling of no configuration")
  void bind_whenAStrategyTakesNoParams_acceptsEverySpellingOfNoConfiguration(String paramsJson) {
    GuardStep step =
        guardsUnderALenientMapper(new TerminalAggregationGuard())
            .bind(TerminalAggregationGuard.TYPE_KEY, paramsJson);

    assertThat(step.typeKey()).isEqualTo(TerminalAggregationGuard.TYPE_KEY);
  }

  /** The parent States a row names are the ones the bound Guard lets through. */
  @Test
  @DisplayName("parent-approval binds the parent States its Wiring row names")
  void bind_whenParentApprovalNamesItsParentStates_gatesOnThem() {
    GuardStep step =
        guardsUnderALenientMapper(new NegotiationApprovedGuard())
            .bind(NegotiationApprovedGuard.TYPE_KEY, IN_PROGRESS_ONLY);

    assertThat(step.check(resourceUnder("IN_PROGRESS")).passed()).isTrue();
    assertThat(step.check(resourceUnder("PAUSED")).passed()).isFalse();
  }

  /**
   * Parent-approval without parent States would refuse every Resource Event, so each form of "none"
   * fails the compile rather than every firing.
   */
  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"{}", "{\"parentStates\":[]}", "{\"parentStates\":[\"\"]}"})
  @DisplayName("parent-approval naming no parent State is refused")
  void bind_whenParentApprovalNamesNoParentState_isRefused(String paramsJson) {
    GuardRegistry registry = guardsUnderALenientMapper(new NegotiationApprovedGuard());

    assertThatThrownBy(() -> registry.bind(NegotiationApprovedGuard.TYPE_KEY, paramsJson))
        .isInstanceOf(InvalidGraphException.class)
        .hasMessageContaining(NegotiationApprovedGuard.TYPE_KEY);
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

  /**
   * Covers all three scope values, because an enum property is the kind a strict reader is most
   * likely to break.
   */
  @ParameterizedTest
  @CsvSource({
    "PUBLIC,true,'public=true'",
    "PRIVATE,true,'private=true'",
    "BOTH,false,'public=false,private=false'"
  })
  @DisplayName("well-formed configuration still binds, over all three values of the scope")
  void bind_whenTheConfigurationIsWellFormed_stillBindsOverAllThreeValuesOfTheScope(
      String scope, boolean enabled, String expected) {
    RecordingPostVisibility posts = new RecordingPostVisibility();
    ActionStep step =
        actionsUnderALenientMapper(new SetPostVisibilityAction(posts))
            .bind(
                SetPostVisibilityAction.TYPE_KEY,
                "{\"scope\":\"%s\",\"enabled\":%s}".formatted(scope, enabled));

    step.run(committingAbandon());

    assertThat(String.join(",", posts.calls)).isEqualTo(expected);
  }

  private static EvaluationContext resourceUnder(String parentState) {
    return EvaluationContext.forResource(
        Caller.person(101L, Set.of()),
        Subject.resource("negotiation-1", "biobank:1:collection:1", "SUBMITTED", 101L, Set.of()),
        parentState);
  }

  private static ActionContext committingAbandon() {
    return new ActionContext(
        EvaluationContext.forNegotiation(
            Caller.system(), Subject.negotiation("negotiation-1", "IN_PROGRESS", 101L), List.of()),
        new CompiledTransition(
            "IN_PROGRESS",
            "ABANDON",
            "ABANDONED",
            Set.of(RequiredAuthority.IS_ADMIN),
            List.of(),
            List.of()));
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

  /** An Action that takes no params. No test here runs it. */
  private static final class ParameterlessAction implements Action<NoParams> {

    @Override
    public String typeKey() {
      return "PARAMETERLESS";
    }

    @Override
    public Class<NoParams> paramsType() {
      return NoParams.class;
    }

    @Override
    public void run(ActionContext context, NoParams params) {}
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
