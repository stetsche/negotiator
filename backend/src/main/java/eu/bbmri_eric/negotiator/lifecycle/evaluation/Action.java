package eu.bbmri_eric.negotiator.lifecycle.evaluation;

import eu.bbmri_eric.negotiator.lifecycle.graph.ActionContext;

/**
 * An Action, with the catalogue key and params type it declares. {@link ActionRegistry} collects
 * every one at startup.
 *
 * <p>The interface is generic so that one Action can cover several Wirings through params. For
 * example, one post-visibility Action takes a scope and a flag instead of being three classes.
 *
 * @param <P> this Action's params type. Use {@link NoParams} for an Action that takes none.
 */
public interface Action<P> {

  /** The catalogue key Wiring rows name this Action by. Unique across every Action bean. */
  String typeKey();

  /** The type this Action's {@code params} jsonb is read into at compile time. */
  Class<P> paramsType();

  /**
   * Runs inside the move's transaction, after the new State is written. If it throws, the move is
   * rolled back.
   */
  void run(ActionContext context, P params);
}
