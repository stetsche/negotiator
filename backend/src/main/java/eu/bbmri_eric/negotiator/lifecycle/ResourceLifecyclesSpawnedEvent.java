package eu.bbmri_eric.negotiator.lifecycle;

import java.util.Set;
import lombok.Getter;
import org.springframework.context.ApplicationEvent;

/**
 * Spawn started Resource Lifecycles of a Negotiation.
 *
 * <p>{@code SpawnResourceLifecyclesAction} publishes it once per run that started a Resource, never
 * once per Resource. Starting a Lifecycle is not a move between States, so it publishes no {@code
 * ResourceStateChangeEvent}, which would add one notification and one webhook delivery per
 * Resource.
 */
@Getter
public class ResourceLifecyclesSpawnedEvent extends ApplicationEvent {

  private final String negotiationId;

  /** The person ids of the representatives of the Resources this run started. */
  private final Set<Long> contactedRepresentatives;

  public ResourceLifecyclesSpawnedEvent(
      Object source, String negotiationId, Set<Long> contactedRepresentatives) {
    super(source);
    this.negotiationId = negotiationId;
    this.contactedRepresentatives = Set.copyOf(contactedRepresentatives);
  }
}
