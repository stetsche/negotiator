package eu.bbmri_eric.negotiator.lifecycle.evaluation;

import eu.bbmri_eric.negotiator.lifecycle.graph.CompiledTransition;
import eu.bbmri_eric.negotiator.lifecycle.graph.FailureCategory;
import java.util.Map;
import lombok.NonNull;

/**
 * What the Transition Evaluator answers about one Event. Either the move is permitted and this is
 * the edge it would take, or it is refused and this is the category and reason.
 *
 * <p>A permitted outcome commits nothing. The services around the evaluator commit the move, run
 * its Actions and write the Lifecycle Record.
 */
public sealed interface EvaluationOutcome {

  boolean permitted();

  /** The move is legal now. {@code transition} names the target State. */
  record Permitted(@NonNull CompiledTransition transition) implements EvaluationOutcome {

    @Override
    public boolean permitted() {
      return true;
    }
  }

  /**
   * The move is not legal now, and the pipeline stopped at the first stage that said so.
   *
   * @param category which stage refused
   * @param reasonCode a stable key naming the specific refusal within that category
   * @param details what a caller needs to act on the refusal, supplied by the refusing step
   */
  record Refused(
      @NonNull FailureCategory category, @NonNull String reasonCode, Map<String, Object> details)
      implements EvaluationOutcome {

    public Refused {
      details = Map.copyOf(details);
    }

    @Override
    public boolean permitted() {
      return false;
    }
  }
}
