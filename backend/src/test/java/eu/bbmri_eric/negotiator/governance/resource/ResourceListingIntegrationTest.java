package eu.bbmri_eric.negotiator.governance.resource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import eu.bbmri_eric.negotiator.util.IntegrationTest;
import eu.bbmri_eric.negotiator.util.WithMockNegotiatorUser;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * What {@code GET /v3/negotiations/{id}/resources} costs in SQL, and what one broken Resource does
 * to the rest of the listing.
 *
 * <p>The subject is the seeded {@code negotiation-3}, IN_PROGRESS. Each test links Resources of its
 * own to it, pinned to the active Resource version and all represented by one person.
 *
 * <p>No test is {@code @Transactional}: a transaction around the request would hide both the
 * reloading and a listing that fails at its own commit.
 */
@IntegrationTest(loadTestData = true)
class ResourceListingIntegrationTest {

  private static final String NEGOTIATION = "negotiation-3";
  private static final long ADMIN = 101L;
  private static final long REPRESENTATIVE = 109L;
  private static final long FIRST_ROW_ID = 5000L;
  private static final int FEW = 5;
  private static final int MANY = 25;

  @Autowired WebApplicationContext context;
  @Autowired JdbcTemplate jdbc;
  @Autowired EntityManagerFactory entityManagerFactory;

  private MockMvc mockMvc;
  private Statistics statistics;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    statistics.setStatisticsEnabled(true);
  }

  @AfterEach
  void tearDown() {
    statistics.setStatisticsEnabled(false);
    unlinkResources();
  }

  @Test
  @WithMockNegotiatorUser(id = REPRESENTATIVE)
  @DisplayName("a pinned link in no State loses its lifecycle links, and the others keep theirs")
  void listing_withAPinnedLinkInNoState_keepsTheOtherResourcesLinks() throws Exception {
    linkResources(3);
    jdbc.update(
        "update negotiation_resource_link set current_state = null"
            + " where negotiation_id = ? and resource_id = ?",
        NEGOTIATION,
        FIRST_ROW_ID + 1);

    listResources()
        .andExpect(status().isOk())
        .andExpect(jsonPath(resource(1) + ".id").value((int) FIRST_ROW_ID + 1))
        .andExpect(jsonPath(resource(1) + lifecycleLinks()).value(empty()))
        .andExpect(jsonPath(resource(0) + lifecycleLinks()).value(hasSize(2)))
        .andExpect(jsonPath(resource(2) + lifecycleLinks()).value(hasSize(2)));
  }

  @Test
  @WithMockNegotiatorUser(id = ADMIN, authorities = "ROLE_ADMIN")
  @DisplayName("an admin's listing does not load the Negotiation again for every Resource")
  void listing_asAnAdmin_costsFewStatementsPerResource() throws Exception {
    assertThat(statementsForTheExtraResources())
        .as("SQL statements for %d more Resources", MANY - FEW)
        .isLessThan(2L * (MANY - FEW));
  }

  @Test
  @WithMockNegotiatorUser(id = REPRESENTATIVE)
  @DisplayName("a representative's listing does not load the Negotiation again for every Resource")
  void listing_asARepresentative_costsFewStatementsPerResource() throws Exception {
    assertThat(statementsForTheExtraResources())
        .as("SQL statements for %d more Resources", MANY - FEW)
        .isLessThan(6L * (MANY - FEW));
  }

  /**
   * How many more SQL statements the long listing takes than the short one. The first listing is
   * not counted, because it may compile the graph the later ones find cached.
   */
  private long statementsForTheExtraResources() throws Exception {
    linkResources(FEW);
    statementsOfAListing();
    long few = statementsOfAListing();
    unlinkResources();
    linkResources(MANY);
    return statementsOfAListing() - few;
  }

  private long statementsOfAListing() throws Exception {
    statistics.clear();
    listResources().andExpect(status().isOk());
    return statistics.getPrepareStatementCount();
  }

  private ResultActions listResources() throws Exception {
    return mockMvc.perform(
        MockMvcRequestBuilders.get("/v3/negotiations/%s/resources".formatted(NEGOTIATION)));
  }

  private static String resource(int index) {
    return "$._embedded.resources[?(@.sourceId == '%s')]".formatted(sourceId(index));
  }

  private static String lifecycleLinks() {
    return "._links.*[?(@.title == 'Next Lifecycle event')]";
  }

  private static String sourceId(int index) {
    return "listing:%d".formatted(index);
  }

  private void linkResources(int count) {
    for (int i = 0; i < count; i++) {
      long rowId = FIRST_ROW_ID + i;
      jdbc.update(
          "insert into resource (id, name, description, source_id, discovery_service_id,"
              + " organization_id, access_form_id, contact_email, uri)"
              + " values (?, 'Listed', 'Listed', ?, 1, 4, 1, 'listed@test.org', 'https://test.org')",
          rowId,
          sourceId(i));
      jdbc.update(
          "insert into resource_representative_link (resource_id, person_id) values (?, ?)",
          rowId,
          REPRESENTATIVE);
      jdbc.update(
          "insert into negotiation_resource_link"
              + " (negotiation_id, resource_id, current_state, lifecycle_definition_id)"
              + " values (?, ?, 'REPRESENTATIVE_CONTACTED',"
              + " (select id from lifecycle_definition where scope = 'RESOURCE' and active))",
          NEGOTIATION,
          rowId);
    }
  }

  private void unlinkResources() {
    jdbc.update("delete from negotiation_resource_link where resource_id >= ?", FIRST_ROW_ID);
    jdbc.update("delete from resource_representative_link where resource_id >= ?", FIRST_ROW_ID);
    jdbc.update("delete from resource where id >= ?", FIRST_ROW_ID);
  }
}
