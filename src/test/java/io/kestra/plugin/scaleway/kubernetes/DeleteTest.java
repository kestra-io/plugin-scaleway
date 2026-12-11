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
class DeleteTest {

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
    void deletesClusterWithAdditionalResources() throws Exception {
        mock.respondWith(200, "{\"id\":\"c1\",\"status\":\"deleting\"}");

        var task = Delete.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .region(Property.ofValue("pl-waw"))
            .clusterId(Property.ofValue("c1"))
            .withAdditionalResources(Property.ofValue(true))
            .build();

        var output = task.run(runContextFactory.of(Map.of()));

        assertThat(output, is(nullValue()));

        var request = mock.requests().getFirst();
        assertThat(request.method(), is("DELETE"));
        assertThat(request.path(), is("/k8s/v1/regions/pl-waw/clusters/c1?with_additional_resources=true"));
    }

    @Test
    void defaultsWithAdditionalResourcesToFalse() throws Exception {
        mock.respondWith(200, "{\"id\":\"c1\",\"status\":\"deleting\"}");

        var task = Delete.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .clusterId(Property.ofValue("c1"))
            .build();

        task.run(runContextFactory.of(Map.of()));

        var request = mock.requests().getFirst();
        assertThat(request.path(), containsString("with_additional_resources=false"));
    }

    @Test
    void throwsOnApiError() {
        mock.respondWith(403, "{\"type\":\"permission_denied\",\"message\":\"insufficient permissions\"}");

        var task = Delete.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .clusterId(Property.ofValue("c1"))
            .build();

        var ex = assertThrows(IllegalStateException.class,
            () -> task.run(runContextFactory.of(Map.of())));
        assertThat(ex.getMessage(), containsString("insufficient permissions"));
    }
}
