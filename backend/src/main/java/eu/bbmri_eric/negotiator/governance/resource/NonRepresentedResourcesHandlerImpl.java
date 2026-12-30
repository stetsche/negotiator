package eu.bbmri_eric.negotiator.governance.resource;

import eu.bbmri_eric.negotiator.lifecycle.LifecycleReferences;
import eu.bbmri_eric.negotiator.lifecycle.WellKnownNegotiationStates;
import eu.bbmri_eric.negotiator.lifecycle.WellKnownResourceStates;
import eu.bbmri_eric.negotiator.negotiation.Negotiation;
import eu.bbmri_eric.negotiator.negotiation.NegotiationRepository;
import jakarta.transaction.Transactional;
import java.util.List;
import lombok.extern.apachecommons.CommonsLog;
import org.springframework.stereotype.Component;

@Component
@CommonsLog
public class NonRepresentedResourcesHandlerImpl implements NonRepresentedResourcesHandler {

  private final NegotiationRepository negotiationRepository;
  private final LifecycleReferences lifecycleReferences;

  public NonRepresentedResourcesHandlerImpl(
      NegotiationRepository negotiationRepository, LifecycleReferences lifecycleReferences) {
    this.negotiationRepository = negotiationRepository;
    this.lifecycleReferences = lifecycleReferences;
  }

  /**
   * Locks each Negotiation before reading it, one after the other in the order of their ids. The
   * States are checked again under the lock, because an Event or Override may have moved either one
   * since the ids were read.
   */
  @Override
  @Transactional
  public void updateResourceInOngoingNegotiations(Long resourceId, String sourceId) {
    List<String> negotiationIds =
        negotiationRepository.findIdsByStateAndResourceState(
            WellKnownNegotiationStates.IN_PROGRESS,
            resourceId,
            WellKnownResourceStates.REPRESENTATIVE_UNREACHABLE);
    for (String negotiationId : negotiationIds) {
      negotiationRepository
          .findAndLockById(negotiationId)
          .filter(negotiation -> isStillUnreachable(negotiation, sourceId))
          .ifPresent(negotiation -> markAsContacted(negotiation, sourceId));
    }
  }

  private static boolean isStillUnreachable(Negotiation negotiation, String sourceId) {
    return WellKnownNegotiationStates.IN_PROGRESS.equals(negotiation.getCurrentState())
        && WellKnownResourceStates.REPRESENTATIVE_UNREACHABLE.equals(
            negotiation.getCurrentStateForResource(sourceId));
  }

  private void markAsContacted(Negotiation negotiation, String sourceId) {
    negotiation.setStateForResource(
        sourceId, WellKnownResourceStates.REPRESENTATIVE_CONTACTED, lifecycleReferences);
    // TODO: add call for notifying the representative
  }
}
