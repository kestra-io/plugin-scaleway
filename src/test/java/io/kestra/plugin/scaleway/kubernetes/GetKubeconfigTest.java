package io.kestra.plugin.scaleway.kubernetes;

import io.kestra.core.junit.annotations.KestraTest;
import io.kestra.core.models.property.Property;
import io.kestra.core.models.tasks.common.FetchType;
import io.kestra.core.runners.RunContextFactory;
import jakarta.inject.Inject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;

@KestraTest
@Execution(ExecutionMode.SAME_THREAD)
class GetKubeconfigTest {

    @Inject
    private RunContextFactory runContextFactory;

    private MockScalewayServer mock;

    private static final String KUBECONFIG_YAML = "apiVersion: v1\nkind: Config\nclusters:\n  - name: prod\n";

    @BeforeEach
    void setUp() throws Exception {
        mock = new MockScalewayServer();
    }

    @AfterEach
    void tearDown() {
        mock.close();
    }

    private void respondWithEncodedKubeconfig() {
        var encoded = Base64.getEncoder().encodeToString(KUBECONFIG_YAML.getBytes(StandardCharsets.UTF_8));
        mock.respondWith(200, "{\"name\":\"prod\",\"content\":\"%s\",\"kind\":\"kubeconfig\",\"region\":\"fr-par\"}".formatted(encoded));
    }

    @Test
    void storesDecodedKubeconfigByDefault() throws Exception {
        respondWithEncodedKubeconfig();

        var task = GetKubeconfig.builder()
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .region(Property.ofValue("fr-par"))
            .clusterId(Property.ofValue("c1"))
            .build();

        var runContext = runContextFactory.of(Map.of());
        var output = task.run(runContext);

        assertThat(output.getUri(), is(notNullValue()));
        assertThat(output.getContent(), is(nullValue()));

        try (var is = runContext.storage().getFile(output.getUri())) {
            var stored = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(stored, is(KUBECONFIG_YAML));
        }

        var request = mock.requests().getFirst();
        assertThat(request.method(), is("GET"));
        assertThat(request.path(), is("/k8s/v1/regions/fr-par/clusters/c1/kubeconfig"));
    }

    @Test
    void returnsDecodedContentInlineWhenFetchTypeIsNone() throws Exception {
        respondWithEncodedKubeconfig();

        var task = GetKubeconfig.builder()
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .clusterId(Property.ofValue("c1"))
            .fetchType(Property.ofValue(FetchType.NONE))
            .build();

        var output = task.run(runContextFactory.of(Map.of()));

        assertThat(output.getContent(), is(KUBECONFIG_YAML));
        assertThat(output.getUri(), is(nullValue()));
    }

    @Test
    void throwsOnUnsupportedFetchType() {
        var task = GetKubeconfig.builder()
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .clusterId(Property.ofValue("c1"))
            .fetchType(Property.ofValue(FetchType.FETCH))
            .build();

        var ex = assertThrows(IllegalArgumentException.class,
            () -> task.run(runContextFactory.of(Map.of())));
        assertThat(ex.getMessage(), containsString("STORE or NONE"));
    }

    @Test
    void throwsOnEmptyKubeconfigContent() {
        mock.respondWith(200, "{\"name\":\"prod\",\"content\":\"\"}");

        var task = GetKubeconfig.builder()
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(mock.baseUrl()))
            .clusterId(Property.ofValue("c1"))
            .build();

        var ex = assertThrows(IllegalStateException.class,
            () -> task.run(runContextFactory.of(Map.of())));
        assertThat(ex.getMessage(), containsString("Empty kubeconfig content"));
    }
}
