package eu.bbmri_eric.negotiator.characterization.adapter;

import eu.bbmri_eric.negotiator.common.exceptions.EntityNotFoundException;
import eu.bbmri_eric.negotiator.governance.resource.ResourceService;
import eu.bbmri_eric.negotiator.governance.resource.dto.ResourceWithStatusDTO;
import eu.bbmri_eric.negotiator.negotiation.Negotiation;
import eu.bbmri_eric.negotiator.negotiation.NegotiationRepository;
import eu.bbmri_eric.negotiator.negotiation.dto.UpdateResourcesDTO;
import eu.bbmri_eric.negotiator.negotiation.state_machine.negotiation.NegotiationLifecycleService;
import eu.bbmri_eric.negotiator.negotiation.state_machine.resource.ResourceLifecycleService;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Passes State and Event names straight through to the Lifecycle services, which take names. A name
 * no Definition Version declares is refused by the service, as it would be for any caller.
 */
final class NameBasedLifecycleTestAdapter implements LifecycleTestAdapter {

  private final NegotiationLifecycleService negotiationLifecycleService;
  private final ResourceLifecycleService resourceLifecycleService;
  private final NegotiationRepository negotiationRepository;
  private final ResourceService resourceService;
  private final JdbcTemplate jdbcTemplate;

  NameBasedLifecycleTestAdapter(
      NegotiationLifecycleService negotiationLifecycleService,
      ResourceLifecycleService resourceLifecycleService,
      NegotiationRepository negotiationRepository,
      ResourceService resourceService,
      JdbcTemplate jdbcTemplate) {
    this.negotiationLifecycleService = negotiationLifecycleService;
    this.resourceLifecycleService = resourceLifecycleService;
    this.negotiationRepository = negotiationRepository;
    this.resourceService = resourceService;
    this.jdbcTemplate = jdbcTemplate;
  }

  @Override
  public Set<String> possibleNegotiationEvents(String negotiationId) {
    return Set.copyOf(negotiationLifecycleService.getPossibleEvents(negotiationId));
  }

  @Override
  public String sendNegotiationEvent(String negotiationId, String event) {
    return negotiationLifecycleService.sendEvent(negotiationId, event);
  }

  @Override
  public String sendNegotiationEvent(String negotiationId, String event, String message) {
    return negotiationLifecycleService.sendEvent(negotiationId, event, message);
  }

  @Override
  public String currentNegotiationState(String negotiationId) {
    return negotiationRepository
        .findById(negotiationId)
        .map(Negotiation::getCurrentState)
        .orElseThrow(() -> new EntityNotFoundException(negotiationId));
  }

  @Override
  public Set<String> possibleResourceEvents(String negotiationId, String resourceId) {
    return Set.copyOf(resourceLifecycleService.getPossibleEvents(negotiationId, resourceId));
  }

  @Override
  public String sendResourceEvent(String negotiationId, String resourceId, String event) {
    return resourceLifecycleService.sendEvent(negotiationId, resourceId, event);
  }

  @Override
  public String currentResourceState(String negotiationId, String resourceId) {
    List<String> states =
        jdbcTemplate.queryForList(
            "SELECT l.current_state FROM negotiation_resource_link l"
                + " JOIN resource r ON r.id = l.resource_id"
                + " WHERE l.negotiation_id = ? AND r.source_id = ?",
            String.class,
            negotiationId,
            resourceId);
    return states.isEmpty() ? null : states.get(0);
  }

  @Override
  public Map<String, String> overrideResourceStates(
      String negotiationId, List<Long> resourceRowIds, String state) {
    List<ResourceWithStatusDTO> resources =
        resourceService.updateResourcesInANegotiation(
            negotiationId, new UpdateResourcesDTO(resourceRowIds, state));
    Map<String, String> statesBySourceId = new HashMap<>();
    for (ResourceWithStatusDTO resource : resources) {
      statesBySourceId.put(resource.getSourceId(), resource.getCurrentState());
    }
    return statesBySourceId;
  }

  @Override
  public Map<String, Object> resourceLifecycleDiagram() {
    return resourceLifecycleService.getStateMachineDiagram();
  }
}
