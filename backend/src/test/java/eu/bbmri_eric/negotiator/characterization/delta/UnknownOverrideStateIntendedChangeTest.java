package eu.bbmri_eric.negotiator.characterization.delta;

import static eu.bbmri_eric.negotiator.characterization.service.SeededResourceSubject.ADMIN;
import static eu.bbmri_eric.negotiator.characterization.service.SeededResourceSubject.CREATOR;
import static eu.bbmri_eric.negotiator.characterization.service.SeededResourceSubject.NEGOTIATION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import eu.bbmri_eric.negotiator.util.IntegrationTest;
import eu.bbmri_eric.negotiator.util.WithMockNegotiatorUser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * The State in {@code PATCH /v3/negotiations/{id}/resources} is checked against each listed link's
 * Definition Version, its pin, or the active Resource version for a link not pinned yet. Under
 * Spring Statemachine it was checked against the Resource State enum while Jackson read the body,
 * so the 400 was the unreadable-body problem detail: title {@code Wrong request}, detail {@code
 * Could not read the request body. Please check the request format.}. It is now title {@code Bad
 * request.} and detail {@code Unknown Resource State: <name>}.
 *
 * <p>The check stays first: ahead of the 403 for a caller who represents none of the Resources,
 * ahead of the 409 for an Override on an unpinned link, and before anything is written, a new link
 * included.
 *
 * <p>The subjects are the seeded {@code negotiation-1}, IN_PROGRESS, whose Resource row 4 is pinned
 * and row 5 is not linked, and {@code negotiation-5}, SUBMITTED, whose rows 5 and 7 have no pin.
 * {@code @DirtiesContext} runs per method because the old behaviour, if it came back, could link a
 * Resource or write a State.
 */
@IntegrationTest(loadTestData = true)
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@Tag(IntendedDelta.TAG)
class UnknownOverrideStateIntendedChangeTest {

  private static final String RESOURCES_ENDPOINT = "/v3/negotiations/%s/resources";
  private static final String UNDER_REVIEW = "negotiation-5";

  @Autowired MockMvc mockMvc;
  @Autowired JdbcTemplate jdbcTemplate;

  @Test
  @WithMockNegotiatorUser(id = ADMIN, authorities = "ROLE_ADMIN")
  @DisplayName("an unknown State is a 400 that names it, and links nothing new")
  void unknownState_isABadRequestThatNamesIt() throws Exception {
    int linksBefore = linksOf(NEGOTIATION);

    patch(NEGOTIATION, "{\"resourceIds\":[4,5],\"state\":\"NOT_A_STATE\"}")
        .andExpect(status().isBadRequest())
        .andExpect(content().contentType("application/json"))
        .andExpect(jsonPath("$.title").value("Bad request."))
        .andExpect(jsonPath("$.status").value(400))
        .andExpect(jsonPath("$.detail").value("Unknown Resource State: NOT_A_STATE"));

    assertThat(linksOf(NEGOTIATION)).isEqualTo(linksBefore);
  }

  @Test
  @WithMockNegotiatorUser(id = CREATOR)
  @DisplayName("an unknown State is a 400 for a caller a known State would get a 403 for")
  void unknownState_comesBeforeTheForbidden() throws Exception {
    patch(NEGOTIATION, "{\"resourceIds\":[4],\"state\":\"RESOURCE_AVAILABLE\"}")
        .andExpect(status().isForbidden());

    patch(NEGOTIATION, "{\"resourceIds\":[4],\"state\":\"NOT_A_STATE\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.detail").value("Unknown Resource State: NOT_A_STATE"));
  }

  @Test
  @WithMockNegotiatorUser(id = ADMIN, authorities = "ROLE_ADMIN")
  @DisplayName("an unknown State is a 400 on unpinned links, where a known State is a 409")
  void unknownState_comesBeforeTheConflict() throws Exception {
    patch(UNDER_REVIEW, "{\"resourceIds\":[5,7],\"state\":\"RESOURCE_AVAILABLE\"}")
        .andExpect(status().isConflict());

    patch(UNDER_REVIEW, "{\"resourceIds\":[5,7],\"state\":\"NOT_A_STATE\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.detail").value("Unknown Resource State: NOT_A_STATE"));
  }

  private ResultActions patch(String negotiationId, String body) throws Exception {
    return mockMvc.perform(
        MockMvcRequestBuilders.patch(RESOURCES_ENDPOINT.formatted(negotiationId))
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  private int linksOf(String negotiationId) {
    return jdbcTemplate.queryForObject(
        "select count(*) from negotiation_resource_link where negotiation_id = ?",
        Integer.class,
        negotiationId);
  }
}
