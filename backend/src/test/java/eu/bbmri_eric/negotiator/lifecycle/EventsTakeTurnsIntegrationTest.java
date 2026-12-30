package eu.bbmri_eric.negotiator.lifecycle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.fasterxml.jackson.databind.ObjectMapper;
import eu.bbmri_eric.negotiator.common.configuration.security.oauth2.NegotiatorJwtAuthenticationToken;
import eu.bbmri_eric.negotiator.common.exceptions.LifecycleConflictException;
import eu.bbmri_eric.negotiator.governance.resource.NonRepresentedResourcesHandler;
import eu.bbmri_eric.negotiator.governance.resource.ResourceService;
import eu.bbmri_eric.negotiator.lifecycle.firing.EventFiring;
import eu.bbmri_eric.negotiator.lifecycle.graph.EvaluationContext;
import eu.bbmri_eric.negotiator.negotiation.NegotiationService;
import eu.bbmri_eric.negotiator.negotiation.dto.NegotiationUpdateDTO;
import eu.bbmri_eric.negotiator.negotiation.dto.UpdateResourcesDTO;
import eu.bbmri_eric.negotiator.negotiation.state_machine.negotiation.NegotiationLifecycleService;
import eu.bbmri_eric.negotiator.negotiation.state_machine.resource.ResourceLifecycleService;
import eu.bbmri_eric.negotiator.user.Person;
import eu.bbmri_eric.negotiator.util.IntegrationTest;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Events and Overrides at one Negotiation take turns: the second one waits for the first to commit,
 * then judges the State the first one left. The handler that marks a Resource as contacted once it
 * has its first representative takes a turn too.
 *
 * <p>Each test runs two requests in two threads. The first has done its work but holds its
 * transaction open until the second either waits for a database lock or has ended. So the second
 * always starts from rows the first is about to change, and without the lock it judges the old
 * State every time, not only when the threads happen to meet.
 *
 * <p>The subject is the seeded {@code negotiation-5}, written afresh for every round, with two
 * Resources: row 5, represented by 109, and row 7, represented by 105. Admin is 101.
 */
