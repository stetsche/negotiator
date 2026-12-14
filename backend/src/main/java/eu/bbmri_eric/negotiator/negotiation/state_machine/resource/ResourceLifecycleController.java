package eu.bbmri_eric.negotiator.negotiation.state_machine.resource;

import eu.bbmri_eric.negotiator.governance.resource.dto.ResourceEventMetadataDto;
import eu.bbmri_eric.negotiator.governance.resource.dto.ResourceStateMetadataDto;
import eu.bbmri_eric.negotiator.lifecycle.LifecycleDescriptions;
import eu.bbmri_eric.negotiator.lifecycle.LifecycleDescriptions.Description;
import eu.bbmri_eric.negotiator.lifecycle.LifecycleDescriptions.StateDescription;
import eu.bbmri_eric.negotiator.negotiation.mappers.ResourceEventAssembler;
import eu.bbmri_eric.negotiator.negotiation.mappers.ResourceStateAssembler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Map;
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

@RestController
@RequestMapping(value = "/v3", produces = MediaTypes.HAL_JSON_VALUE)
@CommonsLog
@Tag(name = "Resource Lifecycle", description = "Information about the lifecycle of Resources")
public class ResourceLifecycleController {
  private final ResourceStateAssembler assembler;
  private final ResourceEventAssembler resourceEventAssembler;
  private final ResourceLifecycleService resourceLifecycleService;
  private final LifecycleDescriptions lifecycleDescriptions;

  public ResourceLifecycleController(
      ResourceStateAssembler assembler,
      ResourceEventAssembler resourceEventAssembler,
      ResourceLifecycleService resourceLifecycleService,
      LifecycleDescriptions lifecycleDescriptions) {
    this.assembler = assembler;
    this.resourceEventAssembler = resourceEventAssembler;
    this.resourceLifecycleService = resourceLifecycleService;
    this.lifecycleDescriptions = lifecycleDescriptions;
  }

  /**
   * Every State of the Resource Lifecycle that new links start on, Legacy States included, lowest
   * Progress Order first. The endpoint names no Lifecycle, so there is no pin to read through. It
   * describes the active version of the Global Default Family. A Lifecycle in flight reads its own
   * labels through its pin elsewhere.
   */
  @GetMapping(value = "/resource-lifecycle/states")
  @Operation(summary = "Retrieve metadata about all possible resource states")
  public CollectionModel<EntityModel<ResourceStateMetadataDto>> getAllStates() {
    return assembler.toCollectionModel(
        lifecycleDescriptions.activeResourceDefinition().states().stream()
            .map(ResourceLifecycleController::metadataOf)
            .toList());
  }

  /** One State of the same version, by its exact name. An unknown name is a 400. */
  @GetMapping(value = "/resource-lifecycle/states/{state}")
  @Operation(summary = "Retrieve metadata about all a specific resource state")
  public EntityModel<ResourceStateMetadataDto> getState(@Valid @PathVariable String state) {
    return assembler.toModel(
        lifecycleDescriptions
            .activeResourceDefinition()
            .state(state)
            .map(ResourceLifecycleController::metadataOf)
            .orElseThrow(() -> new IllegalArgumentException("Unknown Resource State: " + state)));
  }

  private static ResourceStateMetadataDto metadataOf(StateDescription state) {
    return new ResourceStateMetadataDto(
        state.name(), state.progressOrder(), state.label(), state.description());
  }

  /**
   * Every Event the same version declares, whether or not it sits on a Transition, so the Override
   * Event is listed.
   */
  @GetMapping(value = "/resource-lifecycle/events")
  @Operation(summary = "Retrieve metadata about all possible resource events")
  public CollectionModel<EntityModel<ResourceEventMetadataDto>> getAllEvents() {
    return resourceEventAssembler.toCollectionModel(
        lifecycleDescriptions.activeResourceDefinition().events().stream()
            .map(ResourceLifecycleController::metadataOf)
            .toList());
  }

  /** One Event of the same version. The name is upper-cased; an unknown name is an empty 400. */
  @GetMapping(value = "/resource-lifecycle/events/{event}")
  @Operation(summary = "Retrieve metadata about all a specific resource event")
  public EntityModel<ResourceEventMetadataDto> getEvent(@Valid @PathVariable String event) {
    return resourceEventAssembler.toModel(
        lifecycleDescriptions
            .activeResourceDefinition()
            .event(event.toUpperCase())
            .map(ResourceLifecycleController::metadataOf)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST)));
  }

  private static ResourceEventMetadataDto metadataOf(Description event) {
    return new ResourceEventMetadataDto(event.name(), event.label(), event.description());
  }

  @GetMapping(value = "/resource-lifecycle")
  @Operation(summary = "Retrieve a state machine diagram with all states and transitions")
  public EntityModel<Map<String, Object>> getStateMachineDiagram() {
    return EntityModel.of(resourceLifecycleService.getStateMachineDiagram());
  }
}
