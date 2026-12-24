package eu.bbmri_eric.negotiator.lifecycle;

/**
 * The Resource Event names that behaviour outside the Lifecycle depends on <em>existing</em>. There
 * is one. It is a constant rather than a literal so that every name behaviour depends on lives in a
 * holder.
 *
 * <p>{@code OVERRIDE} is not a Well-known State. It is the Event name an admin's direct change of a
 * Resource's State is published under.
 */
public final class WellKnownResourceEvents {

  /**
   * The Override Event: an admin sets a Resource's State directly and skips the Transitions and
   * their Guards. The published state change carries this name.
   */
  public static final String OVERRIDE = "OVERRIDE";

  private WellKnownResourceEvents() {
    throw new AssertionError("WellKnownResourceEvents holds constants and is not instantiable.");
  }
}
