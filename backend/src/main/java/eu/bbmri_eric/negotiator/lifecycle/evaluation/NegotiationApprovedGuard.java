package eu.bbmri_eric.negotiator.lifecycle.evaluation;

import static eu.bbmri_eric.negotiator.lifecycle.RefusalReasons.DETAIL_PARENT_NEGOTIATION_STATE;
import static eu.bbmri_eric.negotiator.lifecycle.RefusalReasons.DETAIL_REQUIRED_PARENT_STATES;
import static eu.bbmri_eric.negotiator.lifecycle.RefusalReasons.PARENT_NEGOTIATION_NOT_IN_REQUIRED_STATE;

import eu.bbmri_eric.negotiator.lifecycle.graph.EvaluationContext;
import eu.bbmri_eric.negotiator.lifecycle.graph.GuardVerdict;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * The parent Negotiation must be in one of the States its params name before any of its Resource
 * Lifecycles will move.
 *
 * <p>The seeded Resource definition names {@code IN_PROGRESS} alone, which reproduces the check in
 * {@code ResourceLifecycleServiceImpl}: it offers nothing unless the parent is in progress. It does
 * not port {@code NegotiationIsApprovedGuard}, which no Transition ever used.
 *
 * <p>It reads the parent's State from the evaluation context, so it needs no port and does no I/O.
 *
 * <p>One Wiring row per Resource-scope Definition Version applies it to every Transition, so a
 * Transition added later cannot miss it. It stays a wired Guard rather than part of the evaluator
 * because a Network may want Resource work to begin before approval.
 */
@Component
class NegotiationApprovedGuard implements Guard<NegotiationApprovedGuard.Params> {

  static final String TYPE_KEY = "NEGOTIATION_APPROVED";

  /**
   * The parent Negotiation States in which Resource Events may fire.
   *
   * <p>It needs at least one State. A gate naming none would refuse every Resource Event, so
   * Definition Compilation fails it as broken configuration. Nothing checks the names against a
   * Negotiation definition, because compiling a Resource definition cannot know which Negotiation
   * definition its parents are pinned to. A name no parent can reach makes the gate refuse.
   */
  record Params(List<String> parentStates) {

    Params {
      if (parentStates == null || parentStates.isEmpty()) {
        throw new IllegalArgumentException("parentStates must name at least one Negotiation State");
      }
      if (parentStates.stream().anyMatch(state -> state == null || state.isBlank())) {
        throw new IllegalArgumentException("parentStates must not contain a blank name");
      }
      parentStates = List.copyOf(parentStates);
    }
  }

  @Override
  public String typeKey() {
    return TYPE_KEY;
  }

  @Override
  public Class<Params> paramsType() {
    return Params.class;
  }

  @Override
  public GuardVerdict check(EvaluationContext context, Params params) {
    String parentState = context.parentNegotiationState();
    if (parentState != null && params.parentStates().contains(parentState)) {
      return GuardVerdict.pass();
    }
    return GuardVerdict.fail(
        PARENT_NEGOTIATION_NOT_IN_REQUIRED_STATE,
        Map.of(
            DETAIL_PARENT_NEGOTIATION_STATE,
            parentState == null ? "none" : parentState,
            DETAIL_REQUIRED_PARENT_STATES,
            params.parentStates()));
  }
}
