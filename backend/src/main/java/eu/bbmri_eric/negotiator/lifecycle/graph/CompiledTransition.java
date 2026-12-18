package eu.bbmri_eric.negotiator.lifecycle.graph;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * One Transition of a Compiled Graph. Firing {@code event} in {@code fromState} moves to {@code
 * toState} if the caller holds any one of {@code requiredAuthority} and the Guard chain permits it.
 *
 * <p>States and Events are identified by name, because callers hold names from a {@code
 * current_state} column or a REST path. Row ids stay in the definition package.
 *
 * @param requiredAuthority who may fire the Event. Holding any one value is enough, and an empty
 *     set admits any person. A set holding {@code SYSTEM} holds nothing else, because beside a
 *     person value it would make a System Event appear in Possible Events. The constructor checks
 *     this because the compiler receives rows, not the table's CHECK.
 * @param guards the effective Guard chain in run order, with definition-level Wiring ahead of this
 *     Transition's own, each group in {@code sort_order}. The Transition Evaluator runs one loop
 *     and never sees the two Guard scopes.
 */
public record CompiledTransition(
    String fromState,
    String event,
    String toState,
    Set<RequiredAuthority> requiredAuthority,
    List<GuardStep> guards) {

  public CompiledTransition {
    Objects.requireNonNull(fromState, "fromState");
    Objects.requireNonNull(event, "event");
    Objects.requireNonNull(toState, "toState");
    Objects.requireNonNull(requiredAuthority, "requiredAuthority");
    requiredAuthority = Set.copyOf(requiredAuthority);
    requireWellFormed(fromState, event, toState, requiredAuthority);
    guards = List.copyOf(guards);
  }

  private static void requireWellFormed(
      String fromState, String event, String toState, Set<RequiredAuthority> required) {
    if (required.size() > 1 && required.contains(RequiredAuthority.SYSTEM)) {
      throw new IllegalStateException(
          "Transition %s --%s--> %s requires %s. SYSTEM must stand alone."
              .formatted(fromState, event, toState, required.stream().sorted().toList()));
    }
  }

  /** A Transition with no Guards and no Actions. */
  public CompiledTransition(
      String fromState, String event, String toState, Set<RequiredAuthority> requiredAuthority) {
    this(fromState, event, toState, requiredAuthority, List.of());
  }
}
