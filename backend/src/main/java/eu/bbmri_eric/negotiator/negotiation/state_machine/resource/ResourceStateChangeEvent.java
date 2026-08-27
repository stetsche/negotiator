package eu.bbmri_eric.negotiator.negotiation.state_machine.resource;

import lombok.Getter;
import org.springframework.context.ApplicationEvent;

/**
 * Event depicting a change of the current state of a Resource in a Negotiation.
 *
 * <p>Carries its two States and its Event as names. {@code fromState} is {@code null} when the
 * Resource had no State before. A State an administrator sets directly carries the Override Event.
 */
@Getter
public class ResourceStateChangeEvent extends ApplicationEvent {
  private final String negotiationId;
  private final String resourceId;
  private final String fromState;
  private final String toState;
  private final String event;

  public ResourceStateChangeEvent(
      Object source,
      String negotiationId,
      String resourceId,
      String fromState,
      String toState,
      String event) {
    super(source);
    this.negotiationId = negotiationId;
    this.resourceId = resourceId;
    this.fromState = fromState;
    this.toState = toState;
    this.event = event;
  }
}
