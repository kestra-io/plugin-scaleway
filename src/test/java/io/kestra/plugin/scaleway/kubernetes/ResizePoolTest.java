package io.kestra.plugin.scaleway.kubernetes;

import io.kestra.core.junit.annotations.KestraTest;
import io.kestra.core.models.property.Property;
import io.kestra.core.runners.RunContextFactory;
import io.kestra.core.utils.IdUtils;
import jakarta.inject.Inject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;

import java.util.Map;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;

@KestraTest
@Execution(ExecutionMode.SAME_THREAD)
class ResizePoolTest {

    @Inject
    private RunContextFactory runContextFactory;

    private MockScalewayServer mock;

    @BeforeEach
    void setUp() throws Exception {
        mock = new MockScalewayServer();
    }

    @AfterEach
    void tearDown() {
        mock.close();
    }

    @Test
    void resizesPoolToFixedSize() throws Exception {
        mock.respondWith(200, "{\"id\":\"p1\",\"size\":5,\"status\":\"scaling\"}");

        var task = ResizePool.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .region(Property.ofValue("fr-par"))
            .poolId(Property.ofValue("p1"))
            .size(Property.ofValue(5))
            .build();

        var pool = task.run(runContextFactory.of(Map.of()));

        assertThat(pool.getSize(), is(5));

        var request = mock.requests().getFirst();
        assertThat(request.method(), is("PATCH"));
        assertThat(request.path(), is("/k8s/v1/regions/fr-par/pools/p1"));
        assertThat(request.body(), is("{\"size\":5}"));
    }

    @Test
    void updatesAutoscalerBoundsOnly() throws Exception {
        mock.respondWith(200, "{\"id\":\"p1\",\"min_size\":2,\"max_size\":10}");

        var task = ResizePool.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .poolId(Property.ofValue("p1"))
            .minSize(Property.ofValue(2))
            .maxSize(Property.ofValue(10))
            .build();

        var pool = task.run(runContextFactory.of(Map.of()));

        assertThat(pool.toMap(), allOf(hasEntry("minSize", 2), hasEntry("maxSize", 10), not(hasKey("max_size"))));

        var request = mock.requests().getFirst();
        assertThat(request.body(), not(containsString("\"size\":")));
        assertThat(request.body(), containsString("\"min_size\":2"));
        assertThat(request.body(), containsString("\"max_size\":10"));
    }

    @Test
    void throwsWhenNoResizeFieldIsProvided() {
        var task = ResizePool.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .poolId(Property.ofValue("p1"))
            .build();

        var ex = assertThrows(IllegalArgumentException.class,
            () -> task.run(runContextFactory.of(Map.of())));
        assertThat(ex.getMessage(), containsString("size"));
        assertThat(mock.requests(), is(empty()));
    }

    @Test
    void rejectsNegativeSize() {
        var task = ResizePool.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .poolId(Property.ofValue("p1"))
            .size(Property.ofValue(-1))
            .build();

        var ex = assertThrows(IllegalArgumentException.class, () -> task.run(runContextFactory.of(Map.of())));

        assertThat(ex.getMessage(), is("size must be 0 or more, got -1"));
        assertThat(mock.requests(), is(empty()));
    }
}
