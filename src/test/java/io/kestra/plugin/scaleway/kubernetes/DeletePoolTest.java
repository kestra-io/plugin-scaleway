package io.kestra.plugin.scaleway.kubernetes;

import io.kestra.core.junit.annotations.KestraTest;
import io.kestra.core.models.property.Property;
import io.kestra.core.runners.RunContextFactory;
import io.kestra.plugin.scaleway.ScalewayHttp;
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
class DeletePoolTest {

    @Inject
    private RunContextFactory runContextFactory;

    private MockScalewayServer mock;

    @BeforeEach
    void setUp() throws Exception {
        mock = new MockScalewayServer();
        ScalewayHttp.apiBaseUrl = mock.baseUrl();
    }

    @AfterEach
    void tearDown() {
        mock.close();
        ScalewayHttp.apiBaseUrl = "https://api.scaleway.com";
    }

    @Test
    void deletesPool() throws Exception {
        mock.respondWith(200, "{\"id\":\"p1\",\"status\":\"deleting\"}");

        var task = DeletePool.builder()
            .secretKey(Property.ofValue("test-secret-key"))
            .region(Property.ofValue("fr-par"))
            .poolId(Property.ofValue("p1"))
            .build();

        var output = task.run(runContextFactory.of(Map.of()));

        assertThat(output, is(notNullValue()));

        var request = mock.requests().getFirst();
        assertThat(request.method(), is("DELETE"));
        assertThat(request.path(), is("/k8s/v1/regions/fr-par/pools/p1"));
    }

    @Test
    void throwsOnApiError() {
        mock.respondWith(404, "{\"type\":\"not_found\",\"message\":\"pool not found\"}");

        var task = DeletePool.builder()
            .secretKey(Property.ofValue("test-secret-key"))
            .poolId(Property.ofValue("unknown-pool"))
            .build();

        var ex = assertThrows(IllegalStateException.class,
            () -> task.run(runContextFactory.of(Map.of())));
        assertThat(ex.getMessage(), containsString("pool not found"));
    }
}
