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

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.jsonResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;

@KestraTest
@WireMockTest
class GetTest {
    private static final String CLUSTER_URL = "/k8s/v1/regions/nl-ams/clusters/c1";

    @Inject
    private RunContextFactory runContextFactory;

    @Test
    void getsCluster(WireMockRuntimeInfo wm) throws Exception {
        stubFor(get(urlEqualTo(CLUSTER_URL)).willReturn(okJson("""
            {"id":"c1","name":"prod-cluster","status":"ready","version":"1.30.5","project_id":"proj-1","created_at":"2026-01-01T00:00:00Z"}
            """)));

        var cluster = task(wm).run(runContextFactory.of(Map.of()));

        assertThat(cluster.getId(), is("c1"));
        assertThat(cluster.getStatus(), is("ready"));
        assertThat(cluster.toMap(), allOf(hasEntry("projectId", "proj-1"), hasEntry("createdAt", "2026-01-01T00:00:00Z"), not(hasKey("project_id"))));
        verify(getRequestedFor(urlEqualTo(CLUSTER_URL)).withHeader("X-Auth-Token", equalTo("test-secret-key")));
    }

    @Test
    void throwsOnNotFound(WireMockRuntimeInfo wm) {
        stubFor(get(urlEqualTo(CLUSTER_URL)).willReturn(jsonResponse("""
            {"type":"not_found","message":"cluster not found"}
            """, 404)));

        var ex = assertThrows(ScalewayApiException.class, () -> task(wm).run(runContextFactory.of(Map.of())));

        assertThat(ex.getMessage(), is("Scaleway API returned HTTP 404: [not_found] cluster not found. Check the resource ID and the region."));
    }

    @Test
    void throwsOnEmptyResponseBody(WireMockRuntimeInfo wm) {
        stubFor(get(urlEqualTo(CLUSTER_URL)).willReturn(ok()));

        var ex = assertThrows(IllegalStateException.class, () -> task(wm).run(runContextFactory.of(Map.of())));

        assertThat(ex.getMessage(), is("Scaleway API returned an empty response for GET /clusters/c1, retry the task."));
    }

    private static Get task(WireMockRuntimeInfo wm) {
        return Get.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(wm.getHttpBaseUrl()))
            .region(Property.ofValue("nl-ams"))
            .clusterId(Property.ofValue("c1"))
            .build();
    }
}
