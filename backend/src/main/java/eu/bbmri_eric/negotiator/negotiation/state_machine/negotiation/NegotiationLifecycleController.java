package eu.bbmri_eric.negotiator.negotiation.state_machine.negotiation;

import eu.bbmri_eric.negotiator.lifecycle.LifecycleDescriptions;
import eu.bbmri_eric.negotiator.lifecycle.LifecycleDescriptions.Description;
import eu.bbmri_eric.negotiator.lifecycle.LifecycleDescriptions.StateDescription;
import eu.bbmri_eric.negotiator.negotiation.dto.NegotiationEventMetadataDTO;
import eu.bbmri_eric.negotiator.negotiation.dto.NegotiationStateMetadataDto;
import eu.bbmri_eric.negotiator.negotiation.mappers.NegotiationEventAssembler;
import eu.bbmri_eric.negotiator.negotiation.mappers.NegotiationStateAssembler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.extern.apachecommons.CommonsLog;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.MediaTypes;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * The States and Events of the Negotiation Lifecycle that new Negotiations start on. The endpoints
 * name no Lifecycle, so there is no pin to read through. They describe the active version of the
 * Negotiation Definition Scope, the version every new Negotiation pins. A Lifecycle in flight reads
 * its own labels through its pin elsewhere.
 */
@RestController
@RequestMapping(value = "/v3", produces = MediaTypes.HAL_JSON_VALUE)
@CommonsLog
@Tag(
    name = "Negotiation Lifecycle",
    description = "Information about the lifecycle of Negotiations")
public class NegotiationLifecycleController {
  private final NegotiationStateAssembler assembler;
  private final NegotiationEventAssembler negotiationEventAssembler;
  private final LifecycleDescriptions lifecycleDescriptions;

  public NegotiationLifecycleController(
      NegotiationStateAssembler assembler,
      NegotiationEventAssembler negotiationEventAssembler,
      LifecycleDescriptions lifecycleDescriptions) {
    this.assembler = assembler;
    this.negotiationEventAssembler = negotiationEventAssembler;
    this.lifecycleDescriptions = lifecycleDescriptions;
  }

  /** Every State the version declares, Legacy States included, lowest Progress Order first. */
  @GetMapping(value = "/negotiation-lifecycle/states")
  @Operation(summary = "Retrieve metadata about all possible negotiation states")
  public CollectionModel<EntityModel<NegotiationStateMetadataDto>> getAllStates() {
    return assembler.toCollectionModel(
        lifecycleDescriptions.activeNegotiationDefinition().states().stream()
            .map(NegotiationLifecycleController::metadataOf)
            .toList());
  }

  /** One State of the same version, by its exact name. An unknown name is a 400. */
  @GetMapping(value = "/negotiation-lifecycle/states/{state}")
  @Operation(summary = "Retrieve metadata about all a specific negotiation state")
  public EntityModel<NegotiationStateMetadataDto> getState(@Valid @PathVariable String state) {
    return assembler.toModel(
        lifecycleDescriptions
            .activeNegotiationDefinition()
            .state(state)
            .map(NegotiationLifecycleController::metadataOf)
            .orElseThrow(
                () -> new IllegalArgumentException("Unknown Negotiation State: " + state)));
  }

  /**
   * Every Event the same version declares, whether or not a person can fire it, so the System
   * Events are listed.
   */
  @GetMapping(value = "/negotiation-lifecycle/events")
  @Operation(summary = "Retrieve metadata about all possible negotiation events")
  public CollectionModel<EntityModel<NegotiationEventMetadataDTO>> getAllEvents() {
    return negotiationEventAssembler.toCollectionModel(
        lifecycleDescriptions.activeNegotiationDefinition().events().stream()
            .map(NegotiationLifecycleController::metadataOf)
            .toList());
  }

  /** One Event of the same version. The name is upper-cased; an unknown name is an empty 400. */
  @GetMapping(value = "/negotiation-lifecycle/events/{event}")
  @Operation(summary = "Retrieve metadata about all a specific negotiation event")
  public EntityModel<NegotiationEventMetadataDTO> getEvent(@Valid @PathVariable String event) {
    return negotiationEventAssembler.toModel(
        lifecycleDescriptions
            .activeNegotiationDefinition()
            .event(event.toUpperCase())
            .map(NegotiationLifecycleController::metadataOf)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST)));
  }

  private static NegotiationStateMetadataDto metadataOf(StateDescription state) {
    return new NegotiationStateMetadataDto(state.name(), state.label(), state.description());
  }

  private static NegotiationEventMetadataDTO metadataOf(Description event) {
    return new NegotiationEventMetadataDTO(event.name(), event.label(), event.description());
  }
}
