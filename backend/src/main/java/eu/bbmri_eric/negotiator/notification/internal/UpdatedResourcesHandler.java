package eu.bbmri_eric.negotiator.notification.internal;

import eu.bbmri_eric.negotiator.negotiation.NewResourcesAddedEvent;
import jakarta.transaction.Transactional;
import lombok.extern.apachecommons.CommonsLog;
import org.springframework.stereotype.Component;

/**
 * Runs Spawn after Resources are linked to an IN_PROGRESS Negotiation. The request has already
 * given the new links a State, so this starts only the Resources that still lack one, and notifies
 * their representatives.
 */
@Component
@CommonsLog
class UpdatedResourcesHandler implements NotificationStrategy<NewResourcesAddedEvent> {

  private final ResourceNotificationService resourceNotificationService;

  UpdatedResourcesHandler(ResourceNotificationService resourceNotificationService) {
    this.resourceNotificationService = resourceNotificationService;
  }

  @Override
  public Class<NewResourcesAddedEvent> getSupportedEventType() {
    return NewResourcesAddedEvent.class;
  }

  @Override
  @Transactional
  public void notify(NewResourcesAddedEvent event) {
    resourceNotificationService.startResourceLifecyclesAndNotify(event.getNegotiationId());
  }
}
