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
import java.util.UUID;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;

@KestraTest
@Execution(ExecutionMode.SAME_THREAD)
class GetTest {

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
    void getsCluster() throws Exception {
        var clusterId = UUID.randomUUID().toString();
        mock.respondWith(200, """
            {"id":"%s","name":"prod-cluster","status":"ready","version":"1.30.5","project_id":"proj-1","created_at":"2026-01-01T00:00:00Z"}
            """.formatted(clusterId));

        var task = Get.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .region(Property.ofValue("nl-ams"))
            .clusterId(Property.ofValue(clusterId))
            .build();

        var cluster = task.run(runContextFactory.of(Map.of()));

        assertThat(cluster.getId(), is(clusterId));
        assertThat(cluster.getStatus(), is("ready"));
        assertThat(cluster.toMap(), allOf(hasEntry("projectId", "proj-1"), hasEntry("createdAt", "2026-01-01T00:00:00Z"), not(hasKey("project_id"))));

        var request = mock.requests().getFirst();
        assertThat(request.method(), is("GET"));
        assertThat(request.path(), is("/k8s/v1/regions/nl-ams/clusters/%s".formatted(clusterId)));
        assertThat(request.authHeader(), is("test-secret-key"));
    }

    @Test
    void throwsOnNotFound() {
        mock.respondWith(404, "{\"type\":\"not_found\",\"message\":\"cluster not found\"}");

        var task = Get.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .clusterId(Property.ofValue("unknown-cluster"))
            .build();

        var ex = assertThrows(IllegalStateException.class,
            () -> task.run(runContextFactory.of(Map.of())));
        assertThat(ex.getMessage(), containsString("cluster not found"));
    }

    @Test
    void throwsOnEmptyResponseBody() {
        mock.respondWith(200, "");

        var task = Get.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .clusterId(Property.ofValue("some-cluster"))
            .build();

        var ex = assertThrows(IllegalStateException.class,
            () -> task.run(runContextFactory.of(Map.of())));
        assertThat(ex.getMessage(), containsString("Empty response"));
    }
}
