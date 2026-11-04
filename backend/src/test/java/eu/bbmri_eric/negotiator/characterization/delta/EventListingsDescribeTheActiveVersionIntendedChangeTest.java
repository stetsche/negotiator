package eu.bbmri_eric.negotiator.characterization.delta;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import eu.bbmri_eric.negotiator.util.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * {@code GET /v3/resource-lifecycle/events} and {@code GET /v3/negotiation-lifecycle/events} list
 * every Event the active Definition Version of their Definition Scope declares. Under Spring
 * Statemachine they listed the constants of the Event enums.
 *
 * <p>The membership moves: {@code RETURN_FOR_RESUBMISSION} (Resource) and {@code START}
 * (Negotiation) were enum constants on no Transition, and the v1 versions do not declare them, so
 * they are no longer listed and their {@code /{event}} answers the empty 400 of any unknown Event.
 * {@code AUTO_CONCLUDE}, the System Event that concludes a Negotiation whose Resources have all
 * finished, was no enum constant; the Negotiation version declares it, so it is listed. {@code
 * OVERRIDE} stays: a declared Event is listed whether or not it sits on a Transition.
 */
@IntegrationTest(loadTestData = true)
@AutoConfigureMockMvc
@Tag(IntendedDelta.TAG)
class EventListingsDescribeTheActiveVersionIntendedChangeTest {

  private static final String RESOURCE_EVENTS = "/v3/resource-lifecycle/events";
  private static final String NEGOTIATION_EVENTS = "/v3/negotiation-lifecycle/events";

  @Autowired MockMvc mockMvc;

  @Test
  @DisplayName("the Resource Event listing leaves out RETURN_FOR_RESUBMISSION and keeps OVERRIDE")
  void resourceEvents_leaveOutReturnForResubmission() throws Exception {
    mockMvc
        .perform(MockMvcRequestBuilders.get(RESOURCE_EVENTS))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$._embedded.events.length()").value(12))
        .andExpect(
            jsonPath("$._embedded.events[?(@.value == 'RETURN_FOR_RESUBMISSION')]").isEmpty())
        .andExpect(jsonPath("$._embedded.events[?(@.value == 'OVERRIDE')]").isNotEmpty());
  }

  @Test
  @DisplayName("RETURN_FOR_RESUBMISSION at the Resource Event endpoint is an empty 400")
  void returnForResubmission_isAnUnknownResourceEvent() throws Exception {
    mockMvc
        .perform(MockMvcRequestBuilders.get(RESOURCE_EVENTS + "/return_for_resubmission"))
        .andExpect(status().isBadRequest())
        .andExpect(content().string(""));
  }

  @Test
  @DisplayName("the Negotiation Event listing leaves out START and lists AUTO_CONCLUDE")
  void negotiationEvents_leaveOutStartAndListAutoConclude() throws Exception {
    mockMvc
        .perform(MockMvcRequestBuilders.get(NEGOTIATION_EVENTS))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$._embedded.events.length()").value(8))
        .andExpect(jsonPath("$._embedded.events[?(@.value == 'START')]").isEmpty())
        .andExpect(jsonPath("$._embedded.events[?(@.value == 'AUTO_CONCLUDE')]").isNotEmpty());
  }

  @Test
  @DisplayName("START at the Negotiation Event endpoint is an empty 400")
  void start_isAnUnknownNegotiationEvent() throws Exception {
    mockMvc
        .perform(MockMvcRequestBuilders.get(NEGOTIATION_EVENTS + "/start"))
        .andExpect(status().isBadRequest())
        .andExpect(content().string(""));
  }

  @Test
  @DisplayName("AUTO_CONCLUDE at the Negotiation Event endpoint is found, upper-cased")
  void autoConclude_isFoundAtTheNegotiationEventEndpoint() throws Exception {
    mockMvc
        .perform(MockMvcRequestBuilders.get(NEGOTIATION_EVENTS + "/auto_conclude"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.value").value("AUTO_CONCLUDE"))
        .andExpect(
            jsonPath("$._links.self.href")
                .value("http://localhost/v3/negotiation-lifecycle/events/AUTO_CONCLUDE"));
  }
}
