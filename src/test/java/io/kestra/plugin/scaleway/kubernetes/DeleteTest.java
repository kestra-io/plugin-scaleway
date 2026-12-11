package io.kestra.plugin.scaleway.kubernetes;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.kestra.core.junit.annotations.KestraTest;
import io.kestra.core.models.property.Property;
import io.kestra.core.runners.RunContextFactory;
import io.kestra.core.utils.IdUtils;
import io.kestra.plugin.scaleway.ScalewayApiException;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.delete;
import static com.github.tomakehurst.wiremock.client.WireMock.deleteRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.jsonResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;

@KestraTest
@WireMockTest
class DeleteTest {
    @Inject
    private RunContextFactory runContextFactory;

    @Test
    void deletesClusterWithAdditionalResources(WireMockRuntimeInfo wm) throws Exception {
        stubFor(delete(urlPathEqualTo("/k8s/v1/regions/pl-waw/clusters/c1")).willReturn(okJson("""
            {"id":"c1","status":"deleting"}
            """)));

        var task = Delete.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(wm.getHttpBaseUrl()))
            .region(Property.ofValue("pl-waw"))
            .clusterId(Property.ofValue("c1"))
            .withAdditionalResources(Property.ofValue(true))
            .build();

        var output = task.run(runContextFactory.of(Map.of()));

        assertThat(output, is(nullValue()));
        verify(deleteRequestedFor(urlEqualTo("/k8s/v1/regions/pl-waw/clusters/c1?with_additional_resources=true")));
    }

    @Test
    void defaultsWithAdditionalResourcesToFalse(WireMockRuntimeInfo wm) throws Exception {
        stubFor(delete(urlPathEqualTo("/k8s/v1/regions/fr-par/clusters/c1")).willReturn(okJson("""
            {"id":"c1","status":"deleting"}
            """)));

        task(wm).run(runContextFactory.of(Map.of()));

        verify(deleteRequestedFor(urlEqualTo("/k8s/v1/regions/fr-par/clusters/c1?with_additional_resources=false")));
    }

    @Test
    void throwsOnApiError(WireMockRuntimeInfo wm) {
        stubFor(delete(urlPathEqualTo("/k8s/v1/regions/fr-par/clusters/c1")).willReturn(jsonResponse("""
            {"type":"permission_denied","message":"insufficient permissions"}
            """, 403)));

        var ex = assertThrows(ScalewayApiException.class, () -> task(wm).run(runContextFactory.of(Map.of())));

        assertThat(ex.getMessage(), containsString("insufficient permissions"));
    }

    @Test
    void rejectsClusterIdThatWouldRewriteThePath(WireMockRuntimeInfo wm) {
        var task = Delete.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(wm.getHttpBaseUrl()))
            .clusterId(Property.ofValue("../../../../iam/v1alpha1/api-keys/k1"))
            .build();

        var ex = assertThrows(IllegalArgumentException.class, () -> task.run(runContextFactory.of(Map.of())));

        assertThat(ex.getMessage(), containsString("clusterId must contain only letters, digits and hyphens"));
        verify(0, anyRequestedFor(anyUrl()));
    }

    private static Delete task(WireMockRuntimeInfo wm) {
        return Delete.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(wm.getHttpBaseUrl()))
            .clusterId(Property.ofValue("c1"))
            .build();
    }
}
