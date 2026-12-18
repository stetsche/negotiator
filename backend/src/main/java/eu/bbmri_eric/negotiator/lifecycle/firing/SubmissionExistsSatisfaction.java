package eu.bbmri_eric.negotiator.lifecycle.firing;

import static eu.bbmri_eric.negotiator.lifecycle.RefusalReasons.DETAIL_EVENT;
import static eu.bbmri_eric.negotiator.lifecycle.RefusalReasons.DETAIL_NEGOTIATION_ID;
import static eu.bbmri_eric.negotiator.lifecycle.RefusalReasons.DETAIL_RESOURCE_ID;
import static eu.bbmri_eric.negotiator.lifecycle.RefusalReasons.INFORMATION_REQUIREMENT_NOT_SATISFIED;

import eu.bbmri_eric.negotiator.info_requirement.InformationRequirementRepository;
import eu.bbmri_eric.negotiator.info_submission.InformationSubmissionRepository;
import eu.bbmri_eric.negotiator.lifecycle.evaluation.InformationRequirementSatisfaction;
import eu.bbmri_eric.negotiator.lifecycle.graph.EvaluationContext;
import eu.bbmri_eric.negotiator.lifecycle.graph.GuardVerdict;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The Information Requirement Built-in Stage: a Requirement on the Event is satisfied once any
 * submission exists for the Resource and Negotiation.
 *
 * <p>It lives in the firing package because it reads two repositories, and {@code
 * EvaluatorPurityGuardTest} bans repositories from {@code graph} and {@code evaluation}.
 *
 * <p>If no Requirement names the Event, the Event is not gated. If one does, any submission for the
 * Resource and Negotiation pair satisfies it, whichever Requirement it was made against and whoever
 * made it.
 *
 * <p>A Negotiation-scope context always passes. A Requirement names its Event only by name, so one
 * naming a Negotiation Event must not start gating the Negotiation.
 */
@Component
@RequiredArgsConstructor
class SubmissionExistsSatisfaction implements InformationRequirementSatisfaction {

  private final InformationRequirementRepository requirements;
  private final InformationSubmissionRepository submissions;

  @Override
  public GuardVerdict check(String event, EvaluationContext context) {
    String resourceId = context.subject().resourceId();
    if (resourceId == null || !requirements.existsByForEvent(event)) {
      return GuardVerdict.pass();
    }
    if (submissions.existsByResource_SourceIdAndNegotiation_Id(
        resourceId, context.subject().negotiationId())) {
      return GuardVerdict.pass();
    }
    return GuardVerdict.fail(
        INFORMATION_REQUIREMENT_NOT_SATISFIED,
        Map.of(
            DETAIL_EVENT, event,
            DETAIL_NEGOTIATION_ID, context.subject().negotiationId(),
            DETAIL_RESOURCE_ID, resourceId));
  }
}
