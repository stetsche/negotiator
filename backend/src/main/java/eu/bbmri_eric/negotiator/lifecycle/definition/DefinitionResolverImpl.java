package eu.bbmri_eric.negotiator.lifecycle.definition;

import java.util.List;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Definition Resolution while every Resource runs the Global Default Family. Associating a Resource
 * with a family, directly or through a Network, changes only {@link #resolveForResource()}.
 */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
class DefinitionResolverImpl implements DefinitionResolver {

  private final LifecycleDefinitionRepository definitions;

  @Override
  public long resolveForNegotiation() {
    List<LifecycleDefinition> active =
        definitions.findByScopeAndActiveTrue(DefinitionScope.NEGOTIATION);
    if (active.isEmpty()) {
      throw new DefinitionResolutionException(
          "No active NEGOTIATION-scope Definition Version exists");
    }
    if (active.size() > 1) {
      throw new DefinitionResolutionException(
          "Expected one Definition Family to have an active NEGOTIATION-scope Definition Version,"
              + " found "
              + active.stream().map(LifecycleDefinition::getFamilyKey).sorted().toList());
    }
    return active.getFirst().getId();
  }

  @Override
  public long resolveForResource() {
    return definitions
        .findByScopeAndActiveTrueAndGlobalDefaultTrue(DefinitionScope.RESOURCE)
        .map(LifecycleDefinition::getId)
        .orElseThrow(
            () ->
                new DefinitionResolutionException(
                    "No RESOURCE-scope Definition Family has an active Definition Version marked"
                        + " as the global default"));
  }
}
