package eu.bbmri_eric.negotiator.negotiation.state_machine.resource;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import eu.bbmri_eric.negotiator.lifecycle.LifecycleDescriptions;
import java.io.IOException;

/**
 * Reads a Resource Event as its name, refusing a name the active Resource Definition Version does
 * not declare. The name belongs to no Lifecycle, so there is no pin to check it against.
 *
 * <p>It refuses while Jackson reads the body, so the client gets a 400 for an unreadable request.
 * Spring's Jackson configuration builds it as a bean, which is how it gets its {@link
 * LifecycleDescriptions}.
 */
public class NegotiationResourceEventNameDeserializer extends JsonDeserializer<String> {

  private final LifecycleDescriptions lifecycleDescriptions;

  public NegotiationResourceEventNameDeserializer(LifecycleDescriptions lifecycleDescriptions) {
    this.lifecycleDescriptions = lifecycleDescriptions;
  }

  @Override
  public String deserialize(JsonParser parser, DeserializationContext context) throws IOException {
    String eventName = parser.getValueAsString();
    if (lifecycleDescriptions.activeResourceDefinition().event(eventName).isEmpty()) {
      throw new IllegalArgumentException("Unknown Resource Event: " + eventName);
    }
    return eventName;
  }
}
