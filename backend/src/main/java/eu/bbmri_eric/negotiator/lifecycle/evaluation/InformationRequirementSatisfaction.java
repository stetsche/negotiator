package eu.bbmri_eric.negotiator.lifecycle.evaluation;

import eu.bbmri_eric.negotiator.lifecycle.graph.EvaluationContext;
import eu.bbmri_eric.negotiator.lifecycle.graph.GuardVerdict;

/**
 * Whether the Information Requirements attached to an Event are satisfied. The evaluation context
 * cannot answer this because it depends on submissions.
 *
 * <p>This is the evaluator's only port. It reads data, so it is injected, and the evaluator still
 * names no repository and runs in tests without a database.
 *
 * <p>It answers with a {@link GuardVerdict}, as a Guard does, but it is not one. No Wiring row
 * names it, so no admin can omit it and no new Transition can miss it.
 *
 * <p>What counts as satisfied is the implementation's rule.
 */
public interface InformationRequirementSatisfaction {

  /**
   * @param event the name of the Event being fired. Requirements attach to the Event, so they apply
   *     from every State it fires from
   * @param context which Lifecycle is moving and who is firing
   * @return a passing verdict when nothing is outstanding; otherwise a failing verdict with a
   *     reason code and details
   */
  GuardVerdict check(String event, EvaluationContext context);
}
