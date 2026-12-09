package eu.bbmri_eric.negotiator.lifecycle;

/**
 * The reason codes and detail keys of a {@link FiringOutcome.Refused}, shared by the stages and
 * Guards that refuse a move and the callers that explain the refusal.
 *
 * <p>A reason code names the specific refusal within its {@link FailureCategory}. A detail key
 * names one entry of the refusal's details, which carry what a caller needs to explain it. Each
 * reason code below lists the detail keys its refusal carries.
 *
 * <p>Both are a contract between the side that refuses and the side that explains. A caller that
 * matches a code or reads a key the refusal does not carry falls back to a generic answer, so both
 * sides name them through these constants.
 */
public final class RefusalReasons {

  /**
   * The Definition Version does not declare the fired Event. Details: {@link #DETAIL_EVENT}, {@link
   * #DETAIL_DEFINITION_VERSION_ID}.
   */
  public static final String UNKNOWN_EVENT = "UNKNOWN_EVENT";

  /**
   * No Transition leaves the current State on the fired Event. Details: {@link #DETAIL_EVENT},
   * {@link #DETAIL_FROM_STATE}.
   */
  public static final String NO_TRANSITION_FOR_EVENT = "NO_TRANSITION_FOR_EVENT";

  /**
   * The caller holds none of the Transition's Required Authority. Details: {@link
   * #DETAIL_REQUIRED_AUTHORITY}.
   */
  public static final String REQUIRED_AUTHORITY_NOT_HELD = "REQUIRED_AUTHORITY_NOT_HELD";

  /**
   * The Resource has an Information Requirement on the fired Event and no submission. Details:
   * {@link #DETAIL_EVENT}, {@link #DETAIL_NEGOTIATION_ID}, {@link #DETAIL_RESOURCE_ID}.
   */
  public static final String INFORMATION_REQUIREMENT_NOT_SATISFIED =
      "INFORMATION_REQUIREMENT_NOT_SATISFIED";

  /**
   * The parent Negotiation is not in a State the {@code NEGOTIATION_APPROVED} Guard admits.
   * Details: {@link #DETAIL_PARENT_NEGOTIATION_STATE}, {@link #DETAIL_REQUIRED_PARENT_STATES},
   * {@link #DETAIL_GUARD}.
   */
  public static final String PARENT_NEGOTIATION_NOT_IN_REQUIRED_STATE =
      "PARENT_NEGOTIATION_NOT_IN_REQUIRED_STATE";

  /**
   * Some Resource of the Negotiation is not in a terminal State. Details: {@link
   * #DETAIL_UNFINISHED_RESOURCE_IDS}, {@link #DETAIL_UNFINISHED_COUNT}, {@link
   * #DETAIL_RESOURCE_COUNT}, {@link #DETAIL_GUARD}.
   */
  public static final String RESOURCES_STILL_RUNNING = "RESOURCES_STILL_RUNNING";

  /** The fired Event's name. */
  public static final String DETAIL_EVENT = "event";

  /** The id of the Definition Version the move was judged against. */
  public static final String DETAIL_DEFINITION_VERSION_ID = "definitionVersionId";

  /** The State the Lifecycle was in when the move was judged. */
  public static final String DETAIL_FROM_STATE = "fromState";

  /** The names of the Transition's Required Authority values, in declaration order. */
  public static final String DETAIL_REQUIRED_AUTHORITY = "requiredAuthority";

  /** The type key of the Guard that refused. Every Guard refusal carries it. */
  public static final String DETAIL_GUARD = "guard";

  /** The id of the Negotiation the refused Lifecycle belongs to. */
  public static final String DETAIL_NEGOTIATION_ID = "negotiationId";

  /** The id of the Resource whose Lifecycle refused. */
  public static final String DETAIL_RESOURCE_ID = "resourceId";

  /** The parent Negotiation's current State, or {@code none} if it has none. */
  public static final String DETAIL_PARENT_NEGOTIATION_STATE = "parentNegotiationState";

  /** The parent Negotiation States the Guard admits, as its params name them. */
  public static final String DETAIL_REQUIRED_PARENT_STATES = "requiredParentStates";

  /** The ids of the Resources that are not in a terminal State. */
  public static final String DETAIL_UNFINISHED_RESOURCE_IDS = "unfinishedResourceIds";

  /** How many Resources are not in a terminal State. */
  public static final String DETAIL_UNFINISHED_COUNT = "unfinishedCount";

  /** How many Resources the Negotiation has. */
  public static final String DETAIL_RESOURCE_COUNT = "resourceCount";

  private RefusalReasons() {}
}
