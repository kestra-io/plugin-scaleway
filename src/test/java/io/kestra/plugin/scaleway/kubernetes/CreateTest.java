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

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;

@KestraTest
@Execution(ExecutionMode.SAME_THREAD)
class CreateTest {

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
    void createsClusterWithNodePool() throws Exception {
        var clusterId = UUID.randomUUID().toString();
        mock.respondWith(200, """
            {"id":"%s","name":"prod-cluster","status":"creating","version":"1.30.5","region":"fr-par"}
            """.formatted(clusterId));

        var task = Create.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .region(Property.ofValue("fr-par"))
            .name(Property.ofValue("prod-cluster"))
            .kubernetesVersion(Property.ofValue("1.30.5"))
            .pools(Property.ofValue(List.of(Map.of("name", "default", "node_type", "DEV1-M", "size", 3))))
            .build();

        var cluster = task.run(runContextFactory.of(Map.of()));

        assertThat(cluster.getId(), is(clusterId));
        assertThat(cluster.getName(), is("prod-cluster"));
        assertThat(cluster.getStatus(), is("creating"));

        assertThat(mock.requests(), hasSize(1));
        var request = mock.requests().getFirst();
        assertThat(request.method(), is("POST"));
        assertThat(request.path(), is("/k8s/v1/regions/fr-par/clusters"));
        assertThat(request.authHeader(), is("test-secret-key"));
        assertThat(request.body(), containsString("\"name\":\"prod-cluster\""));
        assertThat(request.body(), containsString("\"node_type\":\"DEV1-M\""));
    }

    @Test
    void createsClusterWithoutPools() throws Exception {
        mock.respondWith(200, "{\"id\":\"c1\",\"name\":\"prod-cluster\",\"status\":\"pool_required\"}");

        var task = Create.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .name(Property.ofValue("prod-cluster"))
            .kubernetesVersion(Property.ofValue("1.30.5"))
            .build();

        var cluster = task.run(runContextFactory.of(Map.of()));

        assertThat(cluster.getStatus(), is("pool_required"));
        assertThat(mock.requests().getFirst().body(), not(containsString("pools")));
    }

    @Test
    void throwsOnApiError() {
        mock.respondWith(400, "{\"type\":\"invalid_arguments\",\"message\":\"invalid Kubernetes version\"}");

        var task = Create.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .name(Property.ofValue("prod-cluster"))
            .kubernetesVersion(Property.ofValue("not-a-version"))
            .pools(Property.ofValue(List.of(Map.of("name", "default", "node_type", "DEV1-M", "size", 3))))
            .build();

        var ex = assertThrows(IllegalStateException.class,
            () -> task.run(runContextFactory.of(Map.of())));
        assertThat(ex.getMessage(), containsString("invalid Kubernetes version"));
    }
}
