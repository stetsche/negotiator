package eu.bbmri_eric.negotiator.lifecycle.graph;

/**
 * Turns a Guard Wiring row's type key and jsonb params into a callable {@link GuardStep}.
 *
 * <p>Guard logic stays in Java and only the Wiring is data. This interface keeps the definition
 * package, which knows rows, apart from the evaluation package, which knows Guard beans and
 * Jackson. A bad type key or params fail when the graph is compiled, before any Guard runs.
 */
public interface GuardCatalogue {

  /**
   * Binds one Guard Wiring row to its Guard.
   *
   * @param typeKey the row's {@code type_key}
   * @param paramsJson the row's {@code params}, or null for a Guard that takes none
   * @throws InvalidGraphException if no Guard declares that key, or if the params do not read into
   *     the Guard's declared type
   */
  GuardStep bind(String typeKey, String paramsJson);
}
