package eu.bbmri_eric.negotiator.config;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextClosedEvent;

/**
 * Clears ModelMapper's static property caches whenever a test context closes. Their keys hold each
 * context's ModelMapper configuration, whose converters capture Spring beans, and nothing evicts
 * them, so without this every closed context stays on the heap and a full test run runs out of
 * memory. Registered in the test {@code META-INF/spring.factories}.
 */
public class ModelMapperCacheReset implements ApplicationListener<ContextClosedEvent> {

  private static final String REGISTRY = "org.modelmapper.internal.PropertyInfoRegistry";
  private static final List<String> CACHES =
      List.of("MUTATOR_CACHE", "ACCESSOR_CACHE", "FIELD_CACHE");

  @Override
  public void onApplicationEvent(ContextClosedEvent event) {
    clear();
  }

  static void clear() {
    try {
      Class<?> registry = Class.forName(REGISTRY);
      for (String name : CACHES) {
        Field field = registry.getDeclaredField(name);
        field.setAccessible(true);
        ((Map<?, ?>) field.get(null)).clear();
      }
    } catch (ReflectiveOperationException e) {
      throw new IllegalStateException(
          "ModelMapper's PropertyInfoRegistry changed; the test context leak guard needs updating",
          e);
    }
  }
}
