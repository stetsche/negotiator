package eu.bbmri_eric.negotiator.negotiation.state_machine.negotiation;

import lombok.Getter;
import org.springframework.context.ApplicationEvent;
import org.springframework.lang.Nullable;

/**
 * Event depicting a change of the current state of a Negotiation.
 *
 * <p>Carries its two States and its Event as names. {@code postId} is {@code null} when the move
 * came with no Post.
 */
@Getter
public class NegotiationStateChangeEvent extends ApplicationEvent {
  private final String negotiationId;
  private final String fromState;
  private final String toState;
  private final String event;
  @Nullable private final String postId;

  public NegotiationStateChangeEvent(
      Object source,
      String negotiationId,
      String fromState,
      String toState,
      String event,
      @Nullable String postId) {
    super(source);
    this.negotiationId = negotiationId;
    this.fromState = fromState;
    this.toState = toState;
    this.event = event;
    this.postId = postId;
  }
}
