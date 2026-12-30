package eu.bbmri_eric.negotiator.lifecycle;

/**
 * The Lifecycle's configuration is broken. Definition Resolution cannot name exactly one Definition
 * Version, or a Definition Version, often one a Definition Version Pin names, does not exist or
 * does not compile.
 *
 * <p>Nothing a caller sends can cause or fix this. Someone seeded or published broken rows, so the
 * answer is a server fault with a log line, never a refusal. Code outside the Lifecycle catches
 * this type to tell broken configuration apart from other failures. Its subtypes are internal to
 * the Lifecycle and say which part broke.
 *
 * <p>Broken rows of work in flight, such as a pinned link in no State, are not configuration. They
 * fail with a plain {@link IllegalStateException}.
 */
public abstract class LifecycleConfigurationException extends IllegalStateException {

  protected LifecycleConfigurationException(String message) {
    super(message);
  }

  protected LifecycleConfigurationException(String message, Throwable cause) {
    super(message, cause);
  }
}
