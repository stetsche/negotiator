package eu.bbmri_eric.negotiator.lifecycle.definition;

import java.util.List;

/**
 * Every row of one Definition Version, already loaded. The input to {@link DefinitionCompiler}.
 *
 * <p>It keeps loading and compiling as separate steps, so compilation can be tested without a
 * database.
 */
record DefinitionVersionRows(
    LifecycleDefinition definition,
    List<State> states,
    List<Event> events,
    List<Transition> transitions,
    List<GuardWiring> guardWirings,
    List<ActionWiring> actionWirings) {

  DefinitionVersionRows {
    states = List.copyOf(states);
    events = List.copyOf(events);
    transitions = List.copyOf(transitions);
    guardWirings = List.copyOf(guardWirings);
    actionWirings = List.copyOf(actionWirings);
  }
}