@IntegrationTest(loadTestData = true)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class EventsTakeTurnsIntegrationTest {

  private static final int ROUNDS = 3;
  private static final Duration PATIENCE = Duration.ofSeconds(20);

  private static final String NEGOTIATION = "negotiation-5";
  private static final String RESOURCE = "biobank:1:collection:2";
  private static final long RESOURCE_ROW_ID = 5L;
  private static final String OTHER_RESOURCE = "biobank:3:collection:1";
  private static final long OTHER_RESOURCE_ROW_ID = 7L;

  private static final long ADMIN = 101L;
  private static final long REPRESENTATIVE = 109L;
  private static final long OTHER_REPRESENTATIVE = 105L;

  private static final String SUBMITTED = "SUBMITTED";
  private static final String IN_PROGRESS = "IN_PROGRESS";
  private static final String DECLINED = "DECLINED";
  private static final String ABANDONED = "ABANDONED";

  private static final String UNREACHABLE = "REPRESENTATIVE_UNREACHABLE";
  private static final String CONTACTED = "REPRESENTATIVE_CONTACTED";
  private static final String CHECKING = "CHECKING_AVAILABILITY";
  private static final String AVAILABLE = "RESOURCE_AVAILABLE";
  private static final String UNAVAILABLE = "RESOURCE_UNAVAILABLE";
  private static final String CONDITIONS_MET = "ACCESS_CONDITIONS_MET";

  private static final String APPROVE_AFTER_DECLINE =
      "The Negotiation is Declined, and no Transition leaves that State on Approve.";

  @Autowired NegotiationLifecycleService negotiationLifecycle;
  @Autowired ResourceLifecycleService resourceLifecycle;
  @Autowired ResourceService resourceService;
  @Autowired NonRepresentedResourcesHandler firstRepresentativeHandler;
  @Autowired NegotiationService negotiationService;
  @Autowired EventFiring firing;
  @Autowired JdbcTemplate jdbc;
  @Autowired TransactionTemplate transactions;

  private final ExecutorService threads = Executors.newFixedThreadPool(2);

  @AfterEach
  void stopTheThreads() {
    threads.shutdownNow();
  }

  @RepeatedTest(ROUNDS)
  @DisplayName(
      "of two Events at one Negotiation the second is refused from the State the first left")
  void twoEventsAtOneNegotiation_onlyTheFirstMoves() throws Exception {
    putTheNegotiationIn(SUBMITTED, null, null);

    Outcomes outcomes = race(asAdmin(() -> send("DECLINE")), asAdmin(() -> send("APPROVE")));

    assertThat(outcomes.first()).isNull();
    assertThat(outcomes.second())
        .isInstanceOf(LifecycleConflictException.class)
        .hasMessage(APPROVE_AFTER_DECLINE);
    assertThat(negotiationState()).isEqualTo(DECLINED);
    assertThat(negotiationRecords()).containsExactly(DECLINED);
  }

  @RepeatedTest(ROUNDS)
  @DisplayName("of two Events with a message only the one that moves leaves its Post")
  void twoEventsWithAMessage_leaveOnePost() throws Exception {
    putTheNegotiationIn(SUBMITTED, null, null);

    Outcomes outcomes =
        race(
            asAdmin(() -> negotiationLifecycle.sendEvent(NEGOTIATION, "DECLINE", "no")),
            asAdmin(() -> negotiationLifecycle.sendEvent(NEGOTIATION, "APPROVE", "yes")));

    assertThat(outcomes.first()).isNull();
    assertThat(outcomes.second())
        .isInstanceOf(LifecycleConflictException.class)
        .hasMessage(APPROVE_AFTER_DECLINE);
    assertThat(negotiationRecords()).containsExactly(DECLINED);
    assertThat(
            jdbc.queryForList(
                "select text from post where negotiation_id = ?", String.class, NEGOTIATION))
        .containsExactly("no");
  }

  @RepeatedTest(ROUNDS)
  @DisplayName("of two Events at one Resource the second is refused from the State the first left")
  void twoEventsAtOneResource_onlyTheFirstMoves() throws Exception {
    putTheNegotiationIn(IN_PROGRESS, CHECKING, CHECKING);

    Outcomes outcomes =
        race(
            asRepresentative(() -> sendToResource("MARK_AS_UNAVAILABLE")),
            asRepresentative(() -> sendToResource("MARK_AS_AVAILABLE")));

    assertThat(outcomes.first()).isNull();
    assertThat(outcomes.second())
        .isInstanceOf(LifecycleConflictException.class)
        .hasMessage(
            "The Resource is Resource Unavailable, and no Transition leaves that State on Mark as"
                + " Available.");
    assertThat(resourceState(RESOURCE_ROW_ID)).isEqualTo(UNAVAILABLE);
    assertThat(resourceRecords(RESOURCE_ROW_ID)).containsExactly(UNAVAILABLE);
  }

  /** Taking turns delays the second Event and never refuses it for the first one's sake. */
  @RepeatedTest(ROUNDS)
  @DisplayName("two Events at two Resources of one Negotiation both move")
  void twoEventsAtTwoResources_bothMove() throws Exception {
    putTheNegotiationIn(IN_PROGRESS, CHECKING, CHECKING);

    Outcomes outcomes =
        race(
            asRepresentative(() -> sendToResource("MARK_AS_AVAILABLE")),
            as(
                OTHER_REPRESENTATIVE,
                () ->
                    resourceLifecycle.sendEvent(
                        NEGOTIATION, OTHER_RESOURCE, "MARK_AS_UNAVAILABLE")));

    assertThat(outcomes.first()).isNull();
    assertThat(outcomes.second()).isNull();
    assertThat(outcomes.secondWaited()).isTrue();
    assertThat(resourceState(RESOURCE_ROW_ID)).isEqualTo(AVAILABLE);
    assertThat(resourceRecords(RESOURCE_ROW_ID)).containsExactly(AVAILABLE);
    assertThat(resourceState(OTHER_RESOURCE_ROW_ID)).isEqualTo(UNAVAILABLE);
    assertThat(resourceRecords(OTHER_RESOURCE_ROW_ID)).containsExactly(UNAVAILABLE);
  }

  @RepeatedTest(ROUNDS)
  @DisplayName("an Event during an Override is refused from the State the Override wrote")
  void anEventDuringAnOverride_isJudgedFromTheOverriddenState() throws Exception {
    putTheNegotiationIn(IN_PROGRESS, CHECKING, CHECKING);

    Outcomes outcomes =
        race(
            asAdmin(this::overrideToUnavailable),
            asRepresentative(() -> sendToResource("MARK_AS_AVAILABLE")));

    assertThat(outcomes.first()).isNull();
    assertThat(outcomes.second()).isInstanceOf(LifecycleConflictException.class);
    assertThat(resourceState(RESOURCE_ROW_ID)).isEqualTo(UNAVAILABLE);
    assertThat(resourceRecords(RESOURCE_ROW_ID)).containsExactly(UNAVAILABLE);
  }

  /** Read before the approval commits, the link has no pin yet and the Override is a conflict. */
  @RepeatedTest(ROUNDS)
  @DisplayName("an Override during an approval sees the Resource Lifecycles the approval starts")
  void anOverrideDuringAnApproval_seesTheStartedLifecycle() throws Exception {
    putTheNegotiationIn(SUBMITTED, null, null);

    Outcomes outcomes = race(asAdmin(() -> send("APPROVE")), asAdmin(this::overrideToUnavailable));

    assertThat(outcomes.first()).isNull();
    assertThat(outcomes.second()).isNull();
    assertThat(negotiationState()).isEqualTo(IN_PROGRESS);
    assertThat(resourceState(RESOURCE_ROW_ID)).isEqualTo(UNAVAILABLE);
    assertThat(resourceRecords(RESOURCE_ROW_ID)).containsExactly(CONTACTED, UNAVAILABLE);
  }

  /** Judged from the old State, the Resource finishes and Feedback concludes the Negotiation. */
  @RepeatedTest(ROUNDS)
  @DisplayName("the last Resource cannot finish while the Negotiation is being abandoned")
  void theLastResourceFinishingDuringAnAbandon_isRefused() throws Exception {
    putTheNegotiationIn(IN_PROGRESS, CONDITIONS_MET, UNAVAILABLE);

    Outcomes outcomes =
        race(
            asAdmin(() -> send("ABANDON")),
            asRepresentative(() -> sendToResource("GRANT_ACCESS_TO_RESOURCE")));

    assertThat(outcomes.first()).isNull();
    assertThat(outcomes.second())
        .isInstanceOf(LifecycleConflictException.class)
        .hasMessage(
            "Grant Access to Resource cannot fire while the Negotiation is Abandoned, only while it"
                + " is In Progress.");
    assertThat(negotiationState()).isEqualTo(ABANDONED);
    assertThat(negotiationRecords()).containsExactly(ABANDONED);
    assertThat(resourceState(RESOURCE_ROW_ID)).isEqualTo(CONDITIONS_MET);
    assertThat(resourceRecords(RESOURCE_ROW_ID)).isEmpty();
  }

  /** An edit takes no turn. It reads the old State and must not write it back. */
  @RepeatedTest(ROUNDS)
  @DisplayName("a payload edit during an approval keeps the approval, and the edit")
  void aPayloadEditDuringAnApproval_keepsBoth() throws Exception {
    putTheNegotiationIn(SUBMITTED, null, null);

    Outcomes outcomes = race(asAdmin(() -> send("APPROVE")), asAdmin(this::editThePayload));

    assertThat(outcomes.first()).isNull();
    assertThat(outcomes.second()).isNull();
    assertThat(negotiationState()).isEqualTo(IN_PROGRESS);
    assertThat(negotiationRecords()).containsExactly(IN_PROGRESS);
    assertThat(payloadTitle()).isEqualTo("edited");
  }

  @RepeatedTest(ROUNDS)
  @DisplayName("Event Firing takes a turn for a caller that locked nothing")
  void firingWithoutALockOfItsOwn_takesATurn() throws Exception {
    putTheNegotiationIn(SUBMITTED, null, null);
    LifecycleRef lifecycle = LifecycleRef.negotiation(NEGOTIATION);
    EvaluationContext.Caller admin = EvaluationContext.Caller.person(ADMIN, Set.of("ROLE_ADMIN"));

    race(
        asAdmin(() -> firing.fire(lifecycle, "DECLINE", admin)),
        asAdmin(() -> firing.fire(lifecycle, "APPROVE", admin)));

    assertThat(negotiationState()).isEqualTo(DECLINED);
    assertThat(negotiationRecords()).containsExactly(DECLINED);
  }

  @RepeatedTest(ROUNDS)
  @DisplayName("an Override written straight through Event Firing takes a turn too")
  void overridingWithoutALockOfItsOwn_takesATurn() throws Exception {
    putTheNegotiationIn(IN_PROGRESS, CHECKING, CHECKING);

    Outcomes outcomes =
        race(
            asAdmin(
                () -> {
                  firing.override(
                      new LifecycleRef.ResourceLifecycle(NEGOTIATION, RESOURCE), UNAVAILABLE);
                  return null;
                }),
            asRepresentative(() -> sendToResource("MARK_AS_AVAILABLE")));

    assertThat(outcomes.first()).isNull();
    assertThat(outcomes.second()).isInstanceOf(LifecycleConflictException.class);
    assertThat(resourceState(RESOURCE_ROW_ID)).isEqualTo(UNAVAILABLE);
    assertThat(resourceRecords(RESOURCE_ROW_ID)).containsExactly(UNAVAILABLE);
  }

  @RepeatedTest(ROUNDS)
  @DisplayName("a first representative during an Override does not overwrite the Override's State")
  void aFirstRepresentativeDuringAnOverride_keepsTheOverriddenState() throws Exception {
    putTheNegotiationIn(IN_PROGRESS, UNREACHABLE, CHECKING);

    Outcomes outcomes =
        race(asAdmin(this::overrideToUnavailable), asAdmin(this::theFirstRepresentativeArrives));

    assertThat(outcomes.first()).isNull();
    assertThat(outcomes.second()).isNull();
    assertThat(resourceState(RESOURCE_ROW_ID)).isEqualTo(UNAVAILABLE);
    assertThat(resourceRecords(RESOURCE_ROW_ID)).containsExactly(UNAVAILABLE);
  }

  @RepeatedTest(ROUNDS)
  @DisplayName("a first representative during CONTACT adds no second Record of the same State")
  void aFirstRepresentativeDuringContact_addsNoSecondRecord() throws Exception {
    putTheNegotiationIn(IN_PROGRESS, UNREACHABLE, CHECKING);

    Outcomes outcomes =
        race(
            asAdmin(() -> sendToResource("CONTACT")), asAdmin(this::theFirstRepresentativeArrives));

    assertThat(outcomes.first()).isNull();
    assertThat(outcomes.second()).isNull();
    assertThat(resourceState(RESOURCE_ROW_ID)).isEqualTo(CONTACTED);
    assertThat(resourceRecords(RESOURCE_ROW_ID)).containsExactly(CONTACTED);
  }

  @RepeatedTest(ROUNDS)
  @DisplayName("a first representative during an abandon leaves the Resource as it was")
  void aFirstRepresentativeDuringAnAbandon_leavesTheResource() throws Exception {
    putTheNegotiationIn(IN_PROGRESS, UNREACHABLE, CHECKING);

    Outcomes outcomes =
        race(asAdmin(() -> send("ABANDON")), asAdmin(this::theFirstRepresentativeArrives));

    assertThat(outcomes.first()).isNull();
    assertThat(outcomes.second()).isNull();
    assertThat(negotiationState()).isEqualTo(ABANDONED);
    assertThat(resourceState(RESOURCE_ROW_ID)).isEqualTo(UNREACHABLE);
    assertThat(resourceRecords(RESOURCE_ROW_ID)).isEmpty();
  }

  // ---------------------------------------------------------------- The requests

  private String send(String event) {
    return negotiationLifecycle.sendEvent(NEGOTIATION, event);
  }

  private String sendToResource(String event) {
    return resourceLifecycle.sendEvent(NEGOTIATION, RESOURCE, event);
  }

  private Object overrideToUnavailable() {
    return resourceService.updateResourcesInANegotiation(
        NEGOTIATION, new UpdateResourcesDTO(List.of(RESOURCE_ROW_ID), UNAVAILABLE));
  }

  private Object theFirstRepresentativeArrives() {
    firstRepresentativeHandler.updateResourceInOngoingNegotiations(RESOURCE_ROW_ID, RESOURCE);
    return null;
  }

  private Object editThePayload() throws Exception {
    NegotiationUpdateDTO edit = new NegotiationUpdateDTO();
    edit.setPayload(new ObjectMapper().readTree("{\"project\":{\"title\":\"edited\"}}"));
    return negotiationService.update(NEGOTIATION, edit);
  }

  private static Callable<Object> asAdmin(Callable<Object> request) {
    return as(ADMIN, request, "ROLE_ADMIN");
  }

  private static Callable<Object> asRepresentative(Callable<Object> request) {
    return as(REPRESENTATIVE, request);
  }

  private static Callable<Object> as(long personId, Callable<Object> request, String... roles) {
    return () -> {
      Person person = Person.builder().id(personId).name("caller-" + personId).build();
      Jwt jwt =
          new Jwt(
              "testToken",
              Instant.now(),
              Instant.now().plusSeconds(3600),
              Map.of("typ", "JWT"),
              Map.of("sub", "caller-" + personId));
      SecurityContext context = SecurityContextHolder.createEmptyContext();
      context.setAuthentication(
          new NegotiatorJwtAuthenticationToken(
              person, jwt, List.of(roles).stream().map(SimpleGrantedAuthority::new).toList()));
      SecurityContextHolder.setContext(context);
      try {
        return request.call();
      } finally {
        SecurityContextHolder.clearContext();
      }
    };
  }

  // ---------------------------------------------------------------- The race

  /**
   * What the two requests came to.
   *
   * @param first what the first one threw, or null
   * @param second what the second one threw, or null
   * @param secondWaited whether the second one waited for a lock the first one held
   */
  private record Outcomes(Throwable first, Throwable second, boolean secondWaited) {}

  /**
   * Runs {@code first} up to its commit, then starts {@code second}, and lets {@code first} commit
   * once {@code second} waits for a lock or has ended.
   */
  private Outcomes race(Callable<Object> first, Callable<Object> second) throws Exception {
    CountDownLatch firstIsDone = new CountDownLatch(1);
    CountDownLatch firstMayCommit = new CountDownLatch(1);
    Future<?> firstRequest =
        threads.submit(
            () ->
                transactions.executeWithoutResult(
                    status -> {
                      try {
                        first.call();
                        firstIsDone.countDown();
                        firstMayCommit.await(PATIENCE.toSeconds(), TimeUnit.SECONDS);
                      } catch (RuntimeException e) {
                        throw e;
                      } catch (Exception e) {
                        throw new IllegalStateException(e);
                      } finally {
                        firstIsDone.countDown();
                      }
                    }));
    boolean secondWaited;
    Future<?> secondRequest;
    try {
      assertThat(firstIsDone.await(PATIENCE.toSeconds(), TimeUnit.SECONDS)).isTrue();
      secondRequest = threads.submit(second);
      await()
          .atMost(PATIENCE)
          .pollInterval(Duration.ofMillis(10))
          .until(() -> secondRequest.isDone() || somethingWaitsForALock());
      secondWaited = !secondRequest.isDone();
    } finally {
      firstMayCommit.countDown();
    }
    return new Outcomes(failureOf(firstRequest), failureOf(secondRequest), secondWaited);
  }

  private boolean somethingWaitsForALock() {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists (select 1 from pg_stat_activity where datname = current_database()"
                + " and cardinality(pg_blocking_pids(pid)) > 0)",
            Boolean.class));
  }

  private static Throwable failureOf(Future<?> request) throws Exception {
    try {
      request.get(PATIENCE.toSeconds(), TimeUnit.SECONDS);
      return null;
    } catch (ExecutionException e) {
      return e.getCause();
    }
  }

  // ---------------------------------------------------------------- Rows

  /** Puts the Negotiation and its two links in these States, with no Record and no Post. */
  private void putTheNegotiationIn(String state, String resourceState, String otherResourceState) {
    for (String table :
        List.of("post", "negotiation_lifecycle_record", "negotiation_resource_lifecycle_record")) {
      jdbc.update("delete from " + table + " where negotiation_id = ?", NEGOTIATION);
    }
    jdbc.update(
        "update negotiation set current_state = ?, payload = '{\"project\":{\"title\":\"old\"}}'"
            + " where id = ?",
        state,
        NEGOTIATION);
    putTheLinkIn(RESOURCE_ROW_ID, resourceState);
    putTheLinkIn(OTHER_RESOURCE_ROW_ID, otherResourceState);
  }

  /** A link in a State is pinned to the active Resource version, one in none is not. */
  private void putTheLinkIn(long resourceRowId, String state) {
    Long pin =
        state == null
            ? null
            : jdbc.queryForObject(
                "select id from lifecycle_definition where scope = 'RESOURCE' and active",
                Long.class);
    jdbc.update(
        "update negotiation_resource_link set current_state = ?, lifecycle_definition_id = ?"
            + " where negotiation_id = ? and resource_id = ?",
        state,
        pin,
        NEGOTIATION,
        resourceRowId);
  }

  private String negotiationState() {
    return jdbc.queryForObject(
        "select current_state from negotiation where id = ?", String.class, NEGOTIATION);
  }

  private String payloadTitle() {
    return jdbc.queryForObject(
        "select payload::jsonb #>> '{project,title}' from negotiation where id = ?",
        String.class,
        NEGOTIATION);
  }

  private List<String> negotiationRecords() {
    return jdbc.queryForList(
        "select s.name from negotiation_lifecycle_record r join state s on s.id = r.state_id"
            + " where r.negotiation_id = ? order by r.id",
        String.class,
        NEGOTIATION);
  }

  private String resourceState(long resourceRowId) {
    return jdbc.queryForObject(
        "select current_state from negotiation_resource_link"
            + " where negotiation_id = ? and resource_id = ?",
        String.class,
        NEGOTIATION,
        resourceRowId);
  }

  private List<String> resourceRecords(long resourceRowId) {
    return jdbc.queryForList(
        "select s.name from negotiation_resource_lifecycle_record r"
            + " join state s on s.id = r.state_id"
            + " where r.negotiation_id = ? and r.resource_id = ? order by r.id",
        String.class,
        NEGOTIATION,
        resourceRowId);
  }
}
