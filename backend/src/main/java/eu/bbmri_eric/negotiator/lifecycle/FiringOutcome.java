package eu.bbmri_eric.negotiator.lifecycle;

import java.util.Map;
import lombok.NonNull;

/**
 * The result of an Event Firing. Either the Lifecycle moved or the Evaluation Pipeline refused the
 * move.
 *
 * <p>A refusal is data, not an exception, so each caller decides what it answers. Anything that
 * keeps the move from being judged at all throws instead, as {@link LifecycleEvents#fire} lists.
 */
public sealed interface FiringOutcome {

  /**
   * The Evaluation Pipeline permitted the move. The Lifecycle is in {@code toState}, and firing has
   * run the Transition's Actions and published the state change. The move commits with the caller's
   * transaction, if there is one.
   */
  record Moved(@NonNull String fromState, @NonNull String toState) implements FiringOutcome {}

  /**
   * The Evaluation Pipeline refused the move. Firing wrote, ran and published nothing.
   *
   * @param category which stage of the Evaluation Pipeline refused
   * @param reasonCode a stable key naming the specific refusal within that category, such as {@code
   *     REQUIRED_AUTHORITY_NOT_HELD}
   * @param details what a caller needs to explain the refusal, supplied by the refusing stage or
   *     Guard; never null, often empty
   */
  record Refused(
      @NonNull FailureCategory category, @NonNull String reasonCode, Map<String, Object> details)
      implements FiringOutcome {

    public Refused {
      details = Map.copyOf(details);
    }
  }
}
