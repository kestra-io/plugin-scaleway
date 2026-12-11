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

import java.util.List;
import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.jsonResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.notContaining;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;

@KestraTest
@WireMockTest
class CreateTest {
    private static final String CLUSTERS_URL = "/k8s/v1/regions/fr-par/clusters";

    @Inject
    private RunContextFactory runContextFactory;

    @Test
    void createsClusterWithNodePool(WireMockRuntimeInfo wm) throws Exception {
        stubFor(post(urlEqualTo(CLUSTERS_URL)).willReturn(okJson("""
            {"id":"c1","name":"prod-cluster","status":"creating","version":"1.30.5","region":"fr-par"}
            """)));

        var task = builder(wm)
            .pools(Property.ofValue(List.of(PoolSpec.builder().name("default").nodeType("DEV1-M").size(3).build())))
            .build();

        var cluster = task.run(runContextFactory.of(Map.of()));

        assertThat(cluster.getId(), is("c1"));
        assertThat(cluster.getStatus(), is("creating"));
        verify(postRequestedFor(urlEqualTo(CLUSTERS_URL))
            .withHeader("X-Auth-Token", equalTo("test-secret-key"))
            .withRequestBody(equalToJson("""
                {"project_id":"proj-1","name":"prod-cluster","version":"1.30.5","type":"kapsule","cni":"cilium",
                 "pools":[{"name":"default","node_type":"DEV1-M","size":3}]}
                """)));
    }

    @Test
    void createsClusterWithoutPools(WireMockRuntimeInfo wm) throws Exception {
        stubFor(post(urlEqualTo(CLUSTERS_URL)).willReturn(okJson("""
            {"id":"c1","name":"prod-cluster","status":"pool_required"}
            """)));

        var cluster = builder(wm).build().run(runContextFactory.of(Map.of()));

        assertThat(cluster.getStatus(), is("pool_required"));
        verify(postRequestedFor(urlEqualTo(CLUSTERS_URL)).withRequestBody(notContaining("pools")));
    }

    @Test
    void throwsOnApiError(WireMockRuntimeInfo wm) {
        stubFor(post(urlEqualTo(CLUSTERS_URL)).willReturn(jsonResponse("""
            {"type":"invalid_arguments","message":"invalid Kubernetes version"}
            """, 400)));

        var task = builder(wm).kubernetesVersion(Property.ofValue("not-a-version")).build();

        var ex = assertThrows(ScalewayApiException.class, () -> task.run(runContextFactory.of(Map.of())));

        assertThat(ex.getMessage(), containsString("invalid Kubernetes version"));
    }

    private static Create.CreateBuilder<?, ?> builder(WireMockRuntimeInfo wm) {
        return Create.builder()
            .id(IdUtils.create())
            .secretKey(Property.ofValue("test-secret-key"))
            .endpoint(Property.ofValue(wm.getHttpBaseUrl()))
            .projectId(Property.ofValue("proj-1"))
            .name(Property.ofValue("prod-cluster"))
            .kubernetesVersion(Property.ofValue("1.30.5"));
    }
}
