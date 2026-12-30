package eu.bbmri_eric.negotiator.governance.resource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import eu.bbmri_eric.negotiator.form.dto.AccessFormDTO;
import eu.bbmri_eric.negotiator.governance.resource.dto.ResourceWithStatusDTO;
import eu.bbmri_eric.negotiator.info_requirement.InformationRequirementDTO;
import eu.bbmri_eric.negotiator.info_requirement.InformationRequirementService;
import eu.bbmri_eric.negotiator.info_submission.InformationSubmissionService;
import eu.bbmri_eric.negotiator.info_submission.SubmittedInformationDTO;
import eu.bbmri_eric.negotiator.lifecycle.LifecycleDescriptions;
import eu.bbmri_eric.negotiator.negotiation.state_machine.resource.ResourceLifecycleService;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.Link;
import org.springframework.hateoas.RepresentationModel;

/**
 * Which submissions a listing links to. Two Negotiations link the same Resource, and each has a
 * submission of its own for it.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ResourceWithStatusAssemblerTest {

  private static final String NEGOTIATION = "negotiation-1";
  private static final String OTHER_NEGOTIATION = "negotiation-2";
  private static final String SOURCE_ID = "biobank:1:collection:1";
  private static final long RESOURCE_ROW_ID = 4L;
  private static final long REQUIREMENT_ID = 7L;

  @Mock private ResourceLifecycleService resourceLifecycleService;
  @Mock private InformationRequirementService informationRequirementService;
  @Mock private InformationSubmissionService informationSubmissionService;
  @Mock private LifecycleDescriptions lifecycleDescriptions;
  @InjectMocks private ResourceWithStatusAssembler assembler;

  @BeforeEach
  void setUp() {
    when(informationRequirementService.getAllInformationRequirements())
        .thenReturn(
            List.of(
                InformationRequirementDTO.builder()
                    .id(REQUIREMENT_ID)
                    .requiredAccessForm(AccessFormDTO.builder().name("Form").build())
                    .forResourceEvent("CONTACT")
                    .build()));
    when(informationSubmissionService.findAllForNegotiation(NEGOTIATION))
        .thenReturn(List.of(submission(1L)));
    when(informationSubmissionService.findAllForNegotiation(OTHER_NEGOTIATION))
        .thenReturn(List.of(submission(2L)));
  }

  /** The assembler is one shared instance, so another request can run at any point of a listing. */
  @Test
  @DisplayName("a listing keeps its own submissions while another Negotiation is listed")
  void listing_whileAnotherNegotiationIsListed_keepsItsOwnSubmissions() {
    when(resourceLifecycleService.getPossibleEvents(NEGOTIATION, SOURCE_ID))
        .thenAnswer(
            invocation -> {
              assembler.toCollectionModel(List.of(resourceOf(OTHER_NEGOTIATION)));
              return Set.of();
            });

    assertThat(assembler.toCollectionModel(List.of(resourceOf(NEGOTIATION))))
        .singleElement()
        .satisfies(listed -> assertThat(submissionRels(listed)).containsExactly("submission-1"));
  }

  @Test
  @DisplayName("an empty listing has no Resources and keeps its own link")
  void listing_ofNoResources_isEmpty() {
    var listing = assembler.toCollectionModel(List.of());

    assertThat(listing).isEmpty();
    assertThat(listing.getLink("resources")).isPresent();
  }

  @Test
  @DisplayName("a single Resource links its Negotiation's submissions")
  void singleResource_linksItsSubmissions() {
    EntityModel<ResourceWithStatusDTO> model = assembler.toModel(resourceOf(NEGOTIATION));

    assertThat(submissionRels(model)).containsExactly("submission-1");
  }

  private static List<String> submissionRels(RepresentationModel<?> model) {
    return model.getLinks().stream()
        .map(Link::getRel)
        .map(Object::toString)
        .filter(rel -> rel.startsWith("submission-"))
        .toList();
  }

  private static ResourceWithStatusDTO resourceOf(String negotiationId) {
    return ResourceWithStatusDTO.builder()
        .id(RESOURCE_ROW_ID)
        .sourceId(SOURCE_ID)
        .negotiationId(negotiationId)
        .build();
  }

  private static SubmittedInformationDTO submission(long id) {
    return new SubmittedInformationDTO(id, RESOURCE_ROW_ID, REQUIREMENT_ID, null, false);
  }
}
