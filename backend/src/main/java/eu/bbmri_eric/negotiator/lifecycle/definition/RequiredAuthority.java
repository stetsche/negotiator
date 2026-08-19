package eu.bbmri_eric.negotiator.lifecycle.definition;

/**
 * Who may fire a Transition. Deliberately a field of the Transition rather than a Guard: asking
 * <em>who is firing</em> and asking <em>whether the move is currently legal</em> fail differently,
 * so they must not be expressible as the same kind of row.
 *
 * <p>A Transition carries a set of these, and a caller holding any one value may fire it. An empty
 * set admits any person. A set holding {@code SYSTEM} holds nothing else, so a System Event is one
 * whose set is {@code {SYSTEM}}.
 */
enum RequiredAuthority {

  /** The caller holds the admin authority. */
  IS_ADMIN,

  IS_CREATOR,

  IS_REPRESENTATIVE,

  /** The Orchestration Trigger's authority. No person holds it. */
  SYSTEM
}
