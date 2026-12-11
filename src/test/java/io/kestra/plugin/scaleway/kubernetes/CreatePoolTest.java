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
class CreatePoolTest {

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
    void createsAutoscalingPool() throws Exception {
        mock.respondWith(200, """
            {"id":"p1","cluster_id":"c1","name":"workers","node_type":"DEV1-M","size":3,"min_size":2,"max_size":6,"autoscaling":true,"autohealing":true,"status":"creating"}
            """);

        var task = CreatePool.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .region(Property.ofValue("fr-par"))
            .clusterId(Property.ofValue("c1"))
            .name(Property.ofValue("workers"))
            .nodeType(Property.ofValue("DEV1-M"))
            .size(Property.ofValue(3))
            .autoscaling(Property.ofValue(true))
            .minSize(Property.ofValue(2))
            .maxSize(Property.ofValue(6))
            .build();

        var pool = task.run(runContextFactory.of(Map.of()));

        assertThat(pool.getId(), is("p1"));
        assertThat(pool.getAutoscaling(), is(true));
        assertThat(pool.getMinSize(), is(2));
        assertThat(pool.getMaxSize(), is(6));

        var request = mock.requests().getFirst();
        assertThat(request.method(), is("POST"));
        assertThat(request.path(), is("/k8s/v1/regions/fr-par/clusters/c1/pools"));
        assertThat(request.body(), containsString("\"node_type\":\"DEV1-M\""));
        assertThat(request.body(), containsString("\"min_size\":2"));
    }

    @Test
    void defaultsAutoscalingFalseAndAutohealingTrueWhenOmitted() throws Exception {
        mock.respondWith(200, "{\"id\":\"p1\",\"name\":\"workers\"}");

        var task = CreatePool.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .clusterId(Property.ofValue("c1"))
            .name(Property.ofValue("workers"))
            .nodeType(Property.ofValue("DEV1-M"))
            .size(Property.ofValue(3))
            .build();

        task.run(runContextFactory.of(Map.of()));

        var request = mock.requests().getFirst();
        assertThat(request.body(), containsString("\"autoscaling\":false"));
        assertThat(request.body(), containsString("\"autohealing\":true"));
        assertThat(request.body(), not(containsString("min_size")));
    }

    @Test
    void throwsOnApiError() {
        mock.respondWith(400, "{\"type\":\"invalid_arguments\",\"message\":\"unknown node type\"}");

        var task = CreatePool.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .clusterId(Property.ofValue("c1"))
            .name(Property.ofValue("workers"))
            .nodeType(Property.ofValue("NOT-A-TYPE"))
            .size(Property.ofValue(3))
            .build();

        var ex = assertThrows(IllegalStateException.class,
            () -> task.run(runContextFactory.of(Map.of())));
        assertThat(ex.getMessage(), containsString("unknown node type"));
    }
}
