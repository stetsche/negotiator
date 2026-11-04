/**
 * Behaviour that differs on purpose from what Spring Statemachine did, unlike the rest of the
 * characterization tree, which holds the Lifecycle to the old behaviour. Each class's javadoc says
 * what changed, or what a later change will replace.
 *
 * <p>Every test here carries the JUnit tag {@code intended-delta}, so the parity run excludes them
 * with {@code -DexcludedGroups=intended-delta} and runs them alone with {@code
 * -Dgroups=intended-delta}. The package stays inside the characterization tree so the import guard
 * covers it too.
 *
 * @see eu.bbmri_eric.negotiator.characterization.delta.RequirementHintLinksIntendedChangeTest
 * @see
 *     eu.bbmri_eric.negotiator.characterization.delta.PossibleEventsLeaveOutBlockedEventsIntendedChangeTest
 */
package eu.bbmri_eric.negotiator.characterization.delta;
