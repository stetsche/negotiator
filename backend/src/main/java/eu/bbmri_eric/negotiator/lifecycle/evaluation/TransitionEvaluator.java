package eu.bbmri_eric.negotiator.lifecycle.evaluation;

import eu.bbmri_eric.negotiator.lifecycle.graph.CompiledGraph;
import eu.bbmri_eric.negotiator.lifecycle.graph.CompiledTransition;
import eu.bbmri_eric.negotiator.lifecycle.graph.EvaluationContext;
import eu.bbmri_eric.negotiator.lifecycle.graph.FailureCategory;
import eu.bbmri_eric.negotiator.lifecycle.graph.GuardStep;
import eu.bbmri_eric.negotiator.lifecycle.graph.GuardVerdict;
import eu.bbmri_eric.negotiator.lifecycle.graph.RequiredAuthority;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Answers what a Definition Version permits from a given State. It takes a Compiled Graph and the
 * runtime facts, holds no state, reads no data of its own and changes nothing.
 *
 * <p><b>Look at the constructor.</b> There is no repository on it, no {@code EntityManager} and no
 * Spring Data type, and that is the design rather than an accident of the current feature set. ADR
 * 0001 calls it "a deliberate constraint rather than a performance claim: an evaluator that
 * structurally cannot query the database makes loading the definition graph an explicit, testable
 * step". An evaluator that owned its persistence would invite an N+1 across a negotiation's
 * resources, discovered only under load.
 *
 * <p>The one thing on the constructor is {@link InformationRequirementSatisfaction}, and it is an
 * interface for exactly that reason: whether a form has been submitted is the single question about
 * a move that cannot be handed in on the context, so it goes behind a port instead of behind a
 * query.
 *
 * <p><b>{@link #evaluate} and {@link #possibleEvents} are one path, not two.</b> The listing is a
 * dry run of the same function over the Events reachable from the current State, with blocked ones
 * omitted. ADR 0005's central point is that the two can therefore never disagree — which is why
 * today's dead-click bug, where an Event is offered and then refused on submit, cannot be written
 * here even by mistake.
 */
@Component
public final class TransitionEvaluator {

  private final InformationRequirementSatisfaction requirements;

  public TransitionEvaluator(InformationRequirementSatisfaction requirements) {
    this.requirements = requirements;
  }

  /**
   * Whether {@code event} may fire against a Lifecycle in {@code context}'s current State, and
   * where it would go.
   */
  public EvaluationOutcome evaluate(CompiledGraph graph, String event, EvaluationContext context) {
    String fromState = context.subject().currentState();
    if (!graph.declaresEvent(event)) {
      return new EvaluationOutcome.Refused(
          FailureCategory.NO_TRANSITION,
          "UNKNOWN_EVENT",
          Map.of("event", event, "definitionVersionId", graph.definitionVersionId()));
    }
    Optional<CompiledTransition> edge = graph.transition(fromState, event);
    if (edge.isEmpty()) {
      return new EvaluationOutcome.Refused(
          FailureCategory.NO_TRANSITION,
          "NO_TRANSITION_FOR_EVENT",
          Map.of("event", event, "fromState", fromState));
    }
    return gate(edge.get(), context);
  }

  /**
   * The Events a caller could fire right now. Anything blocked is left out rather than listed as
   * unavailable, so the set is exactly what a caller may act on.
   */
  public Set<String> possibleEvents(CompiledGraph graph, EvaluationContext context) {
    Set<String> permitted = new LinkedHashSet<>();
    for (CompiledTransition candidate : graph.transitionsFrom(context.subject().currentState())) {
      if (gate(candidate, context).permitted()) {
        permitted.add(candidate.event());
      }
    }
    return Set.copyOf(permitted);
  }

  /**
   * The Evaluation Pipeline, in fixed order: Required Authority, then Information Requirements,
   * then Guards. It stops at the first failure, so the caller sees the earliest category that
   * failed.
   */
  private EvaluationOutcome gate(CompiledTransition transition, EvaluationContext context) {
    if (!holdsRequiredAuthority(transition.requiredAuthority(), context)) {
      return new EvaluationOutcome.Refused(
          FailureCategory.AUTHORIZATION,
          "REQUIRED_AUTHORITY_NOT_HELD",
          Map.of("requiredAuthority", namesOf(transition.requiredAuthority())));
    }
    GuardVerdict requirement = requirements.check(transition.event(), context);
    if (!requirement.passed()) {
      return new EvaluationOutcome.Refused(
          FailureCategory.UNMET_REQUIREMENT, requirement.reasonCode(), requirement.details());
    }
    for (GuardStep guard : transition.guards()) {
      GuardVerdict verdict = guard.check(context);
      if (!verdict.passed()) {
        return refusedByGuard(guard, verdict);
      }
    }
    return new EvaluationOutcome.Permitted(transition);
  }

  /**
   * A Guard's refusal is always a domain-state conflict. The Guard supplies the reason code and
   * details, and the pipeline assigns the category, so no Guard can report a different one.
   */
  private static EvaluationOutcome refusedByGuard(GuardStep guard, GuardVerdict verdict) {
    Map<String, Object> details = new LinkedHashMap<>(verdict.details());
    details.put("guard", guard.typeKey());
    return new EvaluationOutcome.Refused(
        FailureCategory.DOMAIN_STATE_CONFLICT, verdict.reasonCode(), details);
  }

  /**
   * Asks who is firing, not whether the domain permits the move. Holding any one value of the set
   * is enough, so {@code {IS_ADMIN, IS_CREATOR}} means "admin or creator". An empty set admits any
   * person.
   *
   * <p>The system and people never share a Transition. A person never holds {@code SYSTEM}, so a
   * System Event never appears in Possible Events or fires over REST. The Orchestration Trigger
   * holds only {@code SYSTEM}, so an empty set does not admit it. Otherwise it could fire every
   * Transition that requires no authority.
   */
  private static boolean holdsRequiredAuthority(
      Set<RequiredAuthority> required, EvaluationContext context) {
    return switch (context.caller()) {
      case EvaluationContext.Caller.TheSystem ignored ->
          required.contains(RequiredAuthority.SYSTEM);
      case EvaluationContext.Caller.Person person ->
          required.isEmpty()
              || required.stream().anyMatch(authority -> personHolds(authority, person, context));
    };
  }

  private static boolean personHolds(
      RequiredAuthority authority,
      EvaluationContext.Caller.Person person,
      EvaluationContext context) {
    return switch (authority) {
      case IS_ADMIN -> person.authorities().contains(ROLE_ADMIN);
      case IS_CREATOR ->
          Long.valueOf(person.personId()).equals(context.subject().negotiationCreatorId());
      case IS_REPRESENTATIVE -> context.subject().representativeIds().contains(person.personId());
      case SYSTEM -> false;
    };
  }

  /** In declaration order, so the same set is always reported the same way. */
  private static List<String> namesOf(Set<RequiredAuthority> authorities) {
    return authorities.stream().sorted().map(RequiredAuthority::name).toList();
  }

  /**
   * The granted authority on the token, as {@code isAdmin} checks it. The {@code admin} column of
   * the Person row does not grant admin Events.
   */
  private static final String ROLE_ADMIN = "ROLE_ADMIN";
}
