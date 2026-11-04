package eu.bbmri_eric.negotiator.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;

/**
 * Fails when a ModelMapper upgrade breaks {@link ModelMapperCacheReset}. The reset reaches
 * ModelMapper's static caches by reflection, and Spring only logs a failure in a close listener, so
 * without this test the heap leak would come back silently. If it fails, update the field names to
 * match the new {@code PropertyInfoRegistry}. Remove both, and the {@code spring.factories} entry,
 * once ModelMapper stops caching by {@code Configuration} in static maps.
 */
class ModelMapperCacheResetTest {

  public static class Source {
    private String name = "a";

    public String getName() {
      return name;
    }
  }

  public static class Target {
    private String name;

    public String getName() {
      return name;
    }

    public void setName(String name) {
      this.name = name;
    }
  }

  @Test
  void clearEmptiesTheCachesAMappingFilled() throws Exception {
    new ModelMapper().map(new Source(), Target.class);
    assertFalse(cache("ACCESSOR_CACHE").isEmpty());
    assertFalse(cache("MUTATOR_CACHE").isEmpty());

    ModelMapperCacheReset.clear();

    assertTrue(cache("ACCESSOR_CACHE").isEmpty());
    assertTrue(cache("MUTATOR_CACHE").isEmpty());
    assertTrue(cache("FIELD_CACHE").isEmpty());
  }

  private static Map<?, ?> cache(String name) throws Exception {
    Field field =
        Class.forName("org.modelmapper.internal.PropertyInfoRegistry").getDeclaredField(name);
    field.setAccessible(true);
    return (Map<?, ?>) field.get(null);
  }
}
