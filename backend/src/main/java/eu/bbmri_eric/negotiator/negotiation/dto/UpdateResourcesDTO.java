package eu.bbmri_eric.negotiator.negotiation.dto;

import eu.bbmri_eric.negotiator.lifecycle.WellKnownResourceStates;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Getter
@Setter
@ToString
@NoArgsConstructor
public class UpdateResourcesDTO {
  @NotNull(message = "You must provide at least one resource to update.")
  @NotEmpty(message = "You must provide at least one resource to update.")
  private List<Long> resourceIds;

  /**
   * Name of the State to put the listed Resources into.
   *
   * <p>A request that names no State gets the Well-known State {@code SUBMITTED}. An explicit
   * {@code null} is refused: no link may lose its State. The update checks the name against each
   * listed link's Definition Version and refuses one it does not declare. The check is not here,
   * because the body names no Lifecycle.
   */
  @Schema(
      description = "Name of the state to put the listed resources into",
      example = "RESOURCE_AVAILABLE")
  @NotNull(message = "The state must not be null.")
  private String state = WellKnownResourceStates.SUBMITTED;

  public UpdateResourcesDTO(List<Long> resourceIds) {
    this.resourceIds = resourceIds;
  }

  public UpdateResourcesDTO(List<Long> resourceIds, String state) {
    this.resourceIds = resourceIds;
    this.state = state;
  }
}
