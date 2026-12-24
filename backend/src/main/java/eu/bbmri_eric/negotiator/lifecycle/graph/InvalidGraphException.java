package eu.bbmri_eric.negotiator.lifecycle.graph;

/**
 * A Definition Version is broken, or a Lifecycle does not fit the one it is pinned to: two initial
 * States, a Transition from an undeclared State, two Transitions for one {@code (State, Event)}
 * pair, rows from two versions in one compile, an unknown Wiring type key, params that do not read
 * into the declared type, or a Lifecycle in a State its version does not declare. The catalogues
 * also throw it when two Guards or two Actions claim one type key.
 *
 * <p>One type lets a caller catch graph corruption and nothing else, and lets a test assert a class
 * instead of a message. It extends {@link IllegalStateException} because the data was already
 * broken when it was seeded or published.
 *
 * <p>A refused move is not this exception. The Transition Evaluator reports refusals as outcomes.
 */
public class InvalidGraphException extends IllegalStateException {

  public InvalidGraphException(String message) {
    super(message);
  }

  public InvalidGraphException(String message, Throwable cause) {
    super(message, cause);
  }
}
