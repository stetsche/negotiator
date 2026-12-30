package eu.bbmri_eric.negotiator.negotiation.dto;

import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.hateoas.server.core.Relation;

/** A Negotiation State as people see it, by its name. */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Relation(collectionRelation = "states", itemRelation = "state")
public class NegotiationStateMetadataDto implements Serializable {
  private String value;
  private String label;
  private String description;
}
