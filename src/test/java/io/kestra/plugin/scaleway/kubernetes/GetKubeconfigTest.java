package io.kestra.plugin.scaleway.kubernetes;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.kestra.core.junit.annotations.KestraTest;
import io.kestra.core.models.property.Property;
import io.kestra.core.runners.RunContextFactory;
import io.kestra.core.utils.IdUtils;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;

@KestraTest
@WireMockTest
class GetKubeconfigTest {
    private static final String KUBECONFIG_URL = "/k8s/v1/regions/fr-par/clusters/c1/kubeconfig";
    private static final String KUBECONFIG_YAML = "apiVersion: v1\nkind: Config\nclusters:\n  - name: prod\n";

    @Inject
    private RunContextFactory runContextFactory;

    @Test
    void storesDecodedKubeconfig(WireMockRuntimeInfo wm) throws Exception {
        var encoded = Base64.getEncoder().encodeToString(KUBECONFIG_YAML.getBytes(StandardCharsets.UTF_8));
        stubFor(get(urlEqualTo(KUBECONFIG_URL)).willReturn(okJson("""
            {"name":"prod","content":"%s"}
            """.formatted(encoded))));

        var runContext = runContextFactory.of(Map.of());
        var output = task(wm).run(runContext);

        try (var stream = runContext.storage().getFile(output.getUri())) {
            assertThat(new String(stream.readAllBytes(), StandardCharsets.UTF_8), is(KUBECONFIG_YAML));
        }
        verify(getRequestedFor(urlEqualTo(KUBECONFIG_URL)));
    }

    @Test
    void throwsOnEmptyKubeconfigContent(WireMockRuntimeInfo wm) {
        stubFor(get(urlEqualTo(KUBECONFIG_URL)).willReturn(okJson("""
            {"name":"prod","content":""}
            """)));

        var ex = assertThrows(IllegalStateException.class, () -> task(wm).run(runContextFactory.of(Map.of())));

        assertThat(ex.getMessage(), containsString("Empty kubeconfig content"));
    }

    private static GetKubeconfig task(WireMockRuntimeInfo wm) {
        return GetKubeconfig.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(wm.getHttpBaseUrl()))
            .clusterId(Property.ofValue("c1"))
            .build();
    }
}
