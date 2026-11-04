package eu.bbmri_eric.negotiator.characterization.delta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import eu.bbmri_eric.negotiator.util.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * An Information Requirement's {@code forResourceEvent} belongs to no Definition Version, so it is
 * checked against the active Resource version, the Events the Resource Event listing shows. Under
 * Spring Statemachine it was checked against the Resource Event enum, which held {@code
 * RETURN_FOR_RESUBMISSION}; the v1 version does not declare it, so a requirement on it is now
 * refused while the body is read, with the same 400 as any other unknown Event, and nothing is
 * stored.
 */
@IntegrationTest(loadTestData = true)
@AutoConfigureMockMvc
@Tag(IntendedDelta.TAG)
class ReturnForResubmissionRequirementIsRefusedIntendedChangeTest {

  private static final String INFO_REQUIREMENTS = "/v3/info-requirements";

  @Autowired MockMvc mockMvc;
  @Autowired JdbcTemplate jdbcTemplate;

  @Test
  @WithMockUser(roles = "ADMIN")
  @DisplayName("a requirement for RETURN_FOR_RESUBMISSION is a 400 and stores nothing")
  void requirementForReturnForResubmission_isRefused() throws Exception {
    int requirementsBefore = requirements();

    mockMvc
        .perform(
            MockMvcRequestBuilders.post(INFO_REQUIREMENTS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"requiredAccessFormId\":1,\"forResourceEvent\":\"RETURN_FOR_RESUBMISSION\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.title").value("Wrong request"));

    assertThat(requirements()).isEqualTo(requirementsBefore);
  }

  private int requirements() {
    return jdbcTemplate.queryForObject(
        "select count(*) from information_requirement", Integer.class);
  }
}
